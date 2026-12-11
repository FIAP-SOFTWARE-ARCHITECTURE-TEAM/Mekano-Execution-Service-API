# Integração — Billing Service

**Base:** `http://localhost:8083/api/v4` · **Banco:** `mekano_billing` · **Porta do banco:** `5435` (conflito)

O Billing é o **dono do orçamento e do pagamento**. O Execution **não chama** o Billing
diretamente: ele apenas observa o OS chegar a `AGUARDANDO_EXECUCAO` após a aprovação.

---

## 1. Situação atual do Billing

| Capacidade | Status |
|---|---|
| Criar orçamento (`POST /orcamentos`) | Implementado |
| Aprovar/reprovar (`POST /orcamentos/{uuid}/aprovar|reprovar`) | Implementado |
| Pagamento manual | Implementado |
| Mercado Pago (pedido/QR/webhook) | Implementado |
| Outbox de eventos | Tabela existe, **sem dispatcher** |
| Publicação SNS/SQS | **Não existe** |
| Consumer de eventos | **Não existe** |
| `OrcamentoAprovado`/`Reprovado`/`Expirado` como evento | **Não existe** |
| `PagamentoConfirmado` publicado | **Não existe** (só outbox) |
| Expiração de orçamento | Domínio existe, **sem job/endpoint** |
| `GET /orcamentos?ordemServicoUuid=` | **Não existe** |

---

## 2. Por que o Execution depende do Billing

O fluxo do Execution é:

```text
Diagnóstico concluído
  → OS em AGUARDANDO_APROVACAO
  → Billing cria orçamento e coleta aprovação
  → Billing publica OrcamentoAprovado
  → OS consome e vai para AGUARDANDO_EXECUCAO
  → Execution reenfileira para reparo
```

Sem o evento `OrcamentoAprovado`, a execução fica indefinidamente em `AGUARDANDO_APROVACAO`.

---

## 3. O que o Execution **não** faz

- Não cria orçamento.
- Não consulta orçamento.
- Não aprova/reprova.
- Não processa pagamento.
- Não chama Mercado Pago.
- Não reserva/consome estoque.

---

## 4. Consultas possíveis (se necessário)

Embora o Execution não dependa delas, o Billing expõe:

| Endpoint | Uso |
|---|---|
| `GET /api/v4/orcamentos/{orcamentoUuid}` | Detalhe do orçamento |
| `GET /api/v4/mercado-pago/pedidos?ordemServicoUuid=...` | Pedidos de uma OS |
| `GET /api/v4/pagamentos/{pagamentoUuid}` | Pagamento manual |

Não há listagem de orçamentos por OS. O repositório tem `findByOrdemServicoUuid`, mas falta o
endpoint.

---

## 5. Simulação enquanto o ajuste não existe

O Execution oferece:

```http
POST /api/v1/execucoes/{osUuid}/simular-aprovacao
```

- Habilita a transição local `AGUARDANDO_APROVACAO → AGUARDANDO_REPARO`.
- Controlada por `EXECUTION_PERMITIR_SIMULACAO` (default `true` em dev/test).
- **Não** altera o OS nem o Billing.
- Serve apenas para testes e demonstração.

Alternativa: enviar manualmente um `OrcamentoAprovado` para `os-inbound.fifo` (o OS já o consome).

---

## 6. Ajustes necessários no Billing

Detalhamento completo em
`Mekano-Billing-Service-API/docs/ajustes-necessarios-integracao-Execution-Service.md` e em
[`../08-conflitos-e-ajustes.md`](../08-conflitos-e-ajustes.md).

Resumo:

1. Consumir `DiagnosticoFinalizado` do tópico `os-events.fifo`.
2. Publicar `OrcamentoAprovado`/`OrcamentoReprovado`/`OrcamentoExpirado` em `os-inbound.fifo`.
3. Publicar `PagamentoConfirmado` (com `eventType` compatível com o OS).
4. Implementar job de expiração.
5. Expor listagem de orçamentos por OS (opcional).
6. Mover o banco de `5435` para `5437` (conflito com o OS).

---

## 7. Contrato desejado — `OrcamentoAprovado`

Compatível com `OsInboundEvent`:

```json
{
  "eventId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
  "eventType": "OrcamentoAprovado",
  "osUuid": "77777777-7777-7777-7777-777777777777",
  "orcamentoUuid": "cccccccc-cccc-cccc-cccc-cccccccccccc"
}
```

- Publicado em `os-inbound.fifo`.
- `MessageGroupId = osUuid`.
- `MessageDeduplicationId = eventId`.

---

## 8. Riscos

| Risco | Mitigação |
|---|---|
| Billing não publica aprovação | Simulação local; ajuste documentado |
| Reserva de estoque duplicada | A reserva permanece no OS; Billing só publica evento |
| Conflito de porta `5435` | Mover Billing para `5437` |
| Outbox sem dispatcher | Implementar relay no Billing |
| Evento de pagamento com nome divergente | Padronizar `eventType = PagamentoConfirmado` |
