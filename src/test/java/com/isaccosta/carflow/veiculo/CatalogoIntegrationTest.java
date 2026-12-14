package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.security.JwtService;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste ponta a ponta (sem mocks) do catálogo público.
 * Reproduz o bug em que o tenant era definido DEPOIS de a Session do
 * Hibernate abrir, o que fazia a vitrine voltar vazia (anônimo) ou mostrar
 * o estoque da loja do usuário logado (vazamento entre tenants).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CatalogoIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LojaRepository lojaRepository;

    @Autowired
    private LojaMembroRepository lojaMembroRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private VeiculoRepository veiculoRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JdbcClient jdbcClient;

    private Loja lojaA;
    private Loja lojaB;
    private Usuario usuarioLojaB;
    private LojaMembro membroLojaB;

    @BeforeEach
    void setUp() {
        jdbcClient.sql("DELETE FROM vendas").update();
        jdbcClient.sql("DELETE FROM custos_preparacao").update();
        jdbcClient.sql("DELETE FROM veiculos").update();
        jdbcClient.sql("DELETE FROM clientes").update();
        jdbcClient.sql("DELETE FROM loja_membros").update();
        jdbcClient.sql("DELETE FROM usuarios").update();
        jdbcClient.sql("DELETE FROM lojas").update();

        lojaA = lojaRepository.save(Loja.builder().razaoSocial("Loja A Ltda").nomeFantasia("Loja A")
                .cnpj("11111111000111").telefone("11900000001").slug("loja-a").build());
        lojaB = lojaRepository.save(Loja.builder().razaoSocial("Loja B Ltda").nomeFantasia("Loja B")
                .cnpj("22222222000122").telefone("11900000002").slug("loja-b").build());

        TenantContext.setTenantId(lojaA.getId());
        salvarVeiculo(lojaA, "Gol", "AAA1A11", "AAAAAAAAAAAAAAAA1", StatusVeiculo.DISPONIVEL);
        salvarVeiculo(lojaA, "Polo", "AAA2A22", "AAAAAAAAAAAAAAAA2", StatusVeiculo.EM_PREPARACAO);

        TenantContext.setTenantId(lojaB.getId());
        salvarVeiculo(lojaB, "Onix", "BBB1B11", "BBBBBBBBBBBBBBBB1", StatusVeiculo.DISPONIVEL);
        usuarioLojaB = usuarioRepository.save(Usuario.builder()
                .nome("Bruno")
                .email("bruno@lojab.com")
                .senhaHash("hash")
                .build());
        membroLojaB = lojaMembroRepository.save(LojaMembro.builder()
                .loja(lojaB)
                .usuario(usuarioLojaB)
                .role(Role.VENDEDOR)
                .build());

        TenantContext.clear();
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("Visitante anônimo deve ver apenas os veículos DISPONÍVEIS da loja solicitada")
    void anonimoDeveVerCatalogoDaLoja() throws Exception {
        mockMvc.perform(get("/api/v1/catalogo/{lojaId}", lojaA.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].modelo").value("Gol"));
    }

    @Test
    @DisplayName("Usuário logado na loja B deve ver o catálogo da loja A (e não o próprio estoque)")
    void usuarioLogadoEmOutraLojaNaoDeveVazarEstoque() throws Exception {
        String tokenLojaB = jwtService.generateAccessToken(usuarioLojaB, membroLojaB);

        mockMvc.perform(get("/api/v1/catalogo/{lojaId}", lojaA.getId())
                .header("Authorization", "Bearer " + tokenLojaB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].modelo").value("Gol"));
    }

    @Test
    @DisplayName("Catálogo público deve bloquear ordenação por precoCompra/chassi (400) e loja inativa (404)")
    void catalogoPublicoDeveBloquearSortSigilosoELojaInativa() throws Exception {
        mockMvc.perform(get("/api/v1/catalogo/{lojaId}", lojaA.getId())
                .param("sort", "precoCompra,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Campo de ordenação não permitido: precoCompra"));

        mockMvc.perform(get("/api/v1/catalogo/{lojaId}", lojaA.getId())
                .param("sort", "campoInexistente,asc"))
                .andExpect(status().isBadRequest());

        lojaA.setAtivo(false);
        lojaRepository.saveAndFlush(lojaA);

        mockMvc.perform(get("/api/v1/catalogo/{lojaId}", lojaA.getId()))
                .andExpect(status().isNotFound());
    }

    private void salvarVeiculo(Loja loja, String modelo, String placa, String chassi, StatusVeiculo status) {
        veiculoRepository.save(Veiculo.builder()
                .lojaId(loja.getId())
                .marca("Marca")
                .modelo(modelo)
                .anoFabricacao(2020)
                .anoModelo(2021)
                .placa(placa)
                .chassi(chassi)
                .cor("Preto")
                .kmAtual(10000)
                .combustivel(Combustivel.FLEX)
                .cambio(Cambio.MANUAL)
                .precoCompra(new BigDecimal("40000.00"))
                .precoAnuncio(new BigDecimal("50000.00"))
                .status(status)
                .build());
    }
}
