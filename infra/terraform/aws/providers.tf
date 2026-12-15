terraform {
  required_version = ">= 1.5.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

# Real AWS by default. Point `endpoint` at Floci/LocalStack to provision the same
# table locally, e.g.:
#
#   terraform apply -var 'endpoint=http://localhost:4566' \
#                   -var 'access_key=test' -var 'secret_key=test'
provider "aws" {
  region                      = var.region
  access_key                  = var.access_key
  secret_key                  = var.secret_key
  skip_credentials_validation = var.endpoint != "" ? true : null
  skip_requesting_account_id  = var.endpoint != "" ? true : null
  skip_metadata_api_check     = var.endpoint != "" ? true : null

  dynamic "endpoints" {
    for_each = var.endpoint == "" ? [] : [var.endpoint]
    content {
      dynamodb = endpoints.value
    }
  }
}
