variable "tenancy_ocid" {
  description = "OCID of the OCI tenancy"
  type        = string
  default     = ""
}

variable "compartment_id" {
  description = "Compartment that owns the resources. Defaults to the tenancy root"
  type        = string
  default     = ""
}

variable "user_ocid" {
  description = "API user OCID (empty to rely on OCI_USER or ~/.oci/config)"
  type        = string
  default     = ""
}

variable "fingerprint" {
  description = "API key fingerprint (empty to rely on OCI_FINGERPRINT or ~/.oci/config)"
  type        = string
  default     = ""
}

variable "private_key_path" {
  description = "Path to the API private key (empty to rely on OCI_PRIVATE_KEY_PATH or ~/.oci/config)"
  type        = string
  default     = ""
}

variable "region" {
  description = "OCI region"
  type        = string
  default     = "us-ashburn-1"
}

variable "ssh_public_key" {
  description = "Public key authorised on the instance (required)"
  type        = string
  default     = ""
}

variable "app_cidr" {
  description = "CIDR allowed to reach the API port"
  type        = string
  default     = "0.0.0.0/0"
}

variable "ssh_cidr" {
  description = "CIDR allowed to reach SSH. Narrow it before applying"
  type        = string
  default     = "0.0.0.0/0"
}

variable "app_port" {
  description = "Public port of the API"
  type        = number
  default     = 8080
}

variable "app_image" {
  description = "Container image of the API, e.g. fra.ocir.io/<tenancy>/nequi/franchises-api:1.0.0"
  type        = string
  default     = "nequi/franchises-api:1.0.0"
}

variable "store_image" {
  description = "DynamoDB-compatible image used as persistence on the host"
  type        = string
  default     = "amazon/dynamodb-local:2.5.3"
}

variable "instance_shape" {
  description = "Shape of the host. VM.Standard.A1.Flex and VM.Standard.E2.1.Micro are Always Free"
  type        = string
  default     = "VM.Standard.A1.Flex"
}

variable "instance_ocpus" {
  description = "OCPU count (flexible shapes only)"
  type        = number
  default     = 1
}

variable "instance_memory_gb" {
  description = "Memory in GB (flexible shapes only)"
  type        = number
  default     = 6
}

variable "fault_domain" {
  description = "Fault domain inside the availability domain"
  type        = string
  default     = "FAULT-DOMAIN-1"
}

variable "operating_system" {
  description = "Image operating system looked up in the OCI registry"
  type        = string
  default     = "Canonical Ubuntu"
}

variable "operating_system_version" {
  description = "Image operating system version"
  type        = string
  default     = "22.04"
}
