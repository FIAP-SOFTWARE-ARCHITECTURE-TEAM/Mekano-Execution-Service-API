# Escopo — Mekano Execution Service API

## Missão

O Execution Service cuida da **execução e produção** da Ordem de Serviço. Ele materializa a
**fila de execução**, acompanha o trabalho de **diagnóstico** e **reparo** e **comunica a
finalização ao OS Service**.

O serviço nasce para preencher uma lacuna do ecossistema: nem o monólito nem o OS Service
possuem uma fila de execução real. No monólito, a "fila" é apenas uma listagem ordenada por
`CASE status`; não existe entidade de fila, prioridade, atribuição de mecânico nem histórico
operacional de execução.

## Responsabilidades

1. **Gerenciar a fila de execução da OS**
   - Admitir a OS assim que ela é criada (`RECEBIDA`);
   - Ordenar por prioridade e, dentro da mesma prioridade, por ordem de entrada (FIFO);
   - Registrar entrada, início, pausa, retomada, saída e cancelamento;
   - Permitir ajuste manual de prioridade e atribuição de mecânico.

2. **Atualizar o andamento durante diagnóstico e reparos**
   - Conduzir o diagnóstico (início, conclusão e itens diagnosticados);
   - Conduzir o reparo (início, pausa, retomada e conclusão);
   - Manter histórico auditável de todos os eventos e timestamps;
   - Solicitar ao OS as transições do `StatusOS` correspondentes.

3. **Comunicar a finalização ao OS Service**
   - Publicar o evento `ExecucaoFinalizada` em SQS FIFO;
   - Garantir entrega confiável com outbox transacional, retry e idempotência;
   - Acompanhar a confirmação do OS (`OSFinalizada`/`OsTransitioned`) e tratar falhas.

## Limites de ownership

**Dentro do Execution:**

- Fila de execução, prioridade e posição;
- Status operacional (diagnóstico, reparo, pausa, finalização);
- Histórico de eventos de execução;
- Contratos de integração (REST e eventos) com o OS Service.

**Fora do Execution:**

| Contexto | Dono |
|---|---|
| Abertura da OS, `StatusOS`, histórico macro e consulta de status | `Mekano-OS-Service-API` |
| Orçamento, aprovação, pagamento e Mercado Pago | `Mekano-Billing-Service-API` |
| Clientes, veículos, peças e serviços (catálogo) | `Mekano-Registry-Service-API` |
| Estoque, reserva, consumo, compras e NF de entrada | `Mekano-Supplies-Purchase-Request-Service-API` |

## Decisões de fronteira

1. **O Execution não altera o banco do OS.** Toda transição do `StatusOS` é solicitada por
   REST (diagnóstico/início de reparo) ou por evento (finalização), e aplicada pelo OS.
2. **O Execution não chama o Supplies.** O consumo de peças na finalização continua dentro do
   caso de uso do OS, que já possui o adapter idempotente de estoque. O Execution apenas
   referencia a OS por UUID.
3. **O Execution não cria orçamento nem processa pagamento.** Ele aguarda o OS chegar a
   `AGUARDANDO_EXECUCAO` após a aprovação no Billing.
4. **A pausa é um subestado local.** O OS não possui status `PAUSADA`; durante a pausa o OS
   permanece em `EM_DIAGNOSTICO` ou `EM_EXECUCAO`.
5. **Referências externas são UUIDs opacos**, sem chave estrangeira entre bancos.
6. **Mecânico é um UUID opaco.** Não existe cadastro de mecânico no Registry; a identidade
   será definida em um serviço de identidade futuro (ver `adr/ADR-008-mecanico-sem-cadastro.md`).
7. **Mensageria apenas FIFO**, com `MessageGroupId` por OS para preservar a ordem dos eventos
   de uma mesma ordem de serviço.

## Fluxo macro

```text
OS criada (RECEBIDA)
  → Execution admite na fila (AGUARDANDO_DIAGNOSTICO)
  → Execution inicia diagnóstico (REST no OS)
  → Execution finaliza diagnóstico (REST no OS) e aguarda aprovação
  → Billing aprova orçamento (evento para o OS)
  → OS fica AGUARDANDO_EXECUCAO (evento OsTransitioned)
  → Execution reenfileira para reparo (AGUARDANDO_REPARO)
  → Execution inicia reparo (REST no OS)
  → Execution finaliza (evento ExecucaoFinalizada)
  → OS consome peças no Supplies, fica FINALIZADA e confirma (OSFinalizada)
  → Execution marca FINALIZADA
```

O detalhamento está em [`01-arquitetura.md`](01-arquitetura.md) e
[`events/README.md`](events/README.md).

## Fora do escopo desta entrega (Sprint 0)

- Implementação de endpoints e regras de negócio;
- Migrations e modelo físico;
- Consumer SQS, outbox relay e jobs;
- Autenticação/autorização (apenas TODO documentado);
- Deploy em AWS/EKS.

Esses itens entram nos Sprints 1 a 4, cada um em sua branch e PR. Os ajustes necessários
nos serviços vizinhos estão em [`08-conflitos-e-ajustes.md`](08-conflitos-e-ajustes.md).
