package com.isaccosta.carflow.venda.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record DreResponse(
        int ano,
        int mes,
        long quantidadeVendas,
        BigDecimal faturamentoBruto,
        BigDecimal totalCustoCompra,
        BigDecimal totalPreparacao,
        BigDecimal custoTotal,
        BigDecimal margemBrutaTotal,
        BigDecimal totalComissoes,
        BigDecimal lucroLiquidoLoja,
        BigDecimal ticketMedio,
        BigDecimal tempoMedioGiroDias) {

    public static DreResponse from(int ano, int mes, DreAggregation agg, BigDecimal tempoMedioGiroDias) {
        BigDecimal ticketMedio = agg.quantidadeVendas() > 0
                ? agg.faturamentoBruto().divide(BigDecimal.valueOf(agg.quantidadeVendas()), 2, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);

        BigDecimal giroFormatado = (tempoMedioGiroDias != null && agg.quantidadeVendas() > 0)
                ? tempoMedioGiroDias.setScale(1, RoundingMode.HALF_EVEN)
                : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_EVEN);

        return new DreResponse(
                ano,
                mes,
                agg.quantidadeVendas(),
                agg.faturamentoBruto(),
                agg.totalCustoCompra(),
                agg.totalPreparacao(),
                agg.custoTotal(),
                agg.margemBrutaTotal(),
                agg.totalComissoes(),
                agg.lucroLiquidoLoja(),
                ticketMedio,
                giroFormatado);
    }
}
