# Referencia de la API

Base: `/api/v1/franchises` · Contenido: `application/json` · Errores: `application/problem+json` (RFC 7807)

## Modelo

```
Franchise { id, name, createdAt, updatedAt }
Branch    { id, franchiseId, name, createdAt, updatedAt }
Product   { id, franchiseId, branchId, name, stock, createdAt, updatedAt }
```

## Endpoints

| Método | Ruta | Descripción | Éxito |
|---|---|---|---|
| POST | `/franchises` | Crear franquicia | 201 + `Location` |
| GET | `/franchises` | Listar franquicias | 200 |
| GET | `/franchises/{fid}` | Franquicia con sucursales y productos | 200 |
| PUT | `/franchises/{fid}` | Renombrar franquicia | 200 |
| DELETE | `/franchises/{fid}` | Eliminar franquicia y su contenido | 204 |
| POST | `/franchises/{fid}/branches` | Agregar sucursal | 201 + `Location` |
| GET | `/franchises/{fid}/branches` | Listar sucursales | 200 |
| PUT | `/franchises/{fid}/branches/{bid}` | Renombrar sucursal | 200 |
| DELETE | `/franchises/{fid}/branches/{bid}` | Eliminar sucursal y sus productos | 204 |
| POST | `/franchises/{fid}/branches/{bid}/products` | Agregar producto | 201 + `Location` |
| GET | `/franchises/{fid}/branches/{bid}/products` | Listar productos | 200 |
| PUT | `/franchises/{fid}/branches/{bid}/products/{pid}` | Renombrar producto | 200 |
| PUT | `/franchises/{fid}/branches/{bid}/products/{pid}/stock` | Fijar stock | 200 |
| DELETE | `/franchises/{fid}/branches/{bid}/products/{pid}` | Eliminar producto | 204 |
| GET | `/franchises/{fid}/top-stock-per-branch` | Producto con más stock por sucursal | 200 |
| GET | `/actuator/health` | Estado del servicio | 200 |

## Ejemplos

### Crear franquicia (criterio 2)

```bash
curl -sS -X POST localhost:8080/api/v1/franchises \
  -H 'Content-Type: application/json' -d '{"name":"Nequi Antioquia"}'
```
```json
{"id":"064e42df-2cfe-4776-be11-76004b3d24b6","name":"Nequi Antioquia",
 "createdAt":"2026-12-15T04:57:40.664Z","updatedAt":"2026-12-15T04:57:40.664Z"}
```

### Agregar sucursal (criterio 3)

```bash
curl -sS -X POST localhost:8080/api/v1/franchises/$FID/branches \
  -H 'Content-Type: application/json' -d '{"name":"Centro"}'
```

### Agregar producto (criterio 4)

```bash
curl -sS -X POST localhost:8080/api/v1/franchises/$FID/branches/$BID/products \
  -H 'Content-Type: application/json' -d '{"name":"Gaseosa","stock":40}'
```

### Modificar stock (criterio 6)

```bash
curl -sS -X PUT localhost:8080/api/v1/franchises/$FID/branches/$BID/products/$PID/stock \
  -H 'Content-Type: application/json' -d '{"stock":5}'
```

### Eliminar producto (criterio 5)

```bash
curl -sS -X DELETE localhost:8080/api/v1/franchises/$FID/branches/$BID/products/$PID -i
# HTTP/1.1 204 No Content
```

### Producto con más stock por sucursal (criterio 7)

```bash
curl -sS localhost:8080/api/v1/franchises/$FID/top-stock-per-branch
```
```json
[{"branchId":"57ac2ca6-0984-403f-afbc-6dff50af1362","branchName":"Centro",
  "productId":"ab6cf977-29af-4fe1-8dc1-7338d28e1b26","productName":"Gaseosa","stock":40},
 {"branchId":"655cafb7-dc86-412a-8940-49b54b973959","branchName":"Nordoccidente",
  "productId":"8b7515e4-c312-4656-8335-9ef887c97a0e","productName":"Cafe","stock":7}]
```

Reglas: una entrada por sucursal; orden alfabético por nombre de sucursal; empate
de stock resuelto por nombre de producto (resultado reproducible); las sucursales
sin productos no aparecen.

### Renombrar (extras)

```bash
curl -sS -X PUT localhost:8080/api/v1/franchises/$FID \
  -H 'Content-Type: application/json' -d '{"name":"Nequi EAFIT"}'

curl -sS -X PUT localhost:8080/api/v1/franchises/$FID/branches/$BID \
  -H 'Content-Type: application/json' -d '{"name":"Itagui"}'

curl -sS -X PUT localhost:8080/api/v1/franchises/$FID/branches/$BID/products/$PID \
  -H 'Content-Type: application/json' -d '{"name":"Gaseosa Grande"}'
```

## Errores

Formato RFC 7807 con `code` y, cuando aplica, `resource`/`attribute`/`value`.

| Situación | Estado | `code` |
|---|---|---|
| Franquicia, sucursal o producto inexistente | 404 | `RESOURCE_NOT_FOUND` |
| Nombre repetido en el mismo ámbito | 409 | `DUPLICATE_NAME` |
| Campo inválido (`name` vacío, `stock` negativo o ausente) | 400 | `VALIDATION_FAILED` |
| Nombre en blanco que llega al servicio (red final, sin pasar por el DTO) | 400 | `VALIDATION_FAILED` |
| JSON mal formado | 400 | `INVALID_BODY` |
| Cuerpo que no es JSON | 415 | `UNSUPPORTED_MEDIA_TYPE` |
| DynamoDB no responde | 503 | `PERSISTENCE_UNAVAILABLE` |
| Inesperado | 500 | `INTERNAL_ERROR` |

```json
{"type":"urn:nequi:error:resource-not-found","title":"Resource not found","status":404,
 "detail":"Branch with id 'b-0' was not found",
 "instance":"/api/v1/franchises/f-1/branches/b-0",
 "code":"RESOURCE_NOT_FOUND","resource":"Branch","attribute":"id","value":"b-0"}
```

```json
{"type":"urn:nequi:error:validation-failed","title":"Validation failed","status":400,
 "detail":"One or more fields are not valid","instance":"/api/v1/franchises",
 "code":"VALIDATION_FAILED",
 "errors":[{"field":"name","message":"must not be blank","rejected":""}]}
```
