# Arquitetura — Mekano Execution Service API

## 1. Visão geral

Clean Architecture com Maven multi-módulo, no mesmo padrão dos demais serviços Mekano
(Registry, Supplies, Billing, OS).

```text
execution-rest
  ├── execution-application
  ├── execution-infrastructure
  └── execution-domain
```

| Módulo | Responsabilidade | Depende de |
|---|---|---|
| `execution-domain` | Modelos, VOs, enums, eventos, ports e exceções — sem framework | — |
| `execution-application` | Casos de uso / serviços transacionais | `domain` |
| `execution-infrastructure` | JPA/Panache, repositórios, mappers, Flyway, consumer SQS, outbox, REST client do OS | `domain` |
| `execution-rest` | Resources JAX-RS, DTOs, tratamento de erros e runtime Quarkus | `domain`, `application`, `infrastructure` |

## 2. Pacotes

```text
com.fiap.mekano.execution
├── domain
│   ├── model          # Execucao, ExecucaoEvento, enums, VOs
│   ├── valueobject    # PrioridadeExecucao, PosicaoFila
│   ├── event          # ExecucaoFinalizadaEvent, eventos inbound do OS
│   ├── exception      # AppException, Messages
│   └── port
│       ├── in         # casos de uso + commands
│       └── out        # repositórios, outbox, publisher, OS client, idempotência
├── application.service
├── infrastructure
│   ├── entity
│   ├── mapper
│   ├── repository
│   ├── event          # consumer SQS, outbox relay, jobs
│   └── client         # REST client do OS
└── rest
    ├── api            # FilaResource, ExecucaoResource
    ├── dto
    ├── exception
    └── mapper
```

## 3. Configuração de runtime

| Item | Valor |
|---|---|
| Porta HTTP | `8084` |
| Prefixo REST | `/api/v1` |
| Banco | `mekano_execution` |
| Porta PostgreSQL local | `5436` |
| Schema | Flyway (`hibernate-orm.schema-management.strategy=none`) |
| Health | `/q/health` |
| OpenAPI | `/q/openapi` |
| Swagger UI | `/q/swagger-ui` |
| Métricas | `/q/metrics` |
| LocalStack | `http://localhost:4566` |

## 4. Fronteira síncrona x assíncrona

### 4.1 Por que os dois?

| Necessidade | Mecanismo | Motivo |
|---|---|---|
| Iniciar/finalizar diagnóstico e iniciar reparo | **REST** para o OS | O operador precisa de resposta imediata e o OS valida a transição na hora |
| Finalizar a OS | **Evento SQS FIFO** | Requisito do serviço; dispara consumo de estoque e permite retry/DLQ sem bloquear o mecânico |
| Receber criação/transições/cancelamento da OS | **SNS FIFO + SQS FIFO** | Desacoplamento e ordem por OS |
| Consultar reconciliação | **REST** `GET /os/{id}` | Correção pontual de divergência |

### 4.2 Fluxo completo

```mermaid
sequenceDiagram
    autonumber
    participant OS as OS Service
    participant EX as Execution
    participant BL as Billing
    participant SU as Supplies

    OS-->>EX: OrdemDeServicoCriada (SNS FIFO)
    EX->>EX: admite fila / AGUARDANDO_DIAGNOSTICO

    EX->>OS: PUT /os/{id}/iniciar-diagnostico
    OS->>OS: RECEBIDA -> EM_DIAGNOSTICO
    OS-->>EX: OsTransitioned(EM_DIAGNOSTICO)

    EX->>OS: PUT /os/{id}/finalizar-diagnostico
    OS->>OS: EM_DIAGNOSTICO -> AGUARDANDO_APROVACAO
    OS-->>BL: DiagnosticoFinalizado (SNS FIFO)
    BL->>BL: cria orçamento e envia para aprovação

    BL-->>OS: OrcamentoAprovado (SQS os-inbound.fifo)
    OS->>SU: RESERVA de peças
    OS->>OS: AGUARDANDO_APROVACAO -> AGUARDANDO_EXECUCAO
    OS-->>EX: OsTransitioned(AGUARDANDO_EXECUCAO)

    EX->>EX: reenfileira / AGUARDANDO_REPARO
    EX->>OS: PUT /os/{id}/iniciar-execucao
    OS->>OS: AGUARDANDO_EXECUCAO -> EM_EXECUCAO
    OS-->>EX: OSExecucaoIniciada

    EX->>EX: EM_REPARO (pausa/retomada locais)
    EX->>EX: grava ExecucaoFinalizada no outbox
    EX-->>OS: ExecucaoFinalizada (SQS os-inbound.fifo)
    OS->>SU: CONSUMO de peças (idempotente)
    OS->>OS: EM_EXECUCAO -> FINALIZADA
    OS-->>EX: OSFinalizada + OsTransitioned(FINALIZADA)
    EX->>EX: FINALIZADA
```

> **Dependência externa:** os passos de Billing (`DiagnosticoFinalizado` → `OrcamentoAprovado`)
> ainda **não existem** no Billing atual. Enquanto o ajuste não for implementado, o fluxo
> pode ser exercitado com a simulação de aprovação descrita em
> [`integracoes/BillingService.md`](integracoes/BillingService.md).

## 5. Máquina de estados operacional

O `StatusOS` continua sendo do OS. O Execution mantém um **status operacional** próprio,
mais fino, para controlar a fila e o trabalho do mecânico.

```text
AGUARDANDO_DIAGNOSTICO ──► EM_DIAGNOSTICO ──► AGUARDANDO_APROVACAO
          │                      │                      │
          │                      └──► PAUSADA           │ (aprovação)
          │                                           ▼
          │                                   AGUARDANDO_REPARO
          │                                           │
          │                                           ▼
          │                                      EM_REPARO ──► FINALIZACAO_SOLICITADA
          │                                           │                    │
          │                                           └──► PAUSADA         ├──► FINALIZADA
          │                                                                └──► FALHA_FINALIZACAO
          └────────────── qualquer estado não terminal ──► CANCELADA
```

Regras:

- `AGUARDANDO_*` = na fila, aguardando ação do Execution;
- `EM_*` = em atendimento;
- `PAUSADA` guarda `status_anterior_pausa` para retomar no estado correto;
- `FINALIZACAO_SOLICITADA` = evento publicado, aguardando confirmação do OS;
- `FALHA_FINALIZACAO` = OS não confirmou; permite reprocessamento;
- `FINALIZADA` e `CANCELADA` são terminais e nunca regridem.

## 6. Fila e prioridade

- Uma linha em `execucoes` por OS (`os_uuid` único).
- Ordenação: `prioridade ASC`, `entrou_em ASC`, `id ASC`.
- `prioridade` inteiro de `0` (mais urgente) a `9` (menos urgente), default `5`.
- A **posição** é calculada na leitura, nunca persistida, entre os itens aguardando na mesma fase.
- `tempoEsperaMinutos` é calculado a partir de `entrou_em`.
- A prioridade pode ser alterada por `PATCH /fila/{osUuid}/prioridade`.
- O mecânico pode ser atribuído por `PATCH /fila/{osUuid}/mecanico` (sem validar identidade nesta fase).

## 7. Mensageria

### 7.1 Entrada — OS → Execution

```text
SNS FIFO os-events.fifo  (dono: OS)
  └── subscription com filter policy eventType
        └── SQS FIFO execution-os-events.fifo  (dono: Execution)
              └── DLQ execution-os-events-dlq.fifo (maxReceiveCount=5)
```

Eventos consumidos: `OrdemDeServicoCriada`, `OsTransitioned`, `OSExecucaoIniciada`,
`OSFinalizada`, `OSCancelada`.

### 7.2 Saída — Execution → OS

```text
outbox_events (PENDING)
  └── OutboxRelayJob (5s, lote 20, máx. 10 tentativas)
        └── SQS FIFO os-inbound.fifo  (dono: OS)
              MessageGroupId = osUuid
              MessageDeduplicationId = eventId
              message attribute eventType = ExecucaoFinalizada
```

### 7.3 Garantias

| Garantia | Implementação |
|---|---|
| Ordem por OS | FIFO + `MessageGroupId = osUuid` |
| Não duplicar consumo | `processed_events` por `eventId` |
| Não perder evento de saída | Outbox na mesma transação + relay com retry |
| Não envenenar a fila | DLQ após 5 recebimentos |
| Não regredir estado | Guards de transição + status terminais |

Detalhes em [`events/README.md`](events/README.md).

## 8. Integrações

| Serviço | Direção | Contrato |
|---|---|---|
| OS | Entrada | SNS/SQS FIFO (eventos de OS) |
| OS | Saída | REST para diagnóstico/início de reparo |
| OS | Saída | SQS FIFO `ExecucaoFinalizada` |
| Billing | Indireta | O Execution apenas observa o OS chegar a `AGUARDANDO_EXECUCAO` |
| Supplies | Nenhuma | Consumo de peças permanece no OS |
| Registry | Nenhuma | Catálogo é responsabilidade da OS/UI |

## 9. Resiliência

- REST client do OS com `@Retry`, `@Timeout(3s)` e `@CircuitBreaker`.
- `422` do OS é reconciliado: se o status alvo já foi atingido, o comando é considerado idempotente.
- Consumer SQS não deleta a mensagem em erro → redelivery → DLQ.
- `FinalizacaoTimeoutJob` verifica execuções em `FINALIZACAO_SOLICITADA` há mais de N minutos.
- `ReconciliacaoJob` (opcional, flag) corrige divergências consultando o OS.

## 10. Segurança (fora do escopo desta fase)

- Não há emissão nem validação de JWT nesta entrega.
- Endpoints nascem públicos; `@RolesAllowed` será adicionado comentado com TODO.
- Roles previstas: `admin`, `atendente`, `mecanico`.
- `GET /execucoes/{osUuid}/status` será `@PermitAll` no futuro.
- A integração serviço-a-serviço precisará de token de serviço (`service:execution`) quando o
  ecossistema tiver um emissor de credenciais. Ver `08-conflitos-e-ajustes.md`.

## 11. Decisões

- **Sem acoplamento a banco de outro serviço:** apenas UUIDs de referência.
- **Migrations finais por etapa:** sem migrations de correção na fase acadêmica.
- **Configuração por variáveis de ambiente** com defaults locais em `application.properties`.
- **Testes isolados:** H2 em memória (`MODE=PostgreSQL`) para repositórios e migrations;
  PostgreSQL real via Compose para smoke tests.
