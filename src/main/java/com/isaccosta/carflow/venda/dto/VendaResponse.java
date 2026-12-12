package com.isaccosta.carflow.venda.dto;

import com.isaccosta.carflow.venda.FormaPagamento;
import com.isaccosta.carflow.venda.Venda;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record VendaResponse(
        UUID id,
        UUID veiculoId,
        String veiculoModelo,
        String veiculoPlaca,
        UUID vendedorId,
        String vendedorNome,
        UUID clienteId,
        String clienteNome,
        Instant dataVenda,
        BigDecimal valorVenda,
        FormaPagamento formaPagamento,
        BigDecimal custoCompraSnapshot,
        BigDecimal totalPreparacaoSnapshot,
        BigDecimal custoTotalSnapshot,
        BigDecimal margemBrutaSnapshot,
        BigDecimal percentualComissaoSnapshot,
        BigDecimal valorComissaoSnapshot,
        BigDecimal lucroLiquidoLojaSnapshot) {
    public static VendaResponse fromEntity(Venda venda) {
        return new VendaResponse(
                venda.getId(),
                venda.getVeiculo().getId(),
                venda.getVeiculo().getModelo(),
                venda.getVeiculo().getPlaca(),
                venda.getVendedor().getId(),
                venda.getVendedor().getNome(),
                venda.getCliente().getId(),
                venda.getCliente().getNome(),
                venda.getDataVenda(),
                venda.getValorVenda(),
                venda.getFormaPagamento(),
                venda.getCustoCompraSnapshot(),
                venda.getTotalPreparacaoSnapshot(),
                venda.getCustoTotalSnapshot(),
                venda.getMargemBrutaSnapshot(),
                venda.getPercentualComissaoSnapshot(),
                venda.getValorComissaoSnapshot(),
                venda.getLucroLiquidoLojaSnapshot());
    }
}