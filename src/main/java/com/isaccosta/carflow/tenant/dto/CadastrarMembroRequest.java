package com.isaccosta.carflow.tenant.dto;

import com.isaccosta.carflow.tenant.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CadastrarMembroRequest(
        @NotBlank(message = "O nome é obrigatório") @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres") String nome,

        @NotBlank(message = "O e-mail é obrigatório") @Email(message = "Formato de e-mail inválido") @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres") String email,

        @Size(min = 8, max = 100, message = "A senha inicial deve ter no mínimo 8 caracteres") String senhaInicial,

        @NotNull(message = "O perfil de acesso é obrigatório") Role role) {

    public CadastrarMembroRequest {
        email = email != null ? email.trim().toLowerCase() : null;
    }
}
