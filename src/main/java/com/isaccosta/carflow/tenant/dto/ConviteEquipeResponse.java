package com.isaccosta.carflow.tenant.dto;

import com.isaccosta.carflow.tenant.ConviteEquipe;
import com.isaccosta.carflow.tenant.Role;

import java.time.Instant;
import java.util.UUID;

public record ConviteEquipeResponse(
        UUID conviteId,
        UUID lojaId,
        String lojaNomeFantasia,
        Role role,
        Instant expiresAt) {

    public static ConviteEquipeResponse fromEntity(ConviteEquipe convite) {
        return new ConviteEquipeResponse(
                convite.getId(),
                convite.getLoja().getId(),
                convite.getLoja().getNomeFantasia(),
                convite.getRole(),
                convite.getExpiresAt());
    }
}
