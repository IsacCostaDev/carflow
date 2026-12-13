package com.isaccosta.carflow.venda.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record RankingVendedorResponse(
        UUID vendedorId,
        String vendedorNome,
        Long quantidadeVendas,
        BigDecimal faturamentoTotal,
        BigDecimal totalComissoes,
        BigDecimal lucroLiquidoGerado) {
}
