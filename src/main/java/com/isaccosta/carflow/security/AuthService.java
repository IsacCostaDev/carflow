package com.isaccosta.carflow.security;

import com.isaccosta.carflow.security.dto.AuthResponse;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.security.dto.LojaVinculoResponse;
import com.isaccosta.carflow.security.dto.RefreshTokenRequest;
import com.isaccosta.carflow.security.dto.TrocarLojaRequest;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final LojaMembroRepository lojaMembroRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Value("${security.jwt.access-token-expiration-ms}")
    private long accessTokenExpirationMs;

    public AuthService(
            UsuarioRepository usuarioRepository,
            LojaMembroRepository lojaMembroRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.usuarioRepository = usuarioRepository;
        this.lojaMembroRepository = lojaMembroRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String emailNormalizado = request.email().trim().toLowerCase();

        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .orElseThrow(() -> new BadCredentialsException("Credenciais inválidas"));

        if (!usuario.isAtivo() || !passwordEncoder.matches(request.senha(), usuario.getSenhaHash())) {
            throw new BadCredentialsException("Credenciais inválidas");
        }

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(usuario.getId());
        if (vinculosAtivos.isEmpty()) {
            throw new BadCredentialsException("Credenciais inválidas");
        }
        LojaMembro membroPrincipal = vinculosAtivos.getFirst();
        return buildAuthResponse(usuario, membroPrincipal, vinculosAtivos);
    }

    @Transactional(readOnly = true)
    public AuthResponse trocarLoja(String emailAutenticado, TrocarLojaRequest request) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(emailAutenticado)
                .filter(Usuario::isAtivo)
                .orElseThrow(() -> new BadCredentialsException("Usuário inválido ou inativo"));

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(usuario.getId());
        LojaMembro membroAlvo = vinculosAtivos.stream()
                .filter(m -> m.getLoja().getId().equals(request.lojaId()))
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("Você não possui vínculo ativo com a loja selecionada."));

        return buildAuthResponse(usuario, membroAlvo, vinculosAtivos);
    }

    @Transactional(readOnly = true)
    public AuthResponse refreshToken(RefreshTokenRequest request) {
        JwtService.TokenPayload payload = jwtService.parseRefreshToken(request.refreshToken())
                .orElseThrow(() -> new BadCredentialsException("Refresh token inválido ou expirado"));

        LojaMembro membroAtual = lojaMembroRepository.findActiveMembership(payload.userId(), payload.lojaId())
                .orElseThrow(() -> new BadCredentialsException("Vínculo ou sessão inativa"));

        List<LojaMembro> vinculosAtivos = lojaMembroRepository.findActiveMembershipsByUsuarioId(payload.userId());
        return buildAuthResponse(membroAtual.getUsuario(), membroAtual, vinculosAtivos);
    }

    private AuthResponse buildAuthResponse(Usuario usuario, LojaMembro membroAtual, List<LojaMembro> vinculosAtivos) {
        String accessToken = jwtService.generateAccessToken(usuario, membroAtual);
        String refreshToken = jwtService.generateRefreshToken(usuario, membroAtual);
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