# Decisões e riscos — Mekano Execution Service API

---

## 1. Decisões consolidadas

| # | Decisão | Justificativa |
|---|---|---|
| D-01 | O OS continua sendo a fonte da verdade do `StatusOS` | Evita dois donos do mesmo estado e mantém o histórico macro no OS |
| D-02 | O Execution mantém um **status operacional** próprio | Necessário para fila, pausa, diagnóstico e reparo, que o OS não modela |
| D-03 | A OS é admitida na fila já em `RECEBIDA` | Requisito do serviço: o Execution conduz o diagnóstico |
| D-04 | Diagnóstico e início de reparo usam **REST** para o OS | Resposta imediata e validação síncrona da transição |
| D-05 | A finalização usa **evento SQS FIFO** `ExecucaoFinalizada` | Requisito de broker; permite retry/DLQ e não bloqueia o mecânico |
| D-06 | O Execution **não** chama o Supplies | O consumo de peças permanece no OS, que já tem o adapter idempotente |
| D-07 | Prioridade manual `0..9` + FIFO por `entrou_em` | Simples, explicável e suficiente para o projeto acadêmico |
| D-08 | Posição da fila é calculada, não persistida | Evita reordenação concorrente e mantém a leitura consistente |
| D-09 | Pausa é um subestado local (`PAUSADA`) | O OS não possui `PAUSADA`; não faz sentido alterar o status macro |
| D-10 | Mensageria **somente FIFO** (SNS FIFO + SQS FIFO) | Ordem por OS e menor custo/complexidade no LocalStack |
| D-11 | `MessageGroupId = osUuid` na saída | Preserva a ordem dos eventos de uma mesma OS |
| D-12 | Outbox transacional + `processed_events` | Garantia de entrega e idempotência ponta a ponta |
| D-13 | `mecanicoUuid` é UUID opaco | Não existe cadastro de mecânico no Registry |
| D-14 | Autenticação fora de escopo nesta fase | Não há emissor de token no ecossistema; apenas TODO documentado |
| D-15 | Simulação de aprovação disponível em dev/test | Desbloqueia o E2E enquanto o Billing não publica eventos |
| D-16 | Migrations finais por etapa | Padrão adotado pelos demais serviços Mekano |
| D-17 | Sem FK entre bancos | Serviços independentes; referências por UUID |

---

## 2. ADRs

| ADR | Tema |
|---|---|
| [`ADR-001-stack.md`](adr/ADR-001-stack.md) | Java 17 + Quarkus 3.36 + Maven multi-módulo |
| [`ADR-002-postgresql.md`](adr/ADR-002-postgresql.md) | PostgreSQL 16 + Flyway (**substituída pela ADR-009**) |
| [`ADR-009-dynamodb.md`](adr/ADR-009-dynamodb.md) | DynamoDB como banco do Execution |
| [`ADR-003-ownership-execucao-vs-os.md`](adr/ADR-003-ownership-execucao-vs-os.md) | Fronteira Execution x OS |
| [`ADR-004-sqs-localstack.md`](adr/ADR-004-sqs-localstack.md) | SQS/SNS FIFO e LocalStack |
| [`ADR-005-fila-e-prioridade.md`](adr/ADR-005-fila-e-prioridade.md) | Fila, prioridade e posição |
| [`ADR-006-outbox-e-idempotencia.md`](adr/ADR-006-outbox-e-idempotencia.md) | Outbox, `processed_events` e histórico |
| [`ADR-007-finalizacao-assincrona.md`](adr/ADR-007-finalizacao-assincrona.md) | Finalização por evento |
| [`ADR-008-mecanico-sem-cadastro.md`](adr/ADR-008-mecanico-sem-cadastro.md) | Mecânico como UUID opaco |

---

## 3. Riscos

| Risco | Prob. | Impacto | Mitigação |
|---|---|---|---|
| Billing não publica `OrcamentoAprovado` | Alta | Fluxo para em `AGUARDANDO_APROVACAO` | `simular-aprovacao` em dev; ajuste documentado no Billing |
| OS não consome `ExecucaoFinalizada` | Alta | Finalização não confirma | Ajuste documentado no OS; estado `FALHA_FINALIZACAO` + reprocessamento |
| Perda/duplicidade de evento | Média | Estado divergente | Outbox + `processed_events` + dedup ID + guards |
| Eventos fora de ordem | Média | Regressão de estado | FIFO por OS + guards de status + reconciliação |
| Falha do Supplies na finalização | Média | OS não confirma; peça não consumida | OS não deleta a mensagem; DLQ; `FALHA_FINALIZACAO`; reprocessar |
| Concorrência entre mecânicos | Média | Dois iniciam a mesma OS | `@Version` + transição atômica + `422`/`409` |
| `mecanicoUuid` inválido | Baixa | Dados inconsistentes | UUID opaco; validação futura via identidade |
| Divergência OS x Execution | Média | Fila/status errado | `ReconciliacaoJob` + `GET /os/{id}/status` |
| Portas locais conflitantes | Média | Ambiente não sobe | Mapa fixo de portas (ver abaixo) |
| LocalStack duplicado por repo | Média | Assinaturas/filas duplicadas | Um LocalStack compartilhado; init idempotente |
| Falta de autenticação | Alta | Endpoints abertos | Fora de escopo; TODO e roles planejadas |
| Timeout do OS | Média | Comando falha | Retry + circuit breaker + `503` claro |
| Descrição do diagnóstico perdida | Baixa | Histórico incompleto | Persistida no `payload` de `execucao_eventos` |

### 3.1 Mapa de portas local

| Serviço | API | Banco local |
|---|---|---|
| Registry | `8081` | PostgreSQL `5433` |
| Supplies | `8082` | PostgreSQL `5434` |
| OS | `8080` | PostgreSQL `5435` |
| **Execution** | **`8084`** | **DynamoDB (LocalStack `4566`)** |
| Billing | `8083` | PostgreSQL `5437` (ajuste recomendado; hoje usa `5435`) |

> O Billing está configurado em `5435`, a mesma porta do PostgreSQL do OS. O ajuste está
> documentado em `08-conflitos-e-ajustes.md` e no repo do Billing.

---

## 4. Premissas

- O OS publica eventos no SNS FIFO `os-events.fifo` (já implementado).
- O OS possui outbox relay e consumer SQS (já implementados, com flags default `false`).
- O OS aceita `PUT /os/{id}/iniciar-diagnostico`, `/finalizar-diagnostico` e `/iniciar-execucao`.
- O OS consome peças no Supplies ao finalizar a execução (já implementado).
- O Billing será ajustado para publicar `OrcamentoAprovado`/`PagamentoConfirmado` e consumir
  `DiagnosticoFinalizado` (fora desta entrega).
- O Registry não possui cadastro de mecânico (confirmado).

---

## 5. Itens deliberadamente não feitos

- Autenticação e autorização.
- Cadastro/validação de mecânico.
- Cancelamento da OS pelo Execution (o OS é o dono).
- Entrega e pagamento (Billing/OS).
- Chamada direta ao Supplies.
- Deploy em AWS/EKS.
- Interface gráfica.
