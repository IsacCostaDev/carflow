CREATE TABLE loja_membros (
    id UUID PRIMARY KEY,
    loja_id UUID NOT NULL,
    usuario_id UUID NOT NULL,
    role VARCHAR(30) NOT NULL,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_loja_membros_loja FOREIGN KEY (loja_id) REFERENCES lojas(id) ON DELETE RESTRICT,
    CONSTRAINT fk_loja_membros_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE RESTRICT,
    CONSTRAINT uk_loja_membros_loja_usuario UNIQUE (loja_id, usuario_id)
);

CREATE INDEX idx_loja_membros_loja_id ON loja_membros(loja_id);
CREATE INDEX idx_loja_membros_usuario_id ON loja_membros(usuario_id);

UPDATE usuarios
SET email = LOWER(TRIM(email));

INSERT INTO loja_membros (id, loja_id, usuario_id, role, ativo, created_at, updated_at)
SELECT id, loja_id, id, role, ativo, created_at, updated_at
FROM usuarios;

DROP INDEX IF EXISTS idx_usuarios_loja_id;

ALTER TABLE usuarios
    DROP CONSTRAINT uk_usuarios_loja_email,
    DROP CONSTRAINT fk_usuarios_loja,
    DROP COLUMN loja_id,
    DROP COLUMN role,
    ADD CONSTRAINT uk_usuarios_email UNIQUE (email);