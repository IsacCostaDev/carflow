package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.common.util.PageableValidator;
import com.isaccosta.carflow.veiculo.dto.CatalogoPublicoResponse;
import com.isaccosta.carflow.veiculo.dto.VeiculoFiltro;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalogo")
@Tag(name = "Catálogo Público", description = "Vitrine pública de veículos disponíveis por loja (ID ou slug) com filtros")
@SecurityRequirements
public class CatalogoController {

    private static final Set<String> SORT_CAMPOS_PUBLICOS = Set.of(
            "marca", "modelo", "anoFabricacao", "anoModelo", "kmAtual", "precoAnuncio", "createdAt");

    private final VeiculoService veiculoService;

    public CatalogoController(VeiculoService veiculoService) {
        this.veiculoService = veiculoService;
    }

    @GetMapping("/{lojaId}")
    @Operation(summary = "Listar vitrine pública por ID da loja", description = "Retorna veículos DISPONÍVEIS da loja filtráveis por marca, modelo, ano mínimo, preço máximo, combustível e câmbio.")
    public ResponseEntity<Page<CatalogoPublicoResponse>> listarCatalogo(
            @PathVariable UUID lojaId,
            @RequestParam(required = false) String marca,
            @RequestParam(required = false) String modelo,
            @RequestParam(required = false) Integer anoMin,
            @RequestParam(required = false) BigDecimal precoMax,
            @RequestParam(required = false) Combustivel combustivel,
            @RequestParam(required = false) Cambio cambio,
            Pageable pageable) {
        PageableValidator.validateSort(pageable, SORT_CAMPOS_PUBLICOS);
        VeiculoFiltro filtro = new VeiculoFiltro(
                StatusVeiculo.DISPONIVEL, marca, modelo, anoMin, precoMax, combustivel, cambio);
        return ResponseEntity.ok(veiculoService.listarCatalogoPublico(lojaId, filtro, pageable));
    }

    @GetMapping("/slug/{slug}")
    @Operation(summary = "Listar vitrine pública por slug amigável da loja", description = "Resolve a loja ativa pelo slug e retorna seus veículos DISPONÍVEIS com filtros opcionais.")
    public ResponseEntity<Page<CatalogoPublicoResponse>> listarCatalogoPorSlug(
            @PathVariable String slug,
            @RequestParam(required = false) String marca,
            @RequestParam(required = false) String modelo,
            @RequestParam(required = false) Integer anoMin,
            @RequestParam(required = false) BigDecimal precoMax,
            @RequestParam(required = false) Combustivel combustivel,
            @RequestParam(required = false) Cambio cambio,
            Pageable pageable) {
        PageableValidator.validateSort(pageable, SORT_CAMPOS_PUBLICOS);
        VeiculoFiltro filtro = new VeiculoFiltro(
                StatusVeiculo.DISPONIVEL, marca, modelo, anoMin, precoMax, combustivel, cambio);
        return ResponseEntity.ok(veiculoService.listarCatalogoPublicoPorSlug(slug, filtro, pageable));
    }
}
