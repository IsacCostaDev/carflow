-- =============================================================================
-- V6: Hardening relacional (CHECK constraints, FKs compostas por tenant,
--     remoção de índices redundantes e seed inicial de opcionais)
-- =============================================================================

-- 1. CHECK constraints de integridade financeira e de domínio
ALTER TABLE loja_membros
    ADD CONSTRAINT ck_loja_membros_role
        CHECK (role IN ('DONO', 'GERENTE', 'VENDEDOR'));

ALTER TABLE veiculos
    ADD CONSTRAINT ck_veiculos_ano_fabricacao CHECK (ano_fabricacao > 1900),
    ADD CONSTRAINT ck_veiculos_ano_modelo CHECK (ano_modelo >= ano_fabricacao),
    ADD CONSTRAINT ck_veiculos_km_atual CHECK (km_atual >= 0),
    ADD CONSTRAINT ck_veiculos_preco_compra CHECK (preco_compra > 0),
    ADD CONSTRAINT ck_veiculos_preco_anuncio CHECK (preco_anuncio > 0),
    ADD CONSTRAINT ck_veiculos_combustivel
        CHECK (combustivel IN ('GASOLINA', 'ETANOL', 'FLEX', 'DIESEL', 'ELETRICO', 'HIBRIDO')),
    ADD CONSTRAINT ck_veiculos_cambio
        CHECK (cambio IN ('MANUAL', 'AUTOMATICO')),
    ADD CONSTRAINT ck_veiculos_status
        CHECK (status IN ('EM_PREPARACAO', 'DISPONIVEL', 'RESERVADO', 'VENDIDO'));

ALTER TABLE custos_preparacao
    ADD CONSTRAINT ck_custos_preparacao_valor CHECK (valor > 0),
    ADD CONSTRAINT ck_custos_preparacao_categoria
        CHECK (categoria IN ('MANUTENCAO', 'ESTETICA', 'DOCUMENTACAO', 'OUTROS'));

ALTER TABLE vendas
    ADD CONSTRAINT ck_vendas_valor_venda CHECK (valor_venda > 0),
    ADD CONSTRAINT ck_vendas_percentual_comissao
        CHECK (percentual_comissao_snapshot >= 0 AND percentual_comissao_snapshot <= 100),
    ADD CONSTRAINT ck_vendas_valor_comissao CHECK (valor_comissao_snapshot >= 0),
    ADD CONSTRAINT ck_vendas_forma_pagamento
        CHECK (forma_pagamento IN ('A_VISTA_PIX', 'FINANCIAMENTO', 'CARTAO', 'MISTO'));

-- 2. FKs compostas com loja_id (garantia cross-tenant no próprio motor do PostgreSQL)
ALTER TABLE veiculos
    ADD CONSTRAINT uk_veiculos_loja_id UNIQUE (loja_id, id);

ALTER TABLE clientes
    ADD CONSTRAINT uk_clientes_loja_id UNIQUE (loja_id, id);

ALTER TABLE custos_preparacao
    DROP CONSTRAINT fk_custos_preparacao_veiculo,
    ADD CONSTRAINT fk_custos_preparacao_loja_veiculo
        FOREIGN KEY (loja_id, veiculo_id) REFERENCES veiculos(loja_id, id) ON DELETE CASCADE;

ALTER TABLE vendas
    DROP CONSTRAINT fk_vendas_veiculo,
    DROP CONSTRAINT fk_vendas_cliente,
    ADD CONSTRAINT fk_vendas_loja_veiculo
        FOREIGN KEY (loja_id, veiculo_id) REFERENCES veiculos(loja_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_vendas_loja_cliente
        FOREIGN KEY (loja_id, cliente_id) REFERENCES clientes(loja_id, id) ON DELETE RESTRICT;

-- 3. Remoção de índices redundantes (já cobertos pelo prefixo esquerdo dos índices compostos)
DROP INDEX IF EXISTS idx_veiculos_loja_id;
DROP INDEX IF EXISTS idx_custos_preparacao_loja_id;
DROP INDEX IF EXISTS idx_vendas_loja_id;

-- 4. Seed inicial de opcionais mais comuns em revendas de veículos
INSERT INTO opcionais (id, nome) VALUES
    ('01950000-0000-7000-8000-000000000001', 'Ar-condicionado'),
    ('01950000-0000-7000-8000-000000000002', 'Direção elétrica'),
    ('01950000-0000-7000-8000-000000000003', 'Vidros elétricos'),
    ('01950000-0000-7000-8000-000000000004', 'Travas elétricas'),
    ('01950000-0000-7000-8000-000000000005', 'Airbags'),
    ('01950000-0000-7000-8000-000000000006', 'Freios ABS'),
    ('01950000-0000-7000-8000-000000000007', 'Central multimídia'),
    ('01950000-0000-7000-8000-000000000008', 'Câmera de ré'),
    ('01950000-0000-7000-8000-000000000009', 'Sensor de estacionamento'),
    ('01950000-0000-7000-8000-000000000010', 'Bancos em couro'),
    ('01950000-0000-7000-8000-000000000011', 'Teto solar'),
    ('01950000-0000-7000-8000-000000000012', 'Rodas de liga leve')
ON CONFLICT (nome) DO NOTHING;
