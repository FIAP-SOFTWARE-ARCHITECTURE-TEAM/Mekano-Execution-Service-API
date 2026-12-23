output "dynamodb_table_arns" {
  description = "ARNs das tabelas do Execution."
  value = {
    execucoes        = aws_dynamodb_table.execucoes.arn
    execucao_eventos = aws_dynamodb_table.execucao_eventos.arn
    outbox_events    = aws_dynamodb_table.outbox_events.arn
    processed_events = aws_dynamodb_table.processed_events.arn
  }
}
