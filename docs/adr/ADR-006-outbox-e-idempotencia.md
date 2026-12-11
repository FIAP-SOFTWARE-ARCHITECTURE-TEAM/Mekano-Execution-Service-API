# ADR-006 — Outbox, idempotência e histórico

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O Execution precisa:

- consumir eventos do OS sem processar duplicatas;
- publicar `ExecucaoFinalizada` sem perder eventos;
- manter histórico auditável das transições;
- preservar a descrição e os itens do diagnóstico, que o OS não persiste.

## Decisão

### Entrada

- Tabela `processed_events` com `evento_id` UNIQUE.
- Verificação antes do processamento e marcação após o sucesso, na mesma transação.
- Em erro, a transação reverte e a mensagem é reentregue.

### Saída

- Tabela `outbox_events` gravada na mesma transação da mudança de estado.
- `OutboxRelayJob` publica em `os-inbound.fifo` a cada 5s, lote de 20, máximo de 10 tentativas.
- `MessageGroupId = osUuid`, `MessageDeduplicationId = eventId`.
- `FAILED` é terminal e exige reprocessamento manual.

### Histórico

- Tabela `execucao_eventos` append-only.
- Cada transição grava uma linha com status/fase anterior e novo, origem, observação e payload.
- A descrição e os itens do diagnóstico ficam no `payload` do evento
  `DIAGNOSTICO_FINALIZADO`.

## Consequências

### Positivas

- Entrega pelo menos uma vez com idempotência.
- Rastreabilidade completa.
- Sem perda de informação do diagnóstico.

### Negativas

- Duas tabelas extras.
- Necessidade de job de relay.
- Crescimento do histórico (retenção futura).

## Alternativas consideradas

- Publicar direto no SQS dentro da transação: descartado por não ser atômico com o banco.
- Kafka/event sourcing: descartado por complexidade.
- Guardar a descrição só em memória: descartado por perda de histórico.
