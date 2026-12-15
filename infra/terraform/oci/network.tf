# Minimal VCN: one public subnet reachable from the internet through an IGW,
# with a security list that opens the API port and SSH.

resource "oci_core_vcn" "this" {
  compartment_id = var.compartment_id
  cidr_blocks    = ["10.60.0.0/16"]
  display_name   = "nequi-franchises-vcn"
  dns_label      = "nequifq"
}

resource "oci_core_internet_gateway" "this" {
  compartment_id = var.compartment_id
  vcn_id         = oci_core_vcn.this.id
  display_name   = "nequi-franchises-igw"
  enabled        = true
}

resource "oci_core_route_table" "public" {
  compartment_id = var.compartment_id
  vcn_id         = oci_core_vcn.this.id
  display_name   = "nequi-franchises-rt"

  route_rules {
    destination       = "0.0.0.0/0"
    destination_type  = "CIDR_BLOCK"
    network_entity_id = oci_core_internet_gateway.this.id
  }
}

resource "oci_core_security_list" "this" {
  compartment_id = var.compartment_id
  vcn_id         = oci_core_vcn.this.id
  display_name   = "nequi-franchises-sl"

  egress_security_rules {
    protocol    = "all"
    destination = "0.0.0.0/0"
  }

  # HTTP API
  ingress_security_rules {
    protocol  = "6"
    source    = var.app_cidr
    stateless = false

    tcp_options {
      min = var.app_port
      max = var.app_port
    }
  }

  # SSH administration
  ingress_security_rules {
    protocol  = "6"
    source    = var.ssh_cidr
    stateless = false

    tcp_options {
      min = 22
      max = 22
    }
  }
}

resource "oci_core_subnet" "public" {
  compartment_id             = var.compartment_id
  vcn_id                     = oci_core_vcn.this.id
  cidr_block                 = "10.60.1.0/24"
  display_name               = "nequi-franchises-public"
  dns_label                  = "public"
  route_table_id             = oci_core_route_table.public.id
  security_list_ids          = [oci_core_security_list.this.id]
  prohibit_internet_ingress  = false
  prohibit_public_ip_on_vnic = false
}
