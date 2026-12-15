variable "region" {
  description = "AWS region that hosts the table"
  type        = string
  default     = "us-east-1"
}

variable "table_name" {
  description = "Name of the single table holding franchises, branches and products"
  type        = string
  default     = "nequi-franchises"
}

variable "endpoint" {
  description = "DynamoDB endpoint override. Empty means real AWS; set it to http://localhost:4566 for Floci"
  type        = string
  default     = ""
}

variable "access_key" {
  description = "Static access key, only needed for an emulator"
  type        = string
  default     = ""
}

variable "secret_key" {
  description = "Static secret key, only needed for an emulator"
  type        = string
  default     = ""
}

variable "create_table" {
  description = "Set to false when the application bootstraps the table itself (CREATE_TABLE_IF_MISSING=true)"
  type        = bool
  default     = true
}

variable "tags" {
  description = "Extra tags for the table"
  type        = map(string)
  default = {
    project   = "nequi-franchises"
    managedBy = "terraform"
  }
}
