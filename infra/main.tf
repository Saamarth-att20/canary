################################################################################
# Canary — AWS infrastructure
#
# Stacks up:
#   - DynamoDB tables (Signals, RiskScores, Services, Alerts, ServiceMappings)
#   - SQS queue + DLQ for async ingestion
#   - Secrets Manager entry per tenant webhook secret
#   - S3 bucket + CloudFront distribution for the React dashboard
#   - IAM role for the backend (ECS task or Lambda)
#
# All resources are tagged with {Project=canary, Env=var.env} for cost tracking.
#
# @author Saamarth Attray
################################################################################

terraform {
  required_version = ">= 1.5"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.region
  default_tags {
    tags = {
      Project = "canary"
      Env     = var.env
      Managed = "terraform"
    }
  }
}

locals {
  name_prefix = "canary-${var.env}"
}
