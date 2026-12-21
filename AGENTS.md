# Mekano Execution Service — Clean Architecture Quarkus API

## Overview

Microserviço de **execução e produção** das Ordens de Serviço do Mekano. Java 17,
Quarkus 3.36, Maven multi-módulo, Clean Architecture.

Documentação completa em `docs/` (comece por `docs/README.md`).
Plano de tarefas em `docs/02-plano-de-tarefas.md`.

## Escopo

- **Dentro:** fila de execução, prioridade, diagnóstico, reparo, pausa, histórico operacional,
  comunicação de finalização ao OS.
- **Fora:** ciclo de vida macro da OS (OS Service), orçamento/pagamento (Billing),
  catálogo (Registry), estoque (Supplies).
- **Comunicação:** REST com o OS para diagnóstico/início de reparo; SQS FIFO para finalização;
  SNS/SQS FIFO para receber eventos do OS.

## Módulos

```text
execution-rest (packaging quarkus — entrypoint)
  ├── execution-application
  ├── execution-infrastructure
  └── execution-domain
execution-application → execution-domain
execution-infrastructure → execution-domain
execution-domain — zero framework (só Lombok provided)
```

Pacote base: `com.fiap.mekano.execution.{domain|application|infrastructure|rest}`.

## Convenções

| Tema | Regra |
|---|---|
| Entidades | POJO no domínio, `@Builder(access=PRIVATE)`, factories `criar`/`reconstitute` |
| ID | PK `Long` + `UUID uuid` único (exposto na API) |
| VOs | Imutáveis, validam no construtor |
| Ports | Interfaces puras em `domain/port/in` e `domain/port/out` |
| Services | `@ApplicationScoped`, injeção por construtor; cada comando termina em uma única `TransactWriteItems` (`PersistenciaTransacionalPort`) |
| Resources | `@RequestScoped`, `@RolesAllowed` conforme SECURITY.md §2.2 (`deny-unannotated-endpoints`), nunca lógica de transação |
| DTOs | Input = classe com Bean Validation; Output = `record` |
| Erros | `AppException(status)` + `ApiExceptionMapper` → `application/problem+json` |
| Mappers | MapStruct `componentModel = "cdi"` |
| Auditoria | histórico imutável em `execucao_eventos` (RN-006) |
| Resiliência | `@Retry`/`@Timeout`/`@CircuitBreaker` nos clients REST |
| Config | `application.properties` com `${VAR:default}` |
| Tabelas | DynamoDB (ADR-009): em AWS provisionadas por Terraform; no dev/teste criadas por `DynamoTabelasInicializador` (sem Flyway) |
| Testes | JUnit 5 + Mockito + AssertJ; `@QuarkusTest` + REST Assured; DynamoDB Local embutido |
| Idioma | Javadoc e mensagens de domínio em PT-BR |

## Regras específicas

- **Nunca** acessar o banco de outro serviço.
- **Nunca** chamar o Supplies; o consumo de peças é do OS.
- **Nunca** alterar o `StatusOS` diretamente; solicitar ao OS.
- Toda transição grava `execucao_eventos` na mesma transação.
- Todo evento de saída passa pelo outbox.
- Todo evento de entrada é idempotente por `eventId`.
- `MessageGroupId = osUuid` em todas as publicações FIFO.
- Autenticação fora de escopo: apenas TODO e roles planejadas.

## Comandos

```bash
docker compose up -d --build --wait     # banco + LocalStack + API
./mvnw quarkus:dev -pl execution-rest -am
./mvnw -B verify
```

Swagger: `http://localhost:8084/q/swagger-ui` · Health: `/q/health`.

## Status

- Sprint 0 (`start`): fundação, docs, Compose/LocalStack, POM e config.
- Sprint 1 (`feature/sprint-1-fila-e-eventos`): domínio, serviços de aplicação, persistência
  (V1–V4), consumer SQS FIFO, endpoints REST, testes e suíte verde.
- Sprint 2 (`feature/sprint-2-diagnostico`): `OsServiceClient` resiliente, comandos de
  diagnóstico, simulação de aprovação, endpoints REST e testes.
- Sprint 3 (`feature/sprint-3-reparo-e-finalizacao`): reparo, pausa/retomada, finalização
  assíncrona via outbox/relay, consumer de confirmação, timeout/reconciliação e testes.
- Sprints 4–5: ver `docs/02-plano-de-tarefas.md`.
