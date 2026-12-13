package com.isaccosta.carflow.tenant;

import com.isaccosta.carflow.tenant.dto.AtualizarMembroRequest;
import com.isaccosta.carflow.tenant.dto.CadastrarMembroRequest;
import com.isaccosta.carflow.tenant.dto.MembroEquipeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/equipe")
@Tag(name = "Equipe da Loja", description = "Gestão de vínculos, papéis e ativação de membros da revenda")
@PreAuthorize("hasRole('DONO')")
public class EquipeController {

    private final EquipeService equipeService;

    public EquipeController(EquipeService equipeService) {
        this.equipeService = equipeService;
    }

    @GetMapping
    @Operation(summary = "Listar equipe da loja", description = "Lista todos os membros (ativos e inativos) vinculados à revenda autenticada.")
    public ResponseEntity<List<MembroEquipeResponse>> listar() {
        return ResponseEntity.ok(equipeService.listarEquipe());
    }

    @PostMapping
    @Operation(summary = "Adicionar membro à equipe", description = "Cria novo usuário ou vincula um usuário global existente à loja com o papel informado.")
    public ResponseEntity<MembroEquipeResponse> adicionar(@RequestBody @Valid CadastrarMembroRequest request) {
        MembroEquipeResponse response = equipeService.adicionarMembro(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.membroId())
                .toUri();
        return ResponseEntity.created(location).body(response);
    }

    @PatchMapping("/{membroId}")
    @Operation(summary = "Alterar papel ou status do membro", description = "Promove/altera perfil ou ativa/desativa o vínculo do membro na loja, preservando ao menos um DONO ativo.")
    public ResponseEntity<MembroEquipeResponse> atualizar(
            @PathVariable UUID membroId,
            @RequestBody @Valid AtualizarMembroRequest request) {
        return ResponseEntity.ok(equipeService.atualizarMembro(membroId, request));
    }
}
