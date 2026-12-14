package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.common.exception.ParametroInvalidoException;
import com.isaccosta.carflow.common.exception.RecursoDuplicadoException;
import com.isaccosta.carflow.common.exception.RecursoNaoEncontradoException;
import com.isaccosta.carflow.common.exception.RegraNegocioException;
import com.isaccosta.carflow.tenant.LojaRepository;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.veiculo.dto.AtualizarVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CadastroVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CatalogoPublicoResponse;
import com.isaccosta.carflow.veiculo.dto.VeiculoResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VeiculoServiceTest {

    @Mock
    private VeiculoRepository veiculoRepository;

    @Mock
    private OpcionalRepository opcionalRepository;

    @Mock
    private LojaRepository lojaRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @InjectMocks
    private VeiculoService veiculoService;

    private CadastroVeiculoRequest buildRequestValido() {
        return new CadastroVeiculoRequest(
                "Toyota",
                "Corolla",
                "XEi 2.0",
                2023,
                2024,
                "bra2e19", // minúscula proposital para testar normalização
                "9brbl42e0p0123456",
                "Prata",
                15000,
                Combustivel.FLEX,
                Cambio.AUTOMATICO,
                new BigDecimal("120000.00"),
                new BigDecimal("135000.00"),
                "Carro impecável",
                Set.of(UUID.randomUUID()));
    }

    private Veiculo buildVeiculoMock() {
        return buildVeiculoMock(StatusVeiculo.EM_PREPARACAO);
    }

    private Veiculo buildVeiculoMock(StatusVeiculo status) {
        return Veiculo.builder()
                .id(UUID.randomUUID())
                .lojaId(UUID.randomUUID())
                .marca("Toyota")
                .modelo("Corolla")
                .versao("XEi 2.0")
                .anoFabricacao(2023)
                .anoModelo(2024)
                .placa("BRA2E19")
                .chassi("9BRBL42E0P0123456")
                .cor("Prata")
                .kmAtual(15000)
                .combustivel(Combustivel.FLEX)
                .cambio(Cambio.AUTOMATICO)
                .precoCompra(new BigDecimal("120000.00"))
                .precoAnuncio(new BigDecimal("135000.00"))
                .status(status)
                .version(0L)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("Deve cadastrar veículo com sucesso normalizando placa e chassi para maiúsculas")
    void shouldRegisterVehicleSuccessfullyWithNormalizedPlacaAndChassi() {
        CadastroVeiculoRequest request = buildRequestValido();
        UUID opcionalId = request.opcionaisIds().iterator().next();
        Opcional opcionalMock = Opcional.builder().id(opcionalId).nome("Teto Solar").build();

        when(veiculoRepository.existsByPlaca("BRA2E19")).thenReturn(false);
        when(veiculoRepository.existsByChassi("9BRBL42E0P0123456")).thenReturn(false);
        when(opcionalRepository.findAllById(request.opcionaisIds())).thenReturn(List.of(opcionalMock));
        when(veiculoRepository.save(any(Veiculo.class))).thenAnswer(invocation -> {
            Veiculo v = invocation.getArgument(0);
            v.setId(UUID.randomUUID());
            return v;
        });

        VeiculoResponse response = veiculoService.cadastrar(request);

        assertThat(response.id()).isNotNull();
        assertThat(response.placa()).isEqualTo("BRA2E19");
        assertThat(response.chassi()).isEqualTo("9BRBL42E0P0123456");
        assertThat(response.status()).isEqualTo(StatusVeiculo.EM_PREPARACAO);
        verify(veiculoRepository).save(any(Veiculo.class));
    }

    @Test
    @DisplayName("Deve lançar exceção se a placa já existir na revenda")
    void shouldThrowExceptionWhenPlacaAlreadyExists() {
        CadastroVeiculoRequest request = buildRequestValido();
        when(veiculoRepository.existsByPlaca("BRA2E19")).thenReturn(true);

        assertThatThrownBy(() -> veiculoService.cadastrar(request))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessageContaining("Já existe um veículo cadastrado com a placa: BRA2E19");

        verify(veiculoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar exceção se o chassi já existir na revenda")
    void shouldThrowExceptionWhenChassiAlreadyExists() {
        CadastroVeiculoRequest request = buildRequestValido();
        when(veiculoRepository.existsByPlaca("BRA2E19")).thenReturn(false);
        when(veiculoRepository.existsByChassi("9BRBL42E0P0123456")).thenReturn(true);

        assertThatThrownBy(() -> veiculoService.cadastrar(request))
                .isInstanceOf(RecursoDuplicadoException.class)
                .hasMessageContaining("Já existe um veículo cadastrado com o chassi: 9BRBL42E0P0123456");

        verify(veiculoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve lançar RecursoNaoEncontradoException se algum opcionalId informado não existir")
    void shouldThrowNotFoundWhenOpcionalIdDoesNotExist() {
        CadastroVeiculoRequest request = buildRequestValido();
        when(veiculoRepository.existsByPlaca("BRA2E19")).thenReturn(false);
        when(veiculoRepository.existsByChassi("9BRBL42E0P0123456")).thenReturn(false);
        when(opcionalRepository.findAllById(request.opcionaisIds())).thenReturn(List.of());

        assertThatThrownBy(() -> veiculoService.cadastrar(request))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessageContaining("opcionais");

        verify(veiculoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve atualizar status do veículo respeitando a máquina de estados")
    void shouldUpdateStatusSuccessfully() {
        UUID id = UUID.randomUUID();
        Veiculo veiculo = buildVeiculoMock(); // Inicia como EM_PREPARACAO
        when(veiculoRepository.findWithOpcionaisById(id)).thenReturn(Optional.of(veiculo));
        when(veiculoRepository.save(any(Veiculo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        VeiculoResponse response = veiculoService.atualizarStatus(id, StatusVeiculo.DISPONIVEL);

        assertThat(response.status()).isEqualTo(StatusVeiculo.DISPONIVEL);
        verify(veiculoRepository).save(veiculo);
    }

    @Test
    @DisplayName("Deve lançar exceção ao tentar transição de status inválida no service")
    void shouldThrowExceptionWhenStatusTransitionIsInvalid() {
        UUID id = UUID.randomUUID();
        Veiculo veiculo = buildVeiculoMock(StatusVeiculo.RESERVADO);
        when(veiculoRepository.findWithOpcionaisById(id)).thenReturn(Optional.of(veiculo));

        assertThatThrownBy(() -> veiculoService.atualizarStatus(id, StatusVeiculo.EM_PREPARACAO))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Transição de status inválida");

        verify(veiculoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve bloquear alteração manual para VENDIDO fora do fluxo de venda")
    void shouldBlockManualTransitionToVendido() {
        UUID id = UUID.randomUUID();

        assertThatThrownBy(() -> veiculoService.atualizarStatus(id, StatusVeiculo.VENDIDO))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("registro formal de venda");

        verify(veiculoRepository, never()).findWithOpcionaisById(any());
        verify(veiculoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve bloquear edição de veículo já vendido")
    void shouldBlockUpdateWhenVehicleIsSold() {
        UUID id = UUID.randomUUID();
        Veiculo vendido = buildVeiculoMock(StatusVeiculo.VENDIDO);
        when(veiculoRepository.findWithOpcionaisById(id)).thenReturn(Optional.of(vendido));

        AtualizarVeiculoRequest request = new AtualizarVeiculoRequest(
                "Toyota", "Corolla", "Altis", 2023, 2024, "Preto", 20000,
                Combustivel.FLEX, Cambio.AUTOMATICO,
                new BigDecimal("120000.00"), new BigDecimal("140000.00"), "Atualizado", Set.of());

        assertThatThrownBy(() -> veiculoService.atualizar(id, request))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já vendido");
    }

    @Test
    @DisplayName("Deve lançar ObjectOptimisticLockingFailureException quando version no PUT estiver desatualizada")
    void shouldRejectStaleVersionOnUpdate() {
        UUID id = UUID.randomUUID();
        Veiculo veiculo = buildVeiculoMock(StatusVeiculo.DISPONIVEL); // version = 0L
        when(veiculoRepository.findWithOpcionaisById(id)).thenReturn(Optional.of(veiculo));

        AtualizarVeiculoRequest requestDesatualizado = new AtualizarVeiculoRequest(
                "Toyota", "Corolla", "Altis", 2023, 2024, "Preto", 20000,
                Combustivel.FLEX, Cambio.AUTOMATICO,
                new BigDecimal("120000.00"), new BigDecimal("140000.00"), "Atualizado", Set.of(), 99L);

        assertThatThrownBy(() -> veiculoService.atualizar(id, requestDesatualizado))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(veiculoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Deve rejeitar cadastro quando anoModelo for anterior a anoFabricacao")
    void shouldRejectWhenAnoModeloBeforeAnoFabricacao() {
        CadastroVeiculoRequest request = new CadastroVeiculoRequest(
                "Toyota", "Corolla", null, 2025, 2024, "BRA2E19", "9BRBL42E0P0123456",
                "Prata", 0, Combustivel.FLEX, Cambio.AUTOMATICO,
                new BigDecimal("120000.00"), new BigDecimal("135000.00"), null, Set.of());

        assertThatThrownBy(() -> veiculoService.cadastrar(request))
                .isInstanceOf(ParametroInvalidoException.class)
                .hasMessageContaining("ano do modelo");
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("Deve listar catálogo com o tenant da loja ativo durante a consulta e restaurá-lo no final")
    void shouldListPublicCatalogAndCleanTenantContext() {
        UUID lojaId = UUID.randomUUID();
        Veiculo veiculoDisponivel = buildVeiculoMock(StatusVeiculo.DISPONIVEL);

        when(lojaRepository.existsByIdAndAtivoTrue(lojaId)).thenReturn(true);
        Page<Veiculo> paginaMock = new PageImpl<>(List.of(veiculoDisponivel));
        when(veiculoRepository.findAll(any(Specification.class), any(Pageable.class))).thenAnswer(invocation -> {
            // Durante a consulta, o tenant DEVE ser o da loja do catálogo
            assertThat(TenantContext.getTenantId()).isEqualTo(lojaId);
            return paginaMock;
        });

        Page<CatalogoPublicoResponse> resultado = veiculoService.listarCatalogoPublico(lojaId, PageRequest.of(0, 10));

        assertThat(resultado.getTotalElements()).isEqualTo(1);
        assertThat(resultado.getContent().getFirst().modelo()).isEqualTo("Corolla");

        // Regra de segurança crítica: o TenantContext DEVE estar limpo após a execução!
        assertThat(TenantContext.getTenantId()).isNull();
    }

    @Test
    @DisplayName("Deve retornar 404 (RecursoNaoEncontradoException) no catálogo por UUID de loja inativa")
    void shouldRejectInactiveStoreInPublicCatalog() {
        UUID lojaInativaId = UUID.randomUUID();
        when(lojaRepository.existsByIdAndAtivoTrue(lojaInativaId)).thenReturn(false);

        assertThatThrownBy(() -> veiculoService.listarCatalogoPublico(lojaInativaId, PageRequest.of(0, 10)))
                .isInstanceOf(RecursoNaoEncontradoException.class)
                .hasMessageContaining("inativa");
    }
}
