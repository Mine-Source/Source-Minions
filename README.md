# SourceMinions — by MineSource

Sistema avanzado de minions para **Paper 1.21.4–1.21.8** y **Spigot 1.21.8** (Java 21). Compila contra Spigot API 1.21.4; Paper 1.21.8 tiene validación de integración y Spigot 1.21.8 tiene un smoke test real de arranque, comandos, colocación y modelo visual. Plugin independiente: no necesita otro plugin obligatorio, base de datos externa ni NMS.

> Estado: **release estable 1.1.0 publicado; código consolidado en `main`; cierre de certificación en curso**. Build JDK 21, Paper 1.21.8 y Spigot 1.21.8 pasaron en GitHub Actions sobre el commit `8e006588`. En Paper hay pruebas reales con WorldGuard 7.0.14, GriefPrevention 16.18.4, BentoBox 3.7.4 + BSkyBlock 1.19.1 y SuperiorSkyblock2 2026.4. La prueba de SuperiorSkyblock2 cubre carga real del plugin y del adaptador en wilderness, no una matriz de permisos owner/member/visitor dentro de una isla. Lands permanece en fixtures y revisión de API: no se ha instalado una distribución premium compatible y autorizada. La economía Vault usa un journal fail-closed, pero no ofrece garantía exactly-once porque Vault no comparte transacción ni idempotencia con PlayerData; los casos ambiguos requieren reconciliación manual documentada. No se publica una nueva release ni se declara todavía production-ready mientras sigan abiertos esos límites.

## Funciones

- ~48 tipos de minion en 6 categorías (minería, agricultura, recolección, animales, combate, pesca), 11 tiers cada uno. Nuevos tipos solo con `minion-types.yml`.
- Cada categoría con su propia lógica (colocar/romper bloques, criaturas virtuales, pesca por líquido).
- Combustibles temporales y permanentes, 2 espacios de mejora (configurable), almacén extra, especializaciones con compensaciones y 5 perfiles de automatización.
- Logística: destino (depósito personal, otro minion, contenedor cercano), filtro blanco/negro, envío manual y automático. Sin hoppers.
- Venta manual y auto-venta opcional mediante Vault: precios por material, impuesto, umbral y límite por transacción; desactivadas por defecto y sin dependencia obligatoria. Cada venta usa un marcador durable en `data/economy-pending/`; si el resultado externo queda ambiguo, el minion queda bloqueado contra nuevas ventas, retiros y pickup hasta reconciliación manual. Vault no ofrece idempotencia ni transacción distribuida, por lo que no se promete exactly-once. El procedimiento operativo está en [Reconciliación de economía](docs/ECONOMY-RECONCILIATION.md).
- Integraciones opcionales con WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands: protegen colocación, áreas de trabajo y contenedores enlazados.
- Simulación offline determinista sin cargar chunks; cola DROP persistente con reintentos. La ventana de crash entre spawn y guardado es at-least-once y puede duplicar un stack.
- Gestor de rendimiento: un único scheduler, cola por prioridad, presupuesto por tick, aplazamiento de tareas pesadas bajo carga y recuperación gradual.
- Límites por jugador, mundo y por propietario dentro de cada chunk configurables, además del límite global por chunk y los permisos de bypass.
- GUI completa con paginación y protección contra shift-click, doble clic, arrastre, teclas numéricas y cierres.
- Objetos especiales firmados (HMAC) en PersistentDataContainer; protección anti-duplicación por revisión de objeto.
- Persistencia en un archivo por jugador, escritura atómica, copias `.bak`, recuperación de archivos corruptos.
- Español e inglés (`messages-es.yml`, `messages-en.yml`); se puede añadir otro idioma copiando uno.

## Instalación

1. Copia `SourceMinions-<versión>.jar` a `plugins/` (Java 21; Paper 1.21.4/1.21.8 probado. Spigot 1.21.8 validado en smoke test; consulta el alcance limitado en `docs/validation/SPIGOT-RUNTIME-2027-01-01.md`).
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

Las APIs opcionales y sus permisos se describen en [Compatibilidad de protecciones](docs/PROTECTION_COMPATIBILITY.md). WorldGuard, GriefPrevention y BentoBox tienen matrices reales de permisos; SuperiorSkyblock2 2026.4 tiene prueba real de carga del plugin y adaptador en wilderness, pero no matriz de permisos de isla. Lands sigue pendiente de distribución premium compatible con Java 21 / Minecraft 1.21.8.

## Limitaciones conocidas

- Los objetos de minion **recién fabricados** (sin vincular) son intercambiables por diseño; al colocarlos se crea el registro. Los objetos obtenidos al recoger un minion están vinculados a él y solo el más reciente es válido.
- La simulación offline no modifica el mundo ni genera entidades de ítems mientras el chunk está descargado; los excedentes configurados para DROP quedan en la cola persistente y se entregan cuando el chunk vuelve a estar cargado. Se validaron overflow offline, recuperación SIGKILL del escenario y conservación/reintento del excedente ante un fallo parcial de spawn. La entrega sigue siendo at-least-once: un cierre entre aparición y guardado durable puede duplicar un stack; no se promete exactly-once.
- La simulación offline solo produce si la última comprobación real del área fue válida; nunca modifica el mundo.
- Economía Vault: cada venta crea un marcador durable antes de llamar al proveedor y solo lo elimina después de guardar de forma durable el almacén vacío. Si el resultado externo o el guardado queda ambiguo tras un fallo, la venta queda bloqueada para reconciliación manual; Vault no ofrece claves idempotentes ni transacción distribuida. Los marcadores se guardan en `data/economy-pending/` y no deben borrarse sin comprobar primero el saldo del jugador y el estado del almacén.
- Los nombres de objetos se generan en el idioma por defecto del servidor.
