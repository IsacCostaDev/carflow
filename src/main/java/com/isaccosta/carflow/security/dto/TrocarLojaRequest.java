package com.isaccosta.carflow.security.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record TrocarLojaRequest(
        @NotNull(message = "A loja de destino é obrigatória") UUID lojaId) {
}