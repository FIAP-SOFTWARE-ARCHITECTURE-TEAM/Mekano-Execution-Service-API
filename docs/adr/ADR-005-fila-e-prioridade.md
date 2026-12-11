# ADR-005 — Fila, prioridade e posição

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O monólito não possui entidade de fila: a "fila" é uma listagem de OS ordenada por
`CASE status` e `createdAt`. Não há prioridade, atribuição de mecânico nem posição.

O Execution precisa de uma fila explícita, ordenável e consultável.

## Decisão

- Uma linha em `execucoes` por OS (`os_uuid` UNIQUE).
- Ordenação: `prioridade ASC`, `entrou_em ASC`, `id ASC`.
- `prioridade` inteiro `0..9`, default `5` (menor = mais urgente).
- A **posição é calculada na leitura** com `ROW_NUMBER()`; não é persistida.
- `tempoEsperaMinutos` calculado a partir de `entrou_em`.
- A fila considerada para posição é o conjunto de itens em
  `AGUARDANDO_DIAGNOSTICO`/`AGUARDANDO_REPARO` da fase consultada.
- `PATCH /fila/{osUuid}/prioridade` altera a prioridade.
- `PATCH /fila/{osUuid}/mecanico` atribui o mecânico (UUID opaco).

## Consequências

### Positivas

- Simples de entender e testar.
- Sem contenção para reordenar.
- FIFO natural dentro da mesma prioridade.
- Prioridade ajustável sem perder a ordem de entrada.

### Negativas

- `ROW_NUMBER()` pode ficar caro com muitos itens (não é o caso acadêmico).
- A posição muda quando outro item entra ou muda de prioridade — comportamento esperado.

## Alternativas consideradas

- Persistir `posicao`: descartado por exigir reordenação concorrente.
- Fila por mecânico: descartado por complexidade desnecessária nesta fase.
- Prioridade automática por SLA: descartado; pode evoluir depois.
