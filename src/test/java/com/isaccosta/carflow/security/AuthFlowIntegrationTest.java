package com.isaccosta.carflow.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.security.dto.RefreshTokenRequest;
import com.isaccosta.carflow.security.dto.RegistrarLojaRequest;
import com.isaccosta.carflow.security.dto.TrocarLojaRequest;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.Role;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthFlowIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LojaRepository lojaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private LojaMembroRepository lojaMembroRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private JdbcClient jdbcClient;

    private Loja lojaMatriz;
    private Usuario usuario;
    private LojaMembro vinculoMatriz;

    @BeforeEach
    void setUp() {
        loginRateLimiter.clearAll();
        jdbcClient.sql("DELETE FROM refresh_tokens").update();
        jdbcClient.sql("DELETE FROM vendas").update();
        jdbcClient.sql("DELETE FROM custos_preparacao").update();
        jdbcClient.sql("DELETE FROM veiculos").update();
        jdbcClient.sql("DELETE FROM clientes").update();
        jdbcClient.sql("DELETE FROM loja_membros").update();
        jdbcClient.sql("DELETE FROM usuarios").update();
        jdbcClient.sql("DELETE FROM lojas").update();

        lojaMatriz = lojaRepository.save(Loja.builder()
                .razaoSocial("CarFlow Matriz Ltda")
                .nomeFantasia("CarFlow Matriz")
                .cnpj("33333333000133")
                .telefone("11977776666")
                .slug("carflow-matriz")
                .build());

        usuario = usuarioRepository.save(Usuario.builder()
                .nome("Isac Admin")
                .email("isac@security.com")
                .senhaHash(passwordEncoder.encode("SenhaForte@123"))
                .build());

        vinculoMatriz = lojaMembroRepository.save(LojaMembro.builder()
                .loja(lojaMatriz)
                .usuario(usuario)
                .role(Role.DONO)
                .build());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("Requisição sem token e login com senha incorreta devem retornar 401 ProblemDetail")
    void deveRetornar401EmRotaProtegidaESenhaIncorreta() throws Exception {
        mockMvc.perform(get("/api/v1/veiculos"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));

        LoginRequest senhaErrada = new LoginRequest("isac@security.com", "Errada@123");
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(senhaErrada)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas"));
    }

    @Test
    @DisplayName("Access token e Refresh token não podem ser usados de forma intercambiável")
    void deveImpedirUsoCruzadoDeAccessERefreshTokens() throws Exception {
        LoginRequest login = new LoginRequest("isac@security.com", "SenhaForte@123");
        String body = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode tokens = objectMapper.readTree(body);
        String accessToken = tokens.get("accessToken").asText();
        String refreshToken = tokens.get("refreshToken").asText();

        mockMvc.perform(get("/api/v1/veiculos")
                .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(accessToken))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/veiculos")
                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }

    @Test
    @DisplayName("Dono com Matriz e Filial deve alternar de loja via /trocar-loja e receber 403 para loja alheia")
    void deveAlternarEntreLojasVinculadasEBloquearLojaAlheia() throws Exception {
        Loja lojaFilial = lojaRepository.save(Loja.builder()
                .razaoSocial("CarFlow Filial Ltda")
                .nomeFantasia("CarFlow Filial")
                .cnpj("44444444000144")
                .telefone("11966665555")
                .slug("carflow-filial")
                .build());

        Loja lojaAlheia = lojaRepository.save(Loja.builder()
                .razaoSocial("Concorrente Ltda")
                .nomeFantasia("Concorrente")
                .cnpj("55555555000155")
                .telefone("11955554444")
                .slug("concorrente")
                .build());

        lojaMembroRepository.save(LojaMembro.builder()
                .loja(lojaFilial)
                .usuario(usuario)
                .role(Role.GERENTE)
                .build());

        String loginBody = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("  ISAC@SECURITY.COM  ", "SenhaForte@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lojaAtualId").value(lojaMatriz.getId().toString()))
                .andExpect(jsonPath("$.lojas.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String tokenMatriz = objectMapper.readTree(loginBody).get("accessToken").asText();

        // Alterna para a Filial sem redigitar senha
        mockMvc.perform(post("/api/v1/auth/trocar-loja")
                .header("Authorization", "Bearer " + tokenMatriz)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TrocarLojaRequest(lojaFilial.getId()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lojaAtualId").value(lojaFilial.getId().toString()))
                .andExpect(jsonPath("$.roleAtual").value("GERENTE"));

        // Tentar alternar para loja sem vínculo -> 403 Forbidden
        mockMvc.perform(post("/api/v1/auth/trocar-loja")
                .header("Authorization", "Bearer " + tokenMatriz)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TrocarLojaRequest(lojaAlheia.getId()))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Desativar vínculo ou loja bloqueia refresh na hora, mas permite atuar em nova loja contratante")
    void deveBloquearVinculoInativoEPermitirRecontratacaoEmOutraLoja() throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("isac@security.com", "SenhaForte@123"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String refreshMatriz = objectMapper.readTree(body).get("refreshToken").asText();

        // Desliga o usuário da Matriz -> refresh da Matriz morre na hora (401)
        vinculoMatriz.setAtivo(false);
        lojaMembroRepository.saveAndFlush(vinculoMatriz);

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshMatriz))))
                .andExpect(status().isUnauthorized());

        // Nova loja contrata a mesma pessoa física (mesmo e-mail) -> login volta a
        // funcionar na nova loja!
        Loja novaLoja = lojaRepository.save(Loja.builder()
                .razaoSocial("Nova Revenda Ltda")
                .nomeFantasia("Nova Revenda")
                .cnpj("66666666000166")
                .telefone("11944443333")
                .slug("nova-revenda")
                .build());

        lojaMembroRepository.saveAndFlush(LojaMembro.builder()
                .loja(novaLoja)
                .usuario(usuario)
                .role(Role.VENDEDOR)
                .build());

        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("isac@security.com", "SenhaForte@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lojaAtualId").value(novaLoja.getId().toString()))
                .andExpect(jsonPath("$.roleAtual").value("VENDEDOR"));
    }

    @Test
    @DisplayName("Rotação de refresh token: reuso de token antigo deve revogar toda a família de sessão")
    void deveDetectarReusoDeRefreshTokenERevogarTodaFamilia() throws Exception {
        String loginBody = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("isac@security.com", "SenhaForte@123"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String refresh1 = objectMapper.readTree(loginBody).get("refreshToken").asText();

        // Renovação legítima #1: consome refresh1 e devolve refresh2 na mesma família
        String refreshBody = mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refresh1))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String refresh2 = objectMapper.readTree(refreshBody).get("refreshToken").asText();

        // Reuso suspeito de refresh1 -> 401 E revoga toda a família (incluindo refresh2!)
        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refresh1))))
                .andExpect(status().isUnauthorized());

        // refresh2 da família comprometida agora também deve ser rejeitado com 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refresh2))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Logout deve revogar o refresh token imediatamente retornando 204 No Content")
    void deveRevogarSessaoNoLogout() throws Exception {
        String loginBody = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("isac@security.com", "SenhaForte@123"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String refreshToken = objectMapper.readTree(loginBody).get("refreshToken").asText();

        mockMvc.perform(post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Rate limit por IP+e-mail deve bloquear IP atacante (429) sem bloquear dono legítimo em outro IP e proteger /registrar-loja")
    void deveBloquearForcaBrutaCom429() throws Exception {
        LoginRequest senhaErrada = new LoginRequest("isac@security.com", "SenhaInvalida!");

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                    .header("X-Forwarded-For", "10.0.0.1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(senhaErrada)))
                    .andExpect(status().isUnauthorized());
        }

        // IP atacante recebe 429
        mockMvc.perform(post("/api/v1/auth/login")
                .header("X-Forwarded-For", "10.0.0.1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(senhaErrada)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.title").value("Muitas Requisições"));

        // Usuário legítimo em outro IP NÃO sofre lockout direcionado!
        mockMvc.perform(post("/api/v1/auth/login")
                .header("X-Forwarded-For", "10.0.0.2")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("isac@security.com", "SenhaForte@123"))))
                .andExpect(status().isOk());

        // /registrar-loja também respeita o mesmo rate limit (impede bypass de força bruta)
        RegistrarLojaRequest tentativaBypass = new RegistrarLojaRequest(
                "Bypass Ltda", "Bypass", "88888888000188", "11911112222", "bypass-loja",
                "Atacante", "isac@security.com", "SenhaInvalida!");

        mockMvc.perform(post("/api/v1/auth/registrar-loja")
                .header("X-Forwarded-For", "10.0.0.1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(tentativaBypass)))
                .andExpect(status().isTooManyRequests());
    }
}