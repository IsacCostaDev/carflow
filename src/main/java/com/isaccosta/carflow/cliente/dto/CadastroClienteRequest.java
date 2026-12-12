package com.isaccosta.carflow.cliente.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CadastroClienteRequest(
        @NotBlank(message = "O nome é obrigatório") @Size(max = 150, message = "O nome deve ter no máximo 150 caracteres") String nome,

        @NotBlank(message = "O CPF/CNPJ é obrigatório") @Pattern(regexp = "^(\\d{11}|\\d{14})$", message = "O CPF/CNPJ deve conter apenas dígitos (11 para CPF ou 14 para CNPJ)") String cpfCnpj,

        @NotBlank(message = "O telefone é obrigatório") @Size(max = 20, message = "O telefone deve ter no máximo 20 caracteres") String telefone,

        @Email(message = "O e-mail informado é inválido") @Size(max = 150, message = "O e-mail deve ter no máximo 150 caracteres") String email) {
}