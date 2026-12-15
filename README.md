# API reactiva de Franquicias (Nequi)

API REST en **Spring Boot 3.5 / WebFlux** para administrar franquicias, sus
sucursales y los productos con stock de cada sucursal, con persistencia en
**DynamoDB** y despliegue empaquetado en **Docker**.

| | |
|---|---|
| Autor | Jaime Alfredo Bonilla Perez |
| Correo | jaime_bonilla@epam.com |
| Celular | +57 350 209 3763 |
| Repositorio | https://github.com/jabolinux/nequi |
| CI | [![ci](https://github.com/jabolinux/nequi/actions/workflows/ci.yml/badge.svg)](https://github.com/jabolinux/nequi/actions/workflows/ci.yml) |

---

## 1. Cobertura de la prueba

| # | Criterio de aceptación | Estado | Endpoint |
|---|---|---|---|
| 1 | Proyecto en Spring Boot | ✅ | Spring Boot 3.5.16, Java 21 |
| 2 | Agregar franquicia | ✅ | `POST /api/v1/franchises` |
| 3 | Agregar sucursal a una franquicia | ✅ | `POST /api/v1/franchises/{fid}/branches` |
| 4 | Agregar producto a una sucursal | ✅ | `POST /api/v1/franchises/{fid}/branches/{bid}/products` |
| 5 | Eliminar producto de una sucursal | ✅ | `DELETE .../products/{pid}` |
| 6 | Modificar el stock de un producto | ✅ | `PUT .../products/{pid}/stock` |
| 7 | Producto con más stock por sucursal de una franquicia | ✅ | `GET /api/v1/franchises/{fid}/top-stock-per-branch` |
| 8 | Persistencia (Redis/MySQL/MongoDB/DynamoDB) | ✅ | DynamoDB (Floci en local, AWS/OCI en la nube) |

| Plus | Estado | Detalle |
|---|---|---|
| Empaquetar con Docker | ✅ | `Dockerfile` multi-stage + `docker-compose.yml` |
| Programación funcional / reactiva | ✅ | WebFlux + Reactor: `Mono`/`Flux`, `groupBy`, `reduce`, `flatMap`; cero bloqueos |
| Actualizar nombre de franquicia | ✅ | `PUT /api/v1/franchises/{fid}` |
| Actualizar nombre de sucursal | ✅ | `PUT .../branches/{bid}` |
| Actualizar nombre de producto | ✅ | `PUT .../products/{pid}` |
| Persistencia aprovisionada con IaC | ✅ | `infra/terraform/aws` (tabla DynamoDB) y `infra/terraform/oci` (VCN + compute + Docker) |
| Solución completa en la nube | 📦 | Código y procedimiento listos para OCI (ver §7); no se aplicó sobre la tenancy por indicación del proceso |

Extras de la implementación: listado y detalle del agregado completo, borrado en
cascada de franquicia y sucursal, validación de entradas, errores RFC 7807 y
`/actuator/health`.

---

## 2. Arquitectura

```
 curl ──▶ FranchiseController (WebFlux, Mono/Flux)
              │
              ▼
          FranchiseService        reglas: unicidad de nombre por ámbito,
              │                   existencia de padres, reporte de máximo stock
              ▼
        FranchiseRepository (puerto)
              │
              ▼
   DynamoDbFranchiseRepository (adaptador)
              │  DynamoDbEnhancedAsyncClient  ── no bloquea el event loop
              ▼
           DynamoDB  ◀── Floci (localhost:4566) en local / AWS en la nube
```

**Diseño de tabla única (single-table).** Todo el agregado vive en una tabla, con
una partición por franquicia: una sola consulta lee la franquicia completa.

```
pk = "FRANCHISE#<franchiseId>"                     ← partición de la franquicia
   sk = "FRANCHISE#<franchiseId>"                  ← la franquicia
   sk = "BRANCH#<branchId>"                        ← una sucursal
   sk = "PRODUCT#<branchId>#<productId>"           ← un producto
```

Los prefijos literales `BRANCH#` y `PRODUCT#` hacen que un `begins_with` sobre el
sort key seleccione un único tipo de entidad, sin filtros ni escaneos.

**Decisiones relevantes**

- **DynamoDB** por ser el ajuste natural al patrón (acceso por clave, escrituras
  atómicas con *condition expressions*) y por permitir el modo reactivo del SDK v2.
- **Escrituras condicionales**: `update` y `delete` llevan
  `attribute_exists(#sk)`, así el 404 se resuelve en el motor, sin
  *read-before-write* ni condiciones de carrera.
- **Nombres únicos por ámbito** (franquicia global, sucursal dentro de la
  franquicia, producto dentro de la sucursal): se validan leyendo el ámbito. Para
  producción el índice `entity-by-name` del Terraform da la búsqueda por clave;
  la garantía dura de unicidad requeriría un ítem de índice con escritura
  condicional.
- **Reporte de máximo stock**: `groupBy(branchId)` + `reduce` con comparador
  *stock desc, nombre asc*, de modo que un empate devuelve siempre el mismo
  producto y el resultado es reproducible.
- **Errores RFC 7807** con `code`, `resource`, `attribute` y `value`.

---

## 3. Requisitos

- Java 21, Maven (o el `./mvnw` incluido)
- Docker (para Floci y para el empaquetado)

---

## 4. Ejecutar en local

```bash
# 1) Levantar el emulador AWS local (Floci): DynamoDB en localhost:4566
docker compose -f infra/floci/compose.yaml up -d

# 2) Arrancar la API (crea la tabla si no existe)
./mvnw spring-boot:run

# 3) Probar todo el flujo con curl
BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
```

Variables de entorno (todas con default para local):

| Variable | Default | Descripción |
|---|---|---|
| `AWS_REGION` | `us-east-1` | Región |
| `AWS_ENDPOINT_URL` | `http://localhost:4566` | Endpoint del motor; vacío ⇒ AWS real |
| `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` | `test` / `test` | Credenciales estáticas; vacías ⇒ cadena de credenciales de AWS |
| `DYNAMODB_TABLE` | `nequi-franchises` | Nombre de la tabla |
| `CREATE_TABLE_IF_MISSING` | `true` | Crea la tabla al arrancar; `false` cuando la administra Terraform |
| `SERVER_PORT` | `8080` | Puerto HTTP; `SERVER_PORT=9080 ./mvnw spring-boot:run` si 8080 está ocupado |

> En el equipo de desarrollo el 8080 lo ocupa un servicio local (ORDS), así que
> las verificaciones de `docs/RESULTS.md` se hicieron con `SERVER_PORT=8090`.

## 5. Docker

```bash
docker compose up --build -d          # Floci + API
curl -s localhost:8080/actuator/health
BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh
docker compose down -v
```

Si no se dispone de la imagen de Floci existe una variante con DynamoDB Local
público: `docker compose -f docker-compose.ddb-local.yml up --build -d`.

## 6. Pruebas

```bash
./mvnw test
```

| Suite | Qué cubre |
|---|---|
| `FranchiseServiceTest` (15) | Reglas de negocio con `StepVerifier` y repositorio mockeado |
| `FranchiseControllerTest` (13) | Capa web: códigos 201/204/400/404/409, cabecera `Location`, validaciones, problem+json |
| `FranchiseApiIntegrationTest` (3) | Flujo completo contra un motor DynamoDB real (Floci), incluyendo 404/409 y borrado en cascada |

La prueba de integración se ejecuta sola si hay un motor disponible y se omite
con un mensaje explicativo si no lo hay:

```bash
docker compose -f infra/floci/compose.yaml up -d          # Floci (default)
TEST_DYNAMODB_ENDPOINT=http://localhost:8000 ./mvnw test  # o cualquier DynamoDB Local
```

## 7. Infraestructura como código

```bash
# Tabla DynamoDB (misma definición que la que usa la app)
cd infra/terraform/aws
terraform init
terraform plan -var 'table_name=nequi-franchises'
#   en local, contra Floci:
#   terraform apply -var 'endpoint=http://localhost:4566' -var 'access_key=test' -var 'secret_key=test'

# Toda la solución en OCI: VCN + subnet pública + IGW + security list + instancia
# con Docker Compose (API + almacén compatible con DynamoDB) aprovisionada por cloud-init
cd ../oci
export TF_VAR_tenancy_ocid=ocid1.tenancy.oc1..xxx
export TF_VAR_compartment_id=ocid1.compartment.oc1..xxx
export TF_VAR_ssh_public_key="$(cat ~/.ssh/id_ed25519.pub)"
export OCI_USER=... OCI_FINGERPRINT=... OCI_PRIVATE_KEY_PATH=~/.oci/api_key.pem OCI_REGION=us-ashburn-1
terraform init && terraform plan && terraform apply -auto-approve
terraform output api_base_url
```

Ambos módulos están validados (`terraform validate` sin errores). No se crearon
recursos reales en la tenancy: el `apply` queda a criterio del evaluador.

## 8. Despliegue en la nube (OCI)

1. Construir y publicar la imagen en OCIR:
   ```bash
   docker build -t fra.ocir.io/<tenancy>/nequi/franchises-api:1.0.0 .
   docker push fra.ocir.io/<tenancy>/nequi/franchises-api:1.0.0
   ```
2. `terraform apply` en `infra/terraform/oci` con `app_image` apuntando a OCIR.
   El cloud-init instala Docker y levanta el stack en el puerto 8080.
3. Verificar:
   ```bash
   BASE_URL=$(terraform output -raw api_base_url) ../../scripts/smoke-test.sh
   ```

Para un entorno productivo basta con cambiar `store_image`/`AWS_ENDPOINT_URL` por
un almacén administrado y dejar `CREATE_TABLE_IF_MISSING=false`.

## 9. API

Referencia completa con ejemplos: [docs/API.md](docs/API.md).

```
POST   /api/v1/franchises                                        201
GET    /api/v1/franchises                                        200
GET    /api/v1/franchises/{fid}                                  200   agregado completo
PUT    /api/v1/franchises/{fid}                                  200   renombrar
DELETE /api/v1/franchises/{fid}                                  204   en cascada
POST   /api/v1/franchises/{fid}/branches                         201
GET    /api/v1/franchises/{fid}/branches                         200
PUT    /api/v1/franchises/{fid}/branches/{bid}                   200   renombrar
DELETE /api/v1/franchises/{fid}/branches/{bid}                   204   en cascada
POST   /api/v1/franchises/{fid}/branches/{bid}/products          201
GET    /api/v1/franchises/{fid}/branches/{bid}/products          200
PUT    /api/v1/franchises/{fid}/branches/{bid}/products/{pid}    200   renombrar
PUT    /api/v1/franchises/{fid}/branches/{bid}/products/{pid}/stock 200
DELETE /api/v1/franchises/{fid}/branches/{bid}/products/{pid}    204
GET    /api/v1/franchises/{fid}/top-stock-per-branch             200   criterio 7
GET    /actuator/health                                          200
```

Ejemplo del criterio 7:

```bash
curl -s localhost:8080/api/v1/franchises/$FID/top-stock-per-branch
```
```json
[{"branchId":"2f14...","branchName":"Centro","productId":"9cac...",
  "productName":"Gaseosa","stock":40},
 {"branchId":"138d...","branchName":"Nordoccidente","productId":"7c2e...",
  "productName":"Cafe","stock":7}]
```

## 10. Estructura

```
src/main/java/com/nequi/franchises/
├── config/          DynamoDbConfig, TableBootstrap, AwsProperties
├── domain/
│   ├── entity/      FranchiseItem, BranchItem, ProductItem, ItemKeys (esquema pk/sk)
│   ├── view/        DTOs de salida (records inmutables)
│   └── error/       NotFoundException, ConflictException
├── repository/      FranchiseRepository (puerto) + DynamoDbFranchiseRepository
├── service/         FranchiseService (reglas y reporte)
└── web/             FranchiseController, GlobalExceptionHandler, dto/
infra/floci/         Emulador AWS local
infra/terraform/aws  Tabla DynamoDB + GSI por nombre
infra/terraform/oci  VCN, subred, security list, instancia y cloud-init
scripts/smoke-test.sh  Verificación end to end con curl
docs/                API.md y RESULTS.md (evidencia de la verificación)
```

## 11. Verificación realizada

- `./mvnw test`: **31 pruebas, 0 fallos** (3 de ellas end to end contra Floci).
- `./scripts/smoke-test.sh`: **30 comprobaciones, 0 fallos** contra la API
  empaquetada y contra `mvn spring-boot:run`.
- `terraform validate` en los dos módulos: sin errores.
- GitHub Actions (`.github/workflows/ci.yml`): verde en push y en pull request,
  con DynamoDB Local como motor y `docker build` del `Dockerfile` multi-stage.
- Evidencia completa en [docs/RESULTS.md](docs/RESULTS.md).

## 12. Workflow de desarrollo

Repositorio público con `main` como rama estable y el trabajo entrando por
*pull request*:

```
main ──●───────●────────●───────●──────●  (merge de PR)
        \     / \      / \     /
         hito1   hito2   hito3   rama de feature
```

1. Rama por hito o feature (`api-reactiva`, `docker`, `iac-terraform`, `docs`).
2. Commits pequeños con prefijo de área (`Feat:`, `Fix:`, `Docs:`, `Test:`) y
   cuerpo explicando el *por qué* y las mediciones.
3. PR contra `main` con el resultado de `./mvnw test` y del smoke test pegado.
4. Merge y `git tag -a <hito>` **annotated** sobre el commit que quedó verificado
   (`api_reactiva_dynamodb`, `docker_compose_verificado`,
   `iac_terraform_validado`, `documentacion_completa`).
5. `.github/workflows/ci.yml` ejecuta pruebas + empaquetado en cada push y PR:
   levanta DynamoDB Local, corre `./mvnw verify` (la prueba de integración usa ese
   motor vía `TEST_DYNAMODB_ENDPOINT`) y construye la imagen Docker.

`git log --oneline --decorate` muestra el avance por hitos verificables; cada tag
responde a un estado que pasó pruebas.

## 13. Límites conocidos y siguientes pasos

- La unicidad de nombres se comprueba leyendo el ámbito: dos escrituras simultáneas
  del mismo nombre podrían colar. La solución definitiva es un ítem de índice
  `(type, name)` con `attribute_not_exists`, ya insinuado por el GSI del Terraform.
- `GET /api/v1/franchises` escanea la tabla (suficiente para el alcance de la
  prueba); con el GSI `entity-by-name` se convierte en consulta por clave.
- El almacén del despliegue OCI es un contenedor compatible con DynamoDB pensado
  para demostración; producción pediría un servicio administrado.
- Observabilidad: trazas correlacionadas y métricas de negocio; seguridad: JWT/OIDC
  y autorización por franquicia.
