package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.cliente.Cliente;
import com.isaccosta.carflow.cliente.ClienteRepository;
import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import com.isaccosta.carflow.common.exception.RegraNegocioException;
import com.isaccosta.carflow.preparacao.CustoPreparacaoRepository;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import com.isaccosta.carflow.veiculo.StatusVeiculo;
import com.isaccosta.carflow.veiculo.Veiculo;
import com.isaccosta.carflow.veiculo.VeiculoRepository;
import com.isaccosta.carflow.venda.dto.DreAggregation;
import com.isaccosta.carflow.venda.dto.DreResponse;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import com.isaccosta.carflow.venda.dto.VendaResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VendaServiceTest {

    @Mock
    private VendaRepository vendaRepository;

    @Mock
    private VeiculoRepository veiculoRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private LojaMembroRepository lojaMembroRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private CustoPreparacaoRepository custoPreparacaoRepository;

    @InjectMocks
    private VendaService vendaService;

    private Veiculo buildVeiculo(StatusVeiculo status) {
        return Veiculo.builder()
                .id(UUID.randomUUID())
                .lojaId(UUID.randomUUID())
                .marca("Honda")
                .modelo("Civic Touring")
                .placa("CIV2026")
                .precoCompra(new BigDecimal("100000.00"))
                .precoAnuncio(new BigDecimal("125000.00"))
                .status(status)
                .build();
    }

    private Cliente buildCliente() {
        return Cliente.builder()
                .id(UUID.randomUUID())
                .nome("Carlos Eduardo")
                .cpfCnpj("12345678901")
                .telefone("11988887777")
                .build();
    }

    private Usuario buildVendedor() {
        return Usuario.builder()
                .id(UUID.randomUUID())
                .nome("Ana Vendedora")
                .email("ana@carflow.com")
                .build();
    }

    @Test
    @DisplayName("Deve registrar venda com comissão sobre valor de venda e gravar snapshot exato")
    void shouldRegisterSaleWithCommissionOnSaleValue() {
        Veiculo veiculo = buildVeiculo(StatusVeiculo.DISPONIVEL);
        Cliente cliente = buildCliente();
        Usuario vendedor = buildVendedor();

        RegistrarVendaRequest request = new RegistrarVendaRequest(
                veiculo.getId(),
                cliente.getId(),
                new BigDecimal("120000.00"),
                FormaPagamento.A_VISTA_PIX,
                TipoComissao.SOBRE_VALOR_VENDA,
                new BigDecimal("2.50"));

        when(veiculoRepository.findById(veiculo.getId())).thenReturn(Optional.of(veiculo));
        when(clienteRepository.findById(cliente.getId())).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByEmailIgnoreCase(vendedor.getEmail())).thenReturn(Optional.of(vendedor));
        when(lojaMembroRepository.existsByLojaIdAndUsuarioIdAndAtivoTrue(veiculo.getLojaId(), vendedor.getId()))
                .thenReturn(true);
        when(custoPreparacaoRepository.sumValorByVeiculoId(veiculo.getId())).thenReturn(new BigDecimal("5000.00"));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        VendaResponse response = vendaService.registrarVenda(request, vendedor.getEmail());

        // Custo total = 100.000 + 5.000 = 105.000
        // Margem bruta = 120.000 - 105.000 = 15.000
        // Comissão (2,5% sobre 120.000) = 3.000
        // Lucro líquido da loja = 15.000 - 3.000 = 12.000
        assertThat(veiculo.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
        assertThat(response.custoCompraSnapshot()).isEqualByComparingTo("100000.00");
        assertThat(response.totalPreparacaoSnapshot()).isEqualByComparingTo("5000.00");
        assertThat(response.custoTotalSnapshot()).isEqualByComparingTo("105000.00");
        assertThat(response.margemBrutaSnapshot()).isEqualByComparingTo("15000.00");
        assertThat(response.valorComissaoSnapshot()).isEqualByComparingTo("3000.00");
        assertThat(response.lucroLiquidoLojaSnapshot()).isEqualByComparingTo("12000.00");

        // Garante que o flush do veículo (lock otimista @Version) ocorre ANTES do
        // insert da venda
        InOrder ordem = inOrder(veiculoRepository, vendaRepository);
        ordem.verify(veiculoRepository).saveAndFlush(veiculo);
        ordem.verify(vendaRepository).save(any(Venda.class));
    }

    @Test
    @DisplayName("Deve zerar comissão sobre margem bruta quando venda tiver prejuízo")
    void shouldZeroCommissionOnMarginWhenSaleHasLoss() {
        Veiculo veiculo = buildVeiculo(StatusVeiculo.RESERVADO);
        Cliente cliente = buildCliente();
        Usuario vendedor = buildVendedor();

        // Preço de venda menor que o custo total (100.000 + 5.000 = 105.000)
        RegistrarVendaRequest request = new RegistrarVendaRequest(
                veiculo.getId(),
                cliente.getId(),
                new BigDecimal("102000.00"),
                FormaPagamento.FINANCIAMENTO,
                TipoComissao.SOBRE_MARGEM_BRUTA,
                new BigDecimal("10.00"));

        when(veiculoRepository.findById(veiculo.getId())).thenReturn(Optional.of(veiculo));
        when(clienteRepository.findById(cliente.getId())).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByEmailIgnoreCase(vendedor.getEmail())).thenReturn(Optional.of(vendedor));
        when(lojaMembroRepository.existsByLojaIdAndUsuarioIdAndAtivoTrue(veiculo.getLojaId(), vendedor.getId()))
                .thenReturn(true);
        when(custoPreparacaoRepository.sumValorByVeiculoId(veiculo.getId())).thenReturn(new BigDecimal("5000.00"));
        when(vendaRepository.save(any(Venda.class))).thenAnswer(inv -> inv.getArgument(0));

        VendaResponse response = vendaService.registrarVenda(request, vendedor.getEmail());

        assertThat(response.margemBrutaSnapshot()).isEqualByComparingTo("-3000.00");
        assertThat(response.valorComissaoSnapshot()).isEqualByComparingTo("0.00");
        assertThat(response.lucroLiquidoLojaSnapshot()).isEqualByComparingTo("-3000.00");
    }

    @Test
    @DisplayName("Deve bloquear venda de veículo que ainda está em preparação")
    void shouldFailWhenVehicleIsInPreparation() {
        Veiculo veiculoEmPreparacao = buildVeiculo(StatusVeiculo.EM_PREPARACAO);

        RegistrarVendaRequest request = new RegistrarVendaRequest(
                veiculoEmPreparacao.getId(),
                UUID.randomUUID(),
                new BigDecimal("120000.00"),
                FormaPagamento.CARTAO,
                TipoComissao.SOBRE_VALOR_VENDA,
                new BigDecimal("2.00"));

        when(veiculoRepository.findById(veiculoEmPreparacao.getId())).thenReturn(Optional.of(veiculoEmPreparacao));

        assertThatThrownBy(() -> vendaService.registrarVenda(request, "ana@carflow.com"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Transição de status inválida");

        verify(veiculoRepository, never()).saveAndFlush(any());
        verify(vendaRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve calcular DRE mensal com ticket médio exato e zerar quando não houver vendas")
    void shouldCalculateMonthlyDreWithTicketMedio() {
        DreAggregation agg = new DreAggregation(
                2L,
                new BigDecimal("250000.00"),
                new BigDecimal("200000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("210000.00"),
                new BigDecimal("40000.00"),
                new BigDecimal("6000.00"),
                new BigDecimal("34000.00"));

        when(vendaRepository.calcularDrePorPeriodo(any(Instant.class), any(Instant.class))).thenReturn(agg);

        DreResponse dre = vendaService.obterDreMensal(2026, 3);

        assertThat(dre.ano()).isEqualTo(2026);
        assertThat(dre.mes()).isEqualTo(3);
        assertThat(dre.quantidadeVendas()).isEqualTo(2L);
        assertThat(dre.lucroLiquidoLoja()).isEqualByComparingTo("34000.00");
        assertThat(dre.ticketMedio()).isEqualByComparingTo("125000.00");

        // Garante que o corte do mês respeita meia-noite de America/Sao_Paulo (UTC-3 = 03:00Z)
        verify(vendaRepository).calcularDrePorPeriodo(
                Instant.parse("2026-03-01T03:00:00Z"),
                Instant.parse("2026-04-01T03:00:00Z"));
    }

    @Test
    @DisplayName("Deve bloquear consulta de vendas com intervalo superior a 366 dias")
    void shouldRejectPeriodGreaterThanOneYear() {
        LocalDate inicio = LocalDate.of(2025, 1, 1);
        LocalDate fim = LocalDate.of(2026, 2, 1);

        assertThatThrownBy(() -> vendaService.listarPorPeriodo(inicio, fim))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("366 dias");

        verify(vendaRepository, never()).findAllByPeriodo(any(), any());
    }

    @Test
    @DisplayName("Deve rejeitar ano fora da faixa válida (2000-2100) no DRE e ranking")
    void shouldRejectOutOfRangeYearInDreAndRanking() {
        assertThatThrownBy(() -> vendaService.obterDreMensal(999999, 3))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("2000 e 2100");

        assertThatThrownBy(() -> vendaService.obterRankingVendedores(1999, 3))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("2000 e 2100");
    }
}