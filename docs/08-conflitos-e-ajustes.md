# Conflitos e ajustes necessários nos serviços vizinhos

Este documento registra os conflitos identificados entre o escopo do **Execution Service** e o
estado atual dos demais serviços, e o que precisa ser ajustado para o fluxo ponta a ponta
funcionar.

> **Escopo desta entrega:** o Execution documenta os ajustes. As cópias operacionais dos
> ajustes estão em:
>
> - `Mekano-OS-Service-API/docs/ajustes-necessarios-integracao-Execution-Service.md`
> - `Mekano-Billing-Service-API/docs/ajustes-necessarios-integracao-Execution-Service.md`

---

## 1. Resumo

| Serviço | Situação | Bloqueia o fluxo? |
|---|---|---|
| **OS** | Publica eventos e aceita comandos REST, mas **não consome** `ExecucaoFinalizada` | **Sim** (Sprint 3) |
| **Billing** | Não publica nem consome eventos; só grava outbox | **Sim** (aprovação) |
| **Supplies** | Estoque idempotente via REST, sem eventos | Não (o OS é o chamador) |
| **Registry** | Catálogo por REST, sem mecânico | Não (UUID opaco) |

---

## 2. Matriz de conflitos

| # | Conflito | Serviço | Impacto no Execution | Ajuste proposto |
|---|---|---|---|---|
| C1 | O OS já expõe `iniciar-diagnostico`, `finalizar-diagnostico`, `iniciar-execucao` e `finalizar-execucao` | OS | Dois caminhos para a mesma transição | Manter os endpoints; o Execution é a fachada operacional. A UI do mecânico deve chamar o Execution |
| C2 | `OsTransitioned` não tem atributo SNS `statusNovo`; só `eventType` | OS | Consumer precisa ler o corpo e filtrar em memória | Aceitável. Melhoria opcional: publicar `statusNovo` como atributo para filter policy |
| C3 | O OS **não consome** `ExecucaoFinalizada`; `OsInboundSqsConsumer` só trata `OrcamentoAprovado`, `OrcamentoReprovado`, `OrcamentoExpirado` e `PagamentoConfirmado` | OS | Finalização nunca é aplicada; Execution fica em `FINALIZACAO_SOLICITADA` | **Ajuste obrigatório:** adicionar `case "ExecucaoFinalizada"` chamando `finalizarExecucao` e registrar o evento no schema `OsInboundEvent` |
| C4 | `OsInboundSqsConsumer.processarMensagem` é `@Transactional` mas é autoinvocado por `this` | OS | Atomicidade do consumo de `ExecucaoFinalizada` fica comprometida | **Ajuste obrigatório:** extrair bean transacional ou usar `self` injetado |
| C5 | O OS consome peças no Supplies de forma síncrona dentro de `finalizar-execucao` | OS/Supplies | Nenhum (o Execution não deve chamar o Supplies) | Manter. Documentar que o consumo é do OS |
| C6 | O Billing não publica `OrcamentoAprovado`/`OrcamentoReprovado`/`OrcamentoExpirado` e não consome `DiagnosticoFinalizado` | Billing | A fila fica em `AGUARDANDO_APROVACAO` para sempre | **Ajuste obrigatório:** consumer SQS + outbox relay + eventos |
| C7 | O Billing grava `PagamentoConfirmadoEvent` no outbox, mas não publica; o `eventType` não é `PagamentoConfirmado` | Billing | OS não libera entrega | **Ajuste obrigatório:** relay SQS e `eventType = PagamentoConfirmado` |
| C8 | O Billing não expira orçamento em produção (`expirar()` existe, sem job/endpoint) | Billing | OS nunca recebe `OrcamentoExpirado` | **Ajuste obrigatório:** job de expiração + evento |
| C9 | O Billing não expõe `GET /orcamentos?ordemServicoUuid=` | Billing | Consulta externa limitada | **Ajuste sugerido:** listagem por OS |
| C10 | O Billing usa a porta `5435`, a mesma do PostgreSQL do OS | Billing/OS | Conflito no ambiente local | **Ajuste:** mover Billing para `5437` |
| C11 | Não existe cadastro de mecânico no Registry | Registry | `mecanicoUuid` não é validável | Aceitar UUID opaco; documentar identidade futura |
| C12 | O OS não tem status `PAUSADA` | OS | Pausa local não reflete no OS | Manter `PAUSADA` só no Execution; OS permanece `EM_DIAGNOSTICO`/`EM_EXECUCAO` |
| C13 | O OS não persiste a `descricao` do diagnóstico (só publica evento) | OS | Perda de informação | Execution persiste no `execucao_eventos.payload` (implementado na Sprint 2) |
| C14 | O OS proíbe cancelamento em `EM_EXECUCAO` | OS | Cancelamento durante reparo não é possível | Documentar; Execution só reage a `OSCancelada` |
| C15 | `GET /os/filtro` retorna array sem `totalElements` | OS | Reconciliação limitada | Usar `GET /os` quando precisar de total; limitar janela |
| C16 | Não há autenticação serviço-a-serviço (sem emissor de token) | Todos | Execution não chama OS autenticado em `%prod` | Dev: segurança desabilitada. Futuro: `service:execution` |
| C17 | Cada repo tem seu próprio Compose/LocalStack | Infra local | Assinaturas/filas duplicadas | Um LocalStack compartilhado; scripts idempotentes |
| C18 | `OsTransitioned`/`OSFinalizada` podem chegar fora de ordem | OS/Execution | Regressão de estado | Guards de status + FIFO por OS + reconciliação |
| C19 | O monólito debita estoque no **início** da execução; o OS consome no **fim** | Monólito/OS | Mudança de semântica | O OS atual é a referência: consumo na finalização |
| C20 | Se o Billing implementar reserva de estoque no `OrcamentoAprovado`, haverá dupla reserva | Billing/OS/Supplies | Estoque inconsistente | A reserva permanece no OS; o Billing só publica o evento |
| C21 | O OS não publica a `descricaoProblema` em `OsTransitioned` | OS | Reconciliação não atualiza descrição | Usar `OrdemDeServicoCriada` como fonte inicial |
| C22 | O OS não tem endpoint interno; exige JWT com role `mecanico`/`admin` | OS | Chamadas do Execution falham em `%prod` | Futuro token de serviço; em dev segurança desabilitada |
| C23 | Falha do Supplies na finalização mantém a OS em `EM_EXECUCAO` | OS/Supplies | Execution fica aguardando confirmação | OS devolve mensagem à fila/DLQ; Execution aplica timeout → `FALHA_FINALIZACAO` |
| C24 | `OSFinalizada` não informa `statusNovo`; a confirmação depende do tipo do evento | OS | Consumer precisa tratar dois eventos | Tratar `OSFinalizada` e `OsTransitioned(FINALIZADA)` como confirmação |
| C25 | `OrdemDeServicoCriada` não traz prioridade | OS | Fila começa com prioridade default | `PATCH /fila/{osUuid}/prioridade` ou default `5` |

---

## 3. Ajustes no OS Service (detalhe)

Arquivo operacional: `Mekano-OS-Service-API/docs/ajustes-necessarios-integracao-Execution-Service.md`.

### 3.1 Consumir `ExecucaoFinalizada`

No `OsInboundSqsConsumer`:

```java
case "ExecucaoFinalizada" -> osService.finalizarExecucao(
        new FinalizarExecucaoCommand(payload.osUuid(), payload.motivo()));
```

- Adicionar `ExecucaoFinalizada` ao enum do schema `OsInboundEvent`.
- Reaproveitar `FinalizarExecucaoCommand` (a `observacao` pode vir em `motivo` ou em campo
  próprio `observacao`).
- Garantir que o consumo de peças no Supplies continue dentro da transação.
- Em erro, **não** deletar a mensagem (redelivery → DLQ).

### 3.2 Corrigir a transacionalidade do consumer

Extrair o método transacional para um bean separado (ex.: `OsInboundEventHandler`) ou injetar
`self` com `@Inject OsInboundSqsConsumer self`. Sem isso, o `@Transactional` não passa pelo
proxy CDI.

### 3.3 Atributo `statusNovo` (opcional)

Publicar `statusNovo` como atributo SNS em `OsTransitioned` permite filter policy por status e
reduz o volume no Execution. Não é obrigatório.

### 3.4 Endpoints

- Manter os endpoints atuais.
- Documentar que o caminho oficial do mecânico passa pelo Execution.
- Não criar endpoint `/internal` nesta fase; o Execution usa os endpoints públicos.

### 3.5 Porta do banco

O OS usa `5435`. O Billing também. Recomenda-se mover o Billing para `5437`.

---

## 4. Ajustes no Billing Service (detalhe)

Arquivo operacional: `Mekano-Billing-Service-API/docs/ajustes-necessarios-integracao-Execution-Service.md`.

### 4.1 Consumir `DiagnosticoFinalizado`

- Criar fila SQS FIFO `billing-os-events.fifo` + DLQ.
- Assinar o tópico `os-events.fifo` com filter policy `eventType=DiagnosticoFinalizado`.
- Criar orçamento `PENDENTE` a partir dos itens e publicar/enviar para aprovação.
- Idempotência por `eventId` (`processed_events`).

### 4.2 Publicar `OrcamentoAprovado` / `OrcamentoReprovado` / `OrcamentoExpirado`

- Gravar no outbox na mesma transação da mudança de status.
- Relay para `os-inbound.fifo`, `MessageGroupId = osUuid`, `MessageDeduplicationId = eventId`.
- Payload compatível com `OsInboundEvent` (`eventId`, `eventType`, `osUuid`, `orcamentoUuid`).

### 4.3 Publicar `PagamentoConfirmado`

- Ajustar o `eventType` publicado para `PagamentoConfirmado`.
- Incluir `osUuid` também no fluxo de pagamento manual.
- Relay para `os-inbound.fifo`.

### 4.4 Expiração de orçamento

- Job periódico que aplica `expirar()` e publica `OrcamentoExpirado`.
- Sem o job, o OS nunca recebe a expiração.

### 4.5 Consulta por OS

- Expor `GET /api/v4/orcamentos?ordemServicoUuid=...` (o repositório já tem o método).

### 4.6 Porta do banco

- Mover de `5435` para `5437` no `docker-compose.yml`, `.env.example` e README.

---

## 5. Ajustes no Supplies

Nenhum ajuste obrigatório.

- O OS já chama `POST /api/v4/internal/estoque/movimentos` com `RESERVA` e `CONSUMO`.
- O Execution **não** chama o Supplies.
- Recomenda-se apenas documentar que `referenciaUuid` é o `osUuid` e que as chaves de
  idempotência são `os:<osUuid>:<pecaUuid>:CONSUMO` e `...:LIBERACAO`.

---

## 6. Ajustes no Registry

Nenhum ajuste obrigatório para esta entrega.

- O Execution não consulta o Registry.
- O `mecanicoUuid` é opaco.
- Futuro: cadastro de usuários/mecânicos em um serviço de identidade, não no catálogo.

---

## 7. Ordem recomendada de implementação

```text
1. OS: consumir ExecucaoFinalizada + corrigir transacionalidade
2. Billing: consumer DiagnosticoFinalizado + outbox relay
3. Billing: eventos de orçamento e pagamento
4. Billing: job de expiração
5. Infra local: LocalStack compartilhado e portas padronizadas
6. Autenticação de serviço (fase futura)
```

Enquanto os itens 2–3 não estiverem prontos, o Execution pode ser validado com
`POST /execucoes/{osUuid}/simular-aprovacao` (flag `EXECUTION_PERMITIR_SIMULACAO=true`).

---

## 8. Contratos que precisam ser versionados

| Contrato | Dono | Consumidor | Status |
|---|---|---|---|
| `OrdemDeServicoCriada` | OS | Execution | Já existe |
| `OsTransitioned` | OS | Execution | Já existe |
| `OSExecucaoIniciada` | OS | Execution | Já existe |
| `OSFinalizada` | OS | Execution | Já existe |
| `OSCancelada` | OS | Execution | Já existe |
| `ExecucaoFinalizada` | Execution | OS | **A criar no OS** |
| `DiagnosticoFinalizado` | OS | Billing | Já existe no OS; Billing não consome |
| `OrcamentoAprovado` | Billing | OS | **A criar no Billing** |
| `OrcamentoReprovado` | Billing | OS | **A criar no Billing** |
| `OrcamentoExpirado` | Billing | OS | **A criar no Billing** |
| `PagamentoConfirmado` | Billing | OS | Existe no outbox; **publicação pendente** |
