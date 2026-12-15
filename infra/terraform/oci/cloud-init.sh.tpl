#!/bin/sh
# Provisioned once, on first boot, by the OCI instance metadata (user_data).
# Installs Docker and starts the Franchises API stack.
set -eu

exec >> /var/log/nequi-cloud-init.log 2>&1
echo "=== $(date -Is) cloud-init started"

export DEBIAN_FRONTEND=noninteractive
apt-get update -y
apt-get install -y docker.io docker-compose-v2

systemctl enable docker
systemctl start docker

mkdir -p /opt/nequi
cat > /opt/nequi/docker-compose.yml <<'COMPOSE'
${compose_yaml}
COMPOSE

cd /opt/nequi
docker compose up -d

echo "=== $(date -Is) stack started, API on port ${app_port}"
