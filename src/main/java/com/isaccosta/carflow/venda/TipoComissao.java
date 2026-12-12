package com.isaccosta.carflow.venda;

import java.math.BigDecimal;
import java.math.RoundingMode;

public enum TipoComissao {

    SOBRE_VALOR_VENDA {
        @Override
        public BigDecimal calcular(BigDecimal valorVenda, BigDecimal margemBruta, BigDecimal percentual) {
            return aplicarPercentual(valorVenda, percentual);
        }
    },

    SOBRE_MARGEM_BRUTA {
        @Override
        public BigDecimal calcular(BigDecimal valorVenda, BigDecimal margemBruta, BigDecimal percentual) {
            if (margemBruta.compareTo(BigDecimal.ZERO) <= 0) {
                return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
            }
            return aplicarPercentual(margemBruta, percentual);
        }
    };

    private static final BigDecimal CEM = new BigDecimal("100");

    public abstract BigDecimal calcular(BigDecimal valorVenda, BigDecimal margemBruta, BigDecimal percentual);

    protected static BigDecimal aplicarPercentual(BigDecimal base, BigDecimal percentual) {
        return base.multiply(percentual)
                .divide(CEM, 2, RoundingMode.HALF_EVEN);
    }
}