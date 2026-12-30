# PROGRESS.md — Estado de desarrollo de Mimbre

> **Este es el documento que un agente de IA debe leer primero.** Responde en un
> vistazo: dónde estoy, qué terminé, qué estoy haciendo, qué sigue y qué me
> bloquea. Contexto del sistema: `CONTEXT.md`. Reglas de trabajo: `AGENTS.md`.
> Plan por hitos y revisiones: `PLAN.md`. Traspaso de sesión: `PROCESS.md`.

**Última actualización:** 2026-12-29 · **Versión:** 1.0 · **Rama:** `main` · **Commit v1:** `e27bee7`
**Tests:** 39 · **Cobertura:** sin medir

---

## ⚡ Snapshot para IA (leer primero)

> Si sos un agente: leé esta tabla, después `## Ahora` y `## En curso`, y recién
> entonces proponé o ejecutá. No asumas que algo está hecho porque exista el
> archivo: verificá contra `## Hecho` y contra el repo.

| Pregunta | Estado al 2026-12-27 |
|---|---|
| **¿Qué es el proyecto?** | **Mimbre**: gestión comercial de escritorio para un pequeño negocio paraguayo (productos, categorías, clientes, proveedores, ventas, compras, stock y dashboard). Java 21 + Micronaut 4.8 + H2 + Pebble/HTMX, offline en `http://localhost:8000`. |
| **¿En qué fase está?** | **v1.0 cerrada como base operativa interna.** M0–M3 aprobados, más dashboard, reportes, backups y configuración. Caja, cobranzas, gastos y devoluciones quedan para **v2**. |
| **¿Qué está terminado y usable?** | CRUD de productos, categorías, clientes y proveedores; precios de venta y compra; ventas y compras; kardex; anulaciones; pagos mixtos y vuelto en Ventas; **POS por código de barras**; asistente de consultas como página de inicio; dashboard con 4 KPIs y gráficos monocromos; reportes con CSV; búsqueda global; ajuste de stock con motivo; configuración, backups descargables/importables, restauración y borrado seguro; build multiplataforma. |
| **¿Qué estoy haciendo ahora?** | **Cierre ordenado desde la UI:** el menú del avatar **A** permite cerrar Mimbre; el dashboard ya tiene selector de mes, costo histórico de venta (`V12`) y etiquetas de activos. |
| **¿Cuál es la próxima acción concreta?** | Revisar el asistente y el dashboard, y avanzar con el cierre de v1 (versión/build/docs, anulación de ventas pagadas y backup). Después, iniciar **v2 por M4 — Caja**. |
| **¿Qué me bloquea?** | Nada. |
| **¿Qué decisión está pendiente?** | Orden fino de v2. Recomendación registrada: Caja → formas de pago → Cobranzas → Gastos. |
| **¿Qué NO asumir?** | Que hay caja, cobranzas, gastos o devoluciones: **no las hay en v1**. Kardex, secuencias, reportes, backups, pagos de venta y POS sí. El login no existe por diseño. |
| **¿Dónde toco si...?** | Ver `AGENTS.md` §4 (mapa del código) y §5 (anatomía de un feature). |
| **¿Cómo sé que terminé?** | Criterio del hito en `PLAN.md` + checklist de `AGENTS.md` §9. |

### Frescura del documento (importante para la IA)

1. El commit del encabezado debe coincidir con `git rev-parse --short HEAD`.
2. Si el snapshot tiene **más de 7 días**, el commit no coincide, o `git status`
   muestra cambios sin registrar: **preguntá antes de asumir**.
3. Si el código contradice este documento, **gana el código**: corregí el
   documento en el mismo cambio.
4. Nunca borres entradas de `## Hecho` ni del `## Registro de avances`: son
   historial. Solo se agrega.

---

## Protocolo para agentes de IA

1. Leer `## ⚡ Snapshot`, `## Ahora` y el hito correspondiente de `PLAN.md`.
2. Contrastar con el repo: `git log -1`, `git status`, `./mvnw test`.
3. Si la tarea pedida no está en `## Ahora` ni en `## En curso`, preguntar si se
   agrega antes de empezar.
4. Al terminar: marcar `[x]`, mover la tarea a `## Hecho` con fecha, agregar una
   línea en `## Registro de avances` y actualizar el snapshot y el encabezado.
5. Si el cambio altera dominio, arquitectura o rutas, actualizar también
   `CONTEXT.md`.

---

## Cómo usar este archivo (humano)

1. Marcá `[x]` **solo cuando esté probado**, no cuando esté codeado.
2. Al terminar una tarea: movela a **Hecho** con fecha y referencia (commit, PR o "probado a mano").
3. Lo que no vas a hacer ahora va a **Backlog**, no a **Ahora**.
4. Una tarea = un resultado verificable. Si es grande, partila en subtareas.
5. En cada sesión: actualizá el **Snapshot**, mové tarjetas y agregá una línea al **Registro**.
6. Si una tarea cambia el dominio o la arquitectura, actualizá también `CONTEXT.md`.

**Prioridades:** `alta` = bloquea o duele · `media` = mejora concreta · `baja` = nice to have.

---

## Ficha técnica

| Campo | Valor |
|---|---|
| Versión | 1.0 |
| Java / Micronaut | 21 / 4.8.0 |
| Base de datos | H2 en `~/.mimbre/data/database.mv.db` (backups en `~/.mimbre/backups`) |
| Puerto | 8000 |
| Tests | 39 (humo, baseline, migración, integridad, seed, kardex, numeración, proveedor, reportes, validaciones, pagos/código de barras, dashboard, alertas, asistente, backup y restauración) |
| Distribución | `jpackage` app-image (Win/Linux/macOS) vía `build.py` + CI |
| Último commit | `d2ba73d` + correcciones de v1 sin commitear |

---

## Ahora (máximo 3)

- [ ] **M3 — Numeración** · `alta` — **implementado, en revisión**
  - `secuencia_comprobante` con prefijo/longitud, backfill desde los números existentes y `FOR UPDATE` en la transacción.
  - Ventas y compras usan la secuencia; unique ya impedía duplicados.
  - Criterio: borrar un comprobante no reutiliza su número y la secuencia sobrevive reinicios.

- [ ] **Tests mínimos de ventas y compras** · `alta`
  - Cubrir: venta descuenta stock, venta sin stock falla, anular venta repone, compra aumenta stock, anular compra reduce.
  - Criterio: `./mvnw test` verde con al menos esos 5 casos.

---

## En curso

> Mové acá lo que estés haciendo. Una sola cosa a la vez si es posible.

- [ ] **Revisión de M3** — demo de `PLAN.md` §5: crear 3 ventas, anular/borrar la del medio y verificar que la siguiente no reutiliza.

---

## Próximo

### Calidad y datos

- [ ] **Stock atómico con bloqueo optimista** · `baja`
  - Hoy todo pasa por `MovimientoStockService`, pero sin lock; la app es monousuario local.
  - Criterio: `UPDATE ... WHERE stock >= ?` o versión optimista, con test.

- [ ] **Completar o eliminar `DevSeedController.limpiar`** · `baja`
  - Hoy solo devuelve conteos, no borra.
  - Criterio: borra en orden respetando dependencias, o se elimina el endpoint.

### Producto

- [ ] **Reportes** · `media`
  - El ítem del sidebar existe pero no tiene ruta.
  - Criterio: al menos ventas por período y productos más vendidos, o se quita el enlace.

- [ ] **Exportar / imprimir factura (PDF)** · `media`
  - Hoy el detalle es solo HTML.
  - Criterio: botón "Imprimir/PDF" que genere la factura con los datos del snapshot.

- [ ] **Dashboard con consultas agregadas** · `media`
  - Hoy carga todas las ventas en memoria y agrupa por `dd/MM` (mezcla años).
  - Criterio: `SUM`/`GROUP BY` en SQL y serie separada por año.

- [ ] **Normalizar `Producto.categoria` a FK** · `media`
  - Es M1b: `categoria_id` + migración de datos + formularios y seed por ID.

### Distribución

- [ ] **Instaladores nativos** · `baja`
  - Hoy es app-image portable; evaluar `.msi` (Windows), `.dmg` (macOS), `.deb` (Linux).
  - Criterio: instalador generado en CI y probado en cada SO.

- [ ] **Firma de código / notarización (macOS, Windows)** · `baja`
  - Evita warnings de "app no verificada".
  - Criterio: build firmado en CI (requiere certificados).

- [ ] **Rotación de logs y nivel configurable** · `baja`
  - Criterio: `logback.xml` con rotación diaria y perfil de producción.

---

## Hecho

### Base de datos y calidad

- [x] **Fix guardado de precios de producto** (2026-12-17): los precios visibles se siguen formateando con separador de miles, pero el formulario envía el valor crudo mediante inputs ocultos; se actualizó `main.js` con cache-busting. Así un precio como `450.000` se guarda como `450000` y no como `450`.
- [x] **Backup: descarga, importación y estado pendiente** (2026-12-27): cada backup se puede descargar a una ubicación elegida; se puede importar un `.zip`/`.mv.db` desde el disco con validación de tablas básicas, y la restauración/borrado programados muestran un aviso persistente para reiniciar Mimbre. Tests `BackupServiceTest` y `DatabaseMaintenanceTest`.
- [x] **Clientes con datos opcionales** (2026-12-27): solo `nombre` y `rucDocumento` son obligatorios; `telefono`, `email` y `direccion` se pueden dejar vacíos y se guardan como `NULL`. El correo, si se informa, sigue validándose. Test `ClienteTest` y migración `V11__cliente_opcional.sql`.
- [x] **Estado Activo/Inactivo en catálogos** (2026-12-29): Clientes, Productos, Categorías y Proveedores tienen campo **Estado** en el formulario; los listados incorporan filtros **Todos / Activos / Inactivos** para poder recuperar registros desactivados. Test `ClienteTest`.
- [x] **Dashboard con período y costo histórico** (2026-12-29): selector de mes, `GET /api/dashboard?mes=AAAA-MM`, mensaje “Sin ventas”, etiquetas de activos, aviso de productos vendidos sin costo, historial con productos inactivos, top por ID y `V12__venta_costo_unitario.sql`. Tests `DashboardTest`, `ReportesTest` y `AsistenteTest`.
- [x] **Cerrar aplicación desde el menú del usuario** (2026-12-29): el avatar **A** de la barra superior abre un menú con **Cerrar aplicación**; confirma, muestra el aviso de cierre y llama a `POST /api/app/cerrar`, que cierra el contexto de Micronaut y termina el proceso.
- [x] **Asistente como página de inicio** (2026-12-17): nueva página `/ui/asistente` con título, input, autocompletado, preguntas sugeridas y respuestas con texto, lista, gráfico y enlace; parser local para ventas, ganancia estimada, productos más vendidos, medios de pago, ticket, bajo stock y stock dormido. API `/api/asistente/consultar`. El dashboard pasó a llamarse Panel. Test `AsistenteTest`.
- [x] **Dashboard paso 1** (2026-12-14): de 8 tarjetas KPI a 4 tarjetas (ventas del mes con hoy y variación, ganancia estimada con margen y aviso de productos sin costo, ticket promedio con facturas, bajo stock); compras/inventario/catálogo en franja secundaria; colores de gráficos tomados de `--chart-1..5` del tema, categorías agrupadas en top 4 + Otros y refresco al cambiar tema/paleta. Test `DashboardTest`.
- [x] **Dashboard paso 2** (2026-12-14): ventas por categoría en barras monocromas, gráfico de medios de pago, ventas y ganancia estimada de 6 meses y top productos con importe/unidades. El aviso de productos sin costo pasó a una sección de alertas. Test `DashboardTest`.
- [x] **Dashboard paso 3** (2026-12-14): reposición sugerida con promedio diario y días de cobertura, alerta de stock dormido con valor inmovilizado y nombres, e insights de mejor día y mejor franja horaria. Test `DashboardTest`.
- [x] **Alertas del dashboard en tarjeta** (2026-12-14): la sección de alertas usa el mismo marco que los gráficos, con enlaces a Productos y al reporte Sin movimiento; se corrigió la pluralización.
- [x] **Centro de alertas** (2026-12-14): página propia `/ui/alertas` y API `/api/alertas` con productos sin costo y stock dormido en detalle; campana en la barra superior; la paleta pasó al pie del menú lateral. Test `AlertaTest`.
- [x] **Paleta Grafito y adaptación por tema** (2026-12-14): se agregó la sexta paleta Grafito; cada paleta ahora define `--primary-base` y el primary efectivo se aclara/oscurece según el tema para conservar contraste.
- [x] **Reportes en el menú** (2026-12-14): los 11 reportes pasaron del hub de tarjetas a un submenú desplegable de Reportes en la barra lateral; `/ui/reportes` redirige a Resumen ejecutivo y se quitó el botón “Reportes” del encabezado de cada reporte.
- [x] **POS, pagos y código de barras v1** (2026-12-14): `V10` agrega `producto.codigo_barras`, `forma_pago` y `venta_pago`; POS en dos pasos (código de barras/carga manual; cliente y pago integrados con efectivo por defecto, pagos mixtos y vuelto calculado); pagos mixtos también en Ventas. Tests `PosPagosTest`.
- [x] **Reportes reales** (2026-12-14): ventas y compras excluyen anulados de totales y ticket promedio, muestran KPI de anuladas; margen y ventas por producto conservan costo/categoría de productos inactivos. Test `ReportesTest`.
- [x] **Backup y restauración seguros** (2026-12-14): backup consistente con `BACKUP TO` en `.zip`, compatibilidad con `.mv.db`, copia previa de la base antes de restaurar y vuelta atrás si falla. Tests `BackupServiceTest` y `DatabaseMaintenanceTest`.
- [x] **Validaciones de venta y compra** (2026-12-14): DTOs y API con `@Valid`, servicios validan producto, cantidad, condición y cliente; stock agregado por producto; un número manual válido sincroniza la secuencia. Test `VentaCompraValidacionTest`.
- [x] **M0 — Base segura** (2026-11-23): Flyway V1/V2, baseline, backup automático, `database_empty` completa y 2 tests. Aprobado al continuar con M1.
- [x] **M1 — Integridad** (2026-11-23): datos en `~/.mimbre`, V3, soft delete, categoría FK (V4) y 7 tests. Aprobado al continuar con M2.
- [x] **M2 — Kardex** (2026-11-23): V5, movimientos, costo promedio, stock mínimo y 8 tests. Aprobado al continuar con M3.

### Núcleo de negocio

- [x] CRUD de **productos** (API + UI), con SKU, precio, stock y categoría.
- [x] CRUD de **categorías** de producto, con validación de borrado si tienen productos.
- [x] CRUD de **clientes**, con validación de borrado si tienen ventas.
- [x] CRUD de **proveedores**, con validación de borrado si tienen compras.
- [x] **Ventas**: carrito, validación de stock, descuento automático, total calculado en servidor, factura autogenerada `001-001-%07d`, detalle y filtro por estado.
- [x] **Anulación de ventas** con reposición de stock y `fechaAnulacion`.
- [x] **Compras**: registro, aumento de stock, costo, factura `COMP-%07d`, detalle y filtro por estado.
- [x] **Anulación de compras** con reducción de stock.
- [x] **Dashboard**: KPIs, gráficos y productos con bajo stock.
- [x] Búsqueda por nombre/SKU/RUC y paginación en todos los listados.
- [x] Semilla demo (10 categorías, 10 proveedores, 15 clientes, 49 productos) y endpoints de datos masivos.

### UI / UX

- [x] Layout con sidebar, navbar, tema claro/oscuro y paletas persistidas en `localStorage`.
- [x] Navegación sin recarga con HTMX sobre `#id-main`.
- [x] Modales propios, toasts de éxito/error, `vanilla-select`, selector de tamaño de página.
- [x] Assets vendorizados para funcionar **offline** (HTMX, Chart.js, FontAwesome, fuentes).
- [x] Manejo global de errores con mensajes en español y toast vía `HX-Trigger`.
- [x] Dashboard ampliado y compacto: 8 KPIs, 4 gráficos combinados con relieve, ranking top y bajo stock.
- [x] **Pie del menú lateral** (2026-12-27): el avatar `A` fue reemplazado por un engranaje que abre `/ui/configuracion`; el icono de paleta se mantiene al lado.
- [x] **Asistente: ranking de clientes** (2026-12-27): nueva intención “mejores clientes” con gráfico y enlace al reporte; se agregaron “¿Cuáles son mis mejores clientes este mes?” y “¿Cuánto vendí este año?” a las sugerencias.

### Infraestructura

- [x] H2 en archivo con `AUTO_SERVER`, creación de `./data` y base plantilla `database_empty`.
- [x] Arranque con chequeo de puerto ocupado, apertura del navegador y bandeja del sistema.
- [x] JAR sombreado + `jpackage` (app-image con JRE incluido) mediante `build.py`.
- [x] CI multiplataforma (Windows/Linux/macOS) y release automático en tags `v*`.
- [x] `README.md` con comandos de build y ejecución.

### Documentación

- [x] `CONTEXT.md`: qué es el sistema, arquitectura, modelo, reglas y limitaciones. (2026-11-23)
- [x] `AGENTS.md`: convenciones y guía operativa para agentes. (2026-11-23)
- [x] `PROGRESS.md`: este archivo. (2026-11-23)

---

## Backlog (sin compromiso)

- [ ] Cuentas corrientes / pagos parciales de ventas a crédito.
- [ ] Impuestos y descuentos por línea.
- [ ] Multi-sucursal / multi-depósito.
- [ ] Importación/exportación CSV de productos y clientes.
- [ ] Etiquetas o códigos de barras.
- [ ] Usuarios y auditoría (quién hizo cada venta/anulación).
- [ ] Modo kiosco / pantalla táctil.
- [ ] Tests E2E de UI (Playwright u similar).
- [ ] Accesibilidad y atajos de teclado.

---

## Decisiones

> Registro corto de decisiones que condicionan el futuro. Formato: fecha — decisión — por qué.

- **2026-11-23 — Secuencias de comprobantes.** `secuencia_comprobante` con `FOR UPDATE` reemplaza `count() + 1`. Motivo: no reutilizar números al borrar y sobrevivir reinicios.
- **2026-11-23 — Kardex como única vía de stock.** `producto.stock` es cache; cada cambio escribe `movimiento_stock` en la misma transacción. Motivo: poder explicar diferencias y calcular costo.
- **2026-11-23 — Categoría como FK.** `producto.categoria_id` es la fuente de verdad; `producto.categoria` queda como cache del nombre para las vistas. Motivo: integridad real sin rehacer todas las pantallas.
- **2026-11-23 — Datos en `~/.mimbre`.** La base, la plantilla y los backups viven en la carpeta del usuario; `LegacyDataMigrator` copia una vez desde `./data` o `target/data`. Motivo: sobrevivir a `mvn clean` y no depender del directorio de ejecución.
- **2026-11-23 — Flyway es el dueño del esquema.** `schema-generate=NONE`; `V1` baseline, `V2` fecha_anulacion y `baseline-on-migrate` para bases existentes. Motivo: migrar sin perder datos y dejar de tocar el esquema a mano.
- **2026-11-23 — Aplicación local, monousuario y sin login.** Se descarga y se ejecuta en la PC del negocio; no hay multiempresa, ni roles, ni pantalla de acceso. Puede existir un usuario predeterminado, pero es transparente para el usuario. Motivo: simplicidad y offline. _No agregar `usuario`, `rol`, `permiso` ni `empresa_id`._
- **2026-11-23 — Sin ORM JPA.** Micronaut Data JDBC directo. Motivo: menos magia, SQL predecible.
- **2026-11-23 — Frontend sin bundler.** Pebble + HTMX + JS vanilla y assets locales. Motivo: offline y cero toolchain de npm.
- **2026-11-23 — Snapshot en detalles de venta/compra.** Se copian nombre y precio. Motivo: la factura histórica no debe cambiar si cambia el producto.
- **2026-12-14 — Pagos en v1 sin caja.** `forma_pago` y `venta_pago` guardan los pagos de la venta; el vuelto no se persiste (se calcula con `montoRecibido - monto`). POS y ventas de contado admiten medios mixtos; las ventas a crédito no registran pagos hasta Cobranzas (v2).

---

## Registro de avances

| Fecha | Qué | Referencia |
|---|---|---|
| 2026-12-29 | Menú del avatar con “Cerrar aplicación” y endpoint de cierre ordenado | 39 tests en verde |
| 2026-12-29 | Dashboard: selector de mes, costo de venta histórico (`V12`), historial de productos inactivos, top por ID, etiquetas de activos y aviso de costo | 39 tests en verde |
| 2026-12-29 | Campos Estado Activo/Inactivo en los cuatro formularios de catálogo y filtros Todos/Activos/Inactivos en los listados | 38 tests en verde |
| 2026-12-27 | Fix esquema de clientes: V11 quita `NOT NULL` de teléfono, email y dirección | 37 tests en verde |
| 2026-12-27 | Clientes: solo nombre y RUC obligatorios; el resto de los datos pasa a ser opcional | 37 tests en verde |
| 2026-12-27 | Backups descargables, restauración desde archivo del disco, validación de base, avisos de operación pendiente y límite de subida de 200 MB | 35 tests en verde |
| 2026-12-27 | Engranaje de Configuración en el pie del menú y ranking de mejores clientes en el asistente | 31 tests en verde |
| 2026-12-17 | Asistente como página de inicio con preguntas sugeridas, autocompletado y respuestas con gráfico; dashboard renombrado Panel | 31 tests en verde |
| 2026-12-17 | Fix guardado de precios de producto: el formulario envía el valor crudo además del texto formateado | 30 tests en verde |
| 2026-12-14 | Se agregó la paleta Grafito y el color principal de todas las paletas ahora se adapta suavemente al tema oscuro/claro | 30 tests en verde |
| 2026-12-14 | Centro de alertas en página propia, campana en la barra superior y paleta movida al pie del menú lateral | 30 tests en verde |
| 2026-12-14 | “Ingresos por día” y “Ventas y ganancia estimada” pasaron a una fila 50/50 en el dashboard | 29 tests en verde |
| 2026-12-14 | Alertas del dashboard convertidas en tarjeta, con enlaces a Productos y al reporte Sin movimiento | 29 tests en verde |
| 2026-12-14 | Reportes movidos al submenú lateral; hub de tarjetas eliminado y `/ui/reportes` redirige a Resumen ejecutivo | 29 tests en verde |
| 2026-12-14 | Cyan restaurado como paleta principal; Sunset eliminado; Bordó queda como opción y Violeta se mantiene | 29 tests en verde |
| 2026-12-14 | Dashboard paso 3: reposición con días de stock, alerta de stock dormido y mejor día/franja de ventas | 29 tests en verde |
| 2026-12-14 | Paleta principal reemplazada por Bordó (#B84A5C); icono de bandeja, glow de tarjetas KPI y colores de gráficos actualizados | 29 tests en verde |
| 2026-12-14 | Dashboard paso 2: medios de pago, categorías en barras, ventas/ganancia y top productos con importe | 29 tests en verde |
| 2026-12-14 | Dashboard paso 1: 4 tarjetas KPI, aviso de productos sin costo, variación mensual y gráficos con paleta monocroma del tema | 29 tests en verde |
| 2026-12-14 | POS v1: código de barras, carga manual, cliente con alta rápida, pagos mixtos y vuelto; pagos agregados a Ventas | 28 tests en verde |
| 2026-12-14 | Cierre de v1: reportes reales (anulados e inactivos), backup/restauración segura con copia previa y validaciones de venta/compra | 23 tests en verde |
| 2026-11-25 | v1.0 cerrada: precios venta/compra, reportes, configuración, backups, restauración/borrado, ajuste de stock, bajo stock accionable, presets de fecha y paleta de gráficos | v1.0 |
| 2026-11-25 | Alcance de v2 registrado: Caja, Cobranzas, Gastos/ganancia real, CxP, Devoluciones y costo histórico de venta | PLAN §9 |
| 2026-11-24 | Fix Proveedores: campos opcionales; `V7` quita `NOT NULL` de la tabla vieja y se normalizan RUC/email vacíos | UI |
| 2026-11-24 | Fix Proveedores: email vacío ya no devuelve 400; validación con `@Pattern` que acepta vacío | UI |
| 2026-11-24 | Fix Proveedores: “Nuevo/Editar” quedaba en blanco por `hx-select` sobre un fragmento; se quitó el select | UI |
| 2026-11-23 | Se crea `PROCESS.md` con el traspaso y los próximos pasos | traspaso |
| 2026-11-23 | Dashboard rediseñado: KPIs compactos, evolución con área degradada, composición en 2 doughnuts, ventas vs compras y ranking top | UI |
| 2026-11-23 | UI Venta/Compra: sin título "Detalle de Productos", botón Agregar a la derecha y estilo secundario; total alineado | UI |
| 2026-11-23 | Regla de UI: todos los `<select>` usan `vanilla-select`; clientes, proveedores, productos y condiciones incluidos; modal de producto a 760px | UI |
| 2026-11-23 | **M3 implementado**: `V6` con `secuencia_comprobante`, backfill y uso en ventas/compras; 10 tests | M3 |
| 2026-11-23 | Verificado: dos ventas reales → `001-001-0000001` y `...0002`; secuencia persiste y no reutiliza | M3 |
| 2026-11-23 | **M2 implementado**: `V5` con `movimiento_stock`, `costo_actual`, `stock_minimo`; 49 movimientos iniciales; venta/anulación/ajuste verificados | M2 |
| 2026-11-23 | UI de movimientos por producto y campos de costo/stock mínimo; dashboard usa el mínimo por producto | M2 |
| 2026-11-23 | **M1b implementado**: `V4` con `categoria_id`, backfill de 49 productos, formulario por ID y seed con FK; 6 tests | M1b |
| 2026-11-23 | Verificado: producto con `categoriaId` y con `categoria` legacy → 201; categoría inexistente → 400 | M1b |
| 2026-11-23 | **M1a implementado**: datos en `~/.mimbre`, `V3` con timestamps, unique, checks, FKs e índices, soft delete y 5 tests | M1a |
| 2026-11-23 | Verificado en la base real: SKU duplicado → 400; soft delete → 204 y desaparece del listado; 6 checks y 6 FKs activos | M1a |
| 2026-11-23 | Resuelto el hallazgo de M0: la base ya no vive en `target/data` y `mvn clean` no la borra | M1a |
| 2026-11-23 | Verificación real de M0: base existente migrada con baseline 1 + V2, 49 productos intactos, app en `:8000` y backup generado | M0 |
| 2026-11-23 | **M0 implementado**: Flyway V1/V2 + baseline, 2 tests, `BackupService`, `database_empty` con las 8 tablas. Pendiente revisión | M0 |
| 2026-11-23 | Empaquetado verificado: `target/mimbre-0.1.jar` (22 MB) con Flyway incluido | M0 |
| 2026-11-23 | Hallazgo: con `mn:run` la base queda en `target/data` y `mvn clean` la borra. A resolver antes de M1 | M0 |
| 2026-11-23 | Alcance cerrado: local, monousuario, sin login ni roles. Se elige el subconjunto de tablas del DER para la base | este commit |
| 2026-11-23 | `PROGRESS.md` se reorganiza como snapshot para IA: tabla de estado, protocolo y reglas de frescura | este commit |
| 2026-11-23 | Se crean `AGENTS.md`, `CONTEXT.md` y `PROGRESS.md` con el estado del proyecto | este commit |
| 2026-11-23 | Auditoría del código: 0 tests, sin auth, sin migraciones, numeración por `count()+1` | `20b584f` |

<!--
Plantilla para nuevas entradas:

## Ahora
- [ ] **Título** · `prioridad`
  - Contexto: ...
  - Criterio: ...

## Hecho
- [x] **Título** (fecha, referencia).

## Registro
| 2026-11-23 | Qué se hizo | commit/PR |
-->
