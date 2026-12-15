output "table_name" {
  description = "Table to point the API at with DYNAMODB_TABLE"
  value       = var.create_table ? aws_dynamodb_table.franchises[0].name : var.table_name
}

output "table_arn" {
  description = "ARN of the provisioned table"
  value       = var.create_table ? aws_dynamodb_table.franchises[0].arn : null
}

output "api_environment" {
  description = "Environment variables the container needs to reach this table"
  value = {
    DYNAMODB_TABLE          = var.create_table ? aws_dynamodb_table.franchises[0].name : var.table_name
    AWS_REGION              = var.region
    AWS_ENDPOINT_URL        = var.endpoint
    CREATE_TABLE_IF_MISSING = "false"
  }
}
