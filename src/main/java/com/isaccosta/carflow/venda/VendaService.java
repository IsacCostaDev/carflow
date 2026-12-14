package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.cliente.Cliente;
import com.isaccosta.carflow.cliente.ClienteRepository;
import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.preparacao.CustoPreparacaoRepository;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import com.isaccosta.carflow.veiculo.StatusVeiculo;
import com.isaccosta.carflow.veiculo.Veiculo;
import com.isaccosta.carflow.veiculo.VeiculoRepository;
import com.isaccosta.carflow.venda.dto.DreAggregation;
import com.isaccosta.carflow.venda.dto.DreResponse;
import com.isaccosta.carflow.venda.dto.RankingVendedorResponse;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import com.isaccosta.carflow.venda.dto.VendaResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class VendaService {

    static final ZoneId ZONA_CONTABIL = ZoneId.of("America/Sao_Paulo");
    private static final long MAX_DIAS_PERIODO = 366L;
    private static final int ANO_MINIMO = 2000;
    private static final int ANO_MAXIMO = 2100;

    private final VendaRepository vendaRepository;
    private final VeiculoRepository veiculoRepository;
    private final ClienteRepository clienteRepository;
    private final UsuarioRepository usuarioRepository;
    private final LojaMembroRepository lojaMembroRepository;
    private final CustoPreparacaoRepository custoPreparacaoRepository;

    public VendaService(
            VendaRepository vendaRepository,
            VeiculoRepository veiculoRepository,
            ClienteRepository clienteRepository,
            UsuarioRepository usuarioRepository,
            LojaMembroRepository lojaMembroRepository,
            CustoPreparacaoRepository custoPreparacaoRepository) {
        this.vendaRepository = vendaRepository;
        this.veiculoRepository = veiculoRepository;
        this.clienteRepository = clienteRepository;
        this.usuarioRepository = usuarioRepository;
        this.lojaMembroRepository = lojaMembroRepository;
        this.custoPreparacaoRepository = custoPreparacaoRepository;
    }

    @Transactional
    public VendaResponse registrarVenda(RegistrarVendaRequest request, String emailVendedor) {
        Veiculo veiculo = veiculoRepository.findById(request.veiculoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Veículo não encontrado com o ID: %s".formatted(request.veiculoId())));

        veiculo.transitionTo(StatusVeiculo.VENDIDO);

        Cliente cliente = clienteRepository.findById(request.clienteId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Cliente não encontrado com o ID: %s".formatted(request.clienteId())));

        Usuario vendedor = (request.vendedorId() != null)
                ? usuarioRepository.findById(request.vendedorId())
                        .orElseThrow(() -> new RecursoNaoEncontradoException(
                                "Vendedor não encontrado com o ID: %s".formatted(request.vendedorId())))
                : usuarioRepository.findByEmailIgnoreCase(emailVendedor)
                        .orElseThrow(() -> new RecursoNaoEncontradoException(
                                "Vendedor não encontrado com o e-mail: %s".formatted(emailVendedor)));

        if (!lojaMembroRepository.existsByLojaIdAndUsuarioIdAndAtivoTrue(veiculo.getLojaId(), vendedor.getId())) {
            throw new AccessDeniedException("O vendedor não possui vínculo ativo nesta loja.");
        }

        BigDecimal custoCompra = veiculo.getPrecoCompra();
        BigDecimal totalPreparacao = custoPreparacaoRepository.sumValorByVeiculoId(veiculo.getId());
        BigDecimal custoTotal = custoCompra.add(totalPreparacao);
        BigDecimal margemBruta = request.valorVenda().subtract(custoTotal);
        BigDecimal valorComissao = request.tipoComissao().calcular(
                request.valorVenda(),
                margemBruta,
                request.percentualComissao());
        BigDecimal lucroLiquidoLoja = margemBruta.subtract(valorComissao);

        veiculoRepository.saveAndFlush(veiculo);

        Venda venda = Venda.builder()
                .veiculo(veiculo)
                .vendedor(vendedor)
                .cliente(cliente)
                .valorVenda(request.valorVenda())
                .formaPagamento(request.formaPagamento())
                .custoCompraSnapshot(custoCompra)
                .totalPreparacaoSnapshot(totalPreparacao)
                .custoTotalSnapshot(custoTotal)
                .margemBrutaSnapshot(margemBruta)
                .percentualComissaoSnapshot(request.percentualComissao())
                .valorComissaoSnapshot(valorComissao)
                .lucroLiquidoLojaSnapshot(lucroLiquidoLoja)
                .build();

        Venda vendaSalva = vendaRepository.save(venda);
        return VendaResponse.fromEntity(vendaSalva);
    }

    @Transactional(readOnly = true)
    public List<VendaResponse> listarPorPeriodo(LocalDate dataInicio, LocalDate dataFim) {
        if (dataInicio == null || dataFim == null) {
            throw new ParametroInvalidoException("As datas de início e fim são obrigatórias.");
        }
        if (dataFim.isBefore(dataInicio)) {
            throw new ParametroInvalidoException("A data fim não pode ser anterior à data início.");
        }
        if (ChronoUnit.DAYS.between(dataInicio, dataFim) > MAX_DIAS_PERIODO) {
            throw new ParametroInvalidoException(
                    "O intervalo máximo permitido para consulta é de %d dias.".formatted(MAX_DIAS_PERIODO));
        }

        Instant inicio = dataInicio.atStartOfDay(ZONA_CONTABIL).toInstant();
        Instant fim = dataFim.plusDays(1).atStartOfDay(ZONA_CONTABIL).toInstant();

        return vendaRepository.findAllByPeriodo(inicio, fim)
                .stream()
                .map(VendaResponse::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public DreResponse obterDreMensal(int ano, int mes) {
        validarAnoMes(ano, mes);

        YearMonth periodo = YearMonth.of(ano, mes);
        Instant inicio = periodo.atDay(1).atStartOfDay(ZONA_CONTABIL).toInstant();
        Instant fim = periodo.plusMonths(1).atDay(1).atStartOfDay(ZONA_CONTABIL).toInstant();

        DreAggregation aggregation = vendaRepository.calcularDrePorPeriodo(inicio, fim);
        UUID lojaId = TenantContext.getTenantId();
        BigDecimal tempoMedioGiro = (aggregation.quantidadeVendas() > 0 && lojaId != null)
                ? vendaRepository.calcularTempoMedioGiroDias(lojaId, inicio, fim)
                : BigDecimal.ZERO;
        return DreResponse.from(ano, mes, aggregation, tempoMedioGiro);
    }

    @Transactional(readOnly = true)
    public List<RankingVendedorResponse> obterRankingVendedores(int ano, int mes) {
        validarAnoMes(ano, mes);

        YearMonth periodo = YearMonth.of(ano, mes);
        Instant inicio = periodo.atDay(1).atStartOfDay(ZONA_CONTABIL).toInstant();
        Instant fim = periodo.plusMonths(1).atDay(1).atStartOfDay(ZONA_CONTABIL).toInstant();

        return vendaRepository.calcularRankingVendedores(inicio, fim);
    }

    private void validarAnoMes(int ano, int mes) {
        if (ano < ANO_MINIMO || ano > ANO_MAXIMO) {
            throw new ParametroInvalidoException(
                    "O ano deve estar entre %d e %d.".formatted(ANO_MINIMO, ANO_MAXIMO));
        }
        if (mes < 1 || mes > 12) {
            throw new ParametroInvalidoException("O mês deve estar entre 1 e 12.");
        }
    }
}