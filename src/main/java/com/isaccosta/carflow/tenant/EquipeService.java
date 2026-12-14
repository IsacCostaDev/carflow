package com.isaccosta.carflow.tenant;

import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import com.isaccosta.carflow.common.exception.RecursoDuplicadoException;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.common.exception.RegraNegocioException;
import com.isaccosta.carflow.tenant.dto.AtualizarMembroRequest;
import com.isaccosta.carflow.tenant.dto.CadastrarMembroRequest;
import com.isaccosta.carflow.tenant.dto.MembroEquipeResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class EquipeService {

    private final LojaRepository lojaRepository;
    private final UsuarioRepository usuarioRepository;
    private final LojaMembroRepository lojaMembroRepository;
    private final PasswordEncoder passwordEncoder;

    public EquipeService(
            LojaRepository lojaRepository,
            UsuarioRepository usuarioRepository,
            LojaMembroRepository lojaMembroRepository,
            PasswordEncoder passwordEncoder) {
        this.lojaRepository = lojaRepository;
        this.usuarioRepository = usuarioRepository;
        this.lojaMembroRepository = lojaMembroRepository;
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

        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(request.email())
                .orElseGet(() -> {
                    if (request.senhaInicial() == null || request.senhaInicial().isBlank()) {
                        throw new ParametroInvalidoException(
                                "A senha inicial é obrigatória para cadastrar um novo usuário.");
                    }
                    return usuarioRepository.save(Usuario.builder()
                            .nome(request.nome().trim())
                            .email(request.email())
                            .senhaHash(passwordEncoder.encode(request.senhaInicial()))
                            .build());
                });

        if (lojaMembroRepository.existsByLojaIdAndUsuarioId(lojaId, usuario.getId())) {
            throw new RecursoDuplicadoException(
                    "Este usuário já possui vínculo cadastrado nesta loja.");
        }

        LojaMembro membro = lojaMembroRepository.save(LojaMembro.builder()
                .loja(loja)
                .usuario(usuario)
                .role(request.role())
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
