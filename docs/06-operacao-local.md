# Operação local — Mekano Execution Service API

---

## 1. Pré-requisitos

| Item | Versão |
|---|---|
| Java | 17 |
| Docker Desktop | com Compose v2 |
| Maven Wrapper | `./mvnw` / `mvnw.cmd` |
| Newman (opcional, Sprint 5) | `npm install -g newman` |

---

## 2. Subir tudo com Docker Compose

```bash
cp .env.example .env
docker compose up -d --build --wait
```

Serviços:

| Serviço | Container | Porta | Descrição |
|---|---|---|---|
| (removido) | - | - | O PostgreSQL foi substituído por DynamoDB no LocalStack (porta 4566) |
| `localstack` | `execution-localstack` | `4566` | SNS/SQS/DynamoDB emulados |
| `execution-api` | `execution-api` | `8084` | API Quarkus |

URLs:

- API: `http://localhost:8084/api/v1`
- Swagger UI: `http://localhost:8084/q/swagger-ui`
- OpenAPI: `http://localhost:8084/q/openapi`
- Health: `http://localhost:8084/q/health`
- Métricas: `http://localhost:8084/q/metrics`
- LocalStack: `http://localhost:4566`

---

## 3. LocalStack e mensageria

O script `scripts/localstack-init.sh` roda automaticamente quando o LocalStack fica pronto
(`/etc/localstack/init/ready.d/`). Ele é **idempotente** e cria:

| Recurso | Nome | Uso |
|---|---|---|
| Tópico SNS FIFO | `os-events.fifo` | Criado pelo OS; o script garante a existência |
| Fila SQS FIFO | `execution-os-events.fifo` | Entrada de eventos do OS |
| DLQ SQS FIFO | `execution-os-events-dlq.fifo` | Redrive após 5 recebimentos |
| Assinatura | `execution-os-events.fifo` → `os-events.fifo` | Filter policy por `eventType` |
| Fila SQS FIFO | `os-inbound.fifo` | Saída `ExecucaoFinalizada` |
| DLQ SQS FIFO | `os-inbound-dlq.fifo` | Redrive do OS |

### 3.1 Verificar recursos

```bash
docker exec execution-localstack awslocal sns list-topics
docker exec execution-localstack awslocal sqs list-queues
docker exec execution-localstack awslocal sns list-subscriptions-by-topic \
  --topic-arn arn:aws:sns:us-east-1:000000000000:os-events.fifo
```

### 3.2 Inspecionar mensagens

```bash
# fila de entrada do Execution
docker exec execution-localstack awslocal sqs receive-message \
  --queue-url http://localhost:4566/000000000000/execution-os-events.fifo \
  --max-number-of-messages 10 --wait-time-seconds 1

# fila de saída para o OS
docker exec execution-localstack awslocal sqs receive-message \
  --queue-url http://localhost:4566/000000000000/os-inbound.fifo \
  --max-number-of-messages 10 --wait-time-seconds 1
```

> `receive-message` **não** remove a mensagem; ela volta após o visibility timeout. Use
> `--visibility-timeout 0` para devolver imediatamente em inspeções.

### 3.3 Simular evento de criação de OS

```bash
docker exec execution-localstack awslocal sqs send-message \
  --queue-url http://localhost:4566/000000000000/execution-os-events.fifo \
  --message-group-id 77777777-7777-7777-7777-777777777777 \
  --message-deduplication-id 00000000-0000-0000-0000-000000000001 \
  --message-attributes '{"eventType":{"DataType":"String","StringValue":"OrdemDeServicoCriada"}}' \
  --message-body '{
    "eventId":"00000000-0000-0000-0000-000000000001",
    "eventType":"OrdemDeServicoCriada",
    "version":"1.0",
    "osUuid":"77777777-7777-7777-7777-777777777777",
    "clienteUuid":"11111111-1111-1111-1111-111111111111",
    "veiculoUuid":"22222222-2222-2222-2222-222222222222",
    "descricaoProblema":"Ruído ao frear",
    "occurredAt":"2026-12-12T14:48:00"
  }'
```

> Para que o consumer processe, a flag `EXECUTION_SQS_CONSUMER_ENABLED` precisa estar `true`.

---

## 4. Rodar a API em modo dev (fora do Docker)

```bash
docker compose up -d execution-db localstack
./mvnw quarkus:dev -pl execution-rest -am
```

No Windows:

```powershell
docker compose up -d execution-db localstack
.\mvnw.cmd quarkus:dev -pl execution-rest -am
```

Configuração local necessária:

```bash
export AWS_ENDPOINT_OVERRIDE=http://localhost:4566
export AWS_ACCESS_KEY_ID=test
export AWS_SECRET_ACCESS_KEY=test
export AWS_REGION=us-east-1
export EXECUTION_OS_EVENTS_QUEUE_URL=http://localhost:4566/000000000000/execution-os-events.fifo
export OS_INBOUND_QUEUE_URL=http://localhost:4566/000000000000/os-inbound.fifo
export EXECUTION_SQS_CONSUMER_ENABLED=true
export EXECUTION_OUTBOX_RELAY_ENABLED=true
```

O perfil `%dev` já aponta o endpoint SQS para `http://localhost:4566` e usa credenciais
estáticas de teste.

---

## 5. Banco de dados local (DynamoDB)

O Execution usa **DynamoDB** (ADR-009). No Compose, o banco é o DynamoDB emulado pelo LocalStack
(`http://localhost:4566`, região `us-east-1`, credenciais estáticas `test`/`test`). Não há PostgreSQL,
Flyway nem DBeaver neste serviço. As tabelas (`execucoes`, `execucao_eventos`, `outbox_events`,
`processed_events`) são criadas na subida com `EXECUTION_DYNAMODB_CRIAR_TABELAS=true` (padrão em `%dev`/`%test`).
Nos testes automatizados, o DynamoDB Local roda em processo (sem Docker).

Consultas úteis com a AWS CLI apontada para o LocalStack:

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
EP=http://localhost:4566

# tabelas existentes
aws --endpoint-url $EP dynamodb list-tables

# fila atual (uma partição do gsi_fila; repita para cada FILA_STATUS)
aws --endpoint-url $EP dynamodb query --table-name execucoes --index-name gsi_fila \
  --key-condition-expression "FILA_STATUS = :s" \
  --expression-attribute-values '{":s":{"S":"AGUARDANDO_REPARO"}}'

# histórico de uma OS
aws --endpoint-url $EP dynamodb query --table-name execucao_eventos \
  --key-condition-expression "OS_UUID = :o" --no-scan-index-forward \
  --expression-attribute-values '{":o":{"S":"77777777-7777-7777-7777-777777777777"}}'

# outbox pendente
aws --endpoint-url $EP dynamodb query --table-name outbox_events --index-name gsi_pendentes \
  --key-condition-expression "STATUS_PENDENTE = :p" \
  --expression-attribute-values '{":p":{"S":"PENDING"}}'
```

---

## 6. Variáveis de ambiente

| Variável | Default | Descrição |
|---|---|---|
| `DYNAMODB_ENDPOINT_OVERRIDE` | vazio (`%dev`: `http://localhost:4566`) | Endpoint do DynamoDB (LocalStack) |
| `EXECUTION_API_PORT` | `8084` | Porta exposta da API |
| `EXECUTION_HTTP_PORT` | `8084` | Porta HTTP interna do Quarkus |
| `OS_SERVICE_URL` | `http://localhost:8080` | URL do OS Service |
| `AWS_ENDPOINT_OVERRIDE` | vazio (`%dev`: `http://localhost:4566`) | Endpoint LocalStack |
| `AWS_REGION` | `us-east-1` | Região |
| `EXECUTION_OS_EVENTS_QUEUE_URL` | vazio | Fila de entrada |
| `OS_INBOUND_QUEUE_URL` | vazio | Fila de saída para o OS |
| `EXECUTION_SQS_CONSUMER_ENABLED` | `false` | Liga o consumer |
| `EXECUTION_OUTBOX_RELAY_ENABLED` | `false` | Liga o relay |
| `EXECUTION_PERMITIR_SIMULACAO` | `true` | Habilita `simular-aprovacao` |
| `MEKANO_JWT_PUBLIC_KEY` / `MEKANO_JWT_PUBLIC_KEY_LOCATION` | vazio | Chave pública EdDSA (PEM) para validar o JWT; sem ela todo token é recusado (401) |
| `MEKANO_JWT_ISSUER` / `MEKANO_JWT_AUDIENCE` | `mekano-api` | Emissor e audiência exigidos no JWT |
| `MEKANO_AUTH_URL` | `http://localhost:8090` | URL da função de login (`POST /auth/token/servico`) |
| `MEKANO_AUTH_SERVICE_ID` | `execution` | Identificador do serviço no login de serviço |
| `MEKANO_AUTH_SERVICE_SECRET` | vazio | Segredo do serviço (Secrets Manager ou Secret do cluster; nunca no repositório) |
| `EXECUTION_CORS_ORIGINS` | vazio (`%dev`: localhost:3000 e 4200) | Origens CORS permitidas |

---

## 7. Reset

```bash
# remove banco e filas locais
docker compose down -v
docker compose up -d --build --wait
```

> `docker compose down -v` é destrutivo e remove **apenas** os volumes deste projeto.
> Filas do LocalStack também são recriadas pelo script de init.

---

## 8. Troubleshooting

| Sintoma | Causa provável | Solução |
|---|---|---|
| API não sobe | banco ainda inicializando | aguardar `execution-db` healthy |
| `Connection refused localhost:4566` | LocalStack não subiu | `docker compose up -d localstack` |
| Consumer não processa | flag `EXECUTION_SQS_CONSUMER_ENABLED=false` | habilitar no `.env` |
| Eventos não chegam | assinatura SNS ausente | rodar `scripts/localstack-init.sh` novamente |
| Mensagem na DLQ | erro de processamento | inspecionar logs e `last_error` no outbox |
| `403` em `simular-aprovacao` | flag desabilitada | `EXECUTION_PERMITIR_SIMULACAO=true` |
| `503` ao chamar o OS | OS fora do ar ou URL errada | validar `OS_SERVICE_URL` |
| Porta 8084 ocupada | outro processo | alterar `EXECUTION_API_PORT` |

### 8.1 Logs

```bash
docker compose logs -f execution-api
docker compose logs -f localstack
docker compose logs -f execution-db
```

### 8.2 Health

```bash
curl http://localhost:8084/q/health/ready
curl http://localhost:8084/q/health/live
```
