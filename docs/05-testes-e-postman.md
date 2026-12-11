# Testes e Postman — Mekano Execution Service API

> **Status:** estratégia definida no Sprint 0. A implementação dos testes acompanha cada sprint;
> a coleção Postman é consolidada no Sprint 5.

---

## 1. Pirâmide de testes

| Camada | Ferramenta | Escopo | Onde |
|---|---|---|---|
| Domínio | JUnit 5 + AssertJ | Transições, prioridade, invariantes | `execution-domain/src/test` |
| Application | JUnit 5 + Mockito | Casos de uso, idempotência, orquestração | `execution-application/src/test` |
| Infraestrutura | `@QuarkusTest` + H2 + Flyway | Repositórios, migrations, mappers, consumer | `execution-infrastructure/src/test` |
| REST | `@QuarkusTest` + REST Assured | Contratos, códigos HTTP, erros | `execution-rest/src/test` |
| Integração OS | WireMock | REST client, retries, `422` idempotente | `execution-infrastructure/src/test` |
| Mensageria | LocalStack (SQS) + mock | Consumer, outbox relay, DLQ, FIFO | `execution-infrastructure/src/test` |
| E2E | Postman/Newman | Fluxo completo com OS + LocalStack | `docs/postman` |

Metas:

- Cobertura JaCoCo ≥ **80%** por módulo.
- Nenhum teste de domínio depende de Quarkus, Docker ou banco.
- Testes de infraestrutura usam H2 em modo PostgreSQL (`MODE=PostgreSQL`) quando possível.

---

## 2. Matriz de cenários

### 2.1 Domínio

| Cenário | Resultado esperado |
|---|---|
| Admitir OS em `RECEBIDA` | `AGUARDANDO_DIAGNOSTICO`, fase `DIAGNOSTICO` |
| Iniciar diagnóstico | `EM_DIAGNOSTICO`, timestamp preenchido |
| Finalizar diagnóstico | `AGUARDANDO_APROVACAO` |
| Aprovar (evento/simulação) | `AGUARDANDO_REPARO`, fase `REPARO` |
| Iniciar reparo sem mecânico | `AppException(400)` |
| Pausar em diagnóstico/reparo | `PAUSADA` + `status_anterior_pausa` |
| Retomar | volta ao status anterior |
| Finalizar em `EM_REPARO` | `FINALIZACAO_SOLICITADA` |
| Confirmar finalização | `FINALIZADA` |
| Cancelar em estado não terminal | `CANCELADA` |
| Transição inválida | `422` |
| Regredir estado terminal | `422` |
| Prioridade fora de 0–9 | `400` |
| OS duplicada | idempotente; dados divergentes → `409` |

### 2.2 Application (Mockito)

| Cenário | Resultado esperado |
|---|---|
| `admitir` duas vezes com mesmo `osUuid` | uma linha, sem duplicar evento |
| Evento `OrdemDeServicoCriada` duplicado | `processed_events` impede reprocessamento |
| `OsTransitioned(AGUARDANDO_EXECUCAO)` | reenfileira para reparo |
| `OSFinalizada` | fecha execução |
| `OSCancelada` | cancela execução |
| `finalizar` | grava outbox na mesma transação |
| Falha ao publicar | outbox permanece `PENDING`; estado não regride |
| Ordenação da fila | prioridade ASC, entrada ASC |

### 2.3 Infraestrutura

| Cenário | Resultado esperado |
|---|---|
| `MigrationSmokeTest` | V1–V4 aplicam do zero |
| Repositório | `findByOsUuid`, paginação e ordenação |
| Unique `os_uuid` | violação vira `409` de domínio |
| Lock otimista | segunda atualização concorrente falha |
| Outbox relay | publica e marca `PUBLISHED` |
| Falha de publicação | incrementa `attempts`; após 10, `FAILED` |
| Consumer — JSON cru | processa |
| Consumer — envelope SNS | processa |
| Consumer — evento desconhecido | registra e deleta |
| Consumer — `eventId` repetido | ignora e deleta |
| Consumer — erro | não deleta → DLQ após 5 |

### 2.4 REST

| Endpoint | Cenários |
|---|---|
| `GET /fila` | vazio, com itens, filtros, paginação, ordenação |
| `POST /fila` | `201`, `200` idempotente, `409` divergente, `400` inválido |
| `PATCH /fila/{osUuid}/prioridade` | `200`, `404`, `422` |
| `PATCH /fila/{osUuid}/mecanico` | `200`, `404` |
| `GET /execucoes/{osUuid}` | `200`, `404` |
| `GET /execucoes/{osUuid}/historico` | ordem cronológica |
| `GET /execucoes/{osUuid}/status` | resumo sem PII |
| `POST .../iniciar-diagnostico` | `200`, `422`, `503` |
| `POST .../finalizar-diagnostico` | `200`, `400`, `422`, `503` |
| `POST .../iniciar-reparo` | `200`, `400`, `422` |
| `POST .../pausar` | `200`, `422` |
| `POST .../retomar` | `200`, `422` |
| `POST .../finalizar` | `202`, `422` |
| `POST .../reprocessar-finalizacao` | `202`, `422` |
| `POST .../simular-aprovacao` | `200`, `403` (flag off) |

---

## 3. Testes de contrato com o OS (WireMock)

| Cenário | Stub | Verificação |
|---|---|---|
| Iniciar diagnóstico | `PUT /api/v1/os/{id}/iniciar-diagnostico` → `200` | chamada única |
| OS já em `EM_DIAGNOSTICO` | `422` + `GET /status` → `EM_DIAGNOSTICO` | tratado como sucesso |
| OS indisponível | timeout/`503` | Execution retorna `503`, estado local não muda |
| Finalizar diagnóstico | `PUT /finalizar-diagnostico` → `200` | payload com descrição/itens |
| Iniciar execução | `PUT /iniciar-execucao` → `200` | `mecanicoUuid` enviado |
| Retry | primeira chamada `503`, segunda `200` | `@Retry` aplicado |

---

## 4. Testes de mensageria

### 4.1 Consumer

- Subir LocalStack (ou mock do `SqsClient`).
- Enviar mensagem JSON cru e envelope SNS.
- Verificar criação/atualização da execução.
- Verificar `DeleteMessage` somente em sucesso.
- Verificar redelivery e DLQ.

### 4.2 Outbox relay

- Gravar evento `PENDING`.
- Executar o job.
- Verificar `SendMessage` com:
  - `QueueUrl = os-inbound.fifo`;
  - `MessageGroupId = osUuid`;
  - `MessageDeduplicationId = eventId`;
  - atributo `eventType = ExecucaoFinalizada`.
- Verificar status `PUBLISHED`.
- Simular falha e verificar `attempts`/`FAILED`.

---

## 5. Roteiro E2E (Postman/Newman)

Pré-requisitos:

1. OS Service na `8080` com LocalStack e `OS_OUTBOX_RELAY_ENABLED=true`.
2. Execution na `8084` com LocalStack e flags de consumer/relay `true`.
3. Billing **não** é obrigatório: usar `POST /execucoes/{osUuid}/simular-aprovacao`.

Fluxo:

```text
1. POST /api/v1/os                       (cria OS em RECEBIDA)
2. Aguardar Execution admitir            (GET /api/v1/fila)
3. POST /execucoes/{osUuid}/iniciar-diagnostico
4. POST /execucoes/{osUuid}/finalizar-diagnostico
5. POST /execucoes/{osUuid}/simular-aprovacao
6. POST /execucoes/{osUuid}/iniciar-reparo
7. POST /execucoes/{osUuid}/pausar
8. POST /execucoes/{osUuid}/retomar
9. POST /execucoes/{osUuid}/finalizar    (202)
10. Aguardar OSFinalizada                 (GET /execucoes/{osUuid}/status)
11. Verificar OS em FINALIZADA            (GET /api/v1/os/{id}/status)
12. Verificar estoque consumido           (GET /api/v4/internal/estoque/{pecaUuid})
```

Asserções principais:

- `202` na finalização;
- status `FINALIZADA` após confirmação;
- estoque consumido exatamente uma vez (idempotência);
- histórico contém todos os eventos na ordem;
- fila não contém mais a OS.

---

## 6. Coleção Postman

Arquivos previstos para o Sprint 5:

```text
docs/postman/
├── Mekano-Execution.postman_collection.json
├── Mekano-Execution.postman_environment.json
└── README.md
```

Organização da coleção:

1. **Fila** — listar, admitir manualmente, prioridade, mecânico.
2. **Consultas** — execução, histórico, status.
3. **Diagnóstico** — iniciar, finalizar, erros.
4. **Reparo** — iniciar, pausar, retomar, finalizar.
5. **Finalização** — `202`, reprocessar, confirmação.
6. **Erros** — `404`, `409`, `422`, `503`.

Variáveis do environment:

| Variável | Exemplo |
|---|---|
| `baseUrl` | `http://localhost:8084/api/v1` |
| `osUrl` | `http://localhost:8080/api/v1` |
| `osUuid` | preenchido no passo 1 |
| `pecaUuid` | UUID do seed do Registry/Supplies |
| `mecanicoUuid` | UUID fixo de teste |

---

## 7. Execução local

```bash
# suíte completa
./mvnw -B verify

# apenas domínio
./mvnw test -pl execution-domain

# apenas REST
./mvnw test -pl execution-rest -am

# Newman (Sprint 5)
newman run docs/postman/Mekano-Execution.postman_collection.json \
  -e docs/postman/Mekano-Execution.postman_environment.json
```

---

## 8. Critérios de qualidade

- Nenhum teste depende de ordem de execução.
- Nenhum teste usa dados reais de produção.
- Nenhum teste acessa o banco de outro serviço.
- Testes de mensageria limpam filas antes de cada cenário.
- Cobertura mínima de 80% nos módulos de domínio e application.
