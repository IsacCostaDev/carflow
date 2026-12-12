CREATE TABLE clientes (
    id UUID PRIMARY KEY,
    loja_id UUID NOT NULL,
    nome VARCHAR(150) NOT NULL,
    cpf_cnpj VARCHAR(14) NOT NULL,
    telefone VARCHAR(20) NOT NULL,
    email VARCHAR(150),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_clientes_loja FOREIGN KEY (loja_id) REFERENCES lojas(id) ON DELETE RESTRICT,
    CONSTRAINT uk_clientes_loja_cpf_cnpj UNIQUE (loja_id, cpf_cnpj)
);

CREATE INDEX idx_clientes_loja_id ON clientes(loja_id);

CREATE TABLE vendas (
    id UUID PRIMARY KEY,
    loja_id UUID NOT NULL,
    veiculo_id UUID NOT NULL,
    vendedor_id UUID NOT NULL,
    cliente_id UUID NOT NULL,
    data_venda TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    valor_venda NUMERIC(12,2) NOT NULL,
    forma_pagamento VARCHAR(30) NOT NULL,
    custo_compra_snapshot NUMERIC(12,2) NOT NULL,
    total_preparacao_snapshot NUMERIC(12,2) NOT NULL,
    custo_total_snapshot NUMERIC(12,2) NOT NULL,
    margem_bruta_snapshot NUMERIC(12,2) NOT NULL,
    percentual_comissao_snapshot NUMERIC(5,2) NOT NULL,
    valor_comissao_snapshot NUMERIC(12,2) NOT NULL,
    lucro_liquido_loja_snapshot NUMERIC(12,2) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_vendas_loja FOREIGN KEY (loja_id) REFERENCES lojas(id) ON DELETE RESTRICT,
    CONSTRAINT fk_vendas_veiculo FOREIGN KEY (veiculo_id) REFERENCES veiculos(id) ON DELETE RESTRICT,
    CONSTRAINT fk_vendas_vendedor FOREIGN KEY (vendedor_id) REFERENCES usuarios(id) ON DELETE RESTRICT,
    CONSTRAINT fk_vendas_cliente FOREIGN KEY (cliente_id) REFERENCES clientes(id) ON DELETE RESTRICT,
    CONSTRAINT uk_vendas_veiculo UNIQUE (veiculo_id)
);

CREATE INDEX idx_vendas_loja_id ON vendas(loja_id);
CREATE INDEX idx_vendas_loja_data ON vendas(loja_id, data_venda);
CREATE INDEX idx_vendas_loja_vendedor ON vendas(loja_id, vendedor_id);