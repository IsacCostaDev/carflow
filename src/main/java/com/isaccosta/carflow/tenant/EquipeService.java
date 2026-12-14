package com.isaccosta.carflow.tenant;

import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import com.isaccosta.carflow.common.exception.RecursoDuplicadoException;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.common.exception.RegraNegocioException;
import com.isaccosta.carflow.tenant.dto.AtualizarMembroRequest;
import com.isaccosta.carflow.tenant.dto.CadastrarMembroRequest;
import com.isaccosta.carflow.tenant.dto.ConviteEquipeResponse;
import com.isaccosta.carflow.tenant.dto.MembroEquipeResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class EquipeService {

    private static final long VALIDADE_CONVITE_DIAS = 7L;

    private final LojaRepository lojaRepository;
    private final UsuarioRepository usuarioRepository;
    private final LojaMembroRepository lojaMembroRepository;
    private final ConviteEquipeRepository conviteEquipeRepository;
    private final PasswordEncoder passwordEncoder;

    public EquipeService(
            LojaRepository lojaRepository,
            UsuarioRepository usuarioRepository,
            LojaMembroRepository lojaMembroRepository,
            ConviteEquipeRepository conviteEquipeRepository,
            PasswordEncoder passwordEncoder) {
        this.lojaRepository = lojaRepository;
        this.usuarioRepository = usuarioRepository;
        this.lojaMembroRepository = lojaMembroRepository;
        this.conviteEquipeRepository = conviteEquipeRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<MembroEquipeResponse> listarEquipe() {
        UUID lojaId = requireTenantId();
        return lojaMembroRepository.findAllByLojaIdWithUsuario(lojaId)
                .stream()
                .map(MembroEquipeResponse::fromEntity)
                .toList();
    }

    @Transactional
    public MembroEquipeResponse adicionarMembro(CadastrarMembroRequest request) {
        UUID lojaId = requireTenantId();
        Loja loja = lojaRepository.findById(lojaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Loja não encontrada."));

        Optional<Usuario> usuarioExistente = usuarioRepository.findByEmailIgnoreCase(request.email());

        // Conta global já existente: cria convite pendente (exige aceite explícito e não vaza PII!)
        if (usuarioExistente.isPresent()) {
            Usuario existente = usuarioExistente.get();
            if (lojaMembroRepository.existsByLojaIdAndUsuarioId(lojaId, existente.getId())) {
                throw new RecursoDuplicadoException(
                        "Este usuário já possui vínculo cadastrado nesta loja.");
            }
            if (conviteEquipeRepository.existsByLojaIdAndEmailConvidadoIgnoreCaseAndStatusAndExpiresAtAfter(
                    lojaId, request.email(), StatusConvite.PENDENTE, Instant.now())) {
                throw new RecursoDuplicadoException(
                        "Já existe um convite pendente para este e-mail nesta loja.");
            }

            ConviteEquipe convite = conviteEquipeRepository.save(ConviteEquipe.builder()
                    .loja(loja)
                    .emailConvidado(request.email())
                    .role(request.role())
                    .status(StatusConvite.PENDENTE)
                    .expiresAt(Instant.now().plus(VALIDADE_CONVITE_DIAS, ChronoUnit.DAYS))
                    .build());

            return MembroEquipeResponse.fromConvitePendente(convite, request.nome().trim());
        }

        if (request.senhaInicial() == null || request.senhaInicial().isBlank()) {
            throw new ParametroInvalidoException(
                    "A senha inicial é obrigatória para cadastrar um novo usuário.");
        }

        Usuario novoUsuario = usuarioRepository.save(Usuario.builder()
                .nome(request.nome().trim())
                .email(request.email())
                .senhaHash(passwordEncoder.encode(request.senhaInicial()))
                .build());

        LojaMembro membro = lojaMembroRepository.save(LojaMembro.builder()
                .loja(loja)
                .usuario(novoUsuario)
                .role(request.role())
                .build());

        return MembroEquipeResponse.fromEntity(membro);
    }

    @Transactional(readOnly = true)
    public List<ConviteEquipeResponse> listarMeusConvitesPendentes(String emailAutenticado) {
        return conviteEquipeRepository.findPendingByEmail(emailAutenticado, Instant.now())
                .stream()
                .map(ConviteEquipeResponse::fromEntity)
                .toList();
    }

    @Transactional
    public MembroEquipeResponse aceitarConvite(UUID conviteId, String emailAutenticado) {
        ConviteEquipe convite = conviteEquipeRepository.findByIdWithLoja(conviteId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Convite não encontrado com o ID: %s".formatted(conviteId)));

        if (!convite.getEmailConvidado().equalsIgnoreCase(emailAutenticado)) {
            throw new AccessDeniedException("Este convite não pertence ao usuário autenticado.");
        }

        if (convite.getStatus() != StatusConvite.PENDENTE || convite.isExpired()) {
            throw new RegraNegocioException("Este convite não está mais disponível ou já expirou.");
        }

        if (!convite.getLoja().isAtivo()) {
            throw new RegraNegocioException("A loja deste convite está inativa.");
        }

        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(emailAutenticado)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário autenticado não encontrado."));

        if (lojaMembroRepository.existsByLojaIdAndUsuarioId(convite.getLoja().getId(), usuario.getId())) {
            throw new RecursoDuplicadoException("Você já possui vínculo cadastrado nesta loja.");
        }

        convite.setStatus(StatusConvite.ACEITO);
        conviteEquipeRepository.save(convite);

        LojaMembro membro = lojaMembroRepository.save(LojaMembro.builder()
                .loja(convite.getLoja())
                .usuario(usuario)
                .role(convite.getRole())
                .build());

        return MembroEquipeResponse.fromEntity(membro);
    }

    @Transactional
    public MembroEquipeResponse atualizarMembro(UUID membroId, AtualizarMembroRequest request) {
        UUID lojaId = requireTenantId();
        LojaMembro membro = lojaMembroRepository.findByIdAndLojaId(membroId, lojaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Membro da equipe não encontrado com o ID: %s".formatted(membroId)));

        Role novoRole = request.role() != null ? request.role() : membro.getRole();
        boolean novoAtivo = request.ativo() != null ? request.ativo() : membro.isAtivo();

        boolean removendoDonoAtivo = membro.getRole() == Role.DONO && membro.isAtivo()
                && (novoRole != Role.DONO || !novoAtivo);

        if (removendoDonoAtivo && lojaMembroRepository.countByLojaIdAndRoleAndAtivoTrue(lojaId, Role.DONO) <= 1) {
            throw new RegraNegocioException(
                    "A loja deve manter pelo menos um DONO ativo.");
        }

        membro.setRole(novoRole);
        membro.setAtivo(novoAtivo);

        LojaMembro atualizado = lojaMembroRepository.save(membro);
        return MembroEquipeResponse.fromEntity(atualizado);
    }

    private UUID requireTenantId() {
        UUID lojaId = TenantContext.getTenantId();
        if (lojaId == null) {
            throw new RegraNegocioException("Contexto de loja ativa não identificado.");
        }
        return lojaId;
    }
}
