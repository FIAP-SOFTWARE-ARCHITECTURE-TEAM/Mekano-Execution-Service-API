# ADR-009 — DynamoDB como banco do Execution

**Status:** Aceito (substitui a [ADR-002](ADR-002-postgresql.md))
**Data:** 2026-12-19
**Origem:** ADR-009 do produto (`DECISIONS.md` do repositório de documentação)

## Contexto

O enunciado da fase 4 exige ao menos um banco relacional e ao menos um não relacional. Todos os
microsserviços usavam apenas PostgreSQL. O Execution é o único domínio com acesso por chave
(`osUuid`), fila ordenada por status e idade e histórico append-only, sem joins e com dados
exclusivamente seus. Registry, Supplies, Billing e OS dependem de unicidade, transação e
integridade referencial e permanecem em PostgreSQL.

## Decisão

- O Execution guarda a fila e o histórico de execução em **DynamoDB**, mantendo o **outbox transacional**.
- Tabelas: `execucoes`, `execucao_eventos`, `outbox_events`, `processed_events`.
- Índices secundários: `gsi_fila`, `gsi_status`, `gsi_mecanico`, `gsi_pendentes`.
- Concorrência otimista com `VERSION` em `ConditionExpression`; TTL em `outbox_events` e `processed_events`.
- PostgreSQL, Flyway e H2 deixam de ser usados neste serviço.

## Consequências

- Mudança de código (repositórios DynamoDB, AWS SDK v2) e de infraestrutura (Terraform da tabela, RN-050).
- Testes com DynamoDB Local em processo; LocalStack no Compose.
- O produto passa a atender o requisito de bancos SQL e NoSQL.
- Detalhes do modelo: [`../03-modelo-de-dados.md`](../03-modelo-de-dados.md) e README (seção 7).
