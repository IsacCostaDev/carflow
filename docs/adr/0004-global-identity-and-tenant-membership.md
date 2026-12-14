# ADR 0004: Separação entre Identidade Global (`Usuario`) e Vínculo Multi-tenant (`LojaMembro`)

## Status
Aprovado

## Contexto
Misturar identidade pessoal (`email`, `senha_hash`) com vínculo de loja (`loja_id`, `role`) na tabela `usuarios` causava dois problemas: ambiguidade no login por e-mail quando o mesmo endereço existia em mais de uma revenda, e impossibilidade de um ex-vendedor (mantido para integridade contábil de `vendas`) ou sócio atuar em outra loja com o mesmo e-mail.

## Decisão
Separamos o Control Plane de IAM em duas entidades sem `@TenantId`:
- **`Usuario` (Identidade Global):** armazena dados da pessoa física com `email` globalmente único e normalizado (`LOWER(TRIM(email))`).
- **`LojaMembro` (Membership):** relaciona `Loja` e `Usuario` (`UNIQUE (loja_id, usuario_id)`), armazenando `Role` e status `ativo` por loja.

No login (`POST /api/v1/auth/login`), o sistema autentica o `Usuario`, seleciona o vínculo ativo principal (`loja_membros.ativo = true` e `lojas.ativo = true`) e retorna todos os vínculos ativos para alternância rápida de contexto via `POST /api/v1/auth/trocar-loja` por `lojaId`.

## Consequências
- **Positivas:**
  - Suporte nativo a proprietários multi-loja (*Workspace Switcher*) e recontratação de vendedores entre revendas sem violar FKs históricas de `vendas`.
  - Eliminação total de queries SQL nativas que contornavam o `@TenantId` do Hibernate.
- **Trade-offs:**
  - Exige junção com `loja_membros` na emissão e renovação de tokens JWT.