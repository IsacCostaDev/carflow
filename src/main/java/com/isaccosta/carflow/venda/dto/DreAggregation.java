package com.isaccosta.carflow.venda.dto;

import java.math.BigDecimal;

public record DreAggregation(
        Long quantidadeVendas,
        BigDecimal faturamentoBruto,
        BigDecimal totalCustoCompra,
        BigDecimal totalPreparacao,
        BigDecimal custoTotal,
        BigDecimal margemBrutaTotal,
        BigDecimal totalComissoes,
        BigDecimal lucroLiquidoLoja) {
    public DreAggregation {
        quantidadeVendas = quantidadeVendas != null ? quantidadeVendas : 0L;
        faturamentoBruto = faturamentoBruto != null ? faturamentoBruto : BigDecimal.ZERO;
        totalCustoCompra = totalCustoCompra != null ? totalCustoCompra : BigDecimal.ZERO;
        totalPreparacao = totalPreparacao != null ? totalPreparacao : BigDecimal.ZERO;
        custoTotal = custoTotal != null ? custoTotal : BigDecimal.ZERO;
        margemBrutaTotal = margemBrutaTotal != null ? margemBrutaTotal : BigDecimal.ZERO;
        totalComissoes = totalComissoes != null ? totalComissoes : BigDecimal.ZERO;
        lucroLiquidoLoja = lucroLiquidoLoja != null ? lucroLiquidoLoja : BigDecimal.ZERO;
    }
}