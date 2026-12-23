# Espelha DynamoEsquema/TabelasDynamo (DATA_MODEL §2.5). Alterou lá, altere aqui.
resource "aws_dynamodb_table" "execucoes" {
  name         = "${var.dynamodb_table_prefix}execucoes"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "OS_UUID"

  dynamic "attribute" {
    for_each = toset(["OS_UUID", "FILA_STATUS", "FILA_ORDEM", "STATUS", "ENTROU_EM", "MECANICO_UUID"])
    content {
      name = attribute.value
      type = "S"
    }
  }

  global_secondary_index {
    name            = "gsi_fila"
    hash_key        = "FILA_STATUS"
    range_key       = "FILA_ORDEM"
    projection_type = "ALL"
  }

  global_secondary_index {
    name            = "gsi_status"
    hash_key        = "STATUS"
    range_key       = "ENTROU_EM"
    projection_type = "ALL"
  }

  global_secondary_index {
    name            = "gsi_mecanico"
    hash_key        = "MECANICO_UUID"
    range_key       = "ENTROU_EM"
    projection_type = "ALL"
  }
}

resource "aws_dynamodb_table" "execucao_eventos" {
  name         = "${var.dynamodb_table_prefix}execucao_eventos"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "OS_UUID"
  range_key    = "OCORRIDO_EM_SEQ"

  attribute {
    name = "OS_UUID"
    type = "S"
  }

  attribute {
    name = "OCORRIDO_EM_SEQ"
    type = "S"
  }
}

resource "aws_dynamodb_table" "outbox_events" {
  name         = "${var.dynamodb_table_prefix}outbox_events"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "EVENT_ID"

  attribute {
    name = "EVENT_ID"
    type = "S"
  }

  attribute {
    name = "STATUS_PENDENTE"
    type = "S"
  }

  attribute {
    name = "CREATED_AT"
    type = "S"
  }

  global_secondary_index {
    name            = "gsi_pendentes"
    hash_key        = "STATUS_PENDENTE"
    range_key       = "CREATED_AT"
    projection_type = "ALL"
  }

  ttl {
    attribute_name = "TTL"
    enabled        = true
  }
}

resource "aws_dynamodb_table" "processed_events" {
  name         = "${var.dynamodb_table_prefix}processed_events"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "EVENTO_ID"

  attribute {
    name = "EVENTO_ID"
    type = "S"
  }

  ttl {
    attribute_name = "TTL"
    enabled        = true
  }
}
