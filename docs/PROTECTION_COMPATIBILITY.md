# Compatibilidad de integraciones de protección

SourceMinions no compila contra las APIs de protección ni las incluye en su JAR. Cada adaptador se carga por reflexión únicamente cuando el plugin correspondiente está instalado, habilitado y activado en la configuración.

## APIs consultadas

| Plugin | API pública consultada | Comprobaciones |
|---|---|---|
| WorldGuard 7 | `WorldGuardPlugin.wrapPlayer / wrapOfflinePlayer`, `RegionQuery.testState`, `RegionQuery.testBuild(..., Flags.CHEST_ACCESS)`, flags `BUILD` y `CHEST_ACCESS` | Colocación/área de trabajo con BUILD; contenedores con la precedencia oficial de acciones de construcción (BUILD fallback y CHEST_ACCESS override), también para propietario desconectado. |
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


## Estado runtime vigente — 2027-01-02

La certificación siguiente se ejecutó en `qa/worldguard-container-policy`, commit `3ef8f0636bcfcc2da59841152ebb5dc308198e09`, sin modificar `main`.

Paper 1.21.8 run [53308830189](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830189): **PASS**. El harness cargó distribuciones reales con Java 21:

| Adaptador | Distribución probada | Estado | Alcance real demostrado |
|---|---|---|---|
| WorldGuard | 7.0.14 + WorldEdit 7.3.16 | PASS | Región real; owner/member/visitor para BUILD. Contenedores: fallback BUILD, owner/member allow, visitor deny y CHEST_ACCESS DENY explícito bloquea. |
| GriefPrevention | 16.18.4 | PASS | Claim real; owner/member/visitor y build/container. |
| BentoBox + BSkyBlock | 3.7.4 + 1.19.1 | PASS | Isla real; owner/member/visitor y build/container. |
| SuperiorSkyblock2 | 2026.4 (BG-Software Jenkins stable #12) | PASS | Isla real creada mediante API; owner/member/visitor con privilegios configurados BUILD, BREAK y CHEST_ACCESS; la posición se resuelve después de que GridManager registre la isla. |
| Lands | No instalada | No certificada | Fixtures de API y regresión UUID offline-owner únicamente; no distribución real. |

Marcadores de evidencia Paper:
- `PAPER_QA_WORLDGUARD_CHEST_ACCESS_PASS default-build-fallback=true explicit-deny=true`
- `PAPER_QA_WORLDGUARD_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny`
- `PAPER_QA_GRIEFPREVENTION_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny build=true container=true`
- `PAPER_QA_BENTOBOX_ISLAND_ROLES_PASS owner=allow member=allow visitor=deny build=true container=true`
- `PAPER_QA_SUPERIORSKYBLOCK_ISLAND_ROLES_PASS owner=allow member=allow visitor=deny privileges=[BUILD, BREAK, CHEST_ACCESS]`
- `PAPER_QA_REAL_PROTECTION_PASS ... container-worldguard=true ... superiorskyblock-island-roles=owner-member-visitor`
- `PAPER_RUNTIME_RESULT=PASS`

Spigot 1.21.8 run [53308830260](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830260): **PASS (smoke test)**. Build Java 21 run [53308830146](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830146): **PASS**.

## Lands — compatibilidad y límite restante

La API pública actual expone `LandWorld.hasRoleFlag(UUID, Location, RoleFlag)`. El adaptador usa el método con `LandPlayer` y material para jugadores online, y el overload UUID para propietarios offline si la distribución lo contiene; las APIs antiguas sin el overload siguen cerrando el acceso de forma segura. La variante UUID no recibe material, así que no aplica reglas especiales dependientes del material, por ejemplo algunas excepciones de guerra.

La ficha de actualización de Lands 9.8.1 declara Minecraft 1.21–1.21.10; la versión 9.8.0 declara Minecraft 1.21.11 y Java 21. Por tanto, 9.8.1 es el candidato para certificar Paper 1.21.8 / Java 21. Es un recurso Premium: hace falta el JAR autorizado del usuario; no se sustituye por mirrors ni por fixtures. [Actualizaciones oficiales de Lands](https://www.spigotmc.org/resources/53313/updates/).

## Límites de economía

Vault no expone una clave de idempotencia ni una transacción atómica compartida con PlayerData. SourceMinions escribe un marcador durable y bloquea la operación si el resultado queda ambiguo; el operador debe reconciliar usando [el procedimiento documentado](ECONOMY-RECONCILIATION.md). No se afirma garantía exactly-once. DROP mantiene una ventana at-least-once entre aparición de entidad y guardado durable de la cola.

## Gates de producción restantes

- Probar Lands con el JAR autorizado 9.8.1 (o una versión posterior cuya compatibilidad con Minecraft 1.21.8 / Java 21 se confirme en su ficha y en runtime).
- Aceptar explícitamente el procedimiento manual de Vault y la semántica at-least-once de DROP.
- Después de cerrar esos dos puntos, revisar el commit candidato, fusionar la rama QA a main y publicar una nueva release mediante el proceso normal. No se ha hecho merge ni release.

Paper y Spigot smoke test están certificados únicamente dentro de los alcances y versiones descritos; la matriz completa de protección Spigot no se ha ejecutado.
