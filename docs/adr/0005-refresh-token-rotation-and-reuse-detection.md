# ADR 0005: Rotação de Refresh Token, Detecção de Reuso e Logout Real

## Status
Aprovado

## Contexto
Refresh tokens puramente stateless (JWT de 7 dias sem registro no servidor) não podem ser revogados após logout, demissão imediata ou comprometimento do dispositivo, além de não detectarem se um token já renovado foi roubado e reutilizado.

## Decisão
Implementamos **Refresh Token Rotation com Detecção de Reuso** (padrão OAuth 2.0):
- Cada refresh token emitido carrega um `jti` único (UUID v7), pertence a uma família de sessão (`family_id`) e tem apenas o seu **hash SHA-256** persistido na tabela `refresh_tokens` (`V7`), nunca o token em texto puro.
- Ao chamar `POST /api/v1/auth/refresh`, o token consumido é marcado como `revoked = true` e um novo par de tokens é emitido na mesma `family_id`.
- Se um token já revogado for apresentado novamente (**reuso detectado**), toda a `family_id` é imediatamente revogada (em transação com `noRollbackFor = BadCredentialsException.class`) e a requisição falha com `401 Unauthorized`.
- `POST /api/v1/auth/logout` revoga a família inteira associada ao refresh token e retorna `204 No Content`.

## Consequências
- **Positivas:**
  - Logout imediato e mitigação real contra roubo de refresh tokens.
  - Access tokens continuam 100% stateless (zero consulta ao banco durante requisições comuns de API).
- **Trade-offs:**
  - Exige persistência na tabela `refresh_tokens` nas operações de login, troca de loja, refresh e logout.
