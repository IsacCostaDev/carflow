package com.isaccosta.carflow.security.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegistrarLojaRequest(
        @NotBlank(message = "A razão social é obrigatória") @Size(max = 150, message = "A razão social deve ter no máximo 150 caracteres") String razaoSocial,

        @NotBlank(message = "O nome fantasia é obrigatório") @Size(max = 150, message = "O nome fantasia deve ter no máximo 150 caracteres") String nomeFantasia,

        @NotBlank(message = "O CNPJ é obrigatório") @Pattern(regexp = "^\\d{14}$", message = "O CNPJ deve conter exatamente 14 dígitos numéricos") String cnpj,

        @NotBlank(message = "O telefone é obrigatório") @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres") String telefone,

        @NotBlank(message = "O slug da vitrine é obrigatório") @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$", message = "O slug deve conter apenas letras minúsculas, números e hífens") @Size(max = 100, message = "O slug deve ter no máximo 100 caracteres") String slug,

        @NotBlank(message = "O nome do responsável é obrigatório") @Size(max = 100, message = "O nome deve ter no máximo 100 caracteres") String nomeResponsavel,

        @NotBlank(message = "O e-mail do responsável é obrigatório") @Email(message = "Formato de e-mail inválido") @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres") String emailResponsavel,

        @NotBlank(message = "A senha é obrigatória") @Size(min = 8, max = 100, message = "A senha deve ter no mínimo 8 caracteres") String senhaResponsavel) {

    public RegistrarLojaRequest {
        cnpj = cnpj != null ? cnpj.trim() : null;
        slug = slug != null ? slug.trim().toLowerCase() : null;
        emailResponsavel = emailResponsavel != null ? emailResponsavel.trim().toLowerCase() : null;
    }
}
