package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.venda.dto.DreResponse;
import com.isaccosta.carflow.venda.dto.RegistrarVendaRequest;
import com.isaccosta.carflow.venda.dto.VendaResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/vendas")
public class VendaController {

    private final VendaService vendaService;

    public VendaController(VendaService vendaService) {
        this.vendaService = vendaService;
    }

    @PostMapping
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
    public ResponseEntity<List<VendaResponse>> listarPorPeriodo(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim) {
        return ResponseEntity.ok(vendaService.listarPorPeriodo(inicio, fim));
    }

    @GetMapping("/dre")
    public ResponseEntity<DreResponse> obterDreMensal(
            @RequestParam int ano,
            @RequestParam int mes) {
        return ResponseEntity.ok(vendaService.obterDreMensal(ano, mes));
    }
}