output "instance_id" {
  description = "OCID of the compute instance running the stack"
  value       = oci_core_instance.api.id
}

output "public_ip" {
  description = "Public IP of the instance (first VNIC)"
  value       = oci_core_instance.api.public_ip
}

output "api_base_url" {
  description = "Base URL of the deployed API"
  value       = "http://${oci_core_instance.api.public_ip}:${var.app_port}"
}

output "smoke_test_commands" {
  description = "Copy-paste verification against the deployed instance"
  value       = <<-EOT
    curl -s http://${oci_core_instance.api.public_ip}:${var.app_port}/actuator/health
    curl -s -X POST http://${oci_core_instance.api.public_ip}:${var.app_port}/api/v1/franchises \
      -H 'Content-Type: application/json' -d '{"name":"Nequi Antioquia"}'
    BASE_URL=http://${oci_core_instance.api.public_ip}:${var.app_port} ./scripts/smoke-test.sh
  EOT
}

output "ssh_command" {
  description = "How to reach the host"
  value       = "ssh -i ~/.ssh/<your-key> ubuntu@${oci_core_instance.api.public_ip}"
}
