# SourceMinions — by MineSource

Sistema avanzado de minions para **Paper 1.21.4–1.21.8** (Java 21). Compila contra Spigot API 1.21.4; el runtime Spigot no se ha certificado. Plugin independiente: no necesita
ningún otro plugin ni base de datos externa, ni NMS.

> Estado: **release estable 1.1.0 publicado; cierre de producción en curso**. La validación anterior de Paper 1.21.8 ejecutó la matriz de escala 128/256/512 y pruebas Vault 1.7.3 + EssentialsX 2.21.2. El cierre añade un diario durable fail-closed para ventas Vault: ante un resultado ambiguo bloquea venta, retiro de objetos y pickup hasta reconciliación manual. La nueva prueba de recuperación del marcador tras SIGKILL está incorporada al harness y pendiente de su ejecución final. Las integraciones de protección siguen con fixtures (no distribuciones reales) y la descarga física de chunks no está certificada; no se declara production-ready.

## Funciones

- ~48 tipos de minion en 6 categorías (minería, agricultura, recolección, animales, combate, pesca), 11 tiers cada uno. Nuevos tipos solo con `minion-types.yml`.
- Cada categoría con su propia lógica (colocar/romper bloques, criaturas virtuales, pesca por líquido).
- Combustibles temporales y permanentes, 2 espacios de mejora (configurable), almacén extra, especializaciones con compensaciones y 5 perfiles de automatización.
- Logística: destino (depósito personal, otro minion, contenedor cercano), filtro blanco/negro, envío manual y automático. Sin hoppers.
- Venta manual y auto-venta opcional mediante Vault: precios por material, impuesto, umbral y límite por transacción; desactivadas por defecto y sin dependencia obligatoria. Cada venta usa un marcador durable en `data/economy-pending/`; si el resultado externo queda ambiguo, el minion queda bloqueado contra nuevas ventas, retiros y pickup hasta reconciliación manual. Vault no ofrece idempotencia ni transacción distribuida, por lo que no se promete exactly-once.
- Integraciones opcionales con WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands: protegen colocación, áreas de trabajo y contenedores enlazados.
- Simulación offline determinista sin cargar chunks; cola DROP persistente con reintentos. La ventana de crash entre spawn y guardado es at-least-once y puede duplicar un stack.
- Gestor de rendimiento: un único scheduler, cola por prioridad, presupuesto por tick, aplazamiento de tareas pesadas bajo carga y recuperación gradual.
- Límites por jugador, mundo y por propietario dentro de cada chunk configurables, además del límite global por chunk y los permisos de bypass.
- GUI completa con paginación y protección contra shift-click, doble clic, arrastre, teclas numéricas y cierres.
- Objetos especiales firmados (HMAC) en PersistentDataContainer; protección anti-duplicación por revisión de objeto.
- Persistencia en un archivo por jugador, escritura atómica, copias `.bak`, recuperación de archivos corruptos.
- Español e inglés (`messages-es.yml`, `messages-en.yml`); se puede añadir otro idioma copiando uno.

## Instalación

1. Copia `SourceMinions-<versión>.jar` a `plugins/` (Java 21; Paper 1.21.4/1.21.8 probado. Spigot runtime aún no validado).
2. Arranca el servidor: se crean los `.yml` en `plugins/SourceMinions/`.
3. Edita lo que quieras y usa `/minions reload` (no toca datos ni minions activos).

## Compilar

`mvn -B -ntp clean package` (Java 21). `.github/workflows/build.yml` compila y sube un artefacto en cada push; solo una etiqueta semántica validada publica un GitHub Release.

## Comandos

| Comando | Permiso |
|---|---|
| `/minions` (menú), `help`, `guide`, `settings`, `language [código]`, `recipes [tipo]` | `sourceminions.use` / `collection` |
| `/minions list [jugador]` | `sourceminions.list` (`bypass.access` para otros) |
| `/minions stats`, `production` | `sourceminions.stats` |
| `/minions collection` | `sourceminions.collection` |
| `/minions trust\|untrust <jugador>`, `trusted` | `sourceminions.share` |
| `/minions remove` (recoge el minion al que miras) | `sourceminions.use` |
| `/minions remove <id>` (borrado definitivo) | `sourceminions.remove.admin` |
| `/minions give <jugador> <minion\|fuel\|upgrade\|storage> <id> [tier\|cant] [cant]` | `sourceminions.give` |
| `/minions preset <id-minion> <preset>` | Dueño o jugador con acceso de inserción; consume mejoras firmadas faltantes |
| `/minions sell <id-minion>` | Dueño del minion; requiere Vault y `economy.yml` habilitado |
| `/minions version` | Información de versión (sin permiso adicional) |
| `/minions reload` | `sourceminions.reload` |
| `/minions admin menu` | `sourceminions.admin` (vista global; inspección de solo lectura y teletransporte) |
| `/minions admin repair [id]` | `sourceminions.admin` (repara metadatos seguros; sin ID procesa todos) |
| `/minions admin info\|perf\|save\|setslots\|near\|tp\|open\|wake\|stands` | `sourceminions.admin` |

Otros permisos: `sourceminions.place`, `craft`, `remote`, `bypass.limit`, `bypass.access`, `slots.<n>`.

## Uso rápido

Fabrica un minion (receta en `/minions recipes`), colócalo con clic derecho en el suelo, ábrelo con clic derecho
sobre él, y con shift+clic derecho recoges su producción. Recógelo con `/minions remove` o desde su menú
(shift+clic): conserva todo su contenido. La recogida requiere que todos los chunks del área de trabajo estén cargados.

## Archivos de configuración

`config.yml`, `minion-types.yml`, `upgrades.yml`, `fuels.yml`, `recipes.yml`, `storage.yml`, `performance.yml`,
`messages-es.yml`, `messages-en.yml`, `economy.yml`. Todos comentados.

## Versiones y actualizaciones

El proyecto usa versiones semánticas. Para publicar, se crea una rama `release/vMAJOR.MINOR.PATCH`: primero pasan el build y las pruebas Paper; solo entonces CI crea la etiqueta coincidente y el workflow `paper-runtime.yml` publica el GitHub Release. Los pushes normales generan artefactos, no releases. Consulta el [registro de cambios](CHANGELOG.md), el [proceso de publicación](docs/RELEASE_PROCESS.md) y el [plan de implementación](docs/IMPLEMENTATION_PLAN.md).

## Integraciones de protección

Las APIs opcionales y sus permisos se describen en [Compatibilidad de protecciones](docs/PROTECTION_COMPATIBILITY.md). La revisión de firmas no sustituye las pruebas con las distribuciones reales en Paper, que forman parte del cierre de producción.

## Limitaciones conocidas

- Los objetos de minion **recién fabricados** (sin vincular) son intercambiables por diseño; al colocarlos se crea el registro. Los objetos obtenidos al recoger un minion están vinculados a él y solo el más reciente es válido.
- La simulación offline no modifica el mundo ni genera entidades de ítems mientras el chunk está descargado; los excedentes configurados para DROP quedan en la cola persistente y se entregan cuando el chunk vuelve a estar cargado. Se validaron overflow offline, recuperación SIGKILL del escenario y conservación/reintento del excedente ante un fallo parcial de spawn. La entrega sigue siendo at-least-once: un cierre entre aparición y guardado durable puede duplicar un stack; no se promete exactly-once.
- La simulación offline solo produce si la última comprobación real del área fue válida; nunca modifica el mundo.
- Economía Vault: cada venta crea un marcador durable antes de llamar al proveedor y solo lo elimina después de guardar de forma durable el almacén vacío. Si el resultado externo o el guardado queda ambiguo tras un fallo, la venta queda bloqueada para reconciliación manual; Vault no ofrece claves idempotentes ni transacción distribuida. Los marcadores se guardan en `data/economy-pending/` y no deben borrarse sin comprobar primero el saldo del jugador y el estado del almacén.
- Los nombres de objetos se generan en el idioma por defecto del servidor.
