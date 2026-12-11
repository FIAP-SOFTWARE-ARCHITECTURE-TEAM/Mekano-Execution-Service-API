# Escopo — Mekano Execution Service API

## Missão

O Execution Service cuida da **execução e produção** da Ordem de Serviço: organiza a fila
de execução, acompanha o andamento durante diagnóstico e reparos e comunica a finalização
ao OS Service.

## Responsabilidades

1. **Gerenciar a fila de execução da OS**
   - Receber as OS aptas a executar (após aprovação do orçamento, quando aplicável);
   - Definir e manter a ordem de execução;
   - Registrar entrada, início, pausa e saída da fila.

2. **Atualizar status durante diagnóstico e reparos**
   - Registrar transições de estado da execução;
   - Manter histórico auditável de eventos e timestamps;
   - Refletir o andamento para consulta da oficina.

3. **Comunicar finalização ao OS Service**
   - Notificar o `Mekano-OS-Service-API` ao concluir a execução;
   - Garantir entrega confiável (retry/idempotência) da comunicação;
   - Não decidir entrega, pagamento ou cancelamento da OS — isso pertence ao OS/Billing.

## Limites de ownership

**Dentro do Execution:**

- Fila de execução;
- Estado de execução (diagnóstico, reparo, conclusão);
- Histórico de eventos de execução;
- Contratos de integração com o OS Service.

**Fora do Execution:**

| Contexto | Dono |
|---|---|
| Ciclo de vida e status macro da OS | `Mekano-OS-Service-API` |
| Orçamento e pagamento | `Mekano-Billing-Service-API` |
| Clientes, veículos, peças e serviços | `Mekano-Registry-Service-API` |
| Estoque, compras e NF de entrada | `Mekano-Supplies-Purchase-Request-Service-API` |

## Decisões de fronteira

- O Execution referencia recursos externos por UUID (`osUuid`, `clienteUuid`, `veiculoUuid`);
  não há chave estrangeira entre bancos de serviços distintos.
- A comunicação com o OS Service deve ser explícita (REST e/ou eventos) e documentada
  antes da implementação dos casos de uso.
- O banco é exclusivo (`mekano_execution`) e resetável no ambiente local.

## Fora do escopo desta etapa

- Implementação de endpoints de negócio;
- Migrations e modelo de dados;
- Mensageria e outbox;
- Autenticação/autorização;
- Deploy em AWS/EKS.

Esses itens entram nas etapas seguintes, cada uma em sua branch e PR.
