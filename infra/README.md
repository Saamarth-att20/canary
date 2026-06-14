# Canary Infrastructure

Terraform stack for Canary on AWS.

## What gets created

- **DynamoDB** — 5 tables: `signals`, `risk-scores`, `services`, `alerts`, `service-mappings`. All PAY_PER_REQUEST, PITR on, SSE on.
- **SQS** — ingestion queue + dead-letter queue. Optional CloudWatch alarm wired to SNS email if `alert_email` is set.
- **S3 + CloudFront** — origin bucket (private, OAC-protected) and distribution for the dashboard. SPA fallback returns `index.html` on 404/403 so React Router works.
- **IAM** — least-privilege role for the backend (ECS or Lambda).

## Usage

```bash
cd infra
terraform init
terraform plan -var env=dev
terraform apply -var env=dev -var alert_email=ops@example.com
```

For production:

```bash
terraform apply \
  -var env=prod \
  -var region=us-east-1 \
  -var alert_email=ops@canary.dev \
  -var dashboard_domain=app.canary.dev
```

## State backend

For real deployments, configure a remote backend (S3 + DynamoDB locking) by adding `backend.tf`:

```hcl
terraform {
  backend "s3" {
    bucket         = "canary-terraform-state"
    key            = "canary/prod/terraform.tfstate"
    region         = "us-east-1"
    dynamodb_table = "canary-terraform-locks"
    encrypt        = true
  }
}
```

This file is intentionally not checked in so each deployment owns its state bucket.

## Tenant secret provisioning

Tenant webhook secrets are not managed by Terraform — they're created on demand by the onboarding flow, one Secrets Manager entry per tenant under `${name_prefix}/tenants/${tenantId}/*`. The IAM policy in `iam.tf` already grants read access to that path.
