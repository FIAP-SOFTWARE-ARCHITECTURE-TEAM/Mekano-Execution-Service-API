# ADR-004 — SQS/SNS FIFO + LocalStack

**Status:** Aceito
**Data:** 2026-12-11

## Contexto

O requisito exige um broker de mensagens em AWS e LocalStack localmente. O projeto é
acadêmico e não pode gerar custo real.

O OS já publica no SNS FIFO `os-events.fifo` e consome `os-inbound.fifo`.

## Decisão

- **Somente FIFO.**
- **Entrada:** assinar o SNS FIFO `os-events.fifo` (do OS) com uma fila SQS FIFO própria
  (`execution-os-events.fifo`) e DLQ.
- **Saída:** publicar direto no SQS FIFO `os-inbound.fifo` (do OS), com
  `MessageGroupId = osUuid` e `MessageDeduplicationId = eventId`.
- **LocalStack** (`localstack/localstack:3`, porta `4566`) no Compose.
- Script de init **idempotente** em `scripts/localstack-init.sh`.
- Em produção, a assinatura SNS→SQS e as filas são provisionadas por infraestrutura.

## Consequências

### Positivas

- Ordem por OS preservada.
- Baixo custo local.
- Mesmo modelo do OS.
- Sem fan-out desnecessário na saída.

### Negativas

- FIFO tem menor throughput que standard (suficiente para o projeto).
- SNS FIFO tem limitações de filter policy.
- Necessidade de DLQ e monitoramento.

## Alternativas consideradas

- Kafka/RabbitMQ: descartado por divergir do padrão AWS/LocalStack do ecossistema.
- SQS standard: descartado por não garantir ordem.
- SNS também na saída: desnecessário, pois há um único consumidor (OS).
