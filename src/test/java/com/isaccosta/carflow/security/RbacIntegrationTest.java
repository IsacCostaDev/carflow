package com.isaccosta.carflow.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.isaccosta.carflow.cliente.Cliente;
import com.isaccosta.carflow.cliente.ClienteRepository;
import com.isaccosta.carflow.preparacao.CategoriaCusto;
import com.isaccosta.carflow.preparacao.CustoPreparacao;
import com.isaccosta.carflow.preparacao.CustoPreparacaoRepository;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.Role;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import com.isaccosta.carflow.veiculo.Cambio;
import com.isaccosta.carflow.veiculo.Combustivel;
import com.isaccosta.carflow.veiculo.StatusVeiculo;
import com.isaccosta.carflow.veiculo.Veiculo;
import com.isaccosta.carflow.veiculo.VeiculoRepository;
import com.isaccosta.carflow.veiculo.dto.AtualizarStatusVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CadastroVeiculoRequest;
import com.isaccosta.carflow.venda.FormaPagamento;
import com.isaccosta.carflow.venda.TipoComissao;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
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
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class RbacIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private LojaRepository lojaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private LojaMembroRepository lojaMembroRepository;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private VeiculoRepository veiculoRepository;

    @Autowired
    private CustoPreparacaoRepository custoPreparacaoRepository;

    @Autowired
    private JdbcClient jdbcClient;

    private String tokenVendedor;
    private String tokenGerente;
    private Usuario vendedor;
    private Cliente cliente;
    private Veiculo veiculo;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("DELETE FROM vendas").update();
        jdbcClient.sql("DELETE FROM custos_preparacao").update();
        jdbcClient.sql("DELETE FROM veiculo_opcionais").update();
        jdbcClient.sql("DELETE FROM veiculos").update();
        jdbcClient.sql("DELETE FROM clientes").update();
        jdbcClient.sql("DELETE FROM loja_membros").update();
        jdbcClient.sql("DELETE FROM usuarios").update();
        jdbcClient.sql("DELETE FROM lojas").update();

        Loja loja = lojaRepository.save(Loja.builder()
                .razaoSocial("CarFlow RBAC Ltda")
                .nomeFantasia("CarFlow RBAC")
                .cnpj("77777777000177")
                .telefone("11933332222")
                .slug("carflow-rbac")
                .build());

        vendedor = usuarioRepository.save(Usuario.builder()
                .nome("Pedro Vendedor")
                .email("pedro@rbac.com")
                .senhaHash("hash")
                .build());

        Usuario gerente = usuarioRepository.save(Usuario.builder()
                .nome("Ana Gerente")
                .email("ana@rbac.com")
                .senhaHash("hash")
                .build());

        LojaMembro membroVendedor = lojaMembroRepository.save(LojaMembro.builder()
                .loja(loja)
                .usuario(vendedor)
                .role(Role.VENDEDOR)
                .build());

        LojaMembro membroGerente = lojaMembroRepository.save(LojaMembro.builder()
                .loja(loja)
                .usuario(gerente)
                .role(Role.GERENTE)
                .build());

        tokenVendedor = jwtService.generateAccessToken(vendedor, membroVendedor);
        tokenGerente = jwtService.generateAccessToken(gerente, membroGerente);

        TenantContext.setTenantId(loja.getId());
        cliente = clienteRepository.save(Cliente.builder()
                .lojaId(loja.getId())
                .nome("Lucas Comprador")
                .cpfCnpj("99988877766")
                .telefone("11922221111")
                .build());

        veiculo = veiculoRepository.save(Veiculo.builder()
                .lojaId(loja.getId())
                .marca("Honda")
                .modelo("HR-V")
                .anoFabricacao(2023)
                .anoModelo(2024)
                .placa("HRV2024")
                .chassi("93HRV123456789012")
                .cor("Branco")
                .kmAtual(12000)
                .combustivel(Combustivel.FLEX)
                .cambio(Cambio.AUTOMATICO)
                .precoCompra(new BigDecimal("80000.00"))
                .precoAnuncio(new BigDecimal("100000.00"))
                .status(StatusVeiculo.DISPONIVEL)
                .build());

        custoPreparacaoRepository.save(CustoPreparacao.builder()
                .lojaId(loja.getId())
                .veiculo(veiculo)
                .categoria(CategoriaCusto.ESTETICA)
                .descricao("Higienização")
                .valor(new BigDecimal("1000.00"))
                .dataRealizacao(LocalDate.now())
                .build());
        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("VENDEDOR deve receber 403 Forbidden em rotas financeiras, vendas, custos e cadastro de veículo")
    void vendedorDeveSerBloqueadoEmRotasGerenciais() throws Exception {
        mockMvc.perform(get("/api/v1/vendas/dre")
                .param("ano", "2026").param("mes", "12")
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/vendas")
                .param("inicio", "2026-01-01").param("fim", "2026-12-31")
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/veiculos/{id}/custos", veiculo.getId())
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/veiculos/{id}/financeiro-resumo", veiculo.getId())
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isForbidden());

        RegistrarVendaRequest vendaReq = new RegistrarVendaRequest(
                veiculo.getId(), cliente.getId(), new BigDecimal("99000.00"),
                FormaPagamento.A_VISTA_PIX, TipoComissao.SOBRE_VALOR_VENDA, new BigDecimal("50.00"));

        mockMvc.perform(post("/api/v1/vendas")
                .header("Authorization", "Bearer " + tokenVendedor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(vendaReq)))
                .andExpect(status().isForbidden());

        CadastroVeiculoRequest veiculoReq = new CadastroVeiculoRequest(
                "VW", "T-Cross", "Highline", 2024, 2024, "TCR1234", "9BW12345678901234",
                "Cinza", 5000, Combustivel.FLEX, Cambio.AUTOMATICO,
                new BigDecimal("90000.00"), new BigDecimal("110000.00"), null, Set.of());

        mockMvc.perform(post("/api/v1/veiculos")
                .header("Authorization", "Bearer " + tokenVendedor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(veiculoReq)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("VENDEDOR pode consultar pátio, clientes e reservar veículo sem jamais ver precoCompra")
    void vendedorConsultaEReservaSemVerPrecoCompra() throws Exception {
        mockMvc.perform(get("/api/v1/veiculos")
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].precoAnuncio").value(100000.00))
                .andExpect(jsonPath("$.content[0].precoCompra").value(nullValue()));

        mockMvc.perform(get("/api/v1/veiculos/{id}", veiculo.getId())
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoCompra").value(nullValue()));

        mockMvc.perform(patch("/api/v1/veiculos/{id}/status", veiculo.getId())
                .header("Authorization", "Bearer " + tokenVendedor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AtualizarStatusVeiculoRequest(StatusVeiculo.RESERVADO))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESERVADO"))
                .andExpect(jsonPath("$.precoCompra").value(nullValue()));

        mockMvc.perform(get("/api/v1/clientes")
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isOk());

        // VENDEDOR NÃO pode usar sort=precoCompra para inferir custo de compra (side-channel)
        mockMvc.perform(get("/api/v1/veiculos")
                .param("sort", "precoCompra,asc")
                .header("Authorization", "Bearer " + tokenVendedor))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GERENTE enxerga custos, ordena por precoCompra, fecha venda atribuindo ao vendedor (4A) e acessa o DRE")
    void gerenteAcessaDadosSensiveisEFechaVendaParaVendedor() throws Exception {
        mockMvc.perform(get("/api/v1/veiculos")
                .param("sort", "precoCompra,asc")
                .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/veiculos/{id}", veiculo.getId())
                .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoCompra").value(80000.00));

        mockMvc.perform(get("/api/v1/veiculos/{id}/financeiro-resumo", veiculo.getId())
                .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custoReal").value(81000.00));

        RegistrarVendaRequest vendaReq = new RegistrarVendaRequest(
                veiculo.getId(), cliente.getId(), new BigDecimal("98000.00"),
                FormaPagamento.FINANCIAMENTO, TipoComissao.SOBRE_MARGEM_BRUTA, new BigDecimal("10.00"),
                vendedor.getId());

        mockMvc.perform(post("/api/v1/vendas")
                .header("Authorization", "Bearer " + tokenGerente)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(vendaReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendedorId").value(vendedor.getId().toString()))
                .andExpect(jsonPath("$.vendedorNome").value("Pedro Vendedor"));

        YearMonth hojeSp = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
        mockMvc.perform(get("/api/v1/vendas/dre")
                .param("ano", String.valueOf(hojeSp.getYear()))
                .param("mes", String.valueOf(hojeSp.getMonthValue()))
                .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeVendas").value(1));
    }
}