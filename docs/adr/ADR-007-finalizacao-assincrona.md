# ADR-007 — Finalização assíncrona

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O OS já aceita `PUT /os/{id}/finalizar-execucao` por REST. O requisito do Execution, porém,
pede que o serviço **comunique a finalização ao OS** usando broker SQS.

A finalização no OS dispara o consumo de peças no Supplies. Uma falha de estoque não pode
prender o mecânico na tela.

## Decisão

- O comando `POST /execucoes/{osUuid}/finalizar`:
  1. valida o estado local `EM_REPARO`;
  2. grava `ExecucaoFinalizada` no outbox na mesma transação;
  3. muda para `FINALIZACAO_SOLICITADA`;
  4. responde `202`.
- O outbox relay publica em `os-inbound.fifo`.
- O OS consome, finaliza e publica `OSFinalizada`/`OsTransitioned(FINALIZADA)`.
- O Execution confirma `FINALIZADA`.
- Se não houver confirmação em N minutos, o `FinalizacaoTimeoutJob`:
  - consulta o OS;
  - confirma se já estiver `FINALIZADA`;
  - senão marca `FALHA_FINALIZACAO`.
- `POST /execucoes/{osUuid}/reprocessar-finalizacao` recoloca o evento no outbox.

## Consequências

### Positivas

- Atende ao requisito de broker.
- Não bloqueia o mecânico.
- Retry/DLQ protegem contra falhas temporárias.
- Estado de falha explícito e operável.

### Negativas

- Requer ajuste no OS para consumir o evento.
- Consistência eventual entre Execution e OS.
- Necessidade de job de timeout e endpoint de reprocessamento.

## Alternativas consideradas

- REST síncrono: descartado por não atender ao requisito e por acoplar a disponibilidade do OS.
- Publicar em SNS: descartado por haver um único consumidor.
- Finalizar direto no banco do OS: descartado por violar ownership.
