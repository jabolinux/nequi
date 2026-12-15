# Tabla DynamoDB (persistencia de la API)

Aprovisiona la tabla de tabla única que usa la API, con el mismo esquema
`pk`/`sk` del código y un GSI `entity-by-name` para resolver por clave la
búsqueda por nombre.

```bash
terraform init

# AWS real
terraform plan -var 'region=us-east-1' -var 'table_name=nequi-franchises'

# Emulador local (Floci)
terraform apply -var 'endpoint=http://localhost:4566' \
                -var 'access_key=test' -var 'secret_key=test'
```

Salidas útiles para configurar el contenedor:

```bash
terraform output api_environment
# DYNAMODB_TABLE=nequi-franchises  AWS_REGION=us-east-1
# AWS_ENDPOINT_URL=                CREATE_TABLE_IF_MISSING=false
```

Con la tabla en Terraform, arranca la API con `CREATE_TABLE_IF_MISSING=false`
para que la aplicación no intente crearla.

| Variable | Default | Descripción |
|---|---|---|
| `region` | `us-east-1` | Región AWS |
| `table_name` | `nequi-franchises` | Nombre de la tabla |
| `endpoint` | `""` | Endpoint del motor; `http://localhost:4566` para Floci |
| `access_key` / `secret_key` | `""` | Credenciales estáticas para el emulador |
| `create_table` | `true` | `false` para gobernar la tabla desde otro lado |
