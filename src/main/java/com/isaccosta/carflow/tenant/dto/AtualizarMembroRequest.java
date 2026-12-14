package com.isaccosta.carflow.tenant.dto;

import com.isaccosta.carflow.tenant.Role;

public record AtualizarMembroRequest(
        Role role,
        Boolean ativo) {
}
