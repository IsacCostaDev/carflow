package com.isaccosta.carflow.veiculo;

import com.isaccosta.carflow.veiculo.dto.OpcionalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/opcionais")
@Tag(name = "Opcionais", description = "Catálogo de opcionais disponíveis para associação a veículos")
@PreAuthorize("hasAnyRole('DONO', 'GERENTE', 'VENDEDOR')")
public class OpcionalController {

    private final OpcionalRepository opcionalRepository;

    public OpcionalController(OpcionalRepository opcionalRepository) {
        this.opcionalRepository = opcionalRepository;
    }

    @GetMapping
    @Operation(summary = "Listar opcionais disponíveis", description = "Retorna todos os opcionais ordenados alfabeticamente.")
    public ResponseEntity<List<OpcionalResponse>> listar() {
        List<OpcionalResponse> lista = opcionalRepository.findAll(Sort.by(Sort.Direction.ASC, "nome"))
                .stream()
                .map(OpcionalResponse::fromEntity)
                .toList();
        return ResponseEntity.ok(lista);
    }
}
