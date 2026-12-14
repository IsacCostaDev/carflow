package com.isaccosta.carflow.security;

import com.isaccosta.carflow.security.dto.AuthResponse;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.security.dto.RefreshTokenRequest;
import com.isaccosta.carflow.security.dto.RegistrarLojaRequest;
import com.isaccosta.carflow.security.dto.TrocarLojaRequest;
import com.isaccosta.carflow.tenant.EquipeService;
import com.isaccosta.carflow.tenant.dto.ConviteEquipeResponse;
import com.isaccosta.carflow.tenant.dto.MembroEquipeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação & Onboarding", description = "Cadastro de revenda, login, rotação de refresh token, logout, convites e troca de loja")
public class AuthController {

    private final AuthService authService;
    private final EquipeService equipeService;

    public AuthController(AuthService authService, EquipeService equipeService) {
        this.authService = authService;
        this.equipeService = equipeService;
    }

    @PostMapping("/registrar-loja")
    @SecurityRequirements
    @Operation(summary = "Onboarding de nova revenda", description = "Cria a loja, o usuário responsável (ou vincula conta existente mediante senha atual) com perfil DONO e já devolve os tokens JWT.")
    public ResponseEntity<AuthResponse> registrarLoja(
            @RequestBody @Valid RegistrarLojaRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.registrarLoja(request, resolveClientIp(httpRequest)));
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Autenticar usuário", description = "Autentica por e-mail/senha com rate limit por IP+e-mail, retorna tokens JWT para a loja principal e a lista de lojas vinculadas.")
    public ResponseEntity<AuthResponse> login(
            @RequestBody @Valid LoginRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(authService.login(request, resolveClientIp(httpRequest)));
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Renovar sessão (Refresh Token Rotation)", description = "Consome o refresh token atual com lock pessimista, emite novo par de tokens e revoga toda a família em caso de tentativa de reuso.")
    public ResponseEntity<AuthResponse> refresh(@RequestBody @Valid RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refreshToken(request));
    }

    @PostMapping("/logout")
    @SecurityRequirements
    @Operation(summary = "Encerrar sessão (Logout)", description = "Revoga a família de refresh tokens associada à sessão informada.")
    public ResponseEntity<Void> logout(@RequestBody @Valid RefreshTokenRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/trocar-loja")
    @Operation(summary = "Alternar loja ativa (Workspace Switcher)", description = "Emite novos tokens JWT vinculados a outra loja na qual o usuário autenticado possua vínculo ativo.")
    public ResponseEntity<AuthResponse> trocarLoja(
            @RequestBody @Valid TrocarLojaRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(authService.trocarLoja(authentication.getName(), request));
    }

    @GetMapping("/convites")
    @Operation(summary = "Listar convites de equipe pendentes", description = "Retorna os convites de revendas aguardando aceite pelo usuário autenticado.")
    public ResponseEntity<List<ConviteEquipeResponse>> listarMeusConvites(Authentication authentication) {
        return ResponseEntity.ok(equipeService.listarMeusConvitesPendentes(authentication.getName()));
    }

    @PostMapping("/convites/{conviteId}/aceitar")
    @Operation(summary = "Aceitar convite de equipe", description = "Confirma o aceite explícito e ativa o vínculo do usuário autenticado na revenda convidante.")
    public ResponseEntity<MembroEquipeResponse> aceitarConvite(
            @PathVariable UUID conviteId,
            Authentication authentication) {
        return ResponseEntity.ok(equipeService.aceitarConvite(conviteId, authentication.getName()));
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
