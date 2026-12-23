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
