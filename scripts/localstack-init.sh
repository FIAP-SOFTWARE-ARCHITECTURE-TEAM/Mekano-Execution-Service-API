#!/bin/sh
# Provisiona os recursos FIFO usados pelo Mekano Execution Service no LocalStack.
#
# - Garante o tópico SNS FIFO "os-events.fifo" (dono: OS Service) para permitir a assinatura.
# - Cria a fila de entrada do Execution + DLQ e assina o tópico com filter policy.
# - Garante a fila de saída "os-inbound.fifo" + DLQ (consumida pelo OS Service).
#
# O script é idempotente: pode rodar novamente sem duplicar filas nem assinaturas.
set -e

REGION="${AWS_DEFAULT_REGION:-us-east-1}"
ACCOUNT_ID="000000000000"
TOPIC_NAME="os-events.fifo"
IN_QUEUE="execution-os-events.fifo"
IN_DLQ="execution-os-events-dlq.fifo"
OUT_QUEUE="os-inbound.fifo"
OUT_DLQ="os-inbound-dlq.fifo"

IN_DLQ_ARN="arn:aws:sqs:${REGION}:${ACCOUNT_ID}:${IN_DLQ}"
OUT_DLQ_ARN="arn:aws:sqs:${REGION}:${ACCOUNT_ID}:${OUT_DLQ}"

echo "LocalStack: provisionando topologia FIFO do Execution..."

# ---------------------------------------------------------------- tópico SNS
awslocal sns create-topic --name "${TOPIC_NAME}" \
  --attributes FifoTopic=true,ContentBasedDeduplication=true >/dev/null

TOPIC_ARN=$(awslocal sns list-topics \
  --query "Topics[?contains(TopicArn, ':${TOPIC_NAME}')].TopicArn" \
  --output text | head -n 1)

if [ -z "${TOPIC_ARN}" ]; then
  TOPIC_ARN="arn:aws:sns:${REGION}:${ACCOUNT_ID}:${TOPIC_NAME}"
fi

# ---------------------------------------------------------------- DLQs
awslocal sqs create-queue --queue-name "${IN_DLQ}" \
  --attributes FifoQueue=true >/dev/null

awslocal sqs create-queue --queue-name "${OUT_DLQ}" \
  --attributes FifoQueue=true >/dev/null

# ---------------------------------------------------------------- fila de entrada
awslocal sqs create-queue --queue-name "${IN_QUEUE}" \
  --attributes "{\"FifoQueue\":\"true\",\"ContentBasedDeduplication\":\"true\",\"RedrivePolicy\":\"{\\\"deadLetterTargetArn\\\":\\\"${IN_DLQ_ARN}\\\",\\\"maxReceiveCount\\\":\\\"5\\\"}\"}" \
  >/dev/null

# ---------------------------------------------------------------- fila de saída
awslocal sqs create-queue --queue-name "${OUT_QUEUE}" \
  --attributes "{\"FifoQueue\":\"true\",\"ContentBasedDeduplication\":\"true\",\"RedrivePolicy\":\"{\\\"deadLetterTargetArn\\\":\\\"${OUT_DLQ_ARN}\\\",\\\"maxReceiveCount\\\":\\\"5\\\"}\"}" \
  >/dev/null

# ---------------------------------------------------------------- assinatura SNS -> SQS
IN_QUEUE_URL=$(awslocal sqs get-queue-url --queue-name "${IN_QUEUE}" --output text)
IN_QUEUE_ARN=$(awslocal sqs get-queue-attributes \
  --queue-url "${IN_QUEUE_URL}" \
  --attribute-names QueueArn \
  --query 'Attributes.QueueArn' \
  --output text)

EXISTING_SUBSCRIPTION=$(awslocal sns list-subscriptions-by-topic \
  --topic-arn "${TOPIC_ARN}" \
  --query "Subscriptions[?Endpoint=='${IN_QUEUE_ARN}'].SubscriptionArn" \
  --output text)

if [ -z "${EXISTING_SUBSCRIPTION}" ]; then
  awslocal sns subscribe \
    --topic-arn "${TOPIC_ARN}" \
    --protocol sqs \
    --notification-endpoint "${IN_QUEUE_ARN}" \
    --attributes '{"RawMessageDelivery":"true","FilterPolicy":"{\"eventType\":[\"OrdemDeServicoCriada\",\"OsTransitioned\",\"OSExecucaoIniciada\",\"OSFinalizada\",\"OSCancelada\"]}"}' \
    >/dev/null
  echo "LocalStack: assinatura criada para ${IN_QUEUE}."
else
  echo "LocalStack: assinatura já existente para ${IN_QUEUE}."
fi

echo "LocalStack: topologia pronta (${IN_QUEUE}, ${IN_DLQ}, ${OUT_QUEUE}, ${OUT_DLQ})."
