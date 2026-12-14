CREATE TABLE convites_equipe (
    id UUID PRIMARY KEY,
    loja_id UUID NOT NULL,
    email_convidado VARCHAR(150) NOT NULL,
    role VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDENTE',
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_convites_equipe_loja FOREIGN KEY (loja_id) REFERENCES lojas(id) ON DELETE CASCADE,
    CONSTRAINT ck_convites_equipe_role CHECK (role IN ('DONO', 'GERENTE', 'VENDEDOR')),
    CONSTRAINT ck_convites_equipe_status CHECK (status IN ('PENDENTE', 'ACEITO', 'CANCELADO'))
);

CREATE INDEX idx_convites_equipe_email_status ON convites_equipe(email_convidado, status);
CREATE INDEX idx_convites_equipe_loja_id ON convites_equipe(loja_id);
