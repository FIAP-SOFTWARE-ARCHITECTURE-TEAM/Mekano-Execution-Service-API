# Arquitetura — Mekano Execution Service API

## Visão geral

O serviço segue Clean Architecture com Maven multi-módulo, no mesmo padrão dos demais
serviços do Mekano (Registry, Billing, Supplies, OS).

```text
execution-rest
  ├── execution-application
  ├── execution-infrastructure
  └── execution-domain
```

| Módulo | Responsabilidade | Depende de |
|---|---|---|
| `execution-domain` | Modelos, VOs, eventos, ports e exceções — sem framework | — |
| `execution-application` | Casos de uso / serviços transacionais | `domain` |
| `execution-infrastructure` | JPA/Panache, repositórios, mappers, Flyway, clients e mensageria | `domain` |
| `execution-rest` | Resources JAX-RS, DTOs, tratamento de erros e runtime Quarkus | `domain`, `application`, `infrastructure` |

## Pacotes

```text
com.fiap.mekano.execution
├── domain
│   ├── model
│   ├── valueobject
│   ├── event
│   ├── exception
│   └── port
│       ├── in
│       └── out
├── application.service
├── infrastructure
│   ├── entity
│   ├── mapper
│   └── repository
└── rest
    ├── api
    ├── dto
    ├── exception
    └── mapper
```

## Configuração local

| Item | Valor |
|---|---|
| Porta HTTP | `8084` |
| Prefixo REST | `/api/v1` |
| Banco | `mekano_execution` |
| Porta PostgreSQL | `5436` |
| Schema | Gerenciado pelo Flyway (`schema-management.strategy=none`) |
| Health | `/q/health` |
| OpenAPI | `/q/openapi` |
| Swagger UI | `/q/swagger-ui` |
| Métricas | `/q/metrics` |

## Integrações previstas

| Integração | Direção | Observação |
|---|---|---|
| `Mekano-OS-Service-API` | Entrada | Receber eventos/consultas de OS apta à execução |
| `Mekano-OS-Service-API` | Saída | Comunicar finalização da execução |

Os contratos definitivos (REST x eventos, payloads, retries e idempotência) serão
documentados em `docs/` antes da implementação. O padrão do ecossistema usa SNS + SQS
com outbox transacional no produtor e `processed_events` no consumidor, quando a
comunicação assíncrona for adotada.

## Decisões

- **Sem acoplamento a banco de outro serviço:** apenas UUIDs de referência.
- **Migrations finais por etapa:** sem migrations de correção durante a fase acadêmica.
- **Configuração por variáveis de ambiente** com defaults locais em `application.properties`.
- **Testes isolados:** H2 em memória (`MODE=PostgreSQL`) quando aplicável, PostgreSQL via Docker
  para migrations e smoke tests.
