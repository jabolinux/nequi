# Programación reactiva en este proyecto

Guía de lectura de [`FranchiseService`](../src/main/java/com/nequi/franchises/service/FranchiseService.java):
qué es `Mono` y `Flux`, por qué el servicio está escrito con `Mono.defer`, y qué
operador hace qué. Los ejemplos son el código real del repositorio, no fragmentos
de manual.

Índice: [a. el problema](#a-el-problema-que-resuelve-la-programación-reactiva) ·
[b. Mono y Flux](#b-los-dos-tipos-de-publisher-mono-y-flux) ·
[c. suscripción](#c-el-ciclo-de-vida-nada-ocurre-hasta-que-te-suscribes) ·
[d. operadores](#d-operadores-transformar-filtrar-combinar) ·
[e. errores](#e-los-errores-también-viajan-por-la-tubería) ·
[f. capas](#f-cómo-encaja-con-la-arquitectura) ·
[g. un POST por dentro](#g-el-flujo-de-una-llamada-paso-a-paso) ·
[h. reglas de oro](#h-las-tres-reglas-de-oro)

---

## a. El problema que resuelve la programación reactiva

### Programación imperativa y bloqueante

```java
// repositorio bloqueante hipotético (Spring Data JPA, JDBC)
Franchise f = repository.findFranchise(fid);   // espera aquí
Branch    b = repository.findBranch(bid);      // espera otra vez
Product   p = repository.findProduct(pid);     // y otra vez
```

Cada línea deja el hilo parado hasta que llega la respuesta. Con el modelo
*thread-per-request* el servidor necesita un hilo por petición **en vuelo**: con
10 000 peticiones simultáneas hay 10 000 hilos aparcados, o un *pool* fijo que se
agota y empieza a encolar. Cada hilo cuesta memoria de pila y cambios de
contexto, y la mayor parte del tiempo no hacen nada: esperan a la base de datos.

### Programación reactiva y no bloqueante

```java
// el repositorio de este proyecto
Mono<Franchise> f = repository.findFranchise(fid);   // no espera: describe la llamada
Mono<Branch>    b = repository.findBranch(bid);      // no espera
Mono<Product>   p = repository.findProduct(pid);     // no espera
```

Cada línea devuelve un `Publisher`: la descripción de un resultado futuro. Todavía
no se ejecuta nada. Cuando alguien se suscribe, la tubería se enciende y los
resultados fluyen; mientras el motor trabaja, el hilo queda libre para atender
otras peticiones.

Se parece a `CompletableFuture` o a una `Promise` de JavaScript, con dos
diferencias: los operadores son compositores (se encadenan sin anidar callbacks) y
existe *backpressure*, un canal de demanda por el que el consumidor dice cuántos
elementos puede aceptar. Aquí el backpressure no aprieta: las colecciones están
acotadas por clave (los productos de una sucursal, las sucursales de una
franquicia) y el `sort` del reporte materializa lo que emite.

---

## b. Los dos tipos de Publisher: Mono y Flux

En Project Reactor, la librería que trae Spring WebFlux, hay dos `Publisher`:

![Mono y Flux: valor, vacío y error](diagrams/mono-flux.svg)

### `Mono<T>` — 0 o 1 elemento

Una tubería que transporta como máximo un objeto: no emite nada, emite un valor, o
emite un error. Se usa cuando se espera una sola cosa: una franquicia por id, una
respuesta HTTP, el resultado de un `PutItem`, un éxito sin datos.

```java
public Mono<FranchiseView> createFranchise(String name)
```

«Voy a crear una franquicia; cuando termine devuelvo una `FranchiseView`, y si
falla devuelvo el error por el mismo canal».

### `Flux<T>` — 0, 1, 2, ... N elementos

Un flujo continuo: emite 0..N valores y luego completa, o falla. Se usa para
listados: los productos de una sucursal, las franquicias, el reporte de máximo
stock.

```java
public Flux<FranchiseView> listFranchises()
```

Con tres franquicias emite tres valores; con ninguna, completa vacío y la API
responde `200` con `[]`.

### Regla mental rápida

| Situación | Tipo | Ejemplo del proyecto |
|---|---|---|
| Nada o una cosa | `Mono<T>` | `Mono<FranchiseView> createFranchise(...)` |
| Cero o muchas cosas | `Flux<T>` | `Flux<ProductView> listProducts(...)` |
| Nada y ya (éxito sin datos) | `Mono<Void>` | `Mono<Void> deleteProduct(...)` |

---

## c. El ciclo de vida: nada ocurre hasta que te suscribes

```java
// esto NO ejecuta nada: construye la tubería
Mono<FranchiseView> m = service.createFranchise("Nequi Antioquia");

// esto sí: abre el grifo
m.subscribe(view -> System.out.println("creada: " + view.name()));
```

Construir una tubería de agua no hace salir agua; el agua sale al abrir el grifo.
Suscribirse es abrir el grifo.

![Ensamblar no es ejecutar](diagrams/lazy-subscription.svg)

De ahí que el servicio envuelva cada método en `Mono.defer`:

```java
return Mono.defer(() -> {
    String clean = requireName(name);        // corre al suscribirse, no al llamar
    return noFranchiseNamed(clean)
            .then(Mono.defer(() -> repository.insertFranchise(...)));
});
```

`Mono.defer(supplier)` significa «no construyas ese tramo ahora, constrúyelo cuando
alguien se suscriba». La ventaja no es solo diferir: si `requireName` falla, la
llamada a `insertFranchise` **no llega a crearse**. Sin `defer` los guards se
ensamblan en el momento de llamar al método y un fallo posterior encuentra una
escritura ya construida.

En WebFlux quien se suscribe es el framework al llegar la petición HTTP. Por eso
el servicio devuelve `Mono`/`Flux` y nunca llama a `.subscribe()`: esa
responsabilidad es del consumidor.

---

## d. Operadores: transformar, filtrar, combinar

Se encadenan sin bloquear. Son a los flujos asíncronos lo que `Stream` es a las
colecciones.

| Operador | Qué hace | Dónde se usa aquí |
|---|---|---|
| `map` | transforma cada elemento | `findFranchise(id).map(FranchiseService::toView)` |
| `flatMap` | transforma y aplana un publisher | `findBranches(...).flatMap(branch -> findProducts(...))` |
| `filter` | descarta elementos | `findAllFranchises().filter(f -> equalsIgnoreCase(f.getName(), name))` |
| `then` | ignora el valor y encadena | `requireFranchise(fid).then(...)` |
| `switchIfEmpty` | sustituye la completación vacía | `findFranchise(id).switchIfEmpty(Mono.error(new NotFoundException(...)))` |
| `collectList` | `Flux<T>` → `Mono<List<T>>` | `findProducts(...).collectList()` |
| `collectMap` | `Flux<T>` → `Mono<Map<K,V>>` | `findBranches(fid).collectMap(BranchItem::getBranchId, BranchItem::getName)` |
| `groupBy` | parte el flujo en sub-flujos | `findAllProducts(fid).groupBy(ProductItem::getBranchId)` |
| `reduce` | condensa el flujo en un valor | `byBranch.reduce((best, next) -> ...)` |
| `sort` | ordena el flujo | `.sort(comparing(ProductView::name, BY_NAME))` |
| `zip` | combina varios publishers | `Mono.zip(findFranchiseView(fid), findBranchesWithProducts(fid))` |
| `Mono.error` | emite un error por la tubería | `Mono.error(new ConflictException(...))` |
| `Flux.defer` | `defer` para flujos | `Flux.defer(() -> repository.findAllFranchises())` |

### Los cuatro que sostienen el reporte

```java
repository.findBranches(franchiseId)                       // Flux<BranchItem>
        .collectMap(BranchItem::getBranchId, BranchItem::getName)   // Mono<Map<String,String>>
        .flatMapMany(names -> repository.findAllProducts(franchiseId)
                .groupBy(ProductItem::getBranchId)                  // Flux<GroupedFlux>
                .flatMap(byBranch -> byBranch
                        .reduce((best, candidate) ->                // Mono<ProductItem>
                                BEST_STOCK_FIRST.compare(best, candidate) <= 0 ? best : candidate)
                        .map(best -> toTopView(best, names.getOrDefault(byBranch.key(), ""))))
                .sort(comparing(TopStockProductView::branchName, BY_NAME)));
```

Dos detalles que son decisión de diseño, no sintaxis:

- **`reduce` sin valor semilla** emite vacío si el flujo está vacío. Por eso una
  sucursal sin productos no aparece en el reporte: no hay un «mejor» que elegir.
- **`Flux` no expone `min(Comparator)`**, así que el máximo se obtiene con
  `reduce` y un comparador explícito (`stock` descendente, nombre ascendente), que
  además desempata y hace el reporte reproducible.

`Mono.zip` suscribe ambos lados y combina cuando los dos terminan. Se solapan de
verdad porque el SDK de DynamoDB y el servidor son asíncronos: si una de las dos
ramas bloqueara, `zip` solo sumaría esperas.

---

## e. Los errores también viajan por la tubería

```java
requireFranchise(franchiseId)
        .then(Mono.defer(() -> noBranchNamed(franchiseId, clean)))
        .then(Mono.defer(() -> repository.insertBranch(...)));
```

Si `requireFranchise` falla, `noBranchNamed` no se ejecuta, `insertBranch` no se
ejecuta, y el error llega al consumidor. No hay `try`/`catch`: el error es una
señal más del flujo.

![De la excepción al código HTTP](diagrams/error-flow.svg)

`GlobalExceptionHandler` (`@RestControllerAdvice`) es el único sitio que decide el
status. Los errores de dominio se lanzan en el servicio y se traducen ahí:

| Se lanza | Status | `code` |
|---|---|---|
| `NotFoundException` | 404 | `RESOURCE_NOT_FOUND` |
| `ConflictException` | 409 | `DUPLICATE_NAME` |
| `@NotBlank` / `@Min` en el DTO | 400 | `VALIDATION_FAILED` |
| `IllegalArgumentException` | 400 | `VALIDATION_FAILED` |
| JSON mal formado | 400 | `INVALID_BODY` |
| `DynamoDbException` | 503 | `PERSISTENCE_UNAVAILABLE` |
| cualquier otra | 500 | `INTERNAL_ERROR` |

Los nombres viajan ya validados: `@NotBlank` del DTO corta un `{"name":""}` antes
de entrar al servicio. `requireName` es la red final para llamadas internas, y su
`IllegalArgumentException` se mapea a 400 para no acabar en un 500.

---

## f. Cómo encaja con la arquitectura

![Arquitectura por capas](diagrams/architecture.svg)

Cada capa devuelve `Mono`/`Flux` y ninguna llama a `.subscribe()`. El adaptador
convierte los `CompletableFuture` del SDK en `Mono` con `Mono.fromFuture`, que es
el punto donde el mundo asíncrono de AWS se pega al de Reactor.

El `Controller` no conoce DynamoDB; el `Service` no conoce HTTP; el puerto
`FranchiseRepository` no conoce ninguno de los dos. Por eso se puede probar el
servicio con un mock y un `StepVerifier`, y la capa web con `WebTestClient`, sin
levantar la base de datos.

---

## g. El flujo de una llamada, paso a paso

`POST /api/v1/franchises/{fid}/branches` con `{"name":"Centro"}`:

![POST de sucursal por dentro](diagrams/add-branch-flow.svg)

1. `requireName("Centro")` devuelve `"Centro"`. Un nombre en blanco lanza
   `IllegalArgumentException` → 400.
2. `requireFranchise(fid)` lee la franquicia. Si no existe,
   `NotFoundException` → 404 y el flujo se corta ahí.
3. `noBranchNamed(fid, "Centro")` mira las sucursales. Si ya hay una con ese
   nombre, `ConflictException` → 409.
4. `repository.insertBranch(...)` escribe el `BranchItem` con un id nuevo.
5. `map(toView)` lo convierte en `BranchView` y el framework responde
   `201 Created` con la cabecera `Location`.

Nada de esto bloquea un hilo: entre el paso 2 y el 4 el hilo del *event loop*
atiende otras peticiones.

---

## h. Las tres reglas de oro

1. **Nada se ejecuta hasta suscribirse**: construir la tubería no es ejecutarla.
2. **Los errores viajan por la tubería**: no son excepciones que rompan el hilo.
3. **`Mono` = 0 ó 1, `Flux` = 0..N**: se elige por cuántos resultados se esperan,
   y `Mono<Void>` es el éxito sin datos.

Con eso, `FranchiseService` se lee línea por línea: cada `Mono.defer` es un tramo
perezoso, cada `then` una dependencia sin valor, cada `switchIfEmpty` un 404, y el
`groupBy` + `reduce` del reporte es el criterio 7 de la prueba.
