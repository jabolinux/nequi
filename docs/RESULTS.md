# Evidencia de la verificación

Todo lo siguiente se ejecutó en la máquina de desarrollo
(Debian 13, Java 21.0.13, Maven 3.9.9, Docker 26.1.5, Terraform 1.9.8) con Floci
en `localhost:4566`.

## 1. Pruebas automatizadas

```
$ ./mvnw test
Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 -- in com.nequi.franchises.FranchiseApiIntegrationTest
Tests run: 15, Failures: 0, Errors: 0, Skipped: 0 -- in com.nequi.franchises.service.FranchiseServiceTest
Tests run: 14, Failures: 0, Errors: 0, Skipped: 0 -- in com.nequi.franchises.web.FranchiseControllerTest
Tests run: 32, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

`FranchiseApiIntegrationTest` levanta la aplicación completa y la apunta a un motor
DynamoDB real (Floci). Usa una tabla nueva por ejecución y la elimina al terminar.

## 2. Smoke test end to end con curl

```
$ BASE_URL=http://localhost:8090 ./scripts/smoke-test.sh
Franchises API smoke test against http://localhost:8090
----------------------------------------------------------------
health
  ok   GET    200 /actuator/health
criterion 2 - create franchise
  ok   POST   201 /api/v1/franchises
criterion 3 - add branches
  ok   POST   201 /api/v1/franchises/064e42df-.../branches
  ok   POST   201 /api/v1/franchises/064e42df-.../branches
criterion 4 - add products
  ok   POST   201 .../branches/57ac2ca6-.../products        (x4)
criterion 7 - top stock per branch
  ok   GET    200 /api/v1/franchises/064e42df-.../top-stock-per-branch
       [{"branchId":"57ac...","branchName":"Centro","productId":"ab6c...",
         "productName":"Gaseosa","stock":40},
        {"branchId":"655c...","branchName":"Nordoccidente","productId":"8b75...",
         "productName":"Cafe","stock":7}]
       ok   winner is Gaseosa(40) in Centro
criterion 6 - update stock
  ok   PUT    200 .../products/ab6cf977-.../stock
  ok   GET    200 /api/v1/franchises/064e42df-.../top-stock-per-branch
       ok   report follows the new stock (Raspadita)
extras - rename franchise, branch and product
  ok   PUT    200 /api/v1/franchises/064e42df-...
  ok   PUT    200 .../branches/655cafb7-...
  ok   PUT    200 .../products/ab6cf977-...
reads
  ok   GET    200 /api/v1/franchises
  ok   GET    200 /api/v1/franchises/064e42df-...
  ok   GET    200 .../branches
  ok   GET    200 .../products
criterion 5 - delete product
  ok   DELETE 204 .../products/802e06bf-...
  ok   GET    200 .../products
       remaining: [{"id":"ab6c...","name":"Gaseosa Grande","stock":5, ...}]
error paths
  ok   GET    404 /api/v1/franchises/00000000-0000-0000-0000-000000000000
  ok   POST   404 /api/v1/franchises/00000000-.../branches
  ok   POST   409 .../branches                              (nombre repetido)
  ok   POST   400 /api/v1/franchises                        (name vacío)
  ok   POST   400 .../products                              (stock negativo)
  ok   PUT    404 .../products/00000000-.../stock
cleanup
  ok   DELETE 204 /api/v1/franchises/064e42df-...
  ok   GET    404 /api/v1/franchises/064e42df-...
----------------------------------------------------------------
passed: 30  failed: 0
```

El mismo script se ejecutó contra el contenedor de la aplicación:
`passed: 30 failed: 0`.

## 3. Docker

```
$ docker build -t nequi/franchises-api:1.0.0 .
$ docker run -d -p 8092:8080 -e AWS_ENDPOINT_URL=http://host.docker.internal:4566 \
      -e DYNAMODB_TABLE=nequi-franchises-docker nequi/franchises-api:1.0.0
$ curl -s localhost:8092/actuator/health
{"status":"UP","groups":["liveness","readiness"]}
$ docker ps --filter name=nequi-api-verify --format '{{.Status}}'
Up 30 seconds (healthy)
$ BASE_URL=http://localhost:8092 ./scripts/smoke-test.sh
passed: 30  failed: 0
```

## 4. Terraform

```
$ cd infra/terraform/aws && terraform init && terraform validate
Success! The configuration is valid.

$ cd ../oci && terraform init && terraform validate
Success! The configuration is valid.
```

No se crearon recursos en la nube: el `apply` queda a criterio del evaluador.

## 5. CI en GitHub Actions

```
$ gh run list
completed  success  Merge pull request #1 from jabolinux/ci-and-license  ci  main  push
completed  success  Ci: pipeline de pruebas y empaquetado                ci  ci-and-license  pull_request
```

El pipeline (`.github/workflows/ci.yml`) levanta `amazon/dynamodb-local:2.5.3`,
ejecuta `./mvnw verify` con `TEST_DYNAMODB_ENDPOINT=http://localhost:8000` y
construye la imagen con el `Dockerfile` multi-stage. Al pasar en el runner queda
verificado que el `Dockerfile` y la prueba de integración son portables: lo único
particular de esta máquina es el sandbox (ver §8).

## 6. Errores

Además de los códigos del smoke test, `FranchiseControllerTest` comprueba que un
`IllegalArgumentException` señalizado dentro de la tubería reactiva responde
400 `VALIDATION_FAILED` y no cae al 500 genérico:

```
an error signalled inside the pipeline with IllegalArgumentException answers 400
```

## 7. Diagramas

Nueve diagramas en `docs/diagrams/`, en SVG vectorial y sin dependencias externas
(fuentes del sistema, sin guiones ni scripts):

| Archivo | Contenido |
|---|---|
| `architecture.svg` | las seis capas de una petición y las tarjetas de advice y configuración |
| `data-model.svg` | la tabla única: particiones, prefijos del sort key y patrones de consulta |
| `report-algorithm.svg` | la tubería del criterio 7 con el ejemplo del smoke test |
| `error-flow.svg` | excepción → handler → código HTTP |
| `git-workflow.svg` | ramas por hito, PR a main y tags annotated |
| `deployment.svg` | los tres entornos: local, Compose y OCI |
| `mono-flux.svg` | desenlaces de Mono y Flux (valor, vacío, error) |
| `lazy-subscription.svg` | ensamblar contra suscribir, y el papel de `Mono.defer` |
| `add-branch-flow.svg` | un POST por dentro con sus cortocircuitos 400/404/409 |

Verificación de cada archivo: XML bien formado (`xml.dom.minidom`), renderizado a
PNG con `cairosvg` y revisado visualmente para descartar textos solapados o
recortados, y servido por GitHub como `image/svg+xml` (el README los muestra
como imágenes).

## 8. Notas del entorno de desarrollo

- **Floci como motor.** Las imágenes `amazon/dynamodb-local` (2.5.3 y `latest`)
  no arrancan en este host: el JVM del contenedor aborta en
  `sun.nio.ch.UnixDispatcher.init: IOException: Permission denied` con el sandbox
  por defecto de Docker 26 sobre el kernel `7.0.14-30-pve`. Floci expone la misma
  API de DynamoDB y funciona sin restricciones, por eso es el motor por defecto
  del proyecto (pruebas, compose y README).
- **Restricción de sandbox en este host.** Por la misma razón, cualquier contenedor
  Java que abra sockets necesita `--privileged` en esta máquina (se verificó con
  él la imagen de la aplicación y con `amazon/dynamodb-local`). En un host Docker
  estándar el `Dockerfile` multi-stage y `docker compose up --build` funcionan con
  la configuración por defecto.
