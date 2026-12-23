# Terraform do Mekano Execution

Somente `prod` (ADR-021). Rede, cluster EKS, tópico `os-events.fifo` e fila `os-inbound.fifo` são criados
pelo repositório da OS e descobertos aqui por nome, sem SSM.

| Stack | Conteúdo |
|-------|----------|
| `database/` | 4 tabelas DynamoDB, índices e TTL |
| `app/` | fila `execution-os-events.fifo`, DLQ, redrive, policy, assinatura SNS e role IRSA |

Ordem: stacks da OS, depois `database/`, depois `app/`. Em cada stack:

```bash
cp backend.hcl.example backend.hcl
terraform init -backend-config=backend.hcl
terraform plan
terraform apply
```

Se usar `dynamodb_table_prefix`, informe o mesmo valor nos dois stacks e em `MEKANO_DYNAMODB_TABLE_PREFIX`.

## Saídas de `app/` para o deploy

| Output | Uso no pod |
|--------|------------|
| `execution_os_events_queue_url` | `EXECUTION_OS_EVENTS_QUEUE_URL` |
| `execution_os_events_dlq_url` | `MEKANO_EVENTS_INBOUND_DLQ_URL` |
| `os_inbound_queue_url` | `OS_INBOUND_QUEUE_URL` |
| `irsa_role_arn` | anotação `eks.amazonaws.com/role-arn` do ServiceAccount `mekano-execution-service` |

O pod também precisa de `EXECUTION_SQS_CONSUMER_ENABLED=true` e `EXECUTION_OUTBOX_RELAY_ENABLED=true`.
O deploy é feito por `.github/workflows/cd.yml` com os manifestos de `k8s/` (ver seção Deploy do README da raiz).
