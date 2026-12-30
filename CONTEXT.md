# Contexto del sistema: Mimbre

> Documento descriptivo para dar contexto a una IA (u otra persona) sobre qué es
> este sistema, cómo está construido y cómo se comporta. Para instrucciones de
> trabajo sobre el repositorio, ver `AGENTS.md`.

## 1. Qué es

**Mimbre** es una aplicación de escritorio/local de **gestión comercial para un
pequeño negocio o comercio minorista**, pensada para el mercado paraguayo
(moneda guaraní ₲, RUC, teléfonos `021-...`/`098x-...`, locale `es-PY`). Cubre el
ciclo básico de un comercio:

- Catálogo de **productos** y **categorías**.
- **Clientes** y **proveedores**.
- **Ventas** con descuento automático de stock y anulación con reposición.
- **Compras** con aumento automático de stock y anulación con reducción.
- **Dashboard** con KPIs (ventas del mes, facturas, productos, clientes), gráfico
  de ventas y listado de productos con bajo stock.

No es un SaaS ni una aplicación multiusuario. Se ejecuta **en la máquina del
usuario**, levanta un servidor embebido en `http://localhost:8000`, abre el
navegador y se controla desde un **ícono en la bandeja del sistema** (abrir
navegador / salir). Funciona **offline**: todas las librerías de frontend (HTMX,
Chart.js, FontAwesome, fuentes) están vendorizadas localmente.

## 2. Stack técnico

| Capa | Tecnología |
|---|---|
| Lenguaje | Java 21 |
| Framework | Micronaut 4.8.0 (`micronaut.runtime=netty`) |
| Persistencia | Micronaut Data JDBC + HikariCP + **H2 en archivo** |
| Migraciones | **Flyway 10** (scripts en `src/main/resources/db/migration`) |
| Vistas | Pebble (renderizado en servidor) |
| Frontend | HTMX + JavaScript vanilla + CSS propio + Chart.js |
| Serialización | Micronaut Serialization (Jackson) |
| Validación | Jakarta Validation |
| Build | Maven Wrapper + `maven-shade-plugin` (JAR único) |
| Distribución | `jpackage` → app-image con JRE incluido (Windows/Linux/macOS) |
| CI | GitHub Actions (matriz Windows/Linux/macOS; release en tags `v*`) |

## 3. Arquitectura

Aplicación **monolítica en capas**, organizada **por feature** (package por
funcionalidad), no por capa global:

```
com.app
├── Application.java          # main: arranque, puerto, bandeja, navegador
├── DatabaseInitializer.java  # crea ./data, esquema extra, seed inicial
├── DemoDataSeeder.java       # datos demo (solo primera ejecución)
├── HomeController.java       # "/" → redirige al asistente
├── asistente/{controller,dto,service}
├── <feature>/
│   ├── controller/           # *Controller (API REST) y *UiController (vistas)
│   ├── service/              # lógica de negocio y transacciones
│   ├── repository/           # interfaces Micronaut Data (@JdbcRepository)
│   ├── model/                # entidades @MappedEntity
│   └── dto/                  # DTOs @Serdeable
├── exception/                # excepciones de negocio + handler global
└── utils/DevSeedController   # endpoints de datos masivos (solo desarrollo)
```

Cada feature tiene **dos controladores**:

- `/api/...` → REST JSON (integraciones o consumo programático).
- `/ui/...` → devuelve vistas Pebble completas o fragmentos HTML que HTMX
  inyecta en `#id-main`.

La navegación del sidebar usa `hx-get` + `hx-target="#id-main"` +
`hx-select="#id-main"` + `hx-push-url="true"`. Los formularios se envían como
`application/x-www-form-urlencoded` y el controlador responde con la tabla
actualizada (no JSON). El frontend tiene "managers" JS (`VentaManager`,
`CompraManager`) que mantienen el carrito de ítems en memoria y lo renderizan en
una tabla antes de enviar.

### Capas y responsabilidades

- **Controller**: parseo de request, armado del modelo de la vista o DTO de
  respuesta. No contiene reglas de negocio.
- **Service**: reglas de negocio, validaciones, transacciones, mapeo entidad ↔
  DTO. Es la única capa que otros servicios deberían invocar.
- **Repository**: interfaces Micronaut Data; queries derivadas o `@Query` para
  búsquedas.
- **Model**: entidades `@MappedEntity` con getters/setters manuales.
- **DTO**: objetos `@Serdeable` de entrada/salida; se mapean a mano.

## 4. Modelo de datos

| Entidad | Campos principales |
|---|---|
| `Producto` | id, nombre, sku, **codigoBarras**, precioVenta, precioCompra, stock, **costoActual**, **stockMinimo**, categoria_id (FK) y categoria (nombre cache) |
| `ProductoCategoria` | id, nombre, descripcion |
| `Cliente` | id, nombre, rucDocumento, telefono, email, direccion |
| `Proveedor` | id, nombre, ruc, telefono, email, direccion |
| `Venta` | id, numeroFactura, clienteId, clienteNombre, fecha, condicion, montoTotal, estado, fechaAnulacion |
| `VentaDetalle` | id, ventaId, productoId, productoNombre, cantidad, precioUnitario, subtotal |
| `VentaPago` | id, ventaId, formaPagoId, monto, montoRecibido, referencia, creadoEn, actualizadoEn |
| `FormaPago` | id, codigo, nombre, esEfectivo, activo, creadoEn, actualizadoEn |
| `Compra` | id, numeroFactura, proveedorId, proveedorNombre, fecha, condicion, montoTotal, estado, fechaAnulacion |
| `CompraDetalle` | id, compraId, productoId, productoNombre, cantidad, precioCosto, subtotal |
| `MovimientoStock` | id, productoId, tipo, cantidad, stockAnterior, stockNuevo, costoUnitario, origenTipo, origenId, motivo, creadoEn |
| `SecuenciaComprobante` | id, tipo, prefijo, ultimoNumero, longitud, creadoEn, actualizadoEn |

Notas de diseño:

- Todas las tablas tienen `creado_en` / `actualizado_en`; producto, categoría,
  cliente y proveedor tienen `activo` para soft delete.
- En `Cliente`, solo `nombre` y `rucDocumento` son obligatorios; `telefono`,
  `email` y `direccion` son opcionales y se normalizan a `NULL` si vienen vacíos.
  Si se informa un correo, debe tener formato válido.

- La integridad referencial se apoya en **foreign keys reales** (migraciones V3
  y V4) y en las validaciones de los servicios.
- `Producto.categoria_id` es una **FK real** a `ProductoCategoria`; `categoria`
  queda como cache del nombre para las vistas. Al guardar un producto se setean
  ambos.
- Las líneas de venta/compra **duplican nombre y precio** del producto
  ("snapshot" histórico): una factura vieja conserva los valores originales
  aunque el producto cambie después.
- `condicion` es texto: `"Contado"` o `"Crédito"`. `estado` es `"COMPLETADA"` o
  `"ANULADA"`.
- `forma_pago` es un catálogo fijo (Efectivo, Tarjeta de crédito, Tarjeta de
  débito y Transferencia). `venta_pago` guarda uno o más pagos por venta.
- El **vuelto no se persiste**: se guarda `monto_recibido` del pago en efectivo
  y se calcula `monto_recibido - monto`. Para pagos no efectivos,
  `monto_recibido` es nulo.
- `Producto.codigo_barras` es opcional y único. El POS busca por ese código; el
  SKU sigue existiendo para búsquedas y listados.
- Los montos son `BigDecimal` y la moneda es el guaraní (₲), sin decimales en la
  práctica.

## 5. Reglas de negocio

### Numeracion (`SecuenciaComprobanteService`)

- Cada tipo de comprobante (`VENTA`, `COMPRA`) tiene una fila en
  `secuencia_comprobante` con prefijo, ultimo numero y longitud.
- `siguiente(tipo)` bloquea la fila con `FOR UPDATE`, incrementa y devuelve el
  numero formateado; corre en la misma transaccion del documento.
- Si se envía un número manual, debe respetar el mismo formato; la secuencia se
  adelanta si corresponde para que los próximos automáticos no choquen.
- Formatos: `001-001-0000000` y `COMP-0000000`.

### Stock (`MovimientoStockService`)

- Todo cambio de existencia pasa por `MovimientoStockService.registrar`:
  actualiza `producto.stock` y guarda una fila en `movimiento_stock` dentro de la
  misma transacción.
- Tipos: `INICIAL`, `VENTA`, `COMPRA`, `ANULACION_VENTA`, `ANULACION_COMPRA`,
  `AJUSTE`. `cantidad` es firmada.
- Las compras recalculan `producto.costo_actual` como costo promedio ponderado.
- `producto.stock_minimo` define el umbral de bajo stock (default 5).

### Ventas (`VentaService.registrarVenta`, `@Transactional`)

1. La venta debe tener al menos un detalle.
2. Valida que cada línea tenga producto, que la cantidad sea mayor a cero y que
   la condición sea `Contado` o `Crédito`.
3. Antes de tocar nada, valida el stock **agregado** por producto; si falta
   lanza `StockInsuficienteException`.
4. Si no se envía número de factura, lo autogenera con la secuencia
   (`001-001-%07d`).
5. Si hay `clienteId`, debe existir y estar activo, y copia su nombre; si no,
   usa `"Cliente Ocasional"`.
6. Guarda la venta, luego cada detalle, **descuenta stock** y acumula el total;
   al final actualiza `montoTotal`. Cualquier fallo revierte la transacción.
7. **Pagos**: si la condición es `Contado`, exige al menos un pago y que la
   suma coincida con el total. Admite pagos mixtos. Un pago en efectivo exige
   `montoRecibido >= monto`; el vuelto es derivado. Una venta a `Crédito` no
   admite pagos en esta versión.
8. **Anular**: marca `estado=ANULADA`, setea `fechaAnulacion` y **repone el
   stock** de todos los detalles.
9. Productos y clientes se desactivan (soft delete); su historial se conserva.

### Compras (`CompraService.registrarCompra`, `@Transactional`)

1. Si se envía proveedor, valida que exista y esté activo; exige al menos un
   detalle con producto y cantidad mayor a cero.
2. Autogenera `COMP-%07d` con la secuencia.
3. Cada detalle **aumenta el stock** y usa `precioCosto` (si no viene, toma el
   precio de compra del producto).
4. **Anular** una compra **reduce el stock**; si no hay stock suficiente falla y
   revierte la transacción.
5. Los proveedores se desactivan (soft delete); su historial se conserva.

### Asistente (`/ui/asistente`, `GET /api/asistente/consultar?q=`)

- Página de inicio con título, input de pregunta, autocompletado y preguntas
  sugeridas; el dashboard queda accesible desde el menú **Panel**.
- Motor local por reglas (sin IA externa) que reconoce ventas por período, ticket
  promedio, ganancia estimada, productos más vendidos, mejores clientes, medios
  de pago, bajo stock y productos sin movimiento. Ante una pregunta no reconocida responde con una
  sugerencia en lugar de inventar datos.
- Las respuestas pueden incluir monto, texto, detalle, lista de ítems, gráfico y
  enlace al reporte correspondiente.

### Dashboard (`GET /api/dashboard?mes=AAAA-MM`)

- KPIs: ventas del mes, ventas de hoy, ticket promedio, facturas del mes,
  compras del mes, ganancia estimada, valor de inventario y productos bajo stock.
  En la UI se muestran 4 tarjetas principales: ventas del mes (con hoy y variación
  contra el mes anterior), ganancia estimada (con margen), ticket promedio (con
  facturas del mes) y bajo stock. Compras del mes,
  valor de inventario y totales de catálogo quedan en una franja secundaria.
- El dashboard tiene un **selector de mes** (por defecto el actual). El parámetro
  `mes=AAAA-MM` cambia los KPIs, gráficos, top productos y medios de pago al mes
  elegido; el gráfico de 14 días termina en el mes seleccionado y el de 6 meses
  muestra los seis meses hasta ese mes. Sin ventas, el badge dice **“Sin ventas”**
  en lugar de mostrar una variación de -100%.
- Las etiquetas de catálogo e inventario aclaran que son **activos**. El
  inventario, bajo stock, reposición y stock dormido siempre se calculan con
  datos actuales de productos activos.
- La ganancia usa `venta_detalle.costo_unitario`, guardado al momento de la
  venta. Para ventas anteriores a V12 se completó con el costo actual al migrar.
  El historial de costo y categoría usa **todos los productos**, incluidos los
  inactivos; el top 5 agrupa por `productoId` y no por nombre.
- Si en el período se vendieron productos con costo 0, la tarjeta de ganancia
  muestra un aviso de que el cálculo es estimado.
- Gráficos Chart.js con **paleta monocroma** tomada de `--chart-1` a `--chart-5`
  (`--chart-3` es el color del tema) y colores resueltos según el tema/paleta
  activos. Incluyen evolución de los últimos 14 días (área con degradado), ventas
  por categoría en barras (top 4 + Otros), medios de pago del mes (dona) y ventas
  y ganancia estimada de los últimos 6 meses (barras agrupadas). Al cambiar tema
  o paleta se vuelven a resolver los colores y se redibujan los gráficos.
- Las alertas de productos sin costo y stock dormido tienen página propia en
  `/ui/alertas` (API `/api/alertas`), accesible desde el icono de campana de la
  barra superior. El dashboard ya no muestra la tarjeta de alertas.
- Top 5 productos del mes en barras horizontales con importe y unidades; tabla de
  **reposición sugerida** con stock, mínimo, promedio diario de los últimos 30 días
  y días de cobertura (incluye productos bajo stock o con cobertura ≤ 7 días).
- Dos insights del mes: mejor día de ventas y mejor franja horaria de dos horas.
- La condición Contado/Crédito se sigue calculando en el DTO, pero ya no se
  muestra como gráfico. Las ventas viejas sin detalle de pago se agrupan como
  “Sin detalle” en medios de pago.
- Los cálculos se hacen en memoria sobre ventas con detalle, compras y productos;
  no hay consultas agregadas en SQL todavía.

### Reportes (`ReporteService`)

- Arma los reportes en memoria (resumen, ventas, compras, inventario,
  movimientos, anulaciones, productos sin movimiento y margen) con exportación
  CSV y vista imprimible.
- En los reportes de ventas y compras se listan todos los documentos del rango,
  pero los totales y el ticket promedio excluyen los **anulados**; se muestra un
  KPI de anulados.
- El reporte de anulaciones filtra por fecha de anulación, no por la fecha
  original del comprobante.
- El margen y las ventas por producto buscan el costo/categoría incluso en
  productos inactivos. El costo usado sigue siendo el actual, no el histórico
  del momento de la venta (deuda de v2).

### Punto de venta (`/ui/pos`)

- **Paso 1:** carga por código de barras (`Producto.codigoBarras`) o carga
  manual desde el selector de productos; se maneja cantidad, stock y total.
- **Paso 2 (cliente y pago integrados):** exige seleccionar un cliente de la
  base y permite agregar uno nuevo desde la misma pantalla. El pago se carga por
  defecto en efectivo; se pueden agregar más filas para pagos mixtos, cada una
  con un solo medio de pago. Se cargan montos, referencia, efectivo recibido y
  vuelto calculado; al confirmar se crea una venta `Contado` reutilizando
  `VentaService`.
- El POS no usa listas de precios; toma `precioVenta` del producto. Las ventas
  a crédito siguen por el formulario de Ventas y no registran pagos todavía.

### Eliminaciones

Se validan por conteo y lanzan `BusinessException` con mensaje en español, que
el frontend muestra como toast.

## 6. Manejo de errores

`GlobalExceptionHandler` captura `Throwable` y distingue:

- Petición de UI (`/ui/**` o header `HX-Request`) → responde JSON con
  `error`/`path` + header `HX-Trigger` con un `showToast` para que el frontend
  muestre el mensaje.
- Petición API → JSON `{timestamp, status, error, message, path}`.

Mapeo: `ResourceNotFoundException` → 404; `StockInsuficienteException`,
`BusinessException`, `ConstraintViolationException`,
`IllegalArgumentException/StateException` → 400; resto → 500.

## 7. Rutas principales

### API REST

- `GET/POST /api/productos`, `GET/PUT/DELETE /api/productos/{id}`,
  `GET /api/productos/{id}/movimientos`, `GET /api/productos/por-codigo?codigo=`
- `GET /api/formas-pago`
- `GET/POST /api/clientes`, `GET/PUT/DELETE /api/clientes/{id}`
- `GET/POST /api/proveedores`, `GET/PUT/DELETE /api/proveedores/{id}`
- `GET/POST /api/producto-categorias`,
  `GET/PUT/DELETE /api/producto-categorias/{id}`
- `GET/POST /api/ventas`, `GET /api/ventas/{id}`,
  `POST /api/ventas/{id}/anular`; `POST /api/ventas` acepta `pagos` en el JSON.
- `GET/POST /api/compras`, `GET /api/compras/{id}`,
  `POST /api/compras/{id}/anular`
- `GET /api/dashboard`
- `POST /api/app/cerrar` → cierre ordenado solicitado desde el menú del avatar
- `GET /api/dev/seed/status`, `POST /api/dev/seed/generar?confirmar=true`,
  `POST /api/dev/seed/limpiar?confirmar=true`

### UI (HTMX/Pebble)

- `/` → redirige a `/ui/asistente` (página de inicio)
- `/ui/asistente` → asistente de consultas del negocio
- `/ui/dashboard` → panel (dashboard)
- `/ui/productos/list|form|buscar-producto|movimientos?id=|save|delete/{id}`
- `/ui/categorias/list|form|save|delete/{id}`
- `/ui/proveedores/list|form|buscar-proveedor|save|delete/{id}`
- `/ui/clientes/list|form|buscar-cliente|save|delete/{id}`
- `/ui/pos` → punto de venta
- `/ui/ventas/list|form|detalle|save|anular/{id}`
- `/ui/compras/list|form|detalle|buscar-producto|save|anular/{id}`
- `/ui/configuracion` → backups, descarga, restauración desde archivo y borrado seguro

Listados paginados con `?page=&size=` (default 10) y búsqueda con `?q=` (LIKE
case-insensitive sobre nombre/SKU/RUC). Los reportes se navegan desde el submenú
**Reportes** del menú lateral; `/ui/reportes` redirige a `/ui/reportes/resumen` y
las exportaciones CSV están en `/ui/reportes/exportar/{tipo}`.

## 8. Persistencia y datos iniciales

- Base H2 en archivo **estable**: `~/.mimbre/data/database.mv.db`, URL
  `jdbc:h2:file:${user.home}/.mimbre/data/database;DB_CLOSE_DELAY=-1;AUTO_SERVER=TRUE`,
  usuario `sa` sin contraseña. No depende del directorio desde el que se ejecute
  y sobrevive a `mvn clean`.
- `LegacyDataMigrator` corre al inicio y, si `~/.mimbre/data` está vacío, copia
  la base, la plantilla y los backups de `./data` o `./target/data`. Nunca borra
  el origen.
- **Esquema versionado con Flyway** (`datasources.default.schema-generate=NONE`):
  - `V1__baseline.sql`: las 8 tablas del MVP.
  - `V2__fecha_anulacion.sql`: columnas `fecha_anulacion` en venta y compra.
  - `V3__integridad.sql`: timestamps, `activo`, unique, checks, foreign keys e
    índices.
  - `V4__categoria_fk.sql`: agrega `producto.categoria_id`, crea las categorías
    que existían solo como texto y enlaza los productos.
  - `V5__kardex.sql`: `movimiento_stock`, `costo_actual`, `stock_minimo` y el
    saldo inicial de cada producto.
  - `V6__secuencias.sql`: `secuencia_comprobante` y backfill desde los numeros
    existentes.
  - `V7__proveedor_opcional.sql`: quita el `NOT NULL` de los campos opcionales
    de proveedor (nombre, RUC, teléfono, email, dirección).
  - `V8__proveedor_ruc_obligatorio.sql`: vuelve obligatorios RUC y nombre del
    proveedor.
  - `V9__producto_precios.sql`: separa `precio_venta` y `precio_compra` en el
    producto.
  - `V10__pos_pagos_codigo_barras.sql`: agrega `producto.codigo_barras`,
    `forma_pago`, `venta_pago` y los medios de pago iniciales.
  - `V11__cliente_opcional.sql`: quita el `NOT NULL` de `cliente.telefono`,
    `cliente.email` y `cliente.direccion`; solo nombre y RUC siguen siendo
    obligatorios.
  - `V12__venta_costo_unitario.sql`: agrega `venta_detalle.costo_unitario` y lo
    completa con el costo actual para ventas viejas; las ventas nuevas guardan el
    costo del momento de la venta.
  - `baseline-on-migrate=true` y `baseline-version=1`: una base existente sin
    historial se marca como versión 1 y solo se aplican las migraciones nuevas,
    sin perder datos.
- `DatabaseInitializer` (en `StartupEvent`): usa `~/.mimbre/data`, crea la base
  "plantilla" `database_empty.mv.db` (8 tablas), corre el seed **solo la primera
  vez** (marcador `.initialized`) y al final llama a `BackupService`. Se puede
  desactivar con `app.init.enabled=false` (lo usan los tests).
- `BackupService`: crea respaldos consistentes con `BACKUP TO` de H2 en
  `~/.mimbre/backups/database-AAAAmmdd-HHmmss.zip`; sigue listando y restaurando
  los `.mv.db` antiguos. Borra las copias más viejas que
  `app.backup.retention-days` (30 por defecto). Propiedades:
  `app.backup.enabled`, `app.backup.dir`, `app.backup.retention-days`.
  También importa un `.zip` o `.mv.db` enviado desde otra instalación (valida que
  tenga las tablas básicas de Mimbre y acepta hasta 200 MB), resuelve descargas
  sólo dentro de la carpeta de backups y expone si hay una restauración o borrado
  pendiente. Endpoints de UI: `GET /ui/configuracion/backups/descargar?archivo=`
  y `POST /ui/configuracion/restaurar-archivo` (multipart).
- Al restaurar (al arrancar, antes de abrir H2), `DatabaseMaintenance` guarda
  primero una copia de la base actual con prefijo
  `database-pre-restauracion-AAAAmmdd-HHmmss-SSS.mv.db`; si la restauración
  falla, vuelve a dejar esa copia. Los backups `.zip` se restauran extrayendo el
  `.mv.db` que contienen.
- Restaurar y borrar son operaciones **diferidas**: la UI escribe
  `.restore-request` o `.delete-request` y muestra un aviso; se aplican recién al
  cerrar y volver a abrir Mimbre, antes de abrir H2. Programar una operación
  limpia el marcador opuesto y asegura `.initialized` para no volver a sembrar
  datos demo.
- `DemoDataSeeder` carga 10 categorías, 10 proveedores, 15 clientes y 49
  productos con precios en guaraníes.
- `DevSeedController` permite generar 100 clientes, 100 productos, 50 compras y
  500 ventas por HTTP, y consultar conteos. **No tiene autenticación**: está
  pensado para desarrollo/demo.

## 9. Ejecución, build y distribución

```bash
./mvnw mn:run          # desarrollo
./mvnw clean package    # JAR (shade) → target/mimbre-0.1.jar
python build.py         # package + jpackage → release/Mimbre (JRE incluido)
```

- `build.py` detecta SO, ejecuta `clean package -DskipTests` y arma un
  **app-image** con `jpackage` (`--name Mimbre`, main class
  `com.app.Application`). Salidas: `release/Mimbre/Mimbre.exe` (Windows),
  `release/Mimbre/bin/Mimbre` (Linux), `release/Mimbre.app` (macOS).
- `Application.main` detecta si corre desde JAR (empaquetado) o IDE, **verifica
  si el puerto 8000 ya está ocupado** (si lo está, avisa y abre el navegador en
  vez de fallar), abre el navegador automáticamente solo en modo empaquetado y
  crea el ícono de bandeja con "Abrir en navegador" y "Salir". El avatar **A**
  de la barra superior abre un menú con **Cerrar aplicación**, que confirma,
  cierra el contexto de Micronaut y termina el proceso de forma ordenada.
- GitHub Actions compila en los tres SO y publica los artefactos en un release al
  pushear un tag `v*`.

## 10. Convenciones y estilo

- Código, nombres de clases, mensajes de error, vistas y comentarios en
  **español**.
- Paquetes por feature; DTOs separados de entidades; mapeo **manual** (sin
  MapStruct).
- Servicios `@Singleton` con `@Transactional` en escrituras; repositorios
  `@JdbcRepository(dialect = Dialect.H2)` con `@Query` para búsquedas.
- Vistas Pebble con `layout.html` como base (`{% block content %}`), fragmentos
  reutilizables (paginación, modales, selector de tamaño de página).
- Todos los `<select>` usan el componente `vanilla-select`
  (`class="form-control vanilla-select"`); no se usan selects nativos.
- UI: tema claro/oscuro y paletas de color persistidas en `localStorage`
  (`mimbre-theme`, `mimbre-palette`), modales propios, toasts, ripple,
  `vanilla-select`, HTMX para navegación sin recarga. Las paletas disponibles
  son Cyan, Emerald, Orange, Bordó, Violet y Grafito; cada una define
  `--primary-base` y el `--primary` efectivo se deriva por tema (15% más claro
  en oscuro, 15% más oscuro en claro) para conservar el contraste.
- Frontend sin bundler ni npm: JS y CSS servidos como estáticos desde
  `src/main/resources/public`.

## 11. Limitaciones y deudas técnicas

- **Aplicación local, monousuario y sin login.** No hay multiempresa,
  autenticación, sesiones ni roles: la app se abre directo en la PC del negocio
  y, si existe, el usuario es predeterminado y transparente. Los endpoints de
  desarrollo están expuestos.
- **Tests** (39): humo, baseline, migración, integridad, seed, kardex,
  numeración, proveedor, reportes (anulados/inactivos), validaciones de
  venta/compra, pagos/código de barras, dashboard, alertas, asistente y
  backup/restauración. Todavía no hay tests de caja, cobranzas ni UI.
- **Soft delete con administración básica**: Clientes, Productos, Categorías y
  Proveedores tienen campo **Estado** en el formulario y filtros
  **Todos / Activos / Inactivos** en el listado.
- El stock se escribe solo vía `MovimientoStockService`, pero sin bloqueo
  optimista: en teoría dos ventas simultáneas podrían pisarse (la app es
  monousuario local, así que hoy no ocurre).
- La numeración usa `secuencia_comprobante`; un número manual válido sincroniza
  el contador, pero solo se aceptan los formatos configurados.
- **Caja y cobranzas siguen en v2.** Los pagos de venta ya se registran, pero no
  hay sesión de caja ni cuentas por cobrar; una venta a crédito no admite
  anticipos ni pagos parciales en v1.
- **Sin listas de precios.** El POS trabaja con el único `precioVenta` del
  producto.
- `Producto.categoria` sigue existiendo como cache del nombre; la fuente de
  verdad es `categoria_id`. Hay que mantener ambos sincronizados al guardar.
- `movimiento_stock` es el historial del stock: solo se inserta. `producto.stock`
  es un cache que se actualiza en la misma transacción que el movimiento.
- Dashboard con lógica de fallback discutible y agrupación por `dd/MM` que mezcla
  años.
- No hay exportación a XLSX ni impresión de facturas por comprobante; los
  reportes sí tienen CSV y vista imprimible.
- Los listados de ventas/compras se cargan completos en memoria para el
  dashboard y los filtros (no hay consultas agregadas en SQL).
- `DevSeedController.limpiar` está incompleto (solo devuelve conteos, no borra).

## 12. Resumen en una frase

> Mimbre es una aplicación de escritorio offline para la gestión comercial de un
> pequeño negocio paraguayo, construida con Java 21 + Micronaut 4.8 + H2 +
> Pebble/HTMX, que administra productos, categorías, clientes, proveedores,
> ventas y compras con control de stock, y se distribuye como ejecutable
> multiplataforma con JRE incluido.
