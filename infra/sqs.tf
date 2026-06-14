################################################################################
# SQS — webhook ingestion queue with a dead-letter for poison messages.
#
# The backend can run in two shapes:
#   1. Monolithic Spring Boot: receives the webhook AND processes inline (small tenants).
#   2. Split: webhook receiver pushes to SQS, a separate consumer (Lambda or
#      another Spring Boot worker) drains and processes asynchronously.
#
# In production the split is the default. The queue lives here either way.
################################################################################

resource "aws_sqs_queue" "ingestion_dlq" {
  name                      = "${local.name_prefix}-ingestion-dlq"
  message_retention_seconds = 1209600 # 14 days
  sqs_managed_sse_enabled   = true
}

resource "aws_sqs_queue" "ingestion" {
  name                       = "${local.name_prefix}-ingestion"
  visibility_timeout_seconds = 60
  message_retention_seconds  = 345600 # 4 days
  receive_wait_time_seconds  = 10     # long polling
  sqs_managed_sse_enabled    = true

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.ingestion_dlq.arn
    maxReceiveCount     = 5
  })
}

# CloudWatch alarm on DLQ depth — anything in here means processing failed
# repeatedly and a human should look.
resource "aws_cloudwatch_metric_alarm" "dlq_not_empty" {
  count               = var.alert_email == "" ? 0 : 1
  alarm_name          = "${local.name_prefix}-ingestion-dlq-not-empty"
  comparison_operator = "GreaterThanThreshold"
  evaluation_periods  = 1
  metric_name         = "ApproximateNumberOfMessagesVisible"
  namespace           = "AWS/SQS"
  period              = 60
  statistic           = "Maximum"
  threshold           = 0
  alarm_description   = "Ingestion DLQ has messages — failed signal processing."
  alarm_actions       = [aws_sns_topic.ops_alerts[0].arn]
  dimensions = {
    QueueName = aws_sqs_queue.ingestion_dlq.name
  }
}

resource "aws_sns_topic" "ops_alerts" {
  count = var.alert_email == "" ? 0 : 1
  name  = "${local.name_prefix}-ops-alerts"
}

resource "aws_sns_topic_subscription" "ops_email" {
  count     = var.alert_email == "" ? 0 : 1
  topic_arn = aws_sns_topic.ops_alerts[0].arn
  protocol  = "email"
  endpoint  = var.alert_email
}
