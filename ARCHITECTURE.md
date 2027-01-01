# Arquitectura de SourceMinions

Paquete base: `com.minesource.sourceminions`. Compilación contra Spigot API `1.21.4`, Java 21. Paper `1.21.4–1.21.8` tiene validación runtime; Spigot `1.21.8` pasó smoke test de arranque, comando, colocación y modelo visual, no una matriz funcional completa. El núcleo usa API pública Bukkit/Spigot (sin NMS ni API exclusiva de Paper); WorldGuard es una integración opcional `provided`.

| Paquete | Responsabilidad |
|---|---|
| `model` | Dominio puro: `Minion`, `PlayerData`, `Vault`, `TypeDef`, definiciones de combustibles, mejoras, perfiles, `Effects`, `Bonuses`. Sin lógica de servidor. |
| `registry` | `TypeRegistry`, `ItemRegistry` (combustibles, mejoras, tablas de fundido/compactado), `RecipeManager`. |
| `config` | `ConfigFiles` (copia/valida/recupera), `Settings` (valores tipados), `Lang` (traducciones). |
| `engine` | `MinionScheduler`, `PerformanceManager`, `BonusCalculator`, `ProductionService`, `LogisticsService`, `OfflineSimulator`, `ProgressionService`, `ActionRunner`. |
| `behavior` | Un comportamiento por categoría (`Mining`, `Farming`, `Foraging`, `Animal`, `Combat`, `Fishing`) sobre dos bases (`BlockCycleBehavior`, `MobCycleBehavior`). |
| `manager` | `MinionManager` (ciclo de vida, índices, acceso), `MinionOps` (operaciones transaccionales), `StandManager` (armor stand visual). |
| `storage` | `DataStore` (E/S asíncrona), `PlayerDataCodec` (YAML versionado). |
| `item` | `ItemFactory`, `Signer` (HMAC-SHA256), `Keys` (PDC). |
| `gui` | `Menu` (vista pura), `MenuManager` (cancela todo clic/arrastre), menús concretos. |
| `command`, `listener` | `/minions` y eventos del servidor. |

## Planificador central

Una sola tarea repetitiva y una `PriorityQueue` ordenada por instante de vencimiento. Las entradas se invalidan
perezosamente con `Minion.version`. Cada ejecución tiene presupuesto en unidades de coste y milisegundos,
escalado por el factor del `PerformanceManager` (baja de inmediato con lag, se recupera gradualmente). Las
categorías pesadas se aplazan bajo presión; los efectos cosméticos se suspenden antes. Hay colas separadas con
presupuesto para puestas al día (offline) y creación de soportes. Un minion que falla 5 veces se pausa.

## Elegibilidad

Un minion trabaja solo si: está colocado, no pausado, su mundo está cargado, **todos** los chunks de su área
están cargados (nunca se cargan) y su dueño está conectado (salvo `work-while-owner-offline`). Se indexa por
todos sus chunks, así que cualquier carga de chunk lo despierta.

## Simulación offline

`OfflineSimulator.catchUp`: mueve `lastUpdate` a «ahora» **antes** de producir (nada se duplica), limita el
tiempo a `offline.max-hours`, produce solo si `areaOk` (última comprobación real) es verdadero y nunca toca el
mundo. Si la política es `DROP`, los excedentes live y offline se guardan por material en el registro del minion
y se generan en el mundo en lotes limitados por `max-drop-items-per-action`, solo cuando su chunk está
cargado. La cola central del scheduler continúa drenando los lotes mientras quede excedente y el chunk siga
cargado. Los pendientes sobreviven reinicios mediante el formato de datos 2; los archivos de formato 1 siguen
siendo válidos sin migración destructiva. Divide el tiempo en tramo con combustible y sin él, calcula ciclos con acarreo fraccionario, usa
`Random(id ^ lastUpdate ^ ciclos)` (determinista), expectativa con redondeo probabilístico, hasta 8 lotes con
vaciado de logística, y respeta la política de almacén llena (escala por la proporción aceptada y reembolsa
combustible).

## Bonificaciones

`Effects` es el único formato (combustible, mejora, especialización). Solo `BonusCalculator` los combina, con
topes de `config.yml → limits`. Resultado en caché (`bonusWith/bonusWithout`) invalidado con `Minion.invalidate()`.

## Anti-duplicación

Objetos con PDC firmado (`KIND/ID/TIER/UID/REV/SIG`). Un objeto vinculado lleva la UID del registro y su
revisión; al recoger/colocar/reemitir la revisión sube y las copias antiguas dejan de ser válidas. Los
objetos especiales no se pueden usar como ingredientes, en yunque ni colocarse como bloque.
Los menús son vistas: todo clic se cancela y los objetos solo se mueven mediante `MinionOps`.

## Persistencia

Un YAML por jugador (`data/players/<uuid>.yml`, `format-version` + `migrate()`). La cadena YAML se construye en
el hilo principal con presupuesto; un único hilo de E/S escribe `.tmp` + `ATOMIC_MOVE` y deja `.bak`. Archivo
corrupto: se usa `.bak` y el dañado se aparta como `.corrupt-<ts>`. Autoguardado por lotes y vaciado sincrónico
al apagar. Ninguna API de Bukkit se usa fuera del hilo principal.

## Bloques de trabajo

Los minions de bloques solo rompen bloques que ellos mismos colocaron (máscara `placedMask`, radio ≤ 3), por lo
que nunca destruyen construcciones ajenas. Esos bloques se protegen de jugadores, explosiones y pistones
(`protect-work-blocks`).

## Cómo ampliar

- Nuevo tipo de minion / recursos / tiers: `minion-types.yml`.
- Nuevo combustible o mejora: `fuels.yml`, `upgrades.yml`.
- Nuevo idioma: copiar `messages-es.yml` a `messages-<código>.yml`.
- Nueva categoría con lógica propia: añadir un `Behavior` y registrarlo en `ActionRunner`.
