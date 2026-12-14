package com.isaccosta.carflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.isaccosta.carflow.cliente.dto.AtualizarClienteRequest;
import com.isaccosta.carflow.cliente.dto.CadastroClienteRequest;
import com.isaccosta.carflow.preparacao.CategoriaCusto;
import com.isaccosta.carflow.preparacao.dto.CadastroCustoRequest;
import com.isaccosta.carflow.security.LoginRateLimiter;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.security.dto.RegistrarLojaRequest;
import com.isaccosta.carflow.tenant.Role;
import com.isaccosta.carflow.tenant.dto.AtualizarMembroRequest;
import com.isaccosta.carflow.tenant.dto.CadastrarMembroRequest;
import com.isaccosta.carflow.veiculo.Cambio;
import com.isaccosta.carflow.veiculo.Combustivel;
import com.isaccosta.carflow.veiculo.StatusVeiculo;
import com.isaccosta.carflow.veiculo.dto.AtualizarStatusVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.AtualizarVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CadastroVeiculoRequest;
import com.isaccosta.carflow.venda.FormaPagamento;
import com.isaccosta.carflow.venda.TipoComissao;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste E2E da jornada completa do CarFlow sem inserir nada manualmente no banco:
 * Onboarding -> Opcionais (seed V6) -> Equipe -> Veículos (CRUD + Specification + slug) ->
 * Custos (POST/DELETE) -> Clientes (POST/PUT) -> Vendas -> DRE (giro) + Ranking + CORS.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CarFlowEndToEndJourneyIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private LoginRateLimiter loginRateLimiter;

    @Autowired
    private JdbcClient jdbcClient;

    @BeforeEach
    void setUp() {
        loginRateLimiter.clearAll();
        jdbcClient.sql("DELETE FROM refresh_tokens").update();
        jdbcClient.sql("DELETE FROM vendas").update();
        jdbcClient.sql("DELETE FROM custos_preparacao").update();
        jdbcClient.sql("DELETE FROM veiculo_opcionais").update();
        jdbcClient.sql("DELETE FROM veiculos").update();
        jdbcClient.sql("DELETE FROM clientes").update();
        jdbcClient.sql("DELETE FROM loja_membros").update();
        jdbcClient.sql("DELETE FROM usuarios").update();
        jdbcClient.sql("DELETE FROM lojas").update();
    }

    @Test
    @DisplayName("Jornada completa ponta a ponta: Onboarding, Equipe, Opcionais, CRUDs, Filtros, DRE, Ranking e CORS")
    void deveExecutarJornadaCompletaDoSistema() throws Exception {
        // 1. CORS Preflight para frontend local (Vite)
        mockMvc.perform(options("/api/v1/veiculos")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));

        // 2. Onboarding: cria nova loja + dono sem SQL prévio
        RegistrarLojaRequest onboarding = new RegistrarLojaRequest(
                "Auto Prime Seminovos Ltda",
                "Auto Prime",
                "12345678000195",
                "11999998888",
                "auto-prime",
                "Carlos Dono",
                "carlos@autoprime.com",
                "SenhaForte@2026");

        String onboardingJson = mockMvc.perform(post("/api/v1/auth/registrar-loja")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(onboarding)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roleAtual").value("DONO"))
                .andExpect(jsonPath("$.lojaAtualSlug").value("auto-prime"))
                .andReturn().getResponse().getContentAsString();

        String tokenDono = objectMapper.readTree(onboardingJson).get("accessToken").asText();

        // 3. Opcionais semeados na V6 disponíveis via GET /api/v1/opcionais
        String opcionaisJson = mockMvc.perform(get("/api/v1/opcionais")
                .header("Authorization", "Bearer " + tokenDono))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(12)))
                .andReturn().getResponse().getContentAsString();

        UUID opcionalId1 = UUID.fromString(objectMapper.readTree(opcionaisJson).get(0).get("id").asText());
        UUID opcionalId2 = UUID.fromString(objectMapper.readTree(opcionaisJson).get(1).get("id").asText());

        // 4. Gestão de Equipe: lista dono, bloqueia desativar último DONO (422) e cadastra VENDEDOR
        String equipeJson = mockMvc.perform(get("/api/v1/equipe")
                .header("Authorization", "Bearer " + tokenDono))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andReturn().getResponse().getContentAsString();

        UUID membroDonoId = UUID.fromString(objectMapper.readTree(equipeJson).get(0).get("membroId").asText());

        mockMvc.perform(patch("/api/v1/equipe/{id}", membroDonoId)
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AtualizarMembroRequest(null, false))))
                .andExpect(status().isUnprocessableEntity());

        String vendedorJson = mockMvc.perform(post("/api/v1/equipe")
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CadastrarMembroRequest(
                        "Marina Vendedora", "marina@autoprime.com", "SenhaVendedora@1", Role.VENDEDOR))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("VENDEDOR"))
                .andReturn().getResponse().getContentAsString();

        UUID vendedorUsuarioId = UUID.fromString(objectMapper.readTree(vendedorJson).get("usuarioId").asText());

        // 5. Veículos: cadastra 2 carros, edita via PUT e disponibiliza ambos
        UUID veiculo1Id = cadastrarVeiculo(tokenDono, "Honda", "Civic", "CIV1A11", "93HCIVIC000000001",
                new BigDecimal("100000.00"), new BigDecimal("125000.00"), Cambio.AUTOMATICO, Set.of(opcionalId1));
        UUID veiculo2Id = cadastrarVeiculo(tokenDono, "Fiat", "Argo", "ARG2B22", "9BDARGO0000000002",
                new BigDecimal("55000.00"), new BigDecimal("68000.00"), Cambio.MANUAL, Set.of(opcionalId2));

        mockMvc.perform(put("/api/v1/veiculos/{id}", veiculo1Id)
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AtualizarVeiculoRequest(
                        "Honda", "Civic Touring", "1.5 Turbo", 2023, 2024, "Preto", 18000,
                        Combustivel.GASOLINA, Cambio.AUTOMATICO,
                        new BigDecimal("100000.00"), new BigDecimal("130000.00"),
                        "Revisado na concessionária", Set.of(opcionalId1, opcionalId2), 0L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelo").value("Civic Touring"))
                .andExpect(jsonPath("$.precoAnuncio").value(130000.00))
                .andExpect(jsonPath("$.opcionais.length()").value(2));

        // 5.1 Tentar editar novamente enviando version antiga (0L) -> 409 Conflict (anti Lost Update)
        mockMvc.perform(put("/api/v1/veiculos/{id}", veiculo1Id)
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AtualizarVeiculoRequest(
                        "Honda", "Civic Conflito", "1.5 Turbo", 2023, 2024, "Azul", 18000,
                        Combustivel.GASOLINA, Cambio.AUTOMATICO,
                        new BigDecimal("100000.00"), new BigDecimal("120000.00"),
                        "Aba antiga", Set.of(opcionalId1), 0L))))
                .andExpect(status().isConflict());

        atualizarStatus(tokenDono, veiculo1Id, StatusVeiculo.DISPONIVEL);
        atualizarStatus(tokenDono, veiculo2Id, StatusVeiculo.DISPONIVEL);

        // 6. Vitrine pública por SLUG + filtros Specification (marca + cambio + precoMax)
        mockMvc.perform(get("/api/v1/catalogo/slug/auto-prime")
                .param("marca", "honda")
                .param("cambio", "AUTOMATICO")
                .param("precoMax", "135000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].modelo").value("Civic Touring"));

        // 7. Custos de preparação: lança 2 despesas e remove 1 via DELETE
        String custo1Json = mockMvc.perform(post("/api/v1/veiculos/{id}/custos", veiculo1Id)
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CadastroCustoRequest(
                        CategoriaCusto.MANUTENCAO, "Revisão 20k", new BigDecimal("3000.00"), LocalDate.now(), "Honda"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String custoErradoJson = mockMvc.perform(post("/api/v1/veiculos/{id}/custos", veiculo1Id)
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CadastroCustoRequest(
                        CategoriaCusto.OUTROS, "Lançado errado", new BigDecimal("9999.00"), LocalDate.now(), null))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID custo1Id = UUID.fromString(objectMapper.readTree(custo1Json).get("id").asText());
        UUID custoErradoId = UUID.fromString(objectMapper.readTree(custoErradoJson).get("id").asText());

        mockMvc.perform(delete("/api/v1/veiculos/{veiculoId}/custos/{custoId}", veiculo1Id, custoErradoId)
                .header("Authorization", "Bearer " + tokenDono))
                .andExpect(status().isNoContent());

        // 8. Cliente: cadastra e atualiza via PUT
        String clienteJson = mockMvc.perform(post("/api/v1/clientes")
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CadastroClienteRequest(
                        "João Silva", "12345678909", "11911112222", "joao@email.com"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        UUID clienteId = UUID.fromString(objectMapper.readTree(clienteJson).get("id").asText());

        mockMvc.perform(put("/api/v1/clientes/{id}", clienteId)
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AtualizarClienteRequest(
                        "João Pedro Silva", "11955556666", "joaopedro@email.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("João Pedro Silva"));

        // 9. Simula veiculo1 em pátio há 10 dias para validar tempoMedioGiroDias real
        jdbcClient.sql("UPDATE veiculos SET created_at = NOW() - INTERVAL '10 days' WHERE id = :id")
                .param("id", veiculo1Id)
                .update();

        // 10. Fecha venda do veiculo1 atribuída à Marina Vendedora e venda do veiculo2 pelo Dono
        mockMvc.perform(post("/api/v1/vendas")
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegistrarVendaRequest(
                        veiculo1Id, clienteId, new BigDecimal("128000.00"),
                        FormaPagamento.A_VISTA_PIX, TipoComissao.SOBRE_MARGEM_BRUTA, new BigDecimal("10.00"),
                        vendedorUsuarioId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalPreparacaoSnapshot").value(3000.00))
                .andExpect(jsonPath("$.vendedorNome").value("Marina Vendedora"));

        // Tentar excluir custo de veículo já VENDIDO -> 422
        mockMvc.perform(delete("/api/v1/veiculos/{veiculoId}/custos/{custoId}", veiculo1Id, custo1Id)
                .header("Authorization", "Bearer " + tokenDono))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/v1/vendas")
                .header("Authorization", "Bearer " + tokenDono)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegistrarVendaRequest(
                        veiculo2Id, clienteId, new BigDecimal("66000.00"),
                        FormaPagamento.FINANCIAMENTO, TipoComissao.SOBRE_VALOR_VENDA, new BigDecimal("2.00")))))
                .andExpect(status().isCreated());

        // 11. DRE Mensal com Tempo Médio de Giro + Ranking de Vendedores
        YearMonth mesAtual = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        mockMvc.perform(get("/api/v1/vendas/dre")
                .param("ano", String.valueOf(mesAtual.getYear()))
                .param("mes", String.valueOf(mesAtual.getMonthValue()))
                .header("Authorization", "Bearer " + tokenDono))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeVendas").value(2))
                .andExpect(jsonPath("$.faturamentoBruto").value(194000.00))
                .andExpect(jsonPath("$.tempoMedioGiroDias").value(5.0));

        mockMvc.perform(get("/api/v1/vendas/ranking-vendedores")
                .param("ano", String.valueOf(mesAtual.getYear()))
                .param("mes", String.valueOf(mesAtual.getMonthValue()))
                .header("Authorization", "Bearer " + tokenDono))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].vendedorNome").value("Marina Vendedora"))
                .andExpect(jsonPath("$[0].faturamentoTotal").value(128000.00))
                .andExpect(jsonPath("$[1].vendedorNome").value("Carlos Dono"))
                .andExpect(jsonPath("$[1].faturamentoTotal").value(66000.00));

        // 12. Fluxo seguro de Convite de Equipe (V8): segunda loja convida Marina (conta global existente)
        String loja2Json = mockMvc.perform(post("/api/v1/auth/registrar-loja")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegistrarLojaRequest(
                        "Segunda Loja Ltda", "Segunda Loja", "98765432000188", "11988887777",
                        "segunda-loja", "Roberto Dono", "roberto@segundaloja.com", "SenhaForte@2026"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String tokenDono2 = objectMapper.readTree(loja2Json).get("accessToken").asText();

        // Convidar e-mail já existente NÃO vaza nome real nem usuarioId e exige aceite explícito
        String conviteRespJson = mockMvc.perform(post("/api/v1/equipe")
                .header("Authorization", "Bearer " + tokenDono2)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new CadastrarMembroRequest(
                        "Nome Chutado", "marina@autoprime.com", null, Role.GERENTE))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusVinculo").value("CONVITE_PENDENTE"))
                .andExpect(jsonPath("$.usuarioId").doesNotExist())
                .andExpect(jsonPath("$.nome").value("Nome Chutado"))
                .andReturn().getResponse().getContentAsString();

        UUID conviteId = UUID.fromString(objectMapper.readTree(conviteRespJson).get("membroId").asText());

        // Marina loga na conta dela, vê o convite e aceita explicitamente
        String marinaLoginJson = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("marina@autoprime.com", "SenhaVendedora@1"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String tokenMarina = objectMapper.readTree(marinaLoginJson).get("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/convites")
                .header("Authorization", "Bearer " + tokenMarina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].lojaNomeFantasia").value("Segunda Loja"));

        mockMvc.perform(post("/api/v1/auth/convites/{id}/aceitar", conviteId)
                .header("Authorization", "Bearer " + tokenMarina))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusVinculo").value("ATIVO"))
                .andExpect(jsonPath("$.role").value("GERENTE"));
    }

    private UUID cadastrarVeiculo(
            String token, String marca, String modelo, String placa, String chassi,
            BigDecimal precoCompra, BigDecimal precoAnuncio, Cambio cambio, Set<UUID> opcionaisIds) throws Exception {
        CadastroVeiculoRequest req = new CadastroVeiculoRequest(
                marca, modelo, "Top", 2023, 2024, placa, chassi, "Prata", 15000,
                Combustivel.FLEX, cambio, precoCompra, precoAnuncio, "Impecável", opcionaisIds);

        String body = mockMvc.perform(post("/api/v1/veiculos")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode node = objectMapper.readTree(body);
        return UUID.fromString(node.get("id").asText());
    }

    private void atualizarStatus(String token, UUID veiculoId, StatusVeiculo status) throws Exception {
        mockMvc.perform(patch("/api/v1/veiculos/{id}/status", veiculoId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AtualizarStatusVeiculoRequest(status))))
                .andExpect(status().isOk());
    }
}
