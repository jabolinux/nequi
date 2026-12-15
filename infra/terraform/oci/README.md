# Despliegue completo en Oracle Cloud Infrastructure

Aprovisiona toda la solución:

- VCN `10.60.0.0/16` con una subred pública, pasarela a internet y tabla de rutas.
- Security list con el puerto de la API (`8080`) y SSH abiertos.
- Instancia Always Free (`VM.Standard.A1.Flex`, 1 OCPU / 6 GB) con Ubuntu 22.04.
- `cloud-init` que instala Docker y levanta `docker compose` con la API y un
  almacén compatible con DynamoDB.

## Uso

```bash
export TF_VAR_tenancy_ocid=ocid1.tenancy.oc1..aaaa...
export TF_VAR_compartment_id=ocid1.compartment.oc1..aaaa...
export TF_VAR_ssh_public_key="$(cat ~/.ssh/id_ed25519.pub)"

# Credenciales de API: variables del provider o ~/.oci/config
export OCI_USER=ocid1.user.oc1..aaaa...
export OCI_FINGERPRINT=aa:bb:cc:...
export OCI_PRIVATE_KEY_PATH=~/.oci/api_key.pem
export OCI_REGION=us-ashburn-1

terraform init
terraform plan
terraform apply -auto-approve

terraform output api_base_url
BASE_URL=$(terraform output -raw api_base_url) ../../../scripts/smoke-test.sh
```

Para usar una imagen propia publicada en OCIR:

```bash
docker build -t fra.ocir.io/<tenancy>/nequi/franchises-api:1.0.0 .
docker push fra.ocir.io/<tenancy>/nequi/franchises-api:1.0.0
terraform apply -var 'app_image=fra.ocir.io/<tenancy>/nequi/franchises-api:1.0.0'
```

Si la tenancy no tiene capacidad Ampere, cambia la forma:

```bash
terraform apply -var 'instance_shape=VM.Standard.E2.1.Micro' \
                -var 'operating_system_version=22.04'
```

## Variables principales

| Variable | Default | Descripción |
|---|---|---|
| `region` | `us-ashburn-1` | Región OCI |
| `app_image` | `nequi/franchises-api:1.0.0` | Imagen de la API (OCIR recomendado) |
| `store_image` | `amazon/dynamodb-local:2.5.3` | Almacén compatible con DynamoDB |
| `app_port` | `8080` | Puerto público |
| `app_cidr` / `ssh_cidr` | `0.0.0.0/0` | Orígenes permitidos; conviene restringir SSH |
| `instance_shape` | `VM.Standard.A1.Flex` | Forma Always Free |

## Notas

- El almacén en contenedor es para demostración: en producción se apunta a un
  servicio administrado cambiando `store_image`/`AWS_ENDPOINT_URL` y fijando
  `CREATE_TABLE_IF_MISSING=false`.
- `terraform destroy` libera todos los recursos.
- La configuración está validada con `terraform validate`; no se crearon recursos
  reales durante el desarrollo de la prueba.
