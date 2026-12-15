data "oci_identity_availability_domains" "this" {
  compartment_id = var.tenancy_ocid == "" ? var.compartment_id : var.tenancy_ocid
}

data "oci_core_images" "this" {
  compartment_id           = var.compartment_id
  operating_system         = var.operating_system
  operating_system_version = var.operating_system_version
  sort_by                  = "TIMECREATED"
  sort_order               = "DESC"

  filter {
    name   = "shape"
    values = [var.instance_shape]
  }
}

locals {
  is_flexible = length(regexall("Flex", var.instance_shape)) > 0

  # Docker Compose written by cloud-init: the API plus a DynamoDB-compatible
  # store. Replace store_image / the endpoint with a managed database when the
  # solution leaves the demo phase.
  compose_yaml = <<-EOT
    services:
      dynamodb:
        image: ${var.store_image}
        command: ["-jar", "DynamoDBLocal.jar", "-inMemory", "-sharedDb"]
        restart: unless-stopped

      api:
        image: ${var.app_image}
        restart: unless-stopped
        ports:
          - "${var.app_port}:8080"
        environment:
          AWS_REGION: ${var.region}
          AWS_ENDPOINT_URL: http://dynamodb:8000
          AWS_ACCESS_KEY_ID: test
          AWS_SECRET_ACCESS_KEY: test
          DYNAMODB_TABLE: nequi-franchises
          CREATE_TABLE_IF_MISSING: "true"
        depends_on:
          - dynamodb
  EOT
}

resource "oci_core_instance" "api" {
  availability_domain = data.oci_identity_availability_domains.this.availability_domains[0].name
  compartment_id      = var.compartment_id
  display_name        = "nequi-franchises-api"
  shape               = var.instance_shape
  fault_domain        = var.fault_domain
  # The boot volume keeps the image default size. To pin one (Always Free asks
  # for >= 50 GB) attach it with oci_core_boot_volume_attachment.

  dynamic "shape_config" {
    for_each = local.is_flexible ? [1] : []
    content {
      ocpus         = var.instance_ocpus
      memory_in_gbs = var.instance_memory_gb
    }
  }

  source_details {
    source_type = "image"
    source_id   = data.oci_core_images.this.images[0].id
  }

  create_vnic_details {
    subnet_id        = oci_core_subnet.public.id
    assign_public_ip = true
    display_name     = "nequi-franchises-vnic"
    hostname_label   = "nequiapi"
  }

  metadata = {
    ssh_authorized_keys = var.ssh_public_key
    user_data = base64encode(templatefile("${path.module}/cloud-init.sh.tpl", {
      app_port     = var.app_port
      compose_yaml = trimspace(local.compose_yaml)
    }))
  }

  preserve_boot_volume = false

  lifecycle {
    ignore_changes = [metadata["user_data"]]
  }
}
