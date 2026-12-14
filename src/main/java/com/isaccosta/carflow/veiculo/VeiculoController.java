package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.common.util.PageableValidator;
import com.isaccosta.carflow.veiculo.dto.AtualizarStatusVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.AtualizarVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.CadastroVeiculoRequest;
import com.isaccosta.carflow.veiculo.dto.VeiculoFiltro;
import com.isaccosta.carflow.veiculo.dto.VeiculoResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/veiculos")
@Tag(name = "Veículos & Estoque", description = "Cadastro, edição, filtros dinâmicos e ciclo de vida dos veículos da loja")
public class VeiculoController {

    private static final Set<String> SORT_CAMPOS_VENDEDOR = Set.of(
            "marca", "modelo", "anoFabricacao", "anoModelo", "kmAtual", "precoAnuncio", "status", "createdAt", "updatedAt");

    private static final Set<String> SORT_CAMPOS_GESTAO = Set.of(
            "marca", "modelo", "anoFabricacao", "anoModelo", "kmAtual", "precoCompra", "precoAnuncio", "status", "createdAt", "updatedAt");

    private final VeiculoService veiculoService;

    public VeiculoController(VeiculoService veiculoService) {
        this.veiculoService = veiculoService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('DONO', 'GERENTE')")
    public ResponseEntity<VeiculoResponse> cadastrar(@RequestBody @Valid CadastroVeiculoRequest request) {
        VeiculoResponse response = veiculoService.cadastrar(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('DONO', 'GERENTE')")
    @Operation(summary = "Atualizar dados do veículo", description = "Atualiza informações comerciais e opcionais do veículo (bloqueado se já estiver VENDIDO).")
    public ResponseEntity<VeiculoResponse> atualizar(
            @PathVariable UUID id,
            @RequestBody @Valid AtualizarVeiculoRequest request) {
        return ResponseEntity.ok(veiculoService.atualizar(id, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DONO', 'GERENTE', 'VENDEDOR')")
    @Operation(summary = "Listar estoque com filtros dinâmicos", description = "Filtra o estoque da loja autenticada por status, marca, modelo, ano mínimo, preço máximo, combustível e câmbio.")
    public ResponseEntity<Page<VeiculoResponse>> listar(
            @RequestParam(required = false) StatusVeiculo status,
            @RequestParam(required = false) String marca,
            @RequestParam(required = false) String modelo,
            @RequestParam(required = false) Integer anoMin,
            @RequestParam(required = false) BigDecimal precoMax,
            @RequestParam(required = false) Combustivel combustivel,
            @RequestParam(required = false) Cambio cambio,
            Pageable pageable,
            Authentication authentication) {
        boolean gestor = podeVerCusto(authentication);
        PageableValidator.validateSort(pageable, gestor ? SORT_CAMPOS_GESTAO : SORT_CAMPOS_VENDEDOR);

        VeiculoFiltro filtro = new VeiculoFiltro(status, marca, modelo, anoMin, precoMax, combustivel, cambio);
        Page<VeiculoResponse> pagina = veiculoService.listarEstoque(filtro, pageable);
        return ResponseEntity.ok(gestor
                ? pagina
                : pagina.map(VeiculoResponse::ocultarDadosSensiveis));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('DONO', 'GERENTE', 'VENDEDOR')")
    public ResponseEntity<VeiculoResponse> buscarPorId(
            @PathVariable UUID id,
            Authentication authentication) {
        VeiculoResponse response = veiculoService.buscarPorId(id);
        return ResponseEntity.ok(filtrarVisibilidade(response, authentication));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('DONO', 'GERENTE', 'VENDEDOR')")
    public ResponseEntity<VeiculoResponse> atualizarStatus(
            @PathVariable UUID id,
            @RequestBody @Valid AtualizarStatusVeiculoRequest request,
            Authentication authentication) {
        VeiculoResponse response = veiculoService.atualizarStatus(id, request.novoStatus());
        return ResponseEntity.ok(filtrarVisibilidade(response, authentication));
    }

    private VeiculoResponse filtrarVisibilidade(VeiculoResponse response, Authentication authentication) {
        return podeVerCusto(authentication) ? response : response.ocultarDadosSensiveis();
    }

    private boolean podeVerCusto(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DONO") || a.getAuthority().equals("ROLE_GERENTE"));
    }
}
