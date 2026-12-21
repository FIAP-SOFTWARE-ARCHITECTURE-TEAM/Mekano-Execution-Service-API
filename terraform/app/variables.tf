variable "aws_region" {
  description = "Região AWS onde a infraestrutura compartilhada está provisionada."
  type        = string
  default     = "us-east-1"
}

variable "project_name" {
  description = "Nome do projeto."
  type        = string
  default     = "mekano"
}

variable "service_name" {
  description = "Nome do microserviço."
  type        = string
  default     = "mekano-execution-service"
}

variable "environment" {
  description = "Ambiente de implantação. Este repositório opera somente em prod."
  type        = string
  default     = "prod"

  validation {
    condition     = var.environment == "prod"
    error_message = "Este stack opera somente no ambiente prod."
  }
}

variable "dynamodb_table_prefix" {
  description = "Prefixo dos nomes das tabelas (MEKANO_DYNAMODB_TABLE_PREFIX). Igual nos stacks database e app."
  type        = string
  default     = ""
}

# -----------------------------------------------------------------------------
# Infraestrutura compartilhada (EKS OIDC para IRSA)
# -----------------------------------------------------------------------------
variable "eks_cluster_name" {
  description = "Nome do cluster EKS compartilhado (criado pelo repositório da OS, ADR-021)."
  type        = string
  default     = "mekano-eks"
}

variable "k8s_namespace" {
  description = "Namespace Kubernetes do ServiceAccount (usado na trust policy do IRSA)."
  type        = string
  default     = "mekano"
}

variable "k8s_service_account_name" {
  description = "Nome do ServiceAccount Kubernetes autorizado a assumir a role IRSA."
  type        = string
  default     = "mekano-execution-service"
}

# -----------------------------------------------------------------------------
# Mensageria (fila FIFO própria + integração SNS/SQS com o OS Service)
# -----------------------------------------------------------------------------
variable "sqs_inbound_queue_name" {
  description = "Nome base da fila SQS FIFO de entrada do Execution (eventos da OS)."
  type        = string
  default     = "execution-os-events"
}

variable "sqs_max_receive_count" {
  description = "Tentativas antes da DLQ. Deve ser igual a EXECUTION_SQS_MAX_RECEIVE_COUNT (RN-048)."
  type        = number
  default     = 5
}

variable "os_events_sns_topic_name" {
  description = "Nome base do tópico SNS FIFO publicado pelo serviço de OS."
  type        = string
  default     = "os-events"
}

variable "os_inbound_sqs_queue_name" {
  description = "Nome base da fila SQS FIFO de entrada do serviço de OS."
  type        = string
  default     = "os-inbound"
}

variable "sns_filter_event_types" {
  description = "Tipos de evento da assinatura em os-events.fifo (os tratados pelo OsEventParser)."
  type        = list(string)
  default     = ["OrdemDeServicoCriada", "OsTransitioned", "OSExecucaoIniciada", "OSFinalizada", "OSCancelada"]
}
