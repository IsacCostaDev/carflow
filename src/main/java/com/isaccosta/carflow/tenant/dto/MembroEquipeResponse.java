package com.isaccosta.carflow.tenant.dto;

import com.isaccosta.carflow.tenant.ConviteEquipe;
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
        String statusVinculo,
        Instant createdAt) {

    public static MembroEquipeResponse fromEntity(LojaMembro membro) {
        return new MembroEquipeResponse(
                membro.getId(),
                membro.getUsuario().getId(),
                membro.getUsuario().getNome(),
                membro.getUsuario().getEmail(),
                membro.getRole(),
                membro.isAtivo(),
                membro.isAtivo() ? "ATIVO" : "INATIVO",
                membro.getCreatedAt());
    }

    /**
     * Retornado quando o e-mail já pertence a uma conta global existente:
     * evita vazar o nome real ou usuarioId de terceiros antes do aceite explícito do convite.
     */
    public static MembroEquipeResponse fromConvitePendente(ConviteEquipe convite, String nomeInformado) {
        return new MembroEquipeResponse(
                convite.getId(),
                null,
                nomeInformado,
                convite.getEmailConvidado(),
                convite.getRole(),
                false,
                "CONVITE_PENDENTE",
                convite.getCreatedAt());
    }
}
