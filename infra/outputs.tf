output "dashboard_url" {
  description = "CloudFront URL for the Canary dashboard."
  value       = "https://${aws_cloudfront_distribution.dashboard.domain_name}"
}

output "dashboard_bucket" {
  description = "S3 bucket the frontend bundle uploads to."
  value       = aws_s3_bucket.dashboard.id
}

output "cloudfront_distribution_id" {
  description = "CloudFront distribution id (used for cache invalidations on deploy)."
  value       = aws_cloudfront_distribution.dashboard.id
}

output "ingestion_queue_url" {
  description = "SQS queue URL for the backend to publish to."
  value       = aws_sqs_queue.ingestion.url
}

output "ingestion_dlq_url" {
  description = "Dead-letter queue for failed signal processing."
  value       = aws_sqs_queue.ingestion_dlq.url
}

output "backend_role_arn" {
  description = "IAM role ARN to attach to the backend task/function."
  value       = aws_iam_role.backend.arn
}

output "dynamodb_tables" {
  description = "Map of logical table names to created table names."
  value = {
    signals          = aws_dynamodb_table.signals.name
    risk_scores      = aws_dynamodb_table.risk_scores.name
    services         = aws_dynamodb_table.services.name
    alerts           = aws_dynamodb_table.alerts.name
    service_mappings = aws_dynamodb_table.service_mappings.name
  }
}
