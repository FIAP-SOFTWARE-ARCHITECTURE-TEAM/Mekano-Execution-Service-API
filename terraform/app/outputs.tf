output "irsa_role_arn" {
  description = "ARN da IAM Role (IRSA) do ServiceAccount do Execution no EKS."
  value       = aws_iam_role.execution_service.arn
}

output "k8s_namespace" {
  description = "Namespace Kubernetes esperado na trust policy do IRSA."
  value       = var.k8s_namespace
}

output "k8s_service_account_name" {
  description = "ServiceAccount Kubernetes autorizado a assumir a role IRSA."
  value       = var.k8s_service_account_name
}

output "execution_os_events_queue_url" {
  description = "URL da fila FIFO de entrada (EXECUTION_OS_EVENTS_QUEUE_URL)."
  value       = aws_sqs_queue.execution_os_events.url
}

output "execution_os_events_dlq_url" {
  description = "URL da DLQ (MEKANO_EVENTS_INBOUND_DLQ_URL)."
  value       = aws_sqs_queue.execution_os_events_dlq.url
}

output "os_inbound_queue_url" {
  description = "URL da fila os-inbound.fifo (OS_INBOUND_QUEUE_URL)."
  value       = data.aws_sqs_queue.os_inbound.url
}
