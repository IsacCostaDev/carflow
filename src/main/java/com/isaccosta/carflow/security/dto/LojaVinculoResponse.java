package com.isaccosta.carflow.security.dto;

import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.Role;

import java.util.UUID;

public record LojaVinculoResponse(
        UUID lojaId,
        String nomeFantasia,
        String slug,
        Role role) {
    public static LojaVinculoResponse from(LojaMembro membro) {
        return new LojaVinculoResponse(
                membro.getLoja().getId(),
                membro.getLoja().getNomeFantasia(),
                membro.getLoja().getSlug(),
                membro.getRole());
    }
}