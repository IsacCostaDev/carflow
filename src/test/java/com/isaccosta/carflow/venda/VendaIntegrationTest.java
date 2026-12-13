package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.cliente.Cliente;
import com.isaccosta.carflow.cliente.ClienteRepository;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.preparacao.CategoriaCusto;
import com.isaccosta.carflow.preparacao.CustoPreparacao;
import com.isaccosta.carflow.preparacao.CustoPreparacaoRepository;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.Role;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import com.isaccosta.carflow.veiculo.Cambio;
import com.isaccosta.carflow.veiculo.Combustivel;
import com.isaccosta.carflow.veiculo.StatusVeiculo;
import com.isaccosta.carflow.veiculo.Veiculo;
import com.isaccosta.carflow.veiculo.VeiculoRepository;
import com.isaccosta.carflow.venda.dto.DreResponse;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import com.isaccosta.carflow.venda.dto.VendaResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Testcontainers
class VendaIntegrationTest {

        @Container
        @ServiceConnection
        static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

        @Autowired
        private VendaService vendaService;

        @Autowired
        private LojaRepository lojaRepository;

        @Autowired
        private LojaMembroRepository lojaMembroRepository;

        @Autowired
        private UsuarioRepository usuarioRepository;

        @Autowired
        private ClienteRepository clienteRepository;

        @Autowired
        private VeiculoRepository veiculoRepository;

        @Autowired
        private CustoPreparacaoRepository custoPreparacaoRepository;

        @Autowired
        private JdbcClient jdbcClient;

        private Loja loja;
        private Usuario vendedor;
        private Cliente cliente;
        private Veiculo veiculo;

        @BeforeEach
        void setUp() {
                limparBanco();

                loja = lojaRepository.save(Loja.builder()
                                .razaoSocial("CarFlow Vendas Ltda")
                                .nomeFantasia("CarFlow Vendas")
                                .cnpj("11222333000181")
                                .telefone("11999990000")
                                .slug("carflow-vendas")
                                .build());

                TenantContext.setTenantId(loja.getId());

                vendedor = usuarioRepository.save(Usuario.builder()
                                .nome("Marcos Vendedor")
                                .email("marcos@carflow.com")
                                .senhaHash("hash-fake")
                                .build());

                lojaMembroRepository.save(LojaMembro.builder()
                                .loja(loja)
                                .usuario(vendedor)
                                .role(Role.VENDEDOR)
                                .build());

                cliente = clienteRepository.save(Cliente.builder()
                                .lojaId(loja.getId())
                                .nome("Fernanda Compradora")
                                .cpfCnpj("12345678901")
                                .telefone("11988880000")
                                .email("fernanda@email.com")
                                .build());

                veiculo = veiculoRepository.save(Veiculo.builder()
                                .lojaId(loja.getId())
                                .marca("Toyota")
                                .modelo("Corolla Altis")
                                .versao("Hybrid")
                                .anoFabricacao(2024)
                                .anoModelo(2025)
                                .placa("COR2025")
                                .chassi("9BRBL42E0P0000001")
                                .cor("Prata")
                                .kmAtual(15000)
                                .combustivel(Combustivel.HIBRIDO)
                                .cambio(Cambio.AUTOMATICO)
                                .precoCompra(new BigDecimal("100000.00"))
                                .precoAnuncio(new BigDecimal("125000.00"))
                                .status(StatusVeiculo.DISPONIVEL)
                                .build());

                custoPreparacaoRepository.save(CustoPreparacao.builder()
                                .lojaId(loja.getId())
                                .veiculo(veiculo)
                                .categoria(CategoriaCusto.MANUTENCAO)
                                .descricao("Revisão completa e pneus")
                                .valor(new BigDecimal("5000.00"))
                                .dataRealizacao(LocalDate.now())
                                .fornecedor("Oficina Central")
                                .build());
        }

        @AfterEach
        void tearDown() {
                limparBanco();
        }

        private void limparBanco() {
                TenantContext.clear();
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
        @DisplayName("Deve fechar venda atomicamente, proteger snapshot contra alterações futuras e calcular DRE")
        void shouldCloseSaleKeepImmutableSnapshotAndCalculateDre() {
                RegistrarVendaRequest request = new RegistrarVendaRequest(
                                veiculo.getId(),
                                cliente.getId(),
                                new BigDecimal("120000.00"),
                                FormaPagamento.FINANCIAMENTO,
                                TipoComissao.SOBRE_MARGEM_BRUTA,
                                new BigDecimal("10.00"));

                VendaResponse venda = vendaService.registrarVenda(request, vendedor.getEmail());

                // 1. Verifica transição de status + incremento de @Version no PostgreSQL
                Veiculo veiculoAtualizado = veiculoRepository.findById(veiculo.getId()).orElseThrow();
                assertThat(veiculoAtualizado.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
                assertThat(veiculoAtualizado.getVersion()).isEqualTo(1L);

                // 2. Critério #3: altera o custo de preparação direto no banco APÓS a venda
                jdbcClient.sql("UPDATE custos_preparacao SET valor = 99999.00").update();

                // 3. Reconsulta via JOIN FETCH e DRE mensal: o histórico contábil deve
                // permanecer intocado!
                LocalDate hojeSp = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
                List<VendaResponse> vendasDoDia = vendaService.listarPorPeriodo(hojeSp, hojeSp);
                assertThat(vendasDoDia).hasSize(1);
                assertThat(vendasDoDia.getFirst().id()).isEqualTo(venda.id());
                assertThat(vendasDoDia.getFirst().totalPreparacaoSnapshot()).isEqualByComparingTo("5000.00");
                assertThat(vendasDoDia.getFirst().valorComissaoSnapshot()).isEqualByComparingTo("1500.00");
                assertThat(vendasDoDia.getFirst().lucroLiquidoLojaSnapshot()).isEqualByComparingTo("13500.00");

                YearMonth mesAtual = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
                DreResponse dre = vendaService.obterDreMensal(mesAtual.getYear(), mesAtual.getMonthValue());
                assertThat(dre.quantidadeVendas()).isEqualTo(1L);
                assertThat(dre.faturamentoBruto()).isEqualByComparingTo("120000.00");
                assertThat(dre.totalPreparacao()).isEqualByComparingTo("5000.00");
                assertThat(dre.totalComissoes()).isEqualByComparingTo("1500.00");
                assertThat(dre.lucroLiquidoLoja()).isEqualByComparingTo("13500.00");
                assertThat(dre.ticketMedio()).isEqualByComparingTo("120000.00");

                // 4. Mês sem vendas deve retornar zeros (sem NullPointerException)
                YearMonth mesSemVendas = mesAtual.minusMonths(2);
                DreResponse dreVazio = vendaService.obterDreMensal(mesSemVendas.getYear(),
                                mesSemVendas.getMonthValue());
                assertThat(dreVazio.quantidadeVendas()).isZero();
                assertThat(dreVazio.faturamentoBruto()).isEqualByComparingTo("0.00");
                assertThat(dreVazio.ticketMedio()).isEqualByComparingTo("0.00");
        }

        @Test
        @DisplayName("Deve fazer rollback completo e manter veículo DISPONIVEL quando venda falhar no meio")
        void shouldRollbackVehicleStatusWhenSaleFails() {
                RegistrarVendaRequest requestComClienteInexistente = new RegistrarVendaRequest(
                                veiculo.getId(),
                                UUID.randomUUID(), // cliente inexistente
                                new BigDecimal("120000.00"),
                                FormaPagamento.A_VISTA_PIX,
                                TipoComissao.SOBRE_VALOR_VENDA,
                                new BigDecimal("2.00"));

                assertThatThrownBy(() -> vendaService.registrarVenda(requestComClienteInexistente, vendedor.getEmail()))
                                .isInstanceOf(RecursoNaoEncontradoException.class)
                                .hasMessageContaining("Cliente não encontrado");

                // Prova o rollback: o veículo NÃO ficou VENDIDO no banco!
                Veiculo veiculoNoBanco = veiculoRepository.findById(veiculo.getId()).orElseThrow();
                assertThat(veiculoNoBanco.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
                assertThat(veiculoNoBanco.getVersion()).isEqualTo(0L);
        }
}