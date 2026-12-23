# Cluster EKS compartilhado (apenas para obter o OIDC issuer do IRSA).
data "aws_eks_cluster" "shared" {
  name = var.eks_cluster_name
}

data "aws_iam_openid_connect_provider" "eks" {
  url = data.aws_eks_cluster.shared.identity[0].oidc[0].issuer
}

# Mensageria do serviço de OS (pré-requisito já provisionado; descoberta por nome, sem SSM, ADR-021)
data "aws_sns_topic" "os_events" {
  name = "${var.os_events_sns_topic_name}.fifo"
}

data "aws_sqs_queue" "os_inbound" {
  name = "${var.os_inbound_sqs_queue_name}.fifo"
}

# Tabelas do Execution (stack terraform/database, aplicado antes), também descobertas por nome.
data "aws_dynamodb_table" "execution" {
  for_each = toset(["execucoes", "execucao_eventos", "outbox_events", "processed_events"])
  name     = "${var.dynamodb_table_prefix}${each.key}"
}
