package com.isaccosta.carflow.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.security.dto.RefreshTokenRequest;
import com.isaccosta.carflow.tenant.Loja;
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
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("DELETE FROM vendas").update();
        jdbcClient.sql("DELETE FROM custos_preparacao").update();
        jdbcClient.sql("DELETE FROM veiculos").update();
        jdbcClient.sql("DELETE FROM clientes").update();
        jdbcClient.sql("DELETE FROM usuarios").update();
        jdbcClient.sql("DELETE FROM lojas").update();

        Loja loja = lojaRepository.save(Loja.builder()
                .razaoSocial("CarFlow Security Ltda")
                .nomeFantasia("CarFlow Security")
                .cnpj("33333333000133")
                .telefone("11977776666")
                .slug("carflow-security")
                .build());

        TenantContext.setTenantId(loja.getId());
        usuarioRepository.save(Usuario.builder()
                .lojaId(loja.getId())
                .nome("Isac Admin")
                .email("isac@security.com")
                .senhaHash(passwordEncoder.encode("SenhaForte@123"))
                .role(Role.DONO)
                .build());
        TenantContext.clear();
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

        // 1. Refresh token NÃO pode autenticar chamadas de API
        mockMvc.perform(get("/api/v1/veiculos")
                .header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized());

        // 2. Access token NÃO pode ser aceito no endpoint /refresh
        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(accessToken))))
                .andExpect(status().isUnauthorized());

        // 3. Uso legítimo de cada token funciona normalmente
        mockMvc.perform(get("/api/v1/veiculos")
                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }
}