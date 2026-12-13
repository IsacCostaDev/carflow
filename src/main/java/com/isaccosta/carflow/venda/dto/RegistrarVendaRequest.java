package com.isaccosta.carflow.venda.dto;

import com.isaccosta.carflow.venda.FormaPagamento;
import com.isaccosta.carflow.venda.TipoComissao;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.UUID;

public record RegistrarVendaRequest(
                @NotNull(message = "O ID do veículo é obrigatório") UUID veiculoId,

                @NotNull(message = "O ID do cliente é obrigatório") UUID clienteId,

                @NotNull(message = "O valor da venda é obrigatório") @Positive(message = "O valor da venda deve ser maior que zero") BigDecimal valorVenda,

                @NotNull(message = "A forma de pagamento é obrigatória") FormaPagamento formaPagamento,

                @NotNull(message = "O tipo de comissão é obrigatório") TipoComissao tipoComissao,

                @NotNull(message = "O percentual de comissão é obrigatório") @DecimalMin(value = "0.00", message = "O percentual de comissão não pode ser negativo") @DecimalMax(value = "100.00", message = "O percentual de comissão não pode ultrapassar 100%") BigDecimal percentualComissao,

                UUID vendedorId) {

        public RegistrarVendaRequest(
                        UUID veiculoId,
                        UUID clienteId,
                        BigDecimal valorVenda,
                        FormaPagamento formaPagamento,
                        TipoComissao tipoComissao,
                        BigDecimal percentualComissao) {
                this(veiculoId, clienteId, valorVenda, formaPagamento, tipoComissao, percentualComissao, null);
        }
}