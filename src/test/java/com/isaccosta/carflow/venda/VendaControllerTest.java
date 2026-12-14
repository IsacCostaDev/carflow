package com.isaccosta.carflow.venda;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.isaccosta.carflow.common.exception.GlobalExceptionHandler;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.common.exception.RegraNegocioException;
import com.isaccosta.carflow.security.JwtAuthenticationFilter;
import com.isaccosta.carflow.security.JwtService;
import com.isaccosta.carflow.security.SecurityConfig;
import com.isaccosta.carflow.veiculo.Veiculo;
import com.isaccosta.carflow.venda.dto.DreResponse;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import com.isaccosta.carflow.venda.dto.VendaResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = VendaController.class)
@Import({ SecurityConfig.class, JwtAuthenticationFilter.class, GlobalExceptionHandler.class })
class VendaControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private ObjectMapper objectMapper;

        @MockitoBean
        private VendaService vendaService;

        @MockitoBean
        private JwtService jwtService;

        private RegistrarVendaRequest buildRequestValido(UUID veiculoId, UUID clienteId) {
                return new RegistrarVendaRequest(
                                veiculoId,
                                clienteId,
                                new BigDecimal("120000.00"),
                                FormaPagamento.A_VISTA_PIX,
                                TipoComissao.SOBRE_MARGEM_BRUTA,
                                new BigDecimal("10.00"));
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("POST /api/v1/vendas - Deve registrar venda usando vendedor do JWT e retornar 201 Created")
        void shouldRegisterSaleAndReturn201() throws Exception {
                UUID vendaId = UUID.randomUUID();
                UUID veiculoId = UUID.randomUUID();
                UUID clienteId = UUID.randomUUID();

                VendaResponse response = new VendaResponse(
                                vendaId,
                                veiculoId,
                                "Civic Touring",
                                "CIV2026",
                                UUID.randomUUID(),
                                "Ana Vendedora",
                                clienteId,
                                "Carlos Eduardo",
                                Instant.now(),
                                new BigDecimal("120000.00"),
                                FormaPagamento.A_VISTA_PIX,
                                new BigDecimal("100000.00"),
                                new BigDecimal("5000.00"),
                                new BigDecimal("105000.00"),
                                new BigDecimal("15000.00"),
                                new BigDecimal("10.00"),
                                new BigDecimal("1500.00"),
                                new BigDecimal("13500.00"));

                when(vendaService.registrarVenda(any(RegistrarVendaRequest.class), eq("ana@carflow.com")))
                                .thenReturn(response);

                mockMvc.perform(post("/api/v1/vendas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(buildRequestValido(veiculoId, clienteId))))
                                .andExpect(status().isCreated())
                                .andExpect(header().string("Location", "http://localhost/api/v1/vendas/" + vendaId))
                                .andExpect(jsonPath("$.id").value(vendaId.toString()))
                                .andExpect(jsonPath("$.lucroLiquidoLojaSnapshot").value(13500.00));
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("POST /api/v1/vendas - Deve retornar HTTP 409 Conflict em venda simultânea (lock otimista)")
        void shouldReturn409ConflictOnOptimisticLockFailure() throws Exception {
                UUID veiculoId = UUID.randomUUID();
                UUID clienteId = UUID.randomUUID();

                when(vendaService.registrarVenda(any(RegistrarVendaRequest.class), eq("ana@carflow.com")))
                                .thenThrow(new ObjectOptimisticLockingFailureException(Veiculo.class, veiculoId));

                mockMvc.perform(post("/api/v1/vendas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(buildRequestValido(veiculoId, clienteId))))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.title").value("Conflito de Concorrência"))
                                .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("POST /api/v1/vendas - Deve retornar HTTP 422 quando veículo não puder ser vendido")
        void shouldReturn422WhenVehicleCannotBeSold() throws Exception {
                UUID veiculoId = UUID.randomUUID();
                UUID clienteId = UUID.randomUUID();

                when(vendaService.registrarVenda(any(RegistrarVendaRequest.class), eq("ana@carflow.com")))
                                .thenThrow(new RegraNegocioException("Transição de status inválida"));

                mockMvc.perform(post("/api/v1/vendas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(buildRequestValido(veiculoId, clienteId))))
                                .andExpect(status().isUnprocessableEntity())
                                .andExpect(jsonPath("$.title").value("Regra de Negócio Violada"));
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("POST /api/v1/vendas - Deve retornar HTTP 400 com mapa de erros quando payload for inválido")
        void shouldReturn400WithFieldErrorsWhenPayloadIsInvalid() throws Exception {
                RegistrarVendaRequest payloadInvalido = new RegistrarVendaRequest(
                                null,
                                null,
                                new BigDecimal("-100.00"),
                                null,
                                null,
                                new BigDecimal("150.00"));

                mockMvc.perform(post("/api/v1/vendas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(payloadInvalido)))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.title").value("Erro de Validação"))
                                .andExpect(jsonPath("$.errors.valorVenda").exists())
                                .andExpect(jsonPath("$.errors.percentualComissao").exists());
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("GET /api/v1/vendas/dre - Deve retornar DRE mensal com HTTP 200 OK")
        void shouldReturnMonthlyDreWith200() throws Exception {
                DreResponse dre = new DreResponse(
                                2026,
                                3,
                                2L,
                                new BigDecimal("250000.00"),
                                new BigDecimal("200000.00"),
                                new BigDecimal("10000.00"),
                                new BigDecimal("210000.00"),
                                new BigDecimal("40000.00"),
                                new BigDecimal("6000.00"),
                                new BigDecimal("34000.00"),
                                new BigDecimal("125000.00"),
                                new BigDecimal("14.5"));

                when(vendaService.obterDreMensal(2026, 3)).thenReturn(dre);

                mockMvc.perform(get("/api/v1/vendas/dre")
                                .param("ano", "2026")
                                .param("mes", "3"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.ano").value(2026))
                                .andExpect(jsonPath("$.mes").value(3))
                                .andExpect(jsonPath("$.lucroLiquidoLoja").value(34000.00))
                                .andExpect(jsonPath("$.ticketMedio").value(125000.00))
                                .andExpect(jsonPath("$.tempoMedioGiroDias").value(14.5));
        }

        @Test
        @DisplayName("GET /api/v1/vendas/dre - Deve bloquear requisição sem autenticação com HTTP 401")
        void shouldBlockUnauthenticatedRequests() throws Exception {
                mockMvc.perform(get("/api/v1/vendas/dre")
                                .param("ano", "2026")
                                .param("mes", "3"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("POST /api/v1/vendas - Deve retornar HTTP 404 Not Found quando recurso não existir")
        void shouldReturn404WhenResourceNotFound() throws Exception {
                UUID veiculoId = UUID.randomUUID();
                UUID clienteId = UUID.randomUUID();

                when(vendaService.registrarVenda(any(RegistrarVendaRequest.class), eq("ana@carflow.com")))
                                .thenThrow(new RecursoNaoEncontradoException("Veículo não encontrado"));

                mockMvc.perform(post("/api/v1/vendas")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(buildRequestValido(veiculoId, clienteId))))
                                .andExpect(status().isNotFound())
                                .andExpect(jsonPath("$.title").value("Recurso Não Encontrado"))
                                .andExpect(jsonPath("$.detail").value("Veículo não encontrado"));
        }

        @Test
        @WithMockUser(username = "ana@carflow.com", roles = "GERENTE")
        @DisplayName("GET /api/v1/vendas/dre - Deve retornar HTTP 500 seguro sem vazar detalhes em erro inesperado")
        void shouldReturn500WithoutLeakingInternalDetailsOnUnexpectedError() throws Exception {
                when(vendaService.obterDreMensal(2026, 3))
                                .thenThrow(new IllegalStateException("segredo-interno-do-hibernate"));

                mockMvc.perform(get("/api/v1/vendas/dre")
                                .param("ano", "2026")
                                .param("mes", "3"))
                                .andExpect(status().isInternalServerError())
                                .andExpect(jsonPath("$.title").value("Erro Interno do Servidor"))
                                .andExpect(jsonPath("$.detail")
                                                .value("Ocorreu um erro interno inesperado. Tente novamente mais tarde."));
        }
}