# Mekano Execution Service API

Microserviço de **Execução e Produção** do ecossistema Mekano.

> **Status atual:** Sprint 1 (branch `feature/sprint-1-fila-e-eventos`) — fila de execução,
> admissão idempotente da OS, consumer SQS FIFO, idempotência por `eventId` e endpoints REST de
> fila/consulta. Sprints 2 a 4 seguem o plano.

---

## 1. O que este repositório trata

O **Execution Service** é responsável pelo acompanhamento da execução da Ordem de Serviço
(OS) na oficina. Ele faz a ponte entre a OS criada e o trabalho efetivamente executado.

Responsabilidades do serviço:

- **Gerenciar a fila de execução da OS** — admite a OS em `RECEBIDA`, ordena por prioridade
  e FIFO, controla entrada, pausa, retomada e saída;
- **Atualizar o andamento durante diagnóstico e reparos** — registra o trabalho do mecânico,
  mantém histórico auditável e solicita ao OS as transições do `StatusOS`;
- **Comunicar a finalização ao OS Service** — publica `ExecucaoFinalizada` em SQS FIFO e
  aguarda a confirmação do OS.

## 2. Limites de ownership

**Dentro do Execution Service:**

- Fila de execução, prioridade e posição;
- Estado operacional (diagnóstico, reparo, pausa, finalização);
- Histórico de eventos de execução;
- Integração (REST/eventos) com o `Mekano-OS-Service-API`.

**Fora do Execution Service:**

| Contexto | Serviço responsável |
|---|---|
| Abertura, `StatusOS` e ciclo de vida macro da OS | `Mekano-OS-Service-API` |
| Orçamentos, pagamentos e Mercado Pago | `Mekano-Billing-Service-API` |
| Clientes, veículos, peças e serviços (catálogo) | `Mekano-Registry-Service-API` |
| Estoque, requisições de compra e NF de entrada | `Mekano-Supplies-Purchase-Request-Service-API` |

O Execution **não** é dono da OS nem de dados mestres. Identificadores externos
(`osUuid`, `clienteUuid`, `veiculoUuid`, `mecanicoUuid`) são referências, não chaves
estrangeiras entre bancos. O Execution **não** chama o Supplies; o consumo de peças é do OS.

## 3. Stack

| Item | Versão/uso |
|---|---|
| Java | 17 |
| Quarkus | 3.36.0 |
| Maven | Multi-módulo (wrapper) |
| Amazon DynamoDB (AWS SDK v2, `quarkus-amazon-dynamodb`) | Persistência (ADR-009); DynamoDB Local nos testes, LocalStack no Compose |
| Micrometer | Métricas (`/q/metrics`) e contador `execution_falha_definitiva_total` |
| MapStruct | Mapeamento |
| Lombok | Redução de boilerplate |
| SmallRye OpenAPI | Swagger/OpenAPI |
| Amazon SQS (Quarkiverse) | Mensageria FIFO de saída |
| SmallRye Fault Tolerance | Retry/timeout/circuit breaker |
| LocalStack | SNS/SQS local |
| JUnit 5 / AssertJ / Mockito / RestAssured | Testes |

## 4. Arquitetura

Clean Architecture, no mesmo padrão dos demais serviços Mekano:

```text
execution-rest            (Quarkus app / resources / DTOs)
  ├── execution-application (services / casos de uso)
  ├── execution-infrastructure (DynamoDB / repositórios / SQS / clients / métricas)
  └── execution-domain (models / VOs / eventos / ports / exceptions)
```

- Pacote base: `com.fiap.mekano.execution.*`
- Prefixo REST: `quarkus.rest.path=/api/v1`
- Banco: DynamoDB (tabelas `execucoes`, `execucao_eventos`, `outbox_events`, `processed_events`)
- Porta da API: `8084`
- LocalStack: `4566`

### 4.1 Fluxo resumido

```text
OS criada (RECEBIDA)
  → Execution admite na fila
  → diagnóstico via REST no OS
  → aguarda aprovação do orçamento (Billing)
  → OS em AGUARDANDO_EXECUCAO (evento)
  → Execution reenfileira para reparo
  → início do reparo via REST no OS
  → finalização via evento ExecucaoFinalizada (SQS FIFO)
  → OS finaliza, consome estoque e confirma (OSFinalizada)
```

Detalhes em [`docs/01-arquitetura.md`](docs/01-arquitetura.md) e
[`docs/events/README.md`](docs/events/README.md).

### 4.2 Mensageria FIFO

| Direção | Recurso | Uso |
|---|---|---|
| Entrada | SNS FIFO `os-events.fifo` → SQS FIFO `execution-os-events.fifo` | Eventos do OS |
| Saída | SQS FIFO `os-inbound.fifo` | `ExecucaoFinalizada` |

- `MessageGroupId = osUuid` e `MessageDeduplicationId = eventId`.
- Outbox transacional no produtor e `processed_events` no consumidor.
- DLQ com `maxReceiveCount=5`. Mensagem inválida (JSON ilegível, sem `eventId` ou `osUuid`) vai **direto** à DLQ, sem redelivery (RN-047, ERR-015).
- Falha definitiva (outbox `FAILED` ou DLQ esgotada) incrementa `execution_falha_definitiva_total{origem,tipo}` e registra log de erro com `osUuid` (RN-048); a regra de alerta está em [`observability/alerts/execution-falha-definitiva.yml`](observability/alerts/execution-falha-definitiva.yml).

### 4.3 Saga coreografada (RN-049, ADR-010)

Não há orquestrador: cada serviço reage a eventos e publica o seu. O Execution participa da
saga da OS assim:

| Passo | Quem | Evento | Compensação |
|---|---|---|---|
| 1 | OS | `OrdemDeServicoCriada` | OS cancela e publica `OSCancelada` |
| 2 | Execution | admite na fila (consome `OrdemDeServicoCriada`) | `OSCancelada` → `CANCELADA`, sai da fila (RN-009) |
| 3 | OS / Billing | orçamento aprovado → `OsTransitioned` AGUARDANDO_APROVACAO → AGUARDANDO_EXECUCAO | `OsTransitioned` AGUARDANDO_EXECUCAO → AGUARDANDO_APROVACAO tira a OS da fila; na reaprovação ela é recriada com nova data de entrada (RN-043) |
| 4 | Execution | reparo concluído → publica `ExecucaoFinalizada` v1.0 (outbox) | falha de cobrança: o OS publica `OsTransitioned` FINALIZADA → EM_EXECUCAO e o Execution reabre a execução em `EM_REPARO` e a devolve à fila (RN-014) |
| 5 | OS | consome estoque e publica `OSFinalizada` | Execution marca `FINALIZADA` (sai da fila) |

Garantias: outbox transacional (`TransactWriteItems` grava estado, histórico e outbox juntos),
idempotência por `eventId` (`processed_events`), reprocessamento com o **mesmo** `eventId` (RN-008)
e reconciliação por consulta ao OS quando a confirmação não chega no prazo.

## 5. Estrutura de pastas

```text
Mekano-Execution-Service-API/
├── .github/workflows/ci.yml
├── .mvn/wrapper/
├── docs/
│   ├── 00-escopo.md ... 08-conflitos-e-ajustes.md
│   ├── adr/
│   ├── events/
│   ├── integracoes/
│   └── postman/
├── execution-domain/          # model, valueobject, event, exception, port
├── execution-application/     # service
├── execution-infrastructure/  # entity, mapper, repository, event, client, db/migration
├── execution-rest/            # api, dto, exception, mapper, application.properties
├── scripts/localstack-init.sh
├── AGENTS.md
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── mvnw / mvnw.cmd
└── pom.xml
```

## 6. Como rodar localmente

### 6.1 Pré-requisitos

- Java 17
- Docker Desktop
- Maven Wrapper (`./mvnw` / `mvnw.cmd`)

### 6.2 Subir LocalStack + API

```bash
cp .env.example .env
docker compose up -d --build --wait
```

Serviços:

| Serviço | Container | Porta |
|---|---|---|
| LocalStack (SNS, SQS, DynamoDB) | `execution-localstack` | `4566` |
| API | `execution-api` | `8084` |

A API ficará disponível em:

- API: `http://localhost:8084/api/v1`
- Swagger UI: `http://localhost:8084/q/swagger-ui`
- Health: `http://localhost:8084/q/health`
- Métricas: `http://localhost:8084/q/metrics`

### 6.3 Rodar em modo dev (Maven)

```bash
docker compose up -d localstack
./mvnw quarkus:dev -pl execution-rest -am
```

No Windows:

```powershell
docker compose up -d localstack
.\mvnw.cmd quarkus:dev -pl execution-rest -am
```

Exporte as variáveis de LocalStack (ver [`docs/06-operacao-local.md`](docs/06-operacao-local.md)).

### 6.4 Resetar ambiente

```bash
docker compose down -v
docker compose up -d --build --wait
```

> `docker compose down -v` é destrutivo e remove apenas os volumes locais do Execution.

## 7. Banco de dados (DynamoDB)

Tabelas, chaves e índices (DATA_MODEL §2.5; ADR-009):

| Tabela | Chave | Índices |
|---|---|---|
| `execucoes` | PK `OS_UUID` | `gsi_fila` (PK `FILA_STATUS`, SK `FILA_ORDEM`, esparso), `gsi_status` (`STATUS`, `ENTROU_EM`), `gsi_mecanico` (`MECANICO_UUID`, `ENTROU_EM`) |
| `execucao_eventos` | PK `OS_UUID`, SK `OCORRIDO_EM_SEQ` | histórico imutável (append-only) |
| `outbox_events` | PK `EVENT_ID` | `gsi_pendentes` (`STATUS_PENDENTE`, `CREATED_AT`; esparso), TTL |
| `processed_events` | PK `EVENTO_ID` | TTL |

`FILA_ORDEM = (9 - PRIORIDADE)#ENTROU_EM#OS_UUID`: a fila é a leitura das 5 partições de
`gsi_fila` em ordem (Em execução, Aguardando execução, Aguardando aprovação, Em diagnóstico,
Recebida), prioridade 9 primeiro e, no empate, a mais antiga (RN-013). A OS sai da fila removendo
`FILA_STATUS`/`FILA_ORDEM` (RN-043; Finalizadas/Entregues, `FINALIZACAO_SOLICITADA` e
`FALHA_FINALIZACAO` não aparecem). O bloqueio otimista usa `VERSION` em `ConditionExpression`.

Em desenvolvimento as tabelas são criadas na subida (`EXECUTION_DYNAMODB_CRIAR_TABELAS=true`);
na AWS elas são provisionadas por Terraform (RN-050), em [`terraform/`](terraform/README.md).

## 8. Variáveis de ambiente

| Variável | Default | Descrição |
|---|---|---|
| `DYNAMODB_ENDPOINT_OVERRIDE` | vazio (`%dev`: `http://localhost:4566`) | Endpoint do DynamoDB (LocalStack/Local) |
| `EXECUTION_DYNAMODB_CRIAR_TABELAS` | `false` (`%dev`/`%test`: `true`) | Cria as tabelas na subida |
| `MEKANO_DYNAMODB_TABLE_PREFIX` | vazio | Prefixo opcional das tabelas |
| `MEKANO_EVENTS_INBOUND_DLQ_URL` | vazio | DLQ da fila de entrada (mensagem inválida vai direto) |
| `EXECUTION_API_PORT` | `8084` | Porta exposta da API |
| `EXECUTION_HTTP_PORT` | `8084` | Porta HTTP interna do Quarkus |
| `OS_SERVICE_URL` | `http://localhost:8080` | URL do OS Service |
| `AWS_ENDPOINT_OVERRIDE` | vazio (`%dev`: `http://localhost:4566`) | Endpoint LocalStack |
| `AWS_REGION` | `us-east-1` | Região AWS |
| `EXECUTION_OS_EVENTS_QUEUE_URL` | vazio | Fila de entrada do Execution |
| `OS_INBOUND_QUEUE_URL` | vazio | Fila de saída para o OS |
| `EXECUTION_SQS_CONSUMER_ENABLED` | `false` | Liga o consumer |
| `EXECUTION_OUTBOX_RELAY_ENABLED` | `false` | Liga o relay do outbox |
| (`mekano.execution.permitir-simulacao`) | `true` só em `%dev`/`%test` | `simular-aprovacao` responde 403 (ERR-075) fora desses perfis |

## 9. Endpoints

Endpoints operacionais do Quarkus:

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/q/health` | Health checks (`live` e `ready`) |
| GET | `/q/openapi` | Especificação OpenAPI (somente `dev` e `test`; desativado em produção) |
| GET | `/q/swagger-ui` | Swagger UI (somente `dev` e `test`) |
| GET | `/q/metrics` | Métricas Prometheus (sem token; ver nota abaixo) |

> **Exceção de segurança:** a SECURITY.md §1 declara que apenas `/q/health/**` fica aberto em produção. `/q/metrics`
> permanece sem autenticação porque o scraper do Prometheus no cluster não envia token. Essa exceção será registrada
> na SECURITY.md pelo time de requisitos (esta API não edita a spec). Restrinja o acesso por NetworkPolicy/rede interna.

Os contratos de negócio estão em [`docs/04-contratos-api.md`](docs/04-contratos-api.md):

- `GET/POST/PATCH /api/v1/fila...`
- `GET /api/v1/execucoes...`
- `POST /api/v1/execucoes/{osUuid}/iniciar-diagnostico|finalizar-diagnostico|iniciar-reparo|pausar|retomar|finalizar|reprocessar-finalizacao|simular-aprovacao`

## 10. Testes e build

```bash
./mvnw -B verify
```

- Testes por módulo com JUnit 5, Mockito, AssertJ e REST Assured. Os testes de adapters e de integração usam **DynamoDB Local em processo** (sem Docker; as bibliotecas nativas são copiadas para `target/native-libs`).
- **Gate de cobertura (RN-052-3):** o módulo `execution-coverage` une os dados de todos os módulos e falha o `verify` abaixo de **80%** de instruções. Relatório agregado em `execution-coverage/target/site/jacoco/index.html`.
- Evidência da última medição local: **89,8% de instruções**, **89,6% de linhas**, **66,1% de ramos** (187 testes, 0 falhas).
- CI executa build/testes (com o gate), valida o Compose, sobe LocalStack + API e verifica `/q/health/ready`.
- A suíte funcional Newman será adicionada no Sprint 5.

## 11. Branches e fluxo de entrega

| Branch | Objetivo |
|---|---|
| `main` | Branch protegida; recebe apenas merges via Pull Request |
| `start` | Estrutura inicial, docs, POM, Compose, LocalStack e CI |
| `feature/sprint-1-fila-e-eventos` | Fila, admissão e consumer de eventos |
| `feature/sprint-2-diagnostico` | Diagnóstico via REST no OS |
| `feature/sprint-3-reparo-e-finalizacao` | Reparo, pausa e finalização assíncrona |
| `feature/sprint-4-hardening` | Segurança (TODO), observabilidade e OpenAPI |
| `test/sprint-5-testes-postman` | Testes, Postman/Newman e cobertura |

Regras:

- **Nunca** push direto em `main`.
- Exceção única: o commit inicial de fundação, necessário para criar a branch `main` e viabilizar os próximos PRs.
- Cada etapa = uma branch + PR para `main`.
- Merge somente com CI verde.

## 12. Documentação

| Documento | Conteúdo |
|---|---|
| [`docs/README.md`](docs/README.md) | Índice completo da documentação |
| [`docs/00-escopo.md`](docs/00-escopo.md) | Escopo, limites e responsabilidades |
| [`docs/01-arquitetura.md`](docs/01-arquitetura.md) | Módulos, fluxo síncrono/assíncrono e integrações |
| [`docs/02-plano-de-tarefas.md`](docs/02-plano-de-tarefas.md) | Sprints, branches e critérios de aceite |
| [`docs/08-conflitos-e-ajustes.md`](docs/08-conflitos-e-ajustes.md) | Ajustes necessários no OS e Billing |

## 13. Licença

Projeto acadêmico — FIAP. Uso educacional.

## Deploy (AWS / EKS)

O workflow `.github/workflows/cd.yml` roda em push na `main` e por `workflow_dispatch`: testes, imagem no GHCR, `terraform/app` e deploy no cluster `mekano-eks` (namespace `mekano`). Ele não destrói nada e para com mensagem clara se faltar pré-requisito.

Antes do primeiro deploy:

- Stacks da infra compartilhada, do OS (`terraform/app`, que cria `os-events.fifo` e `os-inbound.fifo`) e do Mekano-Serverless aplicados.
- Workflow `Infra Database (Terraform)` aplicado (4 tabelas DynamoDB, sem prefixo).
- Valores gravados no Secrets Manager: `mekano/dev/auth/jwt-public-key` e `mekano/dev/auth/servico/execution`.
- GitHub: variable `AWS_ROLE_ARN` e secret `GHCR_PULL_TOKEN` (PAT classic com `read:packages`). Variable `AUTH_API_URL` (output `auth_api_endpoint` do Mekano-Serverless); `OS_SERVICE_URL` é opcional (padrão: Service interno do OS).
