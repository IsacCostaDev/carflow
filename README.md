# CarFlow 🚗💨

[![CarFlow CI](https://github.com/IsacCostaDev/carflow/actions/workflows/ci.yml/badge.svg)](https://github.com/IsacCostaDev/carflow/actions/workflows/ci.yml)

> **Sistema Comercial e de Inteligência de Estoque Multi-tenant para Revendas de Veículos**

O **CarFlow** é uma API REST SaaS multi-tenant desenvolvida em **Java 21 + Spring Boot 3.4** para concessionárias e revendas independentes de veículos seminovos. O sistema resolve duas dores centrais do mercado automotivo:

1. **Vitrine Pública Desacoplada (`/api/v1/catalogo`):** Exposição online do estoque disponível por ID ou `slug` da revenda, com filtros dinâmicos e isolamento estrito de tenant.
2. **Backoffice Comercial & Financeiro:** Controle de estoque, despesas de preparação por veículo, gestão de equipe com RBAC, fechamento atômico de vendas com lock otimista, comissões, **DRE Mensal com Tempo Médio de Giro em Pátio** e **Ranking de Vendedores**.

---

## 🛠️ Stack & Arquitetura

| Camada | Tecnologia | Decisão Arquitetural |
|---|---|---|
| **Linguagem** | Java 21 (LTS) | Records, Compact Constructors, Pattern Matching |
| **Framework** | Spring Boot 3.4.x | Package-by-Feature, Spring Security 6, Spring Data JPA `Specification` |
| **Multi-tenancy** | Hibernate 6 `@TenantId` + Control Plane | Isolamento automático no Data Plane + FKs compostas `(loja_id, id)` no PostgreSQL |
| **IAM & Sessões** | `Usuario` Global + `LojaMembro` + JWT | Workspace Switcher (`/trocar-loja`), Refresh Token Rotation com Reuse Detection (`SHA-256`), Logout real e Rate Limit no login |
| **Autorização** | RBAC (`@EnableMethodSecurity`) | Perfis `DONO`, `GERENTE` e `VENDEDOR` + ocultação automática de `precoCompra` para vendedores |
| **Banco & Migrações** | PostgreSQL 16 + Flyway (`V1`–`V7`) | `ddl-auto: validate`, `CHECK` constraints financeiras e FKs compostas por tenant |
| **Identificadores** | UUID v7 (RFC 9562) | Ordenação temporal B-Tree + anti-enumeração na vitrine |
| **Concorrência** | Optimistic Locking (`@Version`) | Prevenção de venda dupla concorrente respondendo HTTP `409 Conflict` |
| **Precisão Monetária** | `BigDecimal` (`HALF_EVEN`) | Zero erro de ponto flutuante; corte contábil do DRE em `America/Sao_Paulo` |
| **Contratos & Erros** | OpenAPI 3 (Swagger) + RFC 7807 + `VIA_DTO` | `ProblemDetail` padronizado (`400`/`401`/`403`/`404`/`409`/`422`/`429`/`500`) e paginação estável |
| **Observabilidade & CI** | Actuator + Testcontainers + JaCoCo | Probes Liveness/Readiness, testes reais em Postgres 16 e cobertura mínima verificada no GitHub Actions |

---

## 📐 Decisões Arquiteturais (ADRs)

Todas as decisões técnicas relevantes estão documentadas em [`docs/adr/`](docs/adr/):
- **[ADR 0001: Multi-tenant com Hibernate 6 `@TenantId`](docs/adr/0001-multi-tenant-architecture.md)**
- **[ADR 0002: Identificadores Primários com UUID v7](docs/adr/0002-uuidv7-primary-keys.md)**
- **[ADR 0003: Controle de Concorrência com Optimistic Locking](docs/adr/0003-optimistic-locking-version.md)**
- **[ADR 0004: Identidade Global (`Usuario`) vs Vínculo Multi-tenant (`LojaMembro`)](docs/adr/0004-global-identity-and-tenant-membership.md)**
- **[ADR 0005: Rotação de Refresh Token, Detecção de Reuso e Logout Real](docs/adr/0005-refresh-token-rotation-and-reuse-detection.md)**

---

## 🔐 Matriz de Permissões (RBAC)

| Módulo / Endpoint | Público | `VENDEDOR` | `GERENTE` | `DONO` |
|---|:---:|:---:|:---:|:---:|
| `POST /api/v1/auth/{registrar-loja,login,refresh,logout}` | ✅ | ✅ | ✅ | ✅ |
| `GET /api/v1/catalogo/{lojaId}` e `/catalogo/slug/{slug}` | ✅ | ✅ | ✅ | ✅ |
| `POST /api/v1/auth/trocar-loja` | ❌ | ✅ | ✅ | ✅ |
| `GET /api/v1/opcionais` | ❌ | ✅ | ✅ | ✅ |
| `GET/POST/PUT /api/v1/clientes` | ❌ | ✅ | ✅ | ✅ |
| `GET /api/v1/veiculos` e `PATCH /veiculos/{id}/status` | ❌ | ✅ *(sem `precoCompra`)* | ✅ | ✅ |
| `POST/PUT /api/v1/veiculos` | ❌ | ❌ | ✅ | ✅ |
| `GET/POST/DELETE /api/v1/veiculos/{id}/custos` e `/financeiro-resumo` | ❌ | ❌ | ✅ | ✅ |
| `POST/GET /api/v1/vendas`, `/vendas/dre` e `/vendas/ranking-vendedores` | ❌ | ❌ | ✅ | ✅ |
| `GET/POST/PATCH /api/v1/equipe` | ❌ | ❌ | ❌ | ✅ |

---

## 🚀 Como Executar

### 1. Desenvolvimento Local (perfil padrão `dev`)

```bash
# Subir PostgreSQL 16
docker compose up -d

# Iniciar a API (carrega application-dev.yml automaticamente)
./mvnw spring-boot:run
```

* **Swagger UI (OpenAPI 3):** `http://localhost:8080/swagger-ui.html`
* **Health Check (Actuator):** `http://localhost:8080/actuator/health`
* **Testes & Cobertura JaCoCo:** `./mvnw clean verify` (relatório HTML em `target/site/jacoco/index.html`)

### 2. Produção (Docker multi-stage + perfil `prod`)

Copie `.env.example` para `.env`, preencha as variáveis obrigatórias (`SPRING_DATASOURCE_*`, `JWT_SECRET` em Base64 e `CORS_ALLOWED_ORIGINS`) — em `prod`, a aplicação falha no boot se qualquer segredo obrigatório estiver ausente:

```bash
docker build -t carflow-api:latest .
docker run --env-file .env -p 8080:8080 carflow-api:latest
```
