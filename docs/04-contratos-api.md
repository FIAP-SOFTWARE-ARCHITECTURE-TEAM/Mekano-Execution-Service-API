# Contratos de API — Mekano Execution Service API

**Base local:** `http://localhost:8084/api/v1`
**Formato:** `application/json`
**Erros:** `application/problem+json` (RFC 7807)

> **Status:** contrato implementado até o Sprint 3 (reparo e finalização assíncrona).

---

## 1. Convenções

| Tema | Regra |
|---|---|
| Identificador da OS | `osUuid` no path (não o `id` interno do OS) |
| Paginação | `page` (0-based), `size` (default 20, máx. 100), `sort` |
| Datas | ISO-8601 sem timezone (`2026-12-12T15:00:00`) |
| Erros | `type`, `title`, `status`, `detail`, `instance` |
| Idempotência de leitura | `GET` sempre idempotente |
| Idempotência de comando | `POST /fila` idempotente por `osUuid`; comandos de transição são idempotentes quando o estado alvo já foi atingido |
| Autenticação | **Fora de escopo nesta fase**; endpoints públicos com `@RolesAllowed` comentado |
| Prefixo | `/api/v1` |

### 1.1 Formato de erro

```json
{
  "type": "https://mekano.local/errors/transicao-invalida",
  "title": "Transição inválida",
  "status": 422,
  "detail": "Execução em AGUARDANDO_REPARO não pode ser finalizada",
  "instance": "/api/v1/execucoes/7f0c.../finalizar"
}
```

| Código | Uso |
|---|---|
| `400` | Payload inválido / validação de campos |
| `404` | Execução/item de fila não encontrado |
| `409` | Conflito (OS já admitida com dados divergentes) |
| `422` | Transição de estado inválida |
| `503` | OS indisponível ou timeout na integração |
| `500` | Falha inesperada |

---

## 2. Fila

### 2.1 `GET /fila`

Lista paginada de itens aguardando ação do Execution.

**Query params:**

| Param | Tipo | Descrição |
|---|---|---|
| `fase` | enum | `DIAGNOSTICO` ou `REPARO` (default: todas) |
| `status` | enum | Filtra por status |
| `mecanicoUuid` | UUID | Filtra por mecânico atribuído |
| `prioridade` | int | Filtra por prioridade (0–9) |
| `page` / `size` | int | Paginação |

**Resposta `200`:**

```json
{
  "content": [
    {
      "osUuid": "77777777-7777-7777-7777-777777777777",
      "execucaoUuid": "88888888-8888-8888-8888-888888888888",
      "clienteUuid": "11111111-1111-1111-1111-111111111111",
      "veiculoUuid": "22222222-2222-2222-2222-222222222222",
      "descricaoProblema": "Ruído ao frear",
      "fase": "DIAGNOSTICO",
      "status": "AGUARDANDO_DIAGNOSTICO",
      "prioridade": 5,
      "posicao": 1,
      "tempoEsperaMinutos": 12,
      "mecanicoUuid": null,
      "entrouEm": "2026-12-12T14:48:00"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

### 2.2 `GET /fila/{osUuid}`

Retorna o item da fila e sua posição. `404` se a OS não estiver aguardando.

### 2.3 `POST /fila`

Admissão manual/idempotente. Normalmente o item é criado pelo evento
`OrdemDeServicoCriada`; este endpoint existe para reprocessamento e testes.

**Request:**

```json
{
  "osUuid": "77777777-7777-7777-7777-777777777777",
  "clienteUuid": "11111111-1111-1111-1111-111111111111",
  "veiculoUuid": "22222222-2222-2222-2222-222222222222",
  "descricaoProblema": "Ruído ao frear",
  "prioridade": 3
}
```

**Respostas:**

| Código | Situação |
|---|---|
| `201` | Admitida agora |
| `200` | Já existia com os mesmos dados (idempotente) |
| `409` | Já existia com dados divergentes |

`prioridade` é opcional (default `5`).

### 2.4 `PATCH /fila/{osUuid}/prioridade`

```json
{ "prioridade": 1 }
```

`200` com o item atualizado. `422` se a execução não estiver em estado de fila.

### 2.5 `PATCH /fila/{osUuid}/mecanico`

```json
{ "mecanicoUuid": "99999999-9999-9999-9999-999999999999" }
```

`200` com o item atualizado. O UUID é opaco (sem validação no Registry nesta fase).

---

## 3. Execuções

### 3.1 `GET /execucoes`

Lista paginada de execuções (todos os estados).

**Query params:** `status`, `fase`, `mecanicoUuid`, `page`, `size`.

### 3.2 `GET /execucoes/{osUuid}`

Detalhe completo:

```json
{
  "execucaoUuid": "88888888-8888-8888-8888-888888888888",
  "osUuid": "77777777-7777-7777-7777-777777777777",
  "clienteUuid": "11111111-1111-1111-1111-111111111111",
  "veiculoUuid": "22222222-2222-2222-2222-222222222222",
  "descricaoProblema": "Ruído ao frear",
  "status": "EM_REPARO",
  "fase": "REPARO",
  "prioridade": 5,
  "mecanicoUuid": "99999999-9999-9999-9999-999999999999",
  "ultimaObservacao": "Pastilhas substituídas",
  "entrouEm": "2026-12-12T14:48:00",
  "diagnosticoIniciadoEm": "2026-12-12T14:50:00",
  "diagnosticoFinalizadoEm": "2026-12-12T15:05:00",
  "reparoIniciadoEm": "2026-12-12T16:00:00",
  "finalizacaoSolicitadaEm": null,
  "finalizadaEm": null,
  "canceladaEm": null
}
```

### 3.3 `GET /execucoes/{osUuid}/historico`

Lista cronológica (mais recente primeiro) de `execucao_eventos`.

```json
{
  "content": [
    {
      "tipoEvento": "REPARO_INICIADO",
      "statusAnterior": "AGUARDANDO_REPARO",
      "statusNovo": "EM_REPARO",
      "origem": "COMANDO_API",
      "observacao": "Início do reparo",
      "ocorridoEm": "2026-12-12T16:00:00"
    },
    {
      "tipoEvento": "DIAGNOSTICO_FINALIZADO",
      "statusAnterior": "EM_DIAGNOSTICO",
      "statusNovo": "AGUARDANDO_APROVACAO",
      "origem": "COMANDO_API",
      "observacao": "Diagnóstico concluído",
      "ocorridoEm": "2026-12-12T15:05:00"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 2,
  "totalPages": 1
}
```

### 3.4 `GET /execucoes/{osUuid}/status`

Resumo público (futuro `@PermitAll`), sem dados pessoais:

```json
{
  "osUuid": "77777777-7777-7777-7777-777777777777",
  "status": "EM_REPARO",
  "fase": "REPARO",
  "atualizadoEm": "2026-12-12T16:00:00"
}
```

---

## 4. Comandos de diagnóstico

### 4.1 `POST /execucoes/{osUuid}/iniciar-diagnostico`

**Request:**

```json
{
  "mecanicoUuid": "99999999-9999-9999-9999-999999999999",
  "observacao": "Início do diagnóstico"
}
```

Ambos opcionais (`mecanicoUuid` pode vir do JWT no futuro).

**Efeito:** `AGUARDANDO_DIAGNOSTICO → EM_DIAGNOSTICO`; chama
`PUT /api/v1/os/{id}/iniciar-diagnostico` no OS.

**Respostas:** `200` com o detalhe da execução; `422` se o estado local não permitir;
`503` se o OS estiver indisponível.

### 4.2 `POST /execucoes/{osUuid}/finalizar-diagnostico`

**Request:**

```json
{
  "descricao": "Pastilhas de freio gastas; disco com desgaste leve",
  "itens": [
    {
      "referenciaUuid": "55555555-5555-5555-5555-555555555555",
      "tipo": "PECA",
      "quantidade": 4
    },
    {
      "referenciaUuid": "33333333-3333-3333-3333-333333333333",
      "tipo": "SERVICO",
      "quantidade": 1
    }
  ],
  "observacao": "Diagnóstico concluído"
}
```

**Efeito:** chama `PUT /api/v1/os/{id}/finalizar-diagnostico`; em sucesso,
`EM_DIAGNOSTICO → AGUARDANDO_APROVACAO`; grava descrição e itens no histórico local.

**Respostas:** `200`; `422` se o estado local não permitir; `503` se o OS falhar.

---

## 5. Comandos de reparo

### 5.1 `POST /execucoes/{osUuid}/iniciar-reparo`

**Request:**

```json
{
  "mecanicoUuid": "99999999-9999-9999-9999-999999999999",
  "observacao": "Início do reparo"
}
```

`mecanicoUuid` é obrigatório.

**Efeito:** `AGUARDANDO_REPARO → EM_REPARO`; chama
`PUT /api/v1/os/{id}/iniciar-execucao` no OS com `mecanicoUuid`.

**Respostas:** `200`; `400` sem mecânico; `422` estado inválido; `503` OS indisponível.

### 5.2 `POST /execucoes/{osUuid}/pausar`

```json
{ "motivo": "Aguardando peça do fornecedor" }
```

**Efeito:** `EM_DIAGNOSTICO`/`EM_REPARO → PAUSADA`, guardando o status anterior.
O OS **não** é alterado (continua em `EM_DIAGNOSTICO`/`EM_EXECUCAO`).

### 5.3 `POST /execucoes/{osUuid}/retomar`

```json
{ "observacao": "Peça recebida" }
```

**Efeito:** `PAUSADA → status_anterior_pausa`.

### 5.4 `POST /execucoes/{osUuid}/finalizar`

```json
{ "observacao": "Serviço concluído, freio testado" }
```

**Efeito:**

1. `EM_REPARO → FINALIZACAO_SOLICITADA`;
2. grava `ExecucaoFinalizada` no outbox na mesma transação;
3. responde `202` imediatamente.

**Resposta `202`:**

```json
{
  "osUuid": "77777777-7777-7777-7777-777777777777",
  "execucaoUuid": "88888888-8888-8888-8888-888888888888",
  "status": "FINALIZACAO_SOLICITADA",
  "eventId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "mensagem": "Finalização enviada ao OS Service",
  "finalizacaoSolicitadaEm": "2026-12-12T17:30:00"
}
```

### 5.5 `POST /execucoes/{osUuid}/reprocessar-finalizacao`

Reprocessa uma execução em `FALHA_FINALIZACAO`: recoloca o evento no outbox e retorna para
`FINALIZACAO_SOLICITADA`.

**Resposta:** `202`.

### 5.6 `POST /execucoes/{osUuid}/simular-aprovacao` (dev/test)

Endpoint de apoio enquanto o Billing não publica `OrcamentoAprovado`.

```json
{ "observacao": "Aprovação simulada para teste local" }
```

**Efeito:** `AGUARDANDO_APROVACAO → AGUARDANDO_REPARO` (somente se a flag
`mekano.execution.permitir-simulacao=true`; default `true` em dev/test e `false` em prod).

**Resposta:** `200`; `403` se a simulação estiver desabilitada.

---

## 6. Eventos

### 6.1 Consumidos do OS

| Evento | Efeito no Execution |
|---|---|
| `OrdemDeServicoCriada` | Admite em `AGUARDANDO_DIAGNOSTICO` |
| `OsTransitioned` | Reconcilia o status conforme `statusNovo` |
| `OSExecucaoIniciada` | Confirma `EM_REPARO` e grava `mecanicoUuid` |
| `OSFinalizada` | `FINALIZACAO_SOLICITADA → FINALIZADA` |
| `OSCancelada` | `→ CANCELADA` |

### 6.2 Publicado para o OS

| Evento | Fila | Quando |
|---|---|---|
| `ExecucaoFinalizada` | `os-inbound.fifo` | `POST /execucoes/{osUuid}/finalizar` |

Payload completo em [`events/README.md`](events/README.md) e
[`events/schemas/ExecucaoFinalizada.json`](events/schemas/ExecucaoFinalizada.json).

---

## 7. Mapeamento de transições

| Origem local | Destino local | Gatilho |
|---|---|---|
| `AGUARDANDO_DIAGNOSTICO` | `EM_DIAGNOSTICO` | `iniciar-diagnostico` |
| `EM_DIAGNOSTICO` | `PAUSADA` | `pausar` |
| `PAUSADA` | `EM_DIAGNOSTICO` | `retomar` |
| `EM_DIAGNOSTICO` | `AGUARDANDO_APROVACAO` | `finalizar-diagnostico` |
| `AGUARDANDO_APROVACAO` | `AGUARDANDO_REPARO` | `OsTransitioned(AGUARDANDO_EXECUCAO)` ou `simular-aprovacao` |
| `AGUARDANDO_REPARO` | `EM_REPARO` | `iniciar-reparo` |
| `EM_REPARO` | `PAUSADA` | `pausar` |
| `PAUSADA` | `EM_REPARO` | `retomar` |
| `EM_REPARO` | `FINALIZACAO_SOLICITADA` | `finalizar` |
| `FINALIZACAO_SOLICITADA` | `FINALIZADA` | `OSFinalizada`/`OsTransitioned(FINALIZADA)` |
| `FINALIZACAO_SOLICITADA` | `FALHA_FINALIZACAO` | timeout do job |
| `FALHA_FINALIZACAO` | `FINALIZACAO_SOLICITADA` | `reprocessar-finalizacao` |
| Qualquer não terminal | `CANCELADA` | `OSCancelada` |

Transições fora da tabela retornam `422`.

---

## 8. Regras de consistência com o OS

- O Execution **não** altera `StatusOS` diretamente; ele solicita a transição.
- Em `422` do OS, o Execution consulta `GET /os/{id}/status`:
  - se o status alvo já foi atingido, trata como sucesso idempotente;
  - caso contrário, retorna `422` com o `detail` do OS.
- Em `OSCancelada`, o Execution cancela localmente e **não** tenta reverter chamadas já feitas.
- Em `OsTransitioned` com status que o Execution não conhece (`ENTREGUE`), o evento é ignorado
  com log e marcado como processado.
