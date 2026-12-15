terraform {
  required_version = ">= 1.5.0"

  required_providers {
    oci = {
      source  = "oracle/oci"
      version = ">= 5.0, < 7.0"
    }
  }
}

# The OCI provider reads the usual API-key variables from the environment:
#   TF_VAR_tenancy_ocid / TF_VAR_compartment_id  (or the variables below)
#   OCI_USER, OCI_FINGERPRINT, OCI_PRIVATE_KEY_PATH, OCI_REGION
# or from ~/.oci/config when OCI_CONFIG_FILE / OCI_CONFIG_PROFILE are set.
provider "oci" {
  tenancy_ocid     = var.tenancy_ocid
  user_ocid        = var.user_ocid
  fingerprint      = var.fingerprint
  private_key_path = var.private_key_path
  region           = var.region
}
