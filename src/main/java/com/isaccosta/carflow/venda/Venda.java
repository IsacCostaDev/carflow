package com.isaccosta.carflow.venda;

import com.isaccosta.carflow.cliente.Cliente;
import com.isaccosta.carflow.common.util.IdGenerator;
import com.isaccosta.carflow.tenant.TenantContext;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.veiculo.Veiculo;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "vendas")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class Venda {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @TenantId
    @Column(name = "loja_id", nullable = false, updatable = false)
    private UUID lojaId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "veiculo_id", nullable = false, updatable = false, unique = true)
    private Veiculo veiculo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendedor_id", nullable = false, updatable = false)
    private Usuario vendedor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false, updatable = false)
    private Cliente cliente;

    @Column(name = "data_venda", nullable = false, updatable = false)
    private Instant dataVenda;

    @Column(name = "valor_venda", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal valorVenda;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, updatable = false, length = 30)
    private FormaPagamento formaPagamento;

    @Column(name = "custo_compra_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal custoCompraSnapshot;

    @Column(name = "total_preparacao_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal totalPreparacaoSnapshot;

    @Column(name = "custo_total_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal custoTotalSnapshot;

    @Column(name = "margem_bruta_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal margemBrutaSnapshot;

    @Column(name = "percentual_comissao_snapshot", nullable = false, updatable = false, precision = 5, scale = 2)
    private BigDecimal percentualComissaoSnapshot;

    @Column(name = "valor_comissao_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal valorComissaoSnapshot;

    @Column(name = "lucro_liquido_loja_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal lucroLiquidoLojaSnapshot;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.id == null) {
            this.id = IdGenerator.v7();
        }
        if (this.lojaId == null) {
            this.lojaId = TenantContext.getTenantId();
        }
        Instant now = Instant.now();
        if (this.dataVenda == null) {
            this.dataVenda = now;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (!(o instanceof Venda other))
            return false;
        return getId() != null && Objects.equals(getId(), other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}