# Mekano Execution Service API

Microserviço de **Execução e Produção** do ecossistema Mekano.

> **Status atual:** Sprint 0 (branch `start`) — fundação do repositório, documentação,
> Maven multi-módulo, Docker Compose com LocalStack, POM, CI e ambiente local.
> Os endpoints e casos de uso de negócio serão implementados nos Sprints 1 a 4.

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
| PostgreSQL | 16 |
| Flyway | Migrations |
| Hibernate ORM / Panache | Persistência |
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
  ├── execution-infrastructure (JPA / repositórios / mappers / migrations / SQS / clients)
  └── execution-domain (models / VOs / eventos / ports / exceptions)
```

- Pacote base: `com.fiap.mekano.execution.*`
- Prefixo REST: `quarkus.rest.path=/api/v1`
- Banco: `mekano_execution`
- Porta da API: `8084`
- Porta do PostgreSQL: `5436`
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
- DLQ com `maxReceiveCount=5`.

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

### 6.2 Subir banco + LocalStack + API

```bash
cp .env.example .env
docker compose up -d --build --wait
```

Serviços:

| Serviço | Container | Porta |
|---|---|---|
| PostgreSQL | `execution-db` | `5436` |
| LocalStack | `execution-localstack` | `4566` |
| API | `execution-api` | `8084` |

A API ficará disponível em:

- API: `http://localhost:8084/api/v1`
- Swagger UI: `http://localhost:8084/q/swagger-ui`
- Health: `http://localhost:8084/q/health`
- Métricas: `http://localhost:8084/q/metrics`

### 6.3 Rodar em modo dev (Maven)

```bash
docker compose up -d execution-db localstack
./mvnw quarkus:dev -pl execution-rest -am
```

No Windows:

```powershell
docker compose up -d execution-db localstack
.\mvnw.cmd quarkus:dev -pl execution-rest -am
```

Exporte as variáveis de LocalStack (ver [`docs/06-operacao-local.md`](docs/06-operacao-local.md)).

### 6.4 Resetar ambiente

```bash
docker compose down -v
docker compose up -d --build --wait
```

> `docker compose down -v` é destrutivo e remove apenas os volumes locais do Execution.

## 7. Banco de dados e DBeaver

| Configuração | Valor |
|---|---|
| Driver | PostgreSQL |
| Host | `localhost` |
| Porta | `5436` |
| Database | `mekano_execution` |
| Usuário | `mekano` |
| Senha | `mekano` |

As migrations ficam em
[`execution-infrastructure/src/main/resources/db/migration`](execution-infrastructure/src/main/resources/db/migration)
e serão criadas no Sprint 1.

## 8. Variáveis de ambiente

| Variável | Default | Descrição |
|---|---|---|
| `EXECUTION_DB_NAME` | `mekano_execution` | Nome do banco local |
| `EXECUTION_DB_USER` | `mekano` | Usuário do banco |
| `EXECUTION_DB_PASSWORD` | `mekano` | Senha do banco |
| `EXECUTION_DB_PORT` | `5436` | Porta exposta do PostgreSQL |
| `EXECUTION_DB_URL` | `jdbc:postgresql://localhost:5436/mekano_execution` | JDBC usada fora do Compose |
| `EXECUTION_API_PORT` | `8084` | Porta exposta da API |
| `EXECUTION_HTTP_PORT` | `8084` | Porta HTTP interna do Quarkus |
| `OS_SERVICE_URL` | `http://localhost:8080` | URL do OS Service |
| `AWS_ENDPOINT_OVERRIDE` | vazio (`%dev`: `http://localhost:4566`) | Endpoint LocalStack |
| `AWS_REGION` | `us-east-1` | Região AWS |
| `EXECUTION_OS_EVENTS_QUEUE_URL` | vazio | Fila de entrada do Execution |
| `OS_INBOUND_QUEUE_URL` | vazio | Fila de saída para o OS |
| `EXECUTION_SQS_CONSUMER_ENABLED` | `false` | Liga o consumer |
| `EXECUTION_OUTBOX_RELAY_ENABLED` | `false` | Liga o relay do outbox |
| `EXECUTION_PERMITIR_SIMULACAO` | `true` (dev/test) | Habilita `simular-aprovacao` |

## 9. Endpoints

Nenhum endpoint de negócio foi implementado nesta etapa. A fundação expõe apenas
os endpoints operacionais do Quarkus:

| Método | Endpoint | Descrição |
|---|---|---|
| GET | `/q/health` | Health checks (`live` e `ready`) |
| GET | `/q/openapi` | Especificação OpenAPI |
| GET | `/q/swagger-ui` | Swagger UI |
| GET | `/q/metrics` | Métricas Prometheus |

Os contratos planejados estão em [`docs/04-contratos-api.md`](docs/04-contratos-api.md):

- `GET/POST/PATCH /api/v1/fila...`
- `GET /api/v1/execucoes...`
- `POST /api/v1/execucoes/{osUuid}/iniciar-diagnostico|finalizar-diagnostico|iniciar-reparo|pausar|retomar|finalizar|reprocessar-finalizacao|simular-aprovacao`

## 10. Testes e build

```bash
./mvnw -B verify
```

- Testes por módulo com JUnit 5, Mockito, AssertJ e REST Assured.
- Cobertura via JaCoCo em `**/target/site/jacoco`.
- CI executa build/testes, valida o Compose, sobe banco + LocalStack + API e verifica `/q/health/ready`.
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
