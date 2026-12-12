package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.venda.dto.DreAggregation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface VendaRepository extends JpaRepository<Venda, UUID> {

    @Query("""
            SELECT v FROM Venda v
            JOIN FETCH v.veiculo
            JOIN FETCH v.vendedor
            JOIN FETCH v.cliente
            WHERE v.dataVenda >= :inicio AND v.dataVenda < :fim
            ORDER BY v.dataVenda DESC
            """)
    List<Venda> findAllByPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query("""
            SELECT new com.isaccosta.carflow.venda.dto.DreAggregation(
                COUNT(v),
                SUM(v.valorVenda),
                SUM(v.custoCompraSnapshot),
                SUM(v.totalPreparacaoSnapshot),
                SUM(v.custoTotalSnapshot),
                SUM(v.margemBrutaSnapshot),
                SUM(v.valorComissaoSnapshot),
                SUM(v.lucroLiquidoLojaSnapshot)
            )
            FROM Venda v
            WHERE v.dataVenda >= :inicio AND v.dataVenda < :fim
            """)
    DreAggregation calcularDrePorPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);
}