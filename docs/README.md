# Documentação — Mekano Execution Service API

Índice da documentação do serviço de **Execução e Produção** do Mekano.

> **Prefixo dos endpoints:** `/api/v1` · **Porta:** `8084` · **Banco:** `mekano_execution`
>
> **Status:** Sprint 2 (`feature/sprint-2-diagnostico`) — diagnóstico conduzido pelo Execution
> com chamadas REST resilientes ao OS e histórico local. Consulte `docs/02-plano-de-tarefas.md`.

## Navegação

| Documento | Conteúdo |
|---|---|
| [`00-escopo.md`](00-escopo.md) | Missão, responsabilidades, limites de ownership e decisões de fronteira |
| [`01-arquitetura.md`](01-arquitetura.md) | Clean Architecture, módulos, portas, fluxo síncrono x assíncrono |
| [`02-plano-de-tarefas.md`](02-plano-de-tarefas.md) | Sprints, branches, tarefas, dependências e critérios de aceite |
| [`03-modelo-de-dados.md`](03-modelo-de-dados.md) | Tabelas, enums, índices, migrations e histórico |
| [`04-contratos-api.md`](04-contratos-api.md) | Endpoints, DTOs, exemplos, erros e semântica da fila |
| [`05-testes-e-postman.md`](05-testes-e-postman.md) | Estratégia de testes, matriz de cenários e Postman/Newman |
| [`06-operacao-local.md`](06-operacao-local.md) | Docker Compose, LocalStack (DynamoDB), variáveis e troubleshooting |
| [`07-decisoes-e-riscos.md`](07-decisoes-e-riscos.md) | ADRs, decisões consolidadas, riscos e mitigações |
| [`08-conflitos-e-ajustes.md`](08-conflitos-e-ajustes.md) | Conflitos entre serviços e ajustes necessários no OS/Billing |
| [`events/README.md`](events/README.md) | Topologia SNS/SQS, envelopes, idempotência e grupos FIFO |
| [`events/schemas/ExecucaoFinalizada.json`](events/schemas/ExecucaoFinalizada.json) | JSON Schema do evento de finalização |
| [`integracoes/OsService.md`](integracoes/OsService.md) | Contrato REST e eventos com o OS Service |
| [`integracoes/BillingService.md`](integracoes/BillingService.md) | Dependência de orçamento/pagamento e lacunas atuais |
| [`integracoes/SuppliesService.md`](integracoes/SuppliesService.md) | Estoque: por que o Execution **não** chama o Supplies |
| [`integracoes/RegistryService.md`](integracoes/RegistryService.md) | Catálogo e ausência de cadastro de mecânico |
| [`adr/`](adr/) | Registros de decisão de arquitetura (ADR-001 a ADR-008) |
| [`postman/README.md`](postman/README.md) | Organização da coleção (Sprint 5) |

## Regras gerais

- **API prefix:** `/api/v1`.
- **Banco exclusivo:** `mekano_execution`; nenhuma FK entre bancos de serviços.
- **OS é a fonte da verdade** do `StatusOS`; o Execution mantém o **status operacional** e solicita transições ao OS.
- **Billing é a fonte da verdade** de orçamento e pagamento; o Execution apenas aguarda a aprovação.
- **Supplies é a fonte da verdade** do estoque; o consumo de peças continua sob responsabilidade do OS.
- **Mensageria somente FIFO** (SNS FIFO de entrada, SQS FIFO de saída), com outbox e `processed_events`.
- **Autenticação fora de escopo nesta fase:** endpoints nascem públicos, com `@RolesAllowed` comentado e TODO de revisão.
- **Migrations finais por etapa:** uma migration completa por tabela, sem correções na fase acadêmica.
- **Nunca** push direto em `main`; cada sprint usa uma branch e um PR com CI verde.
