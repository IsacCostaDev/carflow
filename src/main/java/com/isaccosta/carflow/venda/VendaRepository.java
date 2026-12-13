package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.venda.dto.DreAggregation;
import com.isaccosta.carflow.venda.dto.RankingVendedorResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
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

    @Query("""
            SELECT new com.isaccosta.carflow.venda.dto.RankingVendedorResponse(
                v.vendedor.id,
                v.vendedor.nome,
                COUNT(v),
                SUM(v.valorVenda),
                SUM(v.valorComissaoSnapshot),
                SUM(v.lucroLiquidoLojaSnapshot)
            )
            FROM Venda v
            WHERE v.dataVenda >= :inicio AND v.dataVenda < :fim
            GROUP BY v.vendedor.id, v.vendedor.nome
            ORDER BY SUM(v.valorVenda) DESC
            """)
    List<RankingVendedorResponse> calcularRankingVendedores(
            @Param("inicio") Instant inicio,
            @Param("fim") Instant fim);

    @Query(value = """
            SELECT COALESCE(
                AVG(EXTRACT(EPOCH FROM (v.data_venda - ve.created_at)) / 86400.0),
                0
            )
            FROM vendas v
            INNER JOIN veiculos ve ON ve.id = v.veiculo_id AND ve.loja_id = v.loja_id
            WHERE v.loja_id = :lojaId
              AND v.data_venda >= :inicio
              AND v.data_venda < :fim
            """, nativeQuery = true)
    BigDecimal calcularTempoMedioGiroDias(
            @Param("lojaId") UUID lojaId,
            @Param("inicio") Instant inicio,
            @Param("fim") Instant fim);
}
