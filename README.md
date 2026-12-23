# Mekano Execution Service API

[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=FIAP-SOFTWARE-ARCHITECTURE-TEAM_Mekano-Execution-Service-API&metric=alert_status)](https://sonarcloud.io/summary/overall?id=FIAP-SOFTWARE-ARCHITECTURE-TEAM_Mekano-Execution-Service-API) [![Cobertura](https://sonarcloud.io/api/project_badges/measure?project=FIAP-SOFTWARE-ARCHITECTURE-TEAM_Mekano-Execution-Service-API&metric=coverage)](https://sonarcloud.io/summary/overall?id=FIAP-SOFTWARE-ARCHITECTURE-TEAM_Mekano-Execution-Service-API)

Serviço de **execução e produção**: fila por prioridade, diagnóstico, reparo, pausa, finalização e histórico. Não é dono da OS nem dos cadastros; muda o status da OS por REST e avisa a finalização por evento.

**Banco: DynamoDB (NoSQL, próprio; ADR-009).** O acesso é por chave (`osUuid`), a fila é uma leitura ordenada por índice (status, prioridade e idade), o histórico é append-only, não há joins e os dados são só deste serviço. `TransactWriteItems` grava estado, histórico e outbox juntos. Tabelas: `execucoes`, `execucao_eventos`, `outbox_events`, `processed_events`.

Stack: Java 17, Quarkus 3.36, Maven multi-módulo, AWS SDK v2.

## Arquitetura do produto

```mermaid
flowchart LR
    U["Cliente e equipe"] -->|login| SLS["Serverless: login JWT"]
    SLS -->|REST interno| REG["Registry<br/>PostgreSQL"]
    U -->|REST com JWT| OS["OS<br/>PostgreSQL"]
    U -->|REST com JWT| BIL["Billing<br/>PostgreSQL"]
    U -->|REST com JWT| EXE["Execution<br/>DynamoDB"]
    U -->|REST com JWT| REG
    U -->|REST com JWT| SUP["Supplies<br/>PostgreSQL"]
    OS -->|"SNS os-events.fifo"| BIL
    OS -->|"SNS os-events.fifo"| EXE
    OS -->|"SNS os-events.fifo"| SUP
    BIL -->|"SQS os-inbound.fifo"| OS
    EXE -->|"SQS os-inbound.fifo"| OS
    SUP -->|"SQS os-inbound.fifo"| OS
    OS -->|REST| REG
    SUP -->|REST| REG
    BIL -->|REST| REG
    BIL -->|REST| OS
    EXE -->|REST| OS
    BIL <-->|"pagamento e webhook"| MP["Mercado Pago"]
    BIL -->|avisos| WA["Evolution API (WhatsApp)"]
    classDef atual fill:#ffd54f,stroke:#e65100,stroke-width:3px,color:#000
    class EXE atual
```

## Eventos deste serviço

```mermaid
flowchart LR
    T["SNS os-events.fifo"] -->|"OrdemDeServicoCriada, OsTransitioned, OSExecucaoIniciada, OSFinalizada, OSCancelada"| Q["SQS execution-os-events.fifo"]
    Q --> EXE["Execution"]
    EXE -->|ExecucaoFinalizada| IN["SQS os-inbound.fifo (OS)"]
    EXE -->|"comandos de status (REST)"| OS["OS"]
```

`MessageGroupId = osUuid`, DLQ após 5 entregas; mensagem inválida vai direto à DLQ. Contratos: [docs/events/README.md](docs/events/README.md).

## Saga coreografada

**Escolha:** Saga coreografada por eventos, sem orquestrador central (RN-049, ADR-010).

**Justificativa:** os serviços ficam menos acoplados, não há um orquestrador que seja ponto único de falha e a solução reaproveita o que a OS e a Execução já usavam (outbox transacional e consumidor idempotente por `eventId`). O custo é que o fluxo fica distribuído e precisa ser rastreado pelos eventos, o que é compensado com `X-Correlation-Id` e `traceparent` propagados nas mensagens.

| Passo | Eventos | Se falhar ou for desfeito | Quem compensa |
|---|---|---|---|
| 1. Abertura da OS | `OrdemDeServicoCriada` (OS) | `OSCancelada` | Execution tira a OS da fila |
| 2. Diagnóstico e orçamento | `DiagnosticoFinalizado` (OS), `OrcamentoGerado` (Billing) | `OrcamentoReprovado` ou `OrcamentoExpirado` (72 h) | OS cancela a OS (no adendo, só descarta os itens pendentes) |
| 3. Aprovação e reserva de peças | `OrcamentoAprovado` (Billing), `ReservaPecasSolicitada` (OS) | `ReservaPecasRecusada` (Supplies): peça inexistente ou inativa | OS volta a aguardar aprovação e publica `RefazerOrcamentoSolicitado`; Billing refaz o orçamento; Execution tira a OS da fila |
| 4. Finalização e cobrança | `ExecucaoFinalizada` (Execution), `OSFinalizada` (OS) | `CobrancaFalhou` (Billing) | OS volta ao status anterior; Supplies desfaz a baixa; Execution reabre o reparo |
| 5. Pagamento e entrega | `PagamentoConfirmado` (Billing) | `PagamentoEstornado` | OS bloqueia a entrega |
| Cancelamento da OS | `OSCancelada` (OS) | etapa terminal | Supplies libera e devolve peças; Billing cancela a cobrança ou estorna; Execution encerra |

**O que este serviço compensa:** em `OSCancelada` marca a execução como cancelada e tira a OS da fila; quando a OS volta a aguardar aprovação (reserva recusada), tira da fila e a recria na reaprovação; quando a cobrança falha (`OsTransitioned` de `FINALIZADA` para `EM_EXECUCAO`), reabre a execução em reparo e a devolve à fila.

## Executar localmente

Pré-requisitos: Java 17, Docker e Node.js. O token de teste usa o script do [Billing](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-Billing-Service-API) clonado na pasta ao lado.

```bash
export $(node ../Mekano-Billing-Service-API/scripts/gerar-jwt-teste.mjs administrador)
export MEKANO_JWT_PUBLIC_KEY="$JWT_PUBLIC_KEY"
docker compose up -d --build --wait      # LocalStack 4566, API 8084 (perfil prod)
echo "$JWT_TESTE"                        # use como variável token (vale 15 min)
```

Diagnóstico e reparo chamam o OS-Service (`OS_SERVICE_URL`, padrão `http://host.docker.internal:8080`).

## API e Swagger

Prefixo `/api/v1`: `/fila` (listar, admitir, prioridade, mecânico) e `/execucoes` (consultar, histórico, `iniciar-diagnostico`, `finalizar-diagnostico`, `iniciar-reparo`, `pausar`, `retomar`, `finalizar`, `reprocessar-finalizacao`, `simular-aprovacao`).

**Swagger UI e OpenAPI só existem nos perfis `dev` e `test`.** No Compose e no cluster (perfil `prod`) eles não estão disponíveis. Para abrir:

```bash
docker compose up -d localstack
AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test ./mvnw quarkus:dev -pl execution-rest -am
# http://localhost:8084/q/swagger-ui  e  http://localhost:8084/q/openapi
```

Coleção Postman: [Mekano-Execution](docs/postman/Mekano-Execution.postman_collection.json) (variáveis `baseUrl` e `token`).

## Testes e cobertura

```bash
./mvnw -B verify   # DynamoDB Local em processo, sem Docker
```

Relatório agregado: `execution-coverage/target/site/jacoco/index.html`. O build falha abaixo de **80%** de instruções e linhas (RN-052).

**Evidência medida com JaCoCo em 22/12/2026** (`verify` local com sucesso: 224 testes, 0 falhas, 0 erros, 0 ignorados):

| Escopo | Linhas | Instruções | Ramos |
|---|---|---|---|
| Agregado (exclui as classes `*Impl` geradas pelo MapStruct) | **90,8%** (1939/2136) | 90,8% | 67,5% |

SonarCloud: [FIAP-SOFTWARE-ARCHITECTURE-TEAM_Mekano-Execution-Service-API](https://sonarcloud.io/summary/overall?id=FIAP-SOFTWARE-ARCHITECTURE-TEAM_Mekano-Execution-Service-API). O plano Free só analisa a branch principal e os PRs voltados para ela, então os badges refletem essa branch e podem não incluir o que ainda está em PR.

## CI/CD e deploy

- **CI** ([ci.yml](.github/workflows/ci.yml)), em push (`main`, `feature/**`, `test/**`) e PR para `main`: `verify`, Compose com health check e SonarCloud.
- **CD** ([cd.yml](.github/workflows/cd.yml)), em push na `main` ou manual: imagem no GHCR, `terraform/app` (fila, assinatura no SNS, IRSA) e deploy no EKS `mekano-eks`, namespace `mekano`. As tabelas DynamoDB são criadas por [infra-database.yml](.github/workflows/infra-database.yml). Ver [terraform/README.md](terraform/README.md).
- Antes: rede, cluster e `terraform/app` da OS, chave pública e segredo do serviço `execution` no Secrets Manager, variáveis `AWS_ROLE_ARN` e `AUTH_API_URL`, secret `GHCR_PULL_TOKEN`.

> **Estado do deploy:** os workflows, o Terraform e os manifestos existem no repositório, mas o deploy da fase 4 **ainda não foi executado nem validado na AWS** (22/12/2026).

## Observabilidade

- Métricas Prometheus em `/q/metrics`; os pods têm as anotações `prometheus.io/*`.
- Logs em JSON no perfil `prod`, com `X-Correlation-Id` (recebido ou gerado) e `traceId`.
- Traces OpenTelemetry por OTLP (`OTEL_EXPORTER_OTLP_ENDPOINT`, desligue com `OTEL_SDK_DISABLED=true`); o contexto segue nas mensagens pelo atributo `traceparent`.
- Métrica própria `execution_falha_definitiva_total{origem,tipo}`. `/q/metrics` fica sem autenticação para o scraper do cluster.
- Painéis, alertas e a pilha (Prometheus, Grafana, Loki, Tempo, Alloy) ficam em [Mekano-infrastructure-Observability](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-infrastructure-Observability).

## Documentação

Índice em [docs/README.md](docs/README.md): [escopo](docs/00-escopo.md), [arquitetura](docs/01-arquitetura.md), [ADRs](docs/adr). Os documentos em `docs/` registram o planejamento e podem estar atrás deste README.

## Repositórios do produto

- [OS (ordem de serviço, rede e cluster)](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-OS-Service-API)
- [Billing (orçamento e pagamento)](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-Billing-Service-API)
- [Registry (cadastros)](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-Registry-Service-API)
- [Supplies (estoque e compras)](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-Supplies-Purchase-Request-Service-API)
- [Serverless (login)](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-Serverless)
- [Observabilidade](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-infrastructure-Observability)
- [Documentação do produto](https://github.com/FIAP-SOFTWARE-ARCHITECTURE-TEAM/Mekano-DOCS)
