package com.isaccosta.carflow.veiculo.dto;

import com.isaccosta.carflow.veiculo.Cambio;
import com.isaccosta.carflow.veiculo.Combustivel;
import com.isaccosta.carflow.veiculo.StatusVeiculo;

import java.math.BigDecimal;

public record VeiculoFiltro(
        StatusVeiculo status,
        String marca,
        String modelo,
        Integer anoMin,
        BigDecimal precoMax,
        Combustivel combustivel,
        Cambio cambio) {

    public static VeiculoFiltro vazio() {
        return new VeiculoFiltro(null, null, null, null, null, null, null);
    }

    public VeiculoFiltro comStatus(StatusVeiculo statusFixo) {
        return new VeiculoFiltro(statusFixo, marca, modelo, anoMin, precoMax, combustivel, cambio);
    }
}
