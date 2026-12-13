package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.venda.dto.DreResponse;
import com.isaccosta.carflow.venda.dto.RankingVendedorResponse;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import com.isaccosta.carflow.venda.dto.VendaResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/vendas")
@Tag(name = "Vendas & DRE", description = "Fechamento atômico de vendas, consulta por período e DRE mensal")
@PreAuthorize("hasAnyRole('DONO', 'GERENTE')")
public class VendaController {

    private final VendaService vendaService;

    public VendaController(VendaService vendaService) {
        this.vendaService = vendaService;
    }

    @PostMapping
    @Operation(summary = "Registrar fechamento de venda", description = "Fecha a venda atomicamente com lock otimista (@Version), calcula comissão e grava snapshot contábil imutável.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Venda registrada com sucesso"),
            @ApiResponse(responseCode = "400", description = "Dados de entrada inválidos"),
            @ApiResponse(responseCode = "409", description = "Conflito de concorrência — veículo alterado simultaneamente"),
            @ApiResponse(responseCode = "422", description = "Veículo em status que não permite venda")
    })
    public ResponseEntity<VendaResponse> registrarVenda(
            @RequestBody @Valid RegistrarVendaRequest request,
            Authentication authentication) {
        VendaResponse response = vendaService.registrarVenda(request, authentication.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    @Operation(summary = "Listar vendas por período", description = "Retorna as vendas da loja autenticada no intervalo [inicio, fim] (yyyy-MM-dd).")
    public ResponseEntity<List<VendaResponse>> listarPorPeriodo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return ResponseEntity.ok(vendaService.listarPorPeriodo(inicio, fim));
    }

    @GetMapping("/dre")
    @Operation(summary = "Obter DRE mensal", description = "Calcula faturamento bruto, custos, comissões, lucro líquido, ticket médio e tempo médio de giro em pátio do mês informado.")
    public ResponseEntity<DreResponse> obterDreMensal(
            @RequestParam int ano,
            @RequestParam int mes) {
        return ResponseEntity.ok(vendaService.obterDreMensal(ano, mes));
    }

    @GetMapping("/ranking-vendedores")
    @Operation(summary = "Ranking mensal de vendedores", description = "Agrupa vendas, faturamento, comissões e lucro líquido gerado por vendedor no mês informado.")
    public ResponseEntity<List<RankingVendedorResponse>> obterRankingVendedores(
            @RequestParam int ano,
            @RequestParam int mes) {
        return ResponseEntity.ok(vendaService.obterRankingVendedores(ano, mes));
    }
}