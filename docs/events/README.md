# Eventos — Mekano Execution Service API

---

## 1. Topologia

```text
┌─────────────┐   SNS FIFO os-events.fifo    ┌──────────────────────┐
│ OS Service  │ ───────────────────────────▶ │ subscription          │
└─────────────┘   (eventType como atributo)  │ filter policy         │
                                             └──────────┬───────────┘
                                                        │ SQS FIFO
                                                        ▼
                                   ┌────────────────────────────────┐
                                   │ execution-os-events.fifo       │
                                   │ DLQ: execution-os-events-dlq   │
                                   └──────────────┬─────────────────┘
                                                  │ polling 5s
                                                  ▼
                                          ┌───────────────┐
                                          │ Execution     │
                                          └───────┬───────┘
                                                  │ outbox relay
                                                  ▼
                                   ┌────────────────────────────────┐
                                   │ SQS FIFO os-inbound.fifo       │
                                   │ DLQ: os-inbound-dlq.fifo       │
                                   └──────────────┬─────────────────┘
                                                  │ polling 5s
                                                  ▼
                                          ┌───────────────┐
                                          │ OS Service    │
                                          └───────────────┘
```

- **Somente FIFO.** Não há tópicos ou filas standard.
- **SNS é usado apenas na entrada**, porque o tópico é do OS. O Execution consome a própria fila.
- **A saída usa SQS direto**, porque o consumidor é o OS e não há necessidade de fan-out.

---

## 2. Envelope das mensagens

### 2.1 SNS → SQS (entrada)

O script local `scripts/localstack-init.sh` assina a fila com
**`RawMessageDelivery=true`**, então o corpo que chega ao consumer é o JSON do evento
(sem envelope), e os atributos SNS (`eventType`) viram atributos da mensagem SQS.
Em produção pode-se usar `false`; por isso o consumer aceita **os dois formatos**:

- envelope SNS (`Message` textual);
- JSON cru (quando `RawMessageDelivery=true` ou em testes).

Com `RawMessageDelivery=false` (padrão), a mensagem SQS tem o envelope SNS:

```json
{
  "Type": "Notification",
  "MessageId": "...",
  "TopicArn": "arn:aws:sns:us-east-1:000000000000:os-events.fifo",
  "Message": "{\"eventId\":\"...\",\"eventType\":\"OrdemDeServicoCriada\",...}",
  "MessageAttributes": {
    "eventType": { "Type": "String", "Value": "OrdemDeServicoCriada" }
  }
}
```

O consumer aceita **os dois formatos**:

- envelope SNS (`Message` textual);
- JSON cru (quando `RawMessageDelivery=true` ou em testes).

### 2.2 SQS direto (saída)

O Execution envia o JSON do evento no corpo, sem envelope SNS.

Atributos:

| Atributo | Valor |
|---|---|
| `eventType` | `ExecucaoFinalizada` |

Propriedades da mensagem:

| Propriedade | Valor |
|---|---|
| `MessageGroupId` | `osUuid` |
| `MessageDeduplicationId` | `eventId` |

---

## 3. Eventos consumidos

| Evento | Campos usados | Efeito |
|---|---|---|
| `OrdemDeServicoCriada` | `eventId`, `osUuid`, `clienteUuid`, `veiculoUuid`, `descricaoProblema`, `occurredAt` | Admite em `AGUARDANDO_DIAGNOSTICO` |
| `OsTransitioned` | `eventId`, `osUuid`, `statusAnterior`, `statusNovo`, `observacao`, `occurredAt` | Reconcilia o estado operacional |
| `OSExecucaoIniciada` | `eventId`, `osUuid`, `mecanicoUuid`, `observacao`, `occurredAt` | Confirma `EM_REPARO` e grava mecânico |
| `OSFinalizada` | `eventId`, `osUuid`, `clienteUuid`, `orcamentoUuid`, `valorTotal`, `occurredAt` | Confirma `FINALIZADA` |
| `OSCancelada` | `eventId`, `osUuid`, `motivo`, `occurredAt` | `CANCELADA` |

### 3.1 Mapeamento de `OsTransitioned`

| `statusNovo` | Efeito local |
|---|---|
| `EM_DIAGNOSTICO` | `AGUARDANDO_DIAGNOSTICO → EM_DIAGNOSTICO` (se ainda não iniciado) |
| `AGUARDANDO_APROVACAO` | `EM_DIAGNOSTICO → AGUARDANDO_APROVACAO` |
| `AGUARDANDO_EXECUCAO` | `AGUARDANDO_APROVACAO → AGUARDANDO_REPARO` |
| `EM_EXECUCAO` | `AGUARDANDO_REPARO → EM_REPARO` |
| `FINALIZADA` | `FINALIZACAO_SOLICITADA → FINALIZADA` |
| `ENTREGUE` | Ignorado (fora do escopo do Execution) |
| `CANCELADA` | `→ CANCELADA` |

Regras:

- Nunca regredir `FINALIZADA`/`CANCELADA`.
- Evento de status já aplicado é idempotente (não gera novo histórico).
- Evento desconhecido é logado e marcado como processado.

---

## 4. Evento publicado — `ExecucaoFinalizada`

### 4.1 Payload

```json
{
  "eventId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "eventType": "ExecucaoFinalizada",
  "version": "1.0",
  "osUuid": "77777777-7777-7777-7777-777777777777",
  "execucaoUuid": "88888888-8888-8888-8888-888888888888",
  "mecanicoUuid": "99999999-9999-9999-9999-999999999999",
  "observacao": "Serviço concluído, freio testado",
  "finalizadaEm": "2026-12-12T17:30:00",
  "occurredAt": "2026-12-12T17:30:00"
}
```

Schema: [`schemas/ExecucaoFinalizada.json`](schemas/ExecucaoFinalizada.json).

### 4.2 Regras

- `eventId` é gerado no momento da solicitação e nunca muda em reprocessamento.
- `version` inicia em `1.0`.
- `finalizadaEm` é o instante local da solicitação; `occurredAt` é o instante do evento.
- `mecanicoUuid` pode ser nulo se a OS não tiver mecânico atribuído.
- `observacao` é opcional.

### 4.3 Consumo pelo OS

O OS deve:

1. Validar `eventId`, `eventType` e `osUuid`.
2. Verificar idempotência em `processed_events`.
3. Chamar o caso de uso de finalização (`EM_EXECUCAO → FINALIZADA`).
4. Consumir as peças no Supplies dentro da transação.
5. Publicar `OSFinalizada` e `OsTransitioned(FINALIZADA)`.
6. Marcar `eventId` como processado e deletar a mensagem.

Em erro, **não** deletar a mensagem: o SQS reentrega e, após 5 tentativas, envia para a DLQ.

---

## 5. Idempotência

### 5.1 Entrada

Tabela `processed_events`:

```sql
INSERT INTO processed_events (evento_id, tipo_evento, processado_em)
VALUES (?, ?, NOW());
```

- `evento_id` é UNIQUE.
- O evento é verificado antes do processamento e marcado após o sucesso, na mesma transação.
- Se o processamento falhar, a transação reverte e o evento é reentregue.

### 5.2 Saída

Tabela `outbox_events`:

- UNIQUE em `event_id`.
- `MessageDeduplicationId = eventId` protege contra duplicidade no SQS FIFO (janela de 5 min).
- `attempts` limita a 10; depois `FAILED` (terminal, exige intervenção).

---

## 6. DLQ e operação

| Fila | DLQ | `maxReceiveCount` |
|---|---|---|
| `execution-os-events.fifo` | `execution-os-events-dlq.fifo` | 5 |
| `os-inbound.fifo` | `os-inbound-dlq.fifo` | 5 |

Procedimento para DLQ:

1. Inspecionar a mensagem (`receive-message`).
2. Identificar a causa nos logs do serviço.
3. Corrigir o dado/estado.
4. Reenviar para a fila original com o mesmo `MessageGroupId` e um novo `MessageDeduplicationId`
   (ou o mesmo `eventId` se a intenção for idempotente).
5. Apagar da DLQ.

---

## 7. Ordem e concorrência

- `MessageGroupId = osUuid` garante que eventos de uma mesma OS sejam processados em ordem.
- Eventos de OS diferentes podem ser processados em paralelo.
- O consumer processa em série por polling (10 mensagens por lote), mas a ordem por grupo é
  preservada pelo SQS FIFO.
- Guards de estado evitam regressão mesmo se um evento chegar fora de ordem.
