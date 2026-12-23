locals {
  name_prefix          = "${var.service_name}-${var.environment}"
  eks_oidc_issuer_host = replace(data.aws_eks_cluster.shared.identity[0].oidc[0].issuer, "https://", "")
  dynamodb_table_arns  = [for table in data.aws_dynamodb_table.execution : table.arn]
}

data "aws_iam_policy_document" "irsa_assume_role" {
  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRoleWithWebIdentity"]

    principals {
      type        = "Federated"
      identifiers = [data.aws_iam_openid_connect_provider.eks.arn]
    }

    condition {
      test     = "StringEquals"
      variable = "${local.eks_oidc_issuer_host}:aud"
      values   = ["sts.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "${local.eks_oidc_issuer_host}:sub"
      values   = ["system:serviceaccount:${var.k8s_namespace}:${var.k8s_service_account_name}"]
    }
  }
}

resource "aws_iam_role" "execution_service" {
  name               = "${local.name_prefix}-irsa-role"
  assume_role_policy = data.aws_iam_policy_document.irsa_assume_role.json

  tags = {
    Name = "${local.name_prefix}-irsa-role"
  }
}

data "aws_iam_policy_document" "execution_messaging" {
  statement {
    sid    = "AllowConsumeExecutionOsEventsQueue"
    effect = "Allow"
    actions = [
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:GetQueueAttributes",
      "sqs:ChangeMessageVisibility"
    ]
    resources = [aws_sqs_queue.execution_os_events.arn]
  }

  # OsEventSqsConsumer envia mensagem inválida direto à DLQ (RN-047).
  statement {
    sid       = "AllowSendExecutionDlq"
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.execution_os_events_dlq.arn]
  }

  statement {
    sid       = "AllowSendOsInboundQueue"
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [data.aws_sqs_queue.os_inbound.arn]
  }
}

resource "aws_iam_role_policy" "execution_messaging" {
  name   = "${local.name_prefix}-messaging-policy"
  role   = aws_iam_role.execution_service.id
  policy = data.aws_iam_policy_document.execution_messaging.json
}

# As ações de TransactWriteItems são autorizadas pelas ações de item correspondentes.
data "aws_iam_policy_document" "execution_dynamodb" {
  statement {
    sid    = "AllowExecutionTables"
    effect = "Allow"
    actions = [
      "dynamodb:GetItem",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:DeleteItem",
      "dynamodb:ConditionCheckItem",
      "dynamodb:Query",
      "dynamodb:Scan"
    ]
    resources = concat(local.dynamodb_table_arns, [for arn in local.dynamodb_table_arns : "${arn}/index/*"])
  }
}

resource "aws_iam_role_policy" "execution_dynamodb" {
  name   = "${local.name_prefix}-dynamodb-policy"
  role   = aws_iam_role.execution_service.id
  policy = data.aws_iam_policy_document.execution_dynamodb.json
}
