# Integração — OS Service

**Base:** `http://localhost:8080/api/v1` · **Banco:** `mekano_os` · **Eventos:** SNS FIFO `os-events.fifo`

O OS é o **dono do `StatusOS`** e da abertura da OS. O Execution solicita transições e reage
aos eventos do OS.

---

## 1. Endpoints usados pelo Execution

### 1.1 `PUT /os/{id}/iniciar-diagnostico`

- **Auth atual:** JWT com role `mecanico` ou `admin` (desabilitado em `%dev`).
- **Body:** vazio.
- **Efeito no OS:** `RECEBIDA → EM_DIAGNOSTICO`.
- **Uso:** `POST /execucoes/{osUuid}/iniciar-diagnostico`.

### 1.2 `PUT /os/{id}/finalizar-diagnostico`

- **Body:**

```json
{
  "descricao": "Pastilhas gastas; disco com desgaste leve",
  "itens": [
    { "referenciaUuid": "55555555-5555-5555-5555-555555555555", "tipo": "PECA", "quantidade": 4 },
    { "referenciaUuid": "33333333-3333-3333-3333-333333333333", "tipo": "SERVICO", "quantidade": 1 }
  ]
}
```

- **Efeito no OS:** `EM_DIAGNOSTICO → AGUARDANDO_APROVACAO`; publica `DiagnosticoFinalizado`.

### 1.3 `PUT /os/{id}/iniciar-execucao`

- **Body:**

```json
{
  "mecanicoUuid": "99999999-9999-9999-9999-999999999999",
  "observacao": "Início do reparo"
}
```

- **Efeito no OS:** `AGUARDANDO_EXECUCAO → EM_EXECUCAO`; publica `OSExecucaoIniciada` e `OsTransitioned`.

### 1.4 `GET /os/{id}` e `GET /os/{id}/status`

- `GET /os/{id}` exige role; retorna o detalhe.
- `GET /os/{id}/status` é `@PermitAll` e retorna `id`, `status`, `statusEntrega`, `createdAt`.
- **Uso:** reconciliação quando o OS retorna `422` ou quando o Execution precisa confirmar o estado.

### 1.5 `GET /os/filtro?status=...`

- Lista paginada por status, com prioridade fixa do OS.
- **Limitação:** retorna array (sem `totalElements`) e não informa o total real.
- **Uso:** reconciliação opcional, com janela limitada.

---

## 2. Eventos consumidos

| Evento | Origem | Uso |
|---|---|---|
| `OrdemDeServicoCriada` | OS | Admitir na fila em `AGUARDANDO_DIAGNOSTICO` |
| `OsTransitioned` | OS | Reconciliação contínua do estado |
| `OSExecucaoIniciada` | OS | Confirmar `EM_REPARO` e gravar mecânico |
| `OSFinalizada` | OS | Confirmar `FINALIZADA` |
| `OSCancelada` | OS | Cancelar execução |

O OS publica no SNS FIFO com `MessageGroupId = osUuid`, `MessageDeduplicationId = eventId` e
atributo `eventType`.

---

## 3. Evento publicado pelo Execution

| Evento | Fila | Consumo no OS |
|---|---|---|
| `ExecucaoFinalizada` | `os-inbound.fifo` | **Ainda não implementado** — ver ajuste |

O OS hoje só trata `OrcamentoAprovado`, `OrcamentoReprovado`, `OrcamentoExpirado` e
`PagamentoConfirmado`. `ExecucaoFinalizada` cai no `default` e é marcado como processado.

**Ajuste necessário:** ver
[`../08-conflitos-e-ajustes.md`](../08-conflitos-e-ajustes.md) e
`Mekano-OS-Service-API/docs/ajustes-necessarios-integracao-Execution-Service.md`.

---

## 4. Tratamento de erros

| HTTP do OS | Interpretação | Ação do Execution |
|---|---|---|
| `200` | Transição aplicada | Atualiza estado local |
| `400` | Payload inválido | Retorna `400` |
| `404` | OS não encontrada | Retorna `404` |
| `422` | Transição inválida | Consulta `GET /os/{id}/status`; se o alvo já foi atingido → idempotente; senão → `422` |
| `503`/timeout | OS indisponível | Retry; se persistir → `503`, sem mudar estado local |

### 4.1 Idempotência em `422`

```text
POST /execucoes/{osUuid}/iniciar-reparo
  → PUT /os/{id}/iniciar-execucao → 422
  → GET /os/{id}/status
      status = EM_EXECUCAO  → sucesso idempotente
      outro status          → 422 para o cliente
```

---

## 5. Autenticação

- O OS valida JWT EdDSA (issuer `mekano-api`) e exige role `mecanico`/`admin` nos comandos.
- **Não há emissor de token de serviço no ecossistema.**
- Em `%dev`, a segurança do OS está desabilitada.
- Em `%prod`, o Execution precisará de um token de serviço com role adequada.
- **Decisão desta fase:** não implementar autenticação; documentar o TODO.

---

## 6. Limitações conhecidas

| Limitação | Impacto |
|---|---|
| Sem endpoint interno | Execution usa endpoints públicos e depende de role |
| Sem atributo `statusNovo` no SNS | Consumer filtra `OsTransitioned` no corpo |
| Sem consumo de `ExecucaoFinalizada` | Finalização não aplicada até o ajuste |
| `@Transactional` autoinvocado no consumer | Transacionalidade do consumo comprometida |
| Sem status `PAUSADA` | Pausa é só local |
| Cancelamento proibido em `EM_EXECUCAO` | Execution só reage a `OSCancelada` |
| `GET /os/filtro` sem `totalElements` | Reconciliação limitada |
| Sem persistência da descrição do diagnóstico | Execution guarda no histórico local |
