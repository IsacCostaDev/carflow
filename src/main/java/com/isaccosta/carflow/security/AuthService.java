package com.isaccosta.carflow.security;

import com.isaccosta.carflow.common.exception.RecursoDuplicadoException;
import com.isaccosta.carflow.common.util.IdGenerator;
import com.isaccosta.carflow.security.dto.AuthResponse;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.security.dto.LojaVinculoResponse;
import com.isaccosta.carflow.security.dto.RefreshTokenRequest;
import com.isaccosta.carflow.security.dto.RegistrarLojaRequest;
import com.isaccosta.carflow.security.dto.TrocarLojaRequest;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.Role;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final LojaRepository lojaRepository;
    private final LojaMembroRepository lojaMembroRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;

    @Value("${security.jwt.access-token-expiration-ms}")
    private long accessTokenExpirationMs;

    public AuthService(
            UsuarioRepository usuarioRepository,
            LojaRepository lojaRepository,
            LojaMembroRepository lojaMembroRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LoginRateLimiter loginRateLimiter) {
        this.usuarioRepository = usuarioRepository;
        this.lojaRepository = lojaRepository;
        this.lojaMembroRepository = lojaMembroRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
    }

    @Transactional
    public AuthResponse registrarLoja(RegistrarLojaRequest request) {
        return registrarLoja(request, "local");
    }

    @Transactional
    public AuthResponse registrarLoja(RegistrarLojaRequest request, String clientIp) {
        String rateLimitKey = LoginRateLimiter.key(clientIp, request.emailResponsavel());
        loginRateLimiter.checkAllowed(rateLimitKey);

        if (lojaRepository.existsByCnpj(request.cnpj())) {
            throw new RecursoDuplicadoException("Já existe uma loja cadastrada com o CNPJ: %s".formatted(request.cnpj()));
        }
        if (lojaRepository.existsBySlug(request.slug())) {
            throw new RecursoDuplicadoException("Já existe uma loja cadastrada com o slug: %s".formatted(request.slug()));
        }

        Usuario responsavel = usuarioRepository.findByEmailIgnoreCase(request.emailResponsavel())
                .map(existente -> {
                    if (!existente.isAtivo()
                            || !passwordEncoder.matches(request.senhaResponsavel(), existente.getSenhaHash())) {
                        loginRateLimiter.recordFailure(rateLimitKey);
                        throw new RecursoDuplicadoException(
                                "Já existe uma conta cadastrada com este e-mail. Para abrir uma nova filial, informe a senha atual da conta.");
                    }
                    loginRateLimiter.recordSuccess(rateLimitKey);
                    return existente;
                })
                .orElseGet(() -> usuarioRepository.save(Usuario.builder()
                        .nome(request.nomeResponsavel().trim())
                        .email(request.emailResponsavel())
                        .senhaHash(passwordEncoder.encode(request.senhaResponsavel()))
                        .build()));

        Loja loja = lojaRepository.save(Loja.builder()
                .razaoSocial(request.razaoSocial().trim())
                .nomeFantasia(request.nomeFantasia().trim())
                .cnpj(request.cnpj())
                .telefone(request.telefone().trim())
                .slug(request.slug())
                .build());

        LojaMembro membroDono = lojaMembroRepository.save(LojaMembro.builder()
                .loja(loja)
                .usuario(responsavel)
                .role(Role.DONO)
                .build());

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(responsavel.getId());
        return emitSession(responsavel, membroDono, vinculosAtivos, IdGenerator.v7());
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse login(LoginRequest request) {
        return login(request, "local");
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse login(LoginRequest request, String clientIp) {
        String emailNormalizado = request.email().trim().toLowerCase();
        String rateLimitKey = LoginRateLimiter.key(clientIp, emailNormalizado);
        loginRateLimiter.checkAllowed(rateLimitKey);

        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> {
                    loginRateLimiter.recordFailure(rateLimitKey);
                    return new BadCredentialsException("Credenciais inválidas");
                });

        if (!usuario.isAtivo() || !passwordEncoder.matches(request.senha(), usuario.getSenhaHash())) {
            loginRateLimiter.recordFailure(rateLimitKey);
            throw new BadCredentialsException("Credenciais inválidas");
        }

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(usuario.getId());
        if (vinculosAtivos.isEmpty()) {
            loginRateLimiter.recordFailure(rateLimitKey);
            throw new BadCredentialsException("Credenciais inválidas");
        }

        loginRateLimiter.recordSuccess(rateLimitKey);
        LojaMembro membroPrincipal = vinculosAtivos.getFirst();
        return emitSession(usuario, membroPrincipal, vinculosAtivos, IdGenerator.v7());
    }

    @Transactional
    public AuthResponse trocarLoja(String emailAutenticado, TrocarLojaRequest request) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(emailAutenticado)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new BadCredentialsException("Usuário inválido ou inativo"));

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(usuario.getId());
        LojaMembro membroAlvo = vinculosAtivos.stream()
                .filter(m -> m.getLoja().getId().equals(request.lojaId()))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Você não possui vínculo ativo com a loja selecionada."));

        return emitSession(usuario, membroAlvo, vinculosAtivos, IdGenerator.v7());
    }

    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        JwtService.TokenPayload payload = jwtService.parseRefreshToken(request.refreshToken())
                .orElseThrow(() -> new BadCredentialsException("Refresh token inválido ou expirado"));

        String tokenHash = TokenHashUtil.sha256Hex(request.refreshToken());
        // SELECT ... FOR UPDATE serializa chamadas concorrentes com o mesmo token no PostgreSQL
        RefreshToken storedToken = refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> new BadCredentialsException("Refresh token não reconhecido ou expirado"));

        if (storedToken.isRevoked()) {
            // Detecção de reuso: possível roubo de token -> invalida toda a família de sessão!
            refreshTokenRepository.revokeAllByFamilyId(storedToken.getFamilyId());
            throw new BadCredentialsException("Refresh token reutilizado ou revogado. Faça login novamente.");
        }

        if (storedToken.isExpired()) {
            storedToken.setRevoked(true);
            refreshTokenRepository.save(storedToken);
            throw new BadCredentialsException("Refresh token expirado");
        }

        LojaMembro membroAtual = lojaMembroRepository.findActiveMembership(payload.userId(), payload.lojaId())
                .orElseThrow(() -> {
                    refreshTokenRepository.revokeAllByFamilyId(storedToken.getFamilyId());
                    return new BadCredentialsException("Vínculo ou sessão inativa");
                });

        // Rotação: revoga o token consumido e emite novo par mantendo a mesma familyId
        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(payload.userId());
        return emitSession(membroAtual.getUsuario(), membroAtual, vinculosAtivos, storedToken.getFamilyId());
    }

    @Transactional
    public void logout(RefreshTokenRequest request) {
        String tokenHash = TokenHashUtil.sha256Hex(request.refreshToken());
        refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .ifPresent(token -> refreshTokenRepository.revokeAllByFamilyId(token.getFamilyId()));
    }

    private AuthResponse emitSession(
            Usuario usuario,
            LojaMembro membroAtual,
            List<LojaMembro> vinculosAtivos,
            UUID familyId) {
        String accessToken = jwtService.generateAccessToken(usuario, membroAtual);
        String refreshToken = jwtService.generateRefreshToken(usuario, membroAtual);

        refreshTokenRepository.save(RefreshToken.builder()
                .usuario(usuario)
                .loja(membroAtual.getLoja())
                .familyId(familyId)
                .tokenHash(TokenHashUtil.sha256Hex(refreshToken))
                .expiresAt(Instant.now().plusMillis(jwtService.getRefreshTokenExpirationMs()))
                .revoked(false)
                .build());

        List<LojaVinculoResponse> lojas = vinculosAtivos.stream()
                .map(LojaVinculoResponse::from)
                .toList();

        return new AuthResponse(
                accessToken,
                refreshToken,
                "Bearer",
                accessTokenExpirationMs / 1000,
                membroAtual.getLoja().getId(),
                membroAtual.getLoja().getSlug(),
                membroAtual.getRole(),
                lojas);
    }
}
