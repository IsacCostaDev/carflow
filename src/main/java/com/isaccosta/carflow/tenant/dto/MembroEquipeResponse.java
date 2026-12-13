package com.isaccosta.carflow.tenant.dto;

import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.Role;

import java.time.Instant;
import java.util.UUID;

public record MembroEquipeResponse(
        UUID membroId,
        UUID usuarioId,
        String nome,
        String email,
        Role role,
        boolean ativo,
        Instant createdAt) {

    public static MembroEquipeResponse fromEntity(LojaMembro membro) {
        return new MembroEquipeResponse(
                membro.getId(),
                membro.getUsuario().getId(),
                membro.getUsuario().getNome(),
                membro.getUsuario().getEmail(),
                membro.getRole(),
                membro.isAtivo(),
                membro.getCreatedAt());
    }
}
