################################################################################
# DynamoDB tables.
#
# All tables use PAY_PER_REQUEST so cost scales with usage (good fit for the
# bursty webhook traffic profile). Point-in-time recovery is on across the board.
################################################################################

resource "aws_dynamodb_table" "signals" {
  name         = "${local.name_prefix}-signals"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"
  range_key    = "sk"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "sk"
    type = "S"
  }

  # TTL on raw signals: 90 days. Aggregations live in the RiskScores table.
  ttl {
    attribute_name = "expiresAt"
    enabled        = true
  }

  point_in_time_recovery {
    enabled = true
  }

  server_side_encryption {
    enabled = true
  }
}

resource "aws_dynamodb_table" "risk_scores" {
  name         = "${local.name_prefix}-risk-scores"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"
  range_key    = "sk"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "sk"
    type = "S"
  }

  point_in_time_recovery {
    enabled = true
  }

  server_side_encryption {
    enabled = true
  }
}

resource "aws_dynamodb_table" "services" {
  name         = "${local.name_prefix}-services"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "tenantId"
  range_key    = "serviceId"

  attribute {
    name = "tenantId"
    type = "S"
  }
  attribute {
    name = "serviceId"
    type = "S"
  }

  point_in_time_recovery {
    enabled = true
  }

  server_side_encryption {
    enabled = true
  }
}

resource "aws_dynamodb_table" "alerts" {
  name         = "${local.name_prefix}-alerts"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"
  range_key    = "sk"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "sk"
    type = "S"
  }
  attribute {
    name = "resolved"
    type = "S"
  }

  # GSI for "show me open alerts" — common dashboard query.
  global_secondary_index {
    name            = "open-alerts"
    hash_key        = "pk"
    range_key       = "resolved"
    projection_type = "ALL"
  }

  point_in_time_recovery {
    enabled = true
  }

  server_side_encryption {
    enabled = true
  }
}

resource "aws_dynamodb_table" "service_mappings" {
  name         = "${local.name_prefix}-service-mappings"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "pk"  # tenantId#source
  range_key    = "externalId"

  attribute {
    name = "pk"
    type = "S"
  }
  attribute {
    name = "externalId"
    type = "S"
  }

  server_side_encryption {
    enabled = true
  }
}
