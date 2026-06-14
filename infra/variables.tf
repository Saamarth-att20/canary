variable "env" {
  description = "Deployment environment (dev | staging | prod)."
  type        = string
  default     = "dev"
}

variable "region" {
  description = "AWS region."
  type        = string
  default     = "us-east-1"
}

variable "dashboard_domain" {
  description = "Domain to host the dashboard. Empty string skips ACM/Route53 wiring."
  type        = string
  default     = ""
}

variable "alert_email" {
  description = "Email for CloudWatch alarms on the ingestion pipeline."
  type        = string
  default     = ""
}
