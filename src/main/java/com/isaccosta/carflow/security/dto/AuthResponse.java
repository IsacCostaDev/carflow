package com.isaccosta.carflow.security.dto;

import com.isaccosta.carflow.tenant.Role;

import java.util.List;
import java.util.UUID;

public record AuthResponse(
                String accessToken,
                String refreshToken,
                String tokenType,
                long expiresIn,
                UUID lojaAtualId,
                String lojaAtualSlug,
                Role roleAtual,
                List<LojaVinculoResponse> lojas) {
}