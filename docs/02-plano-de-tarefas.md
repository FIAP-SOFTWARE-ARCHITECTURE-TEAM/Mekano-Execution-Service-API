# Plano de tarefas — Mekano Execution Service API

**API prefix:** `/api/v1` · **Banco:** `mekano_execution` · **Porta:** `8084`

> **Status atual:** Sprint 0 (branch `start`) concluído — fundação, documentação,
> Compose com LocalStack, POM e configuração. Sprints 1 a 5 ainda não implementados.

---

## 1. Estratégia de branches

Cada sprint é entregue em **uma branch por repositório**, com **PR obrigatório** para `main`.
Nunca fazer push direto em `main`.

| Branch | Sprint | Objetivo |
|---|---|---|
| `start` | Sprint 0 | Estrutura, docs, POM, Compose com LocalStack, CI e scripts |
| `feature/sprint-1-fila-e-eventos` | Sprint 1 | Fila, admissão da OS, consumer de eventos e idempotência |
| `feature/sprint-2-diagnostico` | Sprint 2 | Diagnóstico via REST no OS |
| `feature/sprint-3-reparo-e-finalizacao` | Sprint 3 | Reparo, pausa, outbox e finalização assíncrona |
| `feature/sprint-4-hardening` | Sprint 4 | Segurança (TODO), observabilidade, OpenAPI e Compose final |
| `test/sprint-5-testes-postman` | Sprint 5 | Testes, Postman/Newman e cobertura |

Regras:

- Exceção única de commit direto em `main`: commit inicial de fundação já existente.
- Merge somente com CI verde.
- A branch `start` é a base do Sprint 0 e já contém README, `.gitignore` e `docs/`.
- A branch `test/sprint-5-testes-postman` é criada **depois** do Sprint 4.
- O Sprint 2 depende do OS Service com os endpoints de diagnóstico disponíveis.
- O Sprint 3 depende do ajuste de consumo de `ExecucaoFinalizada` no OS (ver `08-conflitos-e-ajustes.md`).
- O fluxo completo de aprovação depende do ajuste de eventos no Billing.

---

## 2. Sprint 0 — Fundação (`start`)

### Objetivo

Criar a base documental e de ambiente para os sprints de implementação, sem código de negócio.

### Tarefas

- [x] Criar branch `start` a partir de `main`.
- [x] Atualizar `README.md` com escopo, arquitetura, execução local e branches.
- [x] Criar documentação `00` a `08` em `docs/`.
- [x] Criar `docs/events/README.md` e `docs/events/schemas/ExecucaoFinalizada.json`.
- [x] Criar `docs/integracoes/{OsService,BillingService,SuppliesService,RegistryService}.md`.
- [x] Criar ADRs `ADR-001` a `ADR-008`.
- [x] Criar `docs/postman/README.md` (organização; coleção no Sprint 5).
- [x] Criar `scripts/localstack-init.sh` com:
  - `execution-os-events.fifo` + DLQ + redrive;
  - assinatura no tópico `os-events.fifo` com filter policy;
  - criação idempotente de `os-inbound.fifo` + DLQ.
- [x] Atualizar `docker-compose.yml` com LocalStack, healthcheck, rede e variáveis AWS.
- [x] Atualizar `.env.example` com todas as variáveis.
- [x] Adicionar dependências ao POM:
  - `quarkus-amazon-sqs`, `quarkus-scheduler`, `quarkus-smallrye-fault-tolerance`,
    `quarkus-rest-client-jackson`, `quarkus-jackson`, `url-connection-client`.
- [x] Configurar `application.properties` com datasource, SQS, REST client do OS e flags default `false`.
- [x] Ajustar CI para o Compose com LocalStack.
- [x] Documentar os ajustes necessários em OS e Billing (`docs/ajustes-necessarios-integracao-Execution-Service.md`).
- [x] Abrir PR `start → main` somente com docs/fundação.

### Critérios de aceite

- [x] `./mvnw -B verify` verde.
- [x] `docker compose config` válido.
- [x] `docker compose up -d --wait` com `execution-db`, `localstack` e `execution-api` saudáveis.
- [x] `/q/health/ready` responde `UP`.
- [x] Documentação revisada e indexada.
- [x] Nenhum endpoint de negócio implementado.

---

## 3. Sprint 1 — Fila e eventos (`feature/sprint-1-fila-e-eventos`)

### Objetivo

Materializar a fila de execução e consumir os eventos do OS, admitindo a OS já em `RECEBIDA`.

### Domínio

- [x] `Execucao` (aggregate) com factories `criar`/`reconstitute`.
- [x] `StatusExecucao`: `AGUARDANDO_DIAGNOSTICO`, `EM_DIAGNOSTICO`, `PAUSADA`,
      `AGUARDANDO_APROVACAO`, `AGUARDANDO_REPARO`, `EM_REPARO`, `FINALIZACAO_SOLICITADA`,
      `FINALIZADA`, `FALHA_FINALIZACAO`, `CANCELADA`.
- [x] `FaseExecucao`: `DIAGNOSTICO`, `REPARO`, `ENCERRAMENTO`.
- [x] `OrigemEvento`: `EVENTO_OS`, `COMANDO_API`, `RECONCILIACAO`, `SISTEMA`.
- [x] `TipoEventoExecucao`: admissão, início/fim de diagnóstico, aprovação, início/pausa/retomada
      de reparo, solicitação/falha/confirmação de finalização, cancelamento.
- [x] `ExecucaoEvento` (histórico imutável).
- [x] `PrioridadeExecucao` (0–9, default 5) e comandos de admissão/prioridade/mecânico.
- [x] `AppException` + `Messages`.
- [x] Invariantes de transição e proteção de estados terminais.

### Application

- [x] `ExecucaoService`: `admitir` (idempotente por `osUuid`), `alterarPrioridade`,
      `atribuirMecanico`, `consultar`, `listar`, `historico`.
- [x] `FilaExecucaoService`: ordenação, cálculo de posição e tempo de espera.
- [x] `ProcessedEventsPort` e idempotência por `eventId`.
- [x] Mapeamento dos eventos inbound:
  - `OrdemDeServicoCriada` → admite `AGUARDANDO_DIAGNOSTICO`;
  - `OsTransitioned` → reconcilia `statusNovo`;
  - `OSExecucaoIniciada` → confirma `EM_REPARO` e grava mecânico;
  - `OSFinalizada` → `FINALIZADA`;
  - `OSCancelada` → `CANCELADA`.

### Infrastructure

- [x] Entities/repos/mappers: `ExecucaoEntity`, `ExecucaoEventoEntity`,
      `ProcessedEventEntity`, `OutboxEventEntity`.
- [x] Migrations `V1__create_execucoes.sql`, `V2__create_execucao_eventos.sql`,
      `V3__create_processed_events.sql`, `V4__create_outbox_events.sql`.
- [x] `OsEventSqsConsumer`: polling 5s, JSON cru + envelope SNS, DLQ, idempotência.
- [x] Configuração SQS/LocalStack e flags de consumer.

### REST

- [x] `FilaResource`: `GET /fila`, `GET /fila/{osUuid}`, `POST /fila`,
      `PATCH /fila/{osUuid}/prioridade`, `PATCH /fila/{osUuid}/mecanico`.
- [x] `ExecucaoResource` de leitura: `GET /execucoes`, `GET /execucoes/{osUuid}`,
      `GET /execucoes/{osUuid}/historico`, `GET /execucoes/{osUuid}/status`.
- [x] DTOs, mapper MapStruct, `ApiExceptionMapper` (RFC 7807) e OpenAPI.
- [x] `@RolesAllowed` comentado com TODO.

### Testes

- [x] Domínio: transições válidas/inválidas, prioridade, estados terminais.
- [x] Application com Mockito: admissão idempotente, evento duplicado, ordenação.
- [x] Repositório H2 + `MigrationSmokeTest`.
- [x] Consumer: JSON cru, envelope SNS, evento desconhecido, `eventId` repetido.
- [x] REST Assured para fila e consultas.

### Critérios de aceite

- OS criada gera exatamente um item na fila.
- Evento duplicado não duplica nem regride estado.
- Cancelamento/finalização refletem no Execution.
- Fila ordenada por prioridade e entrada (FIFO).
- Suíte verde no CI.

---

## 4. Sprint 2 — Diagnóstico (`feature/sprint-2-diagnostico`)

### Objetivo

Conduzir o diagnóstico pelo Execution, mantendo o OS como fonte do `StatusOS`.

### Tarefas

### Domínio e aplicação

- [x] `OsClientPort`, `StatusOs`, `ItemDiagnostico` e `TipoItemDiagnostico`.
- [x] Comandos `IniciarDiagnosticoCommand`, `FinalizarDiagnosticoCommand` e
      `SimularAprovacaoCommand`.
- [x] `Execucao.iniciarDiagnostico`/`finalizarDiagnostico`/`simularAprovacao` com gravação de
      histórico.
- [x] `ExecucaoService` orquestrando a chamada ao OS e a reconciliação em `422`.
- [x] Registro de `mecanicoUuid`, observações, descrição e itens no histórico local.

### Infrastructure

- [x] `OsServiceRestClient` (`GET /api/v1/os/{id}/status`,
      `PUT /api/v1/os/{id}/iniciar-diagnostico`, `PUT /api/v1/os/{id}/finalizar-diagnostico`).
- [x] `OsServiceClient` com `@Retry`, `@Timeout(3s)`, `@CircuitBreaker` e fallback para `503`.
- [x] Tradução de `400`/`404`/`422`/`503` e flag `mekano.integration.os-service.enabled`.

### REST

- [x] `POST /execucoes/{osUuid}/iniciar-diagnostico`.
- [x] `POST /execucoes/{osUuid}/finalizar-diagnostico`.
- [x] `POST /execucoes/{osUuid}/simular-aprovacao` (flag `mekano.execution.permitir-simulacao`).
- [x] DTOs com Bean Validation e OpenAPI.

### Testes

- [x] Domínio: início/fim de diagnóstico, idempotência e validação de itens.
- [x] Application com Mockito: sucesso, `422` idempotente, OS indisponível e simulação bloqueada.
- [x] Adaptador do OS: mapeamento de status e tradução de erros.
- [x] REST Assured com `@InjectMock` do `OsClientPort`: sucesso, `422`, `503`, validação e
      histórico.

### Notas de implementação

- `GET /api/v1/os/{id}` não é necessário nesta sprint: a reconciliação usa apenas
  `GET /api/v1/os/{id}/status`.
- Os testes de integração do OS usam `@InjectMock` (CDI/Quarkus) em vez de WireMock; o adaptador
  REST é coberto por testes unitários com Mockito.

### Critérios de aceite

- Diagnóstico completo via Execution.
- `StatusOS` acompanha as chamadas.
- Retry não gera transição dupla.
- Histórico local contém a descrição e os itens do diagnóstico.

---

## 5. Sprint 3 — Reparo e finalização (`feature/sprint-3-reparo-e-finalizacao`)

### Objetivo

Executar o reparo, permitir pausa/retomada e finalizar de forma assíncrona com confirmação do OS.

### Tarefas

- [x] `iniciarReparo` → `PUT /os/{id}/iniciar-execucao` com `mecanicoUuid` obrigatório.
- [x] `pausar`/`retomar` locais; OS permanece `EM_EXECUCAO`.
- [x] `finalizar` → grava `ExecucaoFinalizada` no outbox e retorna `202` com `FINALIZACAO_SOLICITADA`.
- [x] `OutboxRelayJob` (5s, lote 20, 10 tentativas, `MessageGroupId=osUuid`,
      `MessageDeduplicationId=eventId`).
- [x] Consumer de confirmação: `OSFinalizada`, `OsTransitioned(FINALIZADA)`, `OSCancelada`.
- [x] `FinalizacaoTimeoutJob`: consulta o OS após N minutos e confirma, mantém falha ou
      marca `FALHA_FINALIZACAO`.
- [x] `ReconciliacaoJob` opcional (flag) por `GET /os/filtro` ou `GET /os`.
- [x] `POST /execucoes/{osUuid}/reprocessar-finalizacao`.
- [x] Testes: outbox/relay com SQS mockado, consumer, timeout, reconciliação, duplicidade.
- [ ] Ajuste no OS: consumo de `ExecucaoFinalizada` (documentado em
      `docs/integracoes/OsService.md` e `docs/08-conflitos-e-ajustes.md`; implementação depende
      do repositório do OS).

### Critérios de aceite

- Finalização chega ao OS via SQS FIFO.
- `OSFinalizada` fecha a execução.
- Falha não gera consumo duplo de estoque.
- `FALHA_FINALIZACAO` é operável por endpoint e job.

---

## 6. Sprint 4 — Hardening (`feature/sprint-4-hardening`)

- [ ] Segurança: `@RolesAllowed` comentado (`mecanico`, `admin`, `atendente`);
      status público `@PermitAll`; TODO de JWT/serviço.
- [ ] Observabilidade: métricas de fila, tempo por fase, falhas de finalização e consumer lag.
- [ ] Logs estruturados com `osUuid`/`execucaoUuid`, sem PII.
- [ ] OpenAPI completo com exemplos e erros.
- [ ] Docker/Compose final, healthchecks e `.env.example`.
- [ ] CI com build, testes, Compose e health.
- [ ] Revisão de contratos e documentação.

### Critérios de aceite

- Build e Compose verdes.
- OpenAPI coerente.
- Nenhum endpoint sem documentação de role (mesmo que comentada).

---

## 7. Sprint 5 — Testes e Postman (`test/sprint-5-testes-postman`)

- [ ] Coleção `docs/postman/Mekano-Execution.postman_collection.json` + environment.
- [ ] Cenários: fila, admissão manual, prioridade, diagnóstico, reparo, pausa, finalização e erros.
- [ ] Roteiro E2E com OS + Execution + LocalStack; simulação de `OrcamentoAprovado` enquanto o
      Billing não publica.
- [ ] Adaptação de testes do monólito que façam sentido (máquina de estados e fluxo de execução).
- [ ] Cobertura JaCoCo ≥ 80% e CI verde.
- [ ] Documentação final e evidências.

### Critérios de aceite

- Newman verde no fluxo Execution.
- Cobertura mínima atingida.
- Documentação de testes completa.

---

## 8. Ordem de merge

```text
Sprint 0 (start)
   ↓
Sprint 1 (fila/eventos)
   ↓
Sprint 2 (diagnóstico)        ← depende dos endpoints do OS
   ↓
Sprint 3 (reparo/finalização) ← depende do ajuste no OS para ExecucaoFinalizada
   ↓
Sprint 4 (hardening)
   ↓
Sprint 5 (testes/Postman)
```

O fluxo completo de aprovação (Billing) é uma dependência externa documentada; não bloqueia
os Sprints 1 e 2, que podem ser validados com a simulação de aprovação.

---

## 9. Definition of Done (por sprint)

- [ ] Código compilando e suíte automatizada verde (`./mvnw -B verify`).
- [ ] Tabelas DynamoDB criadas do zero no smoke test (DynamoDB Local em processo; ADR-009; antes: migrations Flyway/H2).
- [ ] Documentação atualizada em `docs/`.
- [ ] README atualizado quando necessário.
- [ ] `@RolesAllowed` comentado com TODO nos novos endpoints.
- [ ] Sem push direto em `main`.
- [ ] PR revisado e mergeado.
- [ ] Nenhum acesso ao banco de outro serviço.
- [ ] Prefixo `/api/v1` respeitado.
- [ ] Eventos idempotentes e ordenados por OS.
