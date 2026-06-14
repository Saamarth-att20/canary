################################################################################
# IAM — execution role for the backend (ECS task or Lambda).
#
# The role is least-privilege: it can read/write the four canary tables, read
# tenant secrets from Secrets Manager, and send/receive on the ingestion queue.
# Nothing else.
################################################################################

data "aws_iam_policy_document" "backend_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com", "lambda.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "backend" {
  name               = "${local.name_prefix}-backend"
  assume_role_policy = data.aws_iam_policy_document.backend_assume.json
}

data "aws_iam_policy_document" "backend_permissions" {
  statement {
    sid    = "DynamoTables"
    effect = "Allow"
    actions = [
      "dynamodb:GetItem",
      "dynamodb:BatchGetItem",
      "dynamodb:Query",
      "dynamodb:Scan",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:DeleteItem",
      "dynamodb:BatchWriteItem"
    ]
    resources = [
      aws_dynamodb_table.signals.arn,
      aws_dynamodb_table.risk_scores.arn,
      aws_dynamodb_table.services.arn,
      aws_dynamodb_table.alerts.arn,
      aws_dynamodb_table.service_mappings.arn,
      "${aws_dynamodb_table.alerts.arn}/index/*"
    ]
  }

  statement {
    sid    = "TenantSecrets"
    effect = "Allow"
    actions = [
      "secretsmanager:GetSecretValue",
      "secretsmanager:DescribeSecret"
    ]
    resources = [
      "arn:aws:secretsmanager:${var.region}:*:secret:${local.name_prefix}/tenants/*"
    ]
  }

  statement {
    sid    = "Ingestion"
    effect = "Allow"
    actions = [
      "sqs:SendMessage",
      "sqs:ReceiveMessage",
      "sqs:DeleteMessage",
      "sqs:GetQueueAttributes"
    ]
    resources = [
      aws_sqs_queue.ingestion.arn,
      aws_sqs_queue.ingestion_dlq.arn
    ]
  }

  statement {
    sid    = "CloudWatchLogs"
    effect = "Allow"
    actions = [
      "logs:CreateLogStream",
      "logs:PutLogEvents",
      "logs:CreateLogGroup"
    ]
    resources = ["arn:aws:logs:${var.region}:*:log-group:/canary/*"]
  }
}

resource "aws_iam_policy" "backend" {
  name   = "${local.name_prefix}-backend"
  policy = data.aws_iam_policy_document.backend_permissions.json
}

resource "aws_iam_role_policy_attachment" "backend" {
  role       = aws_iam_role.backend.name
  policy_arn = aws_iam_policy.backend.arn
}
