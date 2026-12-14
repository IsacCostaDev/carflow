package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import com.isaccosta.carflow.common.exception.RecursoDuplicadoException;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.common.exception.RegraNegocioException;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.veiculo.dto.AtualizarVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CadastroVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CatalogoPublicoResponse;
import com.isaccosta.carflow.veiculo.dto.VeiculoFiltro;
import com.isaccosta.carflow.veiculo.dto.VeiculoResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class VeiculoService {

    private final VeiculoRepository veiculoRepository;
    private final OpcionalRepository opcionalRepository;
    private final LojaRepository lojaRepository;
    private final TransactionTemplate readOnlyTransaction;

    public VeiculoService(
            VeiculoRepository veiculoRepository,
            OpcionalRepository opcionalRepository,
            LojaRepository lojaRepository,
            PlatformTransactionManager transactionManager) {
        this.veiculoRepository = veiculoRepository;
        this.opcionalRepository = opcionalRepository;
        this.lojaRepository = lojaRepository;
        this.readOnlyTransaction = new TransactionTemplate(transactionManager);
        this.readOnlyTransaction.setReadOnly(true);
        this.readOnlyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public VeiculoResponse cadastrar(CadastroVeiculoRequest request) {
        if (request.anoModelo() < request.anoFabricacao()) {
            throw new ParametroInvalidoException("O ano do modelo não pode ser anterior ao ano de fabricação.");
        }

        String placaFormatada = request.placa().toUpperCase().trim();
        String chassiFormatado = request.chassi().toUpperCase().trim();

        if (veiculoRepository.existsByPlaca(placaFormatada)) {
            throw new RecursoDuplicadoException(
                    "Já existe um veículo cadastrado com a placa: %s".formatted(placaFormatada));
        }

        if (veiculoRepository.existsByChassi(chassiFormatado)) {
            throw new RecursoDuplicadoException(
                    "Já existe um veículo cadastrado com o chassi: %s".formatted(chassiFormatado));
        }

        Set<Opcional> opcionais = resolverOpcionais(request.opcionaisIds());

        Veiculo veiculo = Veiculo.builder()
                .marca(request.marca().trim())
                .modelo(request.modelo().trim())
                .versao(request.versao() != null ? request.versao().trim() : null)
                .anoFabricacao(request.anoFabricacao())
                .anoModelo(request.anoModelo())
                .placa(placaFormatada)
                .chassi(chassiFormatado)
                .cor(request.cor().trim())
                .kmAtual(request.kmAtual())
                .combustivel(request.combustivel())
                .cambio(request.cambio())
                .precoCompra(request.precoCompra())
                .precoAnuncio(request.precoAnuncio())
                .status(StatusVeiculo.EM_PREPARACAO)
                .descricao(request.descricao())
                .opcionais(opcionais)
                .build();

        Veiculo salvo = veiculoRepository.save(veiculo);
        return VeiculoResponse.fromEntity(salvo);
    }

    @Transactional
    public VeiculoResponse atualizar(UUID id, AtualizarVeiculoRequest request) {
        if (request.anoModelo() < request.anoFabricacao()) {
            throw new ParametroInvalidoException("O ano do modelo não pode ser anterior ao ano de fabricação.");
        }

        Veiculo veiculo = veiculoRepository.findWithOpcionaisById(id)
                .orElseThrow(
                        () -> new RecursoNaoEncontradoException("Veículo não encontrado com o ID: %s".formatted(id)));

        if (veiculo.getStatus() == StatusVeiculo.VENDIDO) {
            throw new RegraNegocioException("Não é permitido editar dados de um veículo já vendido.");
        }

        if (request.version() != null && !request.version().equals(veiculo.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Veiculo.class, id);
        }

        veiculo.setMarca(request.marca().trim());
        veiculo.setModelo(request.modelo().trim());
        veiculo.setVersao(request.versao() != null ? request.versao().trim() : null);
        veiculo.setAnoFabricacao(request.anoFabricacao());
        veiculo.setAnoModelo(request.anoModelo());
        veiculo.setCor(request.cor().trim());
        veiculo.setKmAtual(request.kmAtual());
        veiculo.setCombustivel(request.combustivel());
        veiculo.setCambio(request.cambio());
        veiculo.setPrecoCompra(request.precoCompra());
        veiculo.setPrecoAnuncio(request.precoAnuncio());
        veiculo.setDescricao(request.descricao());

        if (request.opcionaisIds() != null) {
            veiculo.setOpcionais(resolverOpcionais(request.opcionaisIds()));
        }

        Veiculo atualizado = veiculoRepository.save(veiculo);
        return VeiculoResponse.fromEntity(atualizado);
    }

    @Transactional(readOnly = true)
    public VeiculoResponse buscarPorId(UUID id) {
        Veiculo veiculo = veiculoRepository.findWithOpcionaisById(id)
                .orElseThrow(
                        () -> new RecursoNaoEncontradoException("Veículo não encontrado com o ID: %s".formatted(id)));

        return VeiculoResponse.fromEntity(veiculo);
    }

    @Transactional(readOnly = true)
    public Page<VeiculoResponse> listarEstoque(StatusVeiculo status, Pageable pageable) {
        return listarEstoque(new VeiculoFiltro(status, null, null, null, null, null, null), pageable);
    }

    @Transactional(readOnly = true)
    public Page<VeiculoResponse> listarEstoque(VeiculoFiltro filtro, Pageable pageable) {
        return veiculoRepository.findAll(VeiculoSpecification.comFiltro(filtro), pageable)
                .map(VeiculoResponse::fromEntity);
    }

    @Transactional
    public VeiculoResponse atualizarStatus(UUID id, StatusVeiculo novoStatus) {
        if (novoStatus == StatusVeiculo.VENDIDO) {
            throw new RegraNegocioException(
                    "O status VENDIDO só pode ser atribuído através do registro formal de venda.");
        }

        Veiculo veiculo = veiculoRepository.findWithOpcionaisById(id)
                .orElseThrow(
                        () -> new RecursoNaoEncontradoException("Veículo não encontrado com o ID: %s".formatted(id)));

        veiculo.transitionTo(novoStatus);

        Veiculo atualizado = veiculoRepository.save(veiculo);
        return VeiculoResponse.fromEntity(atualizado);
    }

    public Page<CatalogoPublicoResponse> listarCatalogoPublico(UUID lojaId, Pageable pageable) {
        return listarCatalogoPublico(lojaId, VeiculoFiltro.vazio(), pageable);
    }

    public Page<CatalogoPublicoResponse> listarCatalogoPublico(UUID lojaId, VeiculoFiltro filtro, Pageable pageable) {
        if (!lojaRepository.existsByIdAndAtivoTrue(lojaId)) {
            throw new RecursoNaoEncontradoException("Loja não encontrada ou inativa.");
        }
        return buscarVeiculosPublicosDaLoja(lojaId, filtro, pageable);
    }

    public Page<CatalogoPublicoResponse> listarCatalogoPublicoPorSlug(String slug, VeiculoFiltro filtro,
            Pageable pageable) {
        Loja loja = lojaRepository.findBySlug(slug.trim().toLowerCase())
                .filter(Loja::isAtivo)
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Loja não encontrada para o slug informado: %s".formatted(slug)));

        return buscarVeiculosPublicosDaLoja(loja.getId(), filtro, pageable);
    }

    private Page<CatalogoPublicoResponse> buscarVeiculosPublicosDaLoja(
            UUID lojaId,
            VeiculoFiltro filtro,
            Pageable pageable) {
        VeiculoFiltro filtroDisponivel = (filtro != null ? filtro : VeiculoFiltro.vazio())
                .comStatus(StatusVeiculo.DISPONIVEL);

        return TenantContext.callAs(lojaId, () -> readOnlyTransaction.execute(status -> veiculoRepository
                .findAll(VeiculoSpecification.comFiltro(filtroDisponivel), pageable)
                .map(CatalogoPublicoResponse::fromEntity)));
    }

    private Set<Opcional> resolverOpcionais(Set<UUID> opcionaisIds) {
        Set<Opcional> opcionais = new HashSet<>();
        if (opcionaisIds != null && !opcionaisIds.isEmpty()) {
            List<Opcional> encontrados = opcionalRepository.findAllById(opcionaisIds);
            if (encontrados.size() != opcionaisIds.size()) {
                throw new RecursoNaoEncontradoException(
                        "Um ou mais opcionais informados não foram encontrados.");
            }
            opcionais.addAll(encontrados);
        }
        return opcionais;
    }
}
