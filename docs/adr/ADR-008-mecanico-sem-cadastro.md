# ADR-008 — Mecânico sem cadastro

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O fluxo de execução precisa identificar o mecânico responsável (`mecanicoUuid`).
O OS já recebe `mecanicoUuid`, mas **não existe cadastro de mecânicos** no Registry, no
Supplies, no Billing nem no OS.

Também não há autenticação implementada no ecossistema nesta fase.

## Decisão

- `mecanicoUuid` é um **UUID opaco**.
- O Execution **não valida** a existência do mecânico.
- O UUID pode vir:
  - do corpo do request (`mecanicoUuid`);
  - futuramente, do `subject` do JWT.
- Não há nome, e-mail, matrícula ou especialidade no Execution.
- A ausência de validação é registrada como **dívida consciente**.

## Consequências

### Positivas

- Desbloqueia o fluxo sem criar um serviço de identidade prematuro.
- Mantém o Execution independente do catálogo.
- Facilita testes com UUIDs fixos.

### Negativas

- Dados podem ficar inconsistentes (UUID inexistente).
- Não há relatório por mecânico confiável.
- A validação futura exigirá migração/integração.

## Evolução prevista

1. Criar um serviço de identidade/usuários (fora do Registry).
2. Emitir JWT com `subject` e role `mecanico`.
3. O Execution passa a derivar o mecânico do JWT.
4. Opcionalmente, validar o UUID por consulta ao serviço de identidade.
5. Adicionar `@RolesAllowed` nos endpoints.

## Alternativas consideradas

- Criar mecânicos no Registry: descartado por misturar catálogo com identidade.
- Criar uma tabela local de mecânicos: descartado por duplicar uma futura fonte da verdade.
- Bloquear a funcionalidade até haver identidade: descartado por inviabilizar a entrega.
