package com.isaccosta.carflow.veiculo.dto;

import com.isaccosta.carflow.veiculo.Opcional;

import java.util.UUID;

public record OpcionalResponse(
        UUID id,
        String nome) {

    public static OpcionalResponse fromEntity(Opcional opcional) {
        return new OpcionalResponse(opcional.getId(), opcional.getNome());
    }
}
