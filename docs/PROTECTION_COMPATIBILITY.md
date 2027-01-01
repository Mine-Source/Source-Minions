# Compatibilidad de integraciones de protección

SourceMinions no compila contra las APIs de protección ni las incluye en su JAR. Cada adaptador se carga por reflexión únicamente cuando el plugin correspondiente está instalado, habilitado y activado en la configuración.

## APIs consultadas

| Plugin | API pública consultada | Comprobaciones |
|---|---|---|
| WorldGuard 7 | `WorldGuardPlugin.wrapPlayer / wrapOfflinePlayer`, `RegionQuery.testState`, flags `BUILD` y `CHEST_ACCESS` | Colocación, área de trabajo y contenedores; se consulta como jugador propietario también cuando está desconectado. |
| GriefPrevention | `DataStore.getClaimAt(Location, boolean, Claim)`, `Claim.checkPermission(UUID, ClaimPermission, Event)` y overload para `Player` | Build y Container; usa el overload UUID para dueños offline. |
| BentoBox | `IslandsManager.getIslandAt(Location)`, `Island.isAllowed(User, Flag)`, `Flag.isSetForWorld(World)` | Rangos de isla y flags BREAK_BLOCKS, PLACE_BLOCKS y CONTAINER; en wilderness respeta el ajuste del mundo. |
| SuperiorSkyblock2 | `SuperiorSkyblockAPI.getIslandAt / getPlayer / getSettings`, `SettingsManager.getBlockCategoriesMapping`, `KeyCategory.getRequiredPrivilege / getRequiredFlag`, `Island.hasPermission / hasSettingsEnabled` | Requisitos efectivos de categoría para BREAK, PLACE e INTERACT. No se asumen privilegios inventados como BREAK, BUILD o CHEST_ACCESS. |
| Lands | `LandsIntegration.of`, `getWorld`, `getLandPlayer`, `LandWorld.hasRoleFlag(LandPlayer, Location, RoleFlag, Material, boolean)` | BLOCK_BREAK, BLOCK_PLACE e INTERACT_CONTAINER, incluidos flags de wilderness y subáreas. |

## Comportamiento seguro

- Si un adaptador está activo pero su API no puede cargarse o una consulta falla, la acción se bloquea y se registra una advertencia; no se permite automatización por defecto ante un error.
- Las consultas de áreas no deben forzar la carga de chunks.
- Las comprobaciones de Lands y SuperiorSkyblock reciben el material que el minion realmente trabaja, no el material temporal que pueda haber en el bloque durante un ciclo.
- La recogida del minion exige que todos los chunks de su área estén cargados. Si no lo están, no se elimina la entidad ni se borra la máscara de bloques; se informa al jugador.
- El borrado administrativo que entrega el contenido verifica los drops y revierte los objetos ya generados si un evento cancela o modifica parcialmente la entrega. Un minion almacenado con contenido no se elimina mediante la ruta de entrega al mundo: primero debe volver a colocarse.

## Evidencia runtime del Bloque 3 (2026-12-30)

Paper 1.21.8 run #52738369378 ejecutó los cinco adaptadores con fixtures aislados y registró PAPER_QA_PROTECTION_PASS adapters=5 island-lookup=true fail-closed-contracts=true. Esto confirma los contratos simulados de permitir/denegar y fail-closed, no la compatibilidad runtime con las distribuciones reales.

| Adaptador | Estado de evidencia |
|---|---|
| WorldGuard | API revisada + fixture; distribución real no certificada |
| GriefPrevention | API revisada + fixture; distribución real no certificada |
| BentoBox | API revisada + fixture; distribución real no certificada |
| SuperiorSkyblock2 | API revisada + fixture; distribución real no certificada |
| Lands | API revisada + fixture; distribución real no certificada |

La matriz real de propietario/miembro/no miembro, presencia/ausencia y versiones soportadas sigue pendiente. No interpretar el marcador de fixtures como una certificación de esas combinaciones.

## Estado de certificación

La inspección de firmas contra código/documentación oficial confirma los nombres y firmas de API descritos arriba. **No equivale a probar las distribuciones reales dentro de Paper.** La matriz de versiones reales, permisos de propietario/miembro/no miembro y las pruebas runtime se reservan al Bloque 3.

Las versiones actuales de Lands publican `LandWorld.hasRoleFlag(UUID, Location, RoleFlag)`. El adaptador usa primero la variante con `LandPlayer` y material cuando el propietario está online; si está desconectado, usa la variante UUID cuando existe para consultar el permiso de su rol sin exigir un `LandPlayer` cargado. La variante UUID es opcional para conservar compatibilidad con APIs antiguas; si no existe, la comprobación offline falla de forma segura. Esta variante no recibe material, por lo que no representa excepciones de guerra específicas de material.


## Estado runtime vigente — 2027-01-01

Paper 1.21.8 run [53101061579](https://github.com/Mine-Source/Source-Minions/actions/runs/53101061579) sobre el commit `8e0065888b148679d20900dda92c44e7e56be22c` arrancó las distribuciones reales indicadas abajo y terminó con `PAPER_RUNTIME_RESULT=PASS`.

| Integración | Distribución probada | Evidencia | Alcance real demostrado |
|---|---|---|---|
| WorldGuard | 7.0.14 | PASS | Región real; owner/member/visitor y build/container |
| GriefPrevention | 16.18.4 | PASS | Claim real; owner/member/visitor y build/container |
| BentoBox + BSkyBlock | 3.7.4 + 1.19.1 | PASS | Isla real; owner/member/visitor y build/container |
| SuperiorSkyblock2 | 2026.4 (Jenkins estable #12) | PASS limitado | El plugin real carga y habilita; SourceMinions carga el adaptador y valida build/work/container en wilderness. **No** se creó una isla real ni se probó owner/member/visitor dentro de una isla. |
| Lands | No instalada | No certificada | Fixture contractual y regresión UUID offline-owner; no distribución real |

La evidencia del segundo arranque Paper incluye:
`PAPER_QA_REAL_PROTECTION_PASS worldedit=7.3.16 worldguard=7.0.14 griefprevention=16.18.4 bentobox=3.7.4 superiorskyblock=2026.4 ... container-superiorskyblock=true`.

La regresión de Lands incluye `PAPER_QA_LANDS_OFFLINE_OWNER_PASS allow-deny=true uuid-fallback=true`, pero usa el fixture de contrato local, no el plugin Lands real.

## Limitaciones de Lands

Lands es un recurso Premium. La ficha actual de Lands 9.8.2 indica Java 25+ y soporte de la línea Minecraft 26.x; no es una distribución para certificar el entorno objetivo Paper 1.21.8 / Java 21. Para cerrar Lands se necesita una copia autorizada de una versión compatible con Java 21 y Minecraft 1.21.8. El adaptador mantiene fail-closed si no encuentra la API o falla una consulta. (La variante `hasRoleFlag(UUID, Location, RoleFlag)` es opcional; la variante `LandPlayer` sigue siendo la ruta online con material.)

La ausencia del JAR real no se sustituye con fixtures: no se afirma compatibilidad runtime Lands ni matriz de permisos de propietario/miembro/visitante.

## Gates de producción restantes

- Probar SuperiorSkyblock2 2026.4 con una isla real y roles owner/member/visitor; hoy solo se probó carga del plugin y permisos de wilderness.
- Probar Lands con distribución autorizada compatible con el Java/Minecraft objetivo.
- Aceptar y seguir el procedimiento manual cuando Vault deja un marcador ambiguo; la API no ofrece transacciones distribuidas ni idempotencia compartida con PlayerData.

Paper y Spigot smoke test (scope limitado) están certificados para las versiones declaradas; no inferir por ello que las integraciones premium o la matriz completa de Spigot están certificadas.
