# Estado vigente — 2027-01-02 (fuente de verdad)

- **Bloques 1, 2 y 3: COMPLETADOS.** No se reinician ni se repiten.
- **Estado de ramas:** `main` permanece intacta en `d620bb9c623927c1cb6f5e26096eaac4fe3ed295`. Para cerrar la corrección final de WorldGuard se creó `qa/worldguard-container-policy`, con código validado en `3ef8f0636bcfcc2da59841152ebb5dc308198e09` y documentación actualizada en esta misma rama. No hay PR abierto para esta rama. No se publicó release nueva; tags/releases `v1.1.0` y `build-4` se conservaron.
- **Build Java 21: PASS**, run [53308830146](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830146).
- **Paper 1.21.8: PASS**, run [53308830189](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830189). Distribuciones reales: WorldEdit 7.3.16, WorldGuard 7.0.14, GriefPrevention 16.18.4, BentoBox 3.7.4 + BSkyBlock 1.19.1 y SuperiorSkyblock2 2026.4.
- **Protección real:** WorldGuard owner/member/visitor pasa; contenedores heredan BUILD y un CHEST_ACCESS DENY explícito bloquea owner/member. GriefPrevention pasa claim owner/member/visitor con build/container. BentoBox/BSkyBlock pasa island owner/member/visitor con build/container. SuperiorSkyblock2 pasa isla real owner/member/visitor con privilegios BUILD, BREAK y CHEST_ACCESS. El marcador final es `PAPER_QA_REAL_PROTECTION_PASS ... container-worldguard=true ... superiorskyblock-island-roles=owner-member-visitor`.
- **Spigot 1.21.8: PASS (smoke test)**, run [53308830260](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830260). BuildTools oficial, arranque del plugin, comando `/minions version`, entrega/colocación de minion firmado y modelo compacto. No es una matriz completa de funciones en Spigot.
- **Lands:** el fixture contractual comprueba allow/deny y fallback UUID offline-owner, pero no se ha ejecutado el plugin premium real. El candidato para Paper 1.21.8 es Lands 9.8.1: su actualización declara soporte Minecraft 1.21–1.21.10; 9.8.0 declaró 1.21.11 y Java 21. La API pública documenta `LandWorld.hasRoleFlag(UUID, Location, RoleFlag)`; el adaptador la usa como fallback si el propietario no está online. Falta la copia JAR autorizada para certificar la distribución real.
- **Límites funcionales:** Vault no comparte transacción ni clave idempotente con PlayerData; no se promete exactly-once. Los marcadores ambiguos bloquean la venta y requieren reconciliación manual. DROP mantiene semántica at-least-once en la ventana spawn/guardado. La venta está desactivada por defecto; el procedimiento de reconciliación está documentado en `docs/ECONOMY-RECONCILIATION.md`.
- **Release gate:** queda la prueba runtime de Lands con distribución autorizada compatible y la aceptación explícita de los límites Vault/DROP. SSB ya no está pendiente. No fusionar a main ni publicar una release hasta cerrar estos gates y revisar el JAR final.

---
---

# Estado del proyecto

## Historial de trabajo y validaciones previas (no representa el estado vigente)

### Bloque 3 — cierre de validación (actualización 2026-12-30)

- Checkpoint de QA con recogida segura: 23476fb18f6aa8680596bdd0f51fa3ec3efece1a. Build JDK 21 #52738369392 y Paper 1.21.8 #52738369378: ambos success.
- El runtime confirmó PAPER_QA_PROTECTION_PASS (cinco adaptadores contractuales con fixtures), PAPER_QA_DROP_FAILURE_PASS (64 creados, 66 pendientes, 66 recuperados), PAPER_QA_LOGISTICS_PASS, PAPER_QA_PICKUP_UNLOADED_PASS (AREA_UNLOADED, índice y máscara conservados, sin forzar carga) y PAPER_RUNTIME_RESULT=PASS.
- Benchmark previo de 512 minions: run #52566628287, success; 128/256/512 colocados y produciendo; heap observado 489/503/531 MiB; tiempos acumulados de colocación 7,913/8,001/8,081 ms. Son métricas de un runner CI aislado, no garantías de TPS ni consumo de producción.
- El log de ese benchmark mostró thread dumps durante la eliminación de 512 minions en un mismo tick. Se cambió el fixture para borrar en lotes de 32 por tick y guardar una sola vez al terminar. Checkpoints de código: f8bbc36d370f2361058fa7b31645a5b84ef36907 y dec65a40d2a4504b139dce06ea912341ae133bff. Esta corrección de limpieza por lotes todavía requiere build/runtime nuevo; los runs #52813526327 y #52813526259 permanecían en cola y no prueban esos commits.
- No se ha probado el runtime con las distribuciones reales de WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands; los cinco adaptadores pasaron fixtures de contrato. La matriz owner/member/non-member real sigue pendiente.
- La prueba de chunks valida el contrato de área no disponible y preservación de estado; no demuestra descarga física de chunks con tickets/tareas reales del servidor.
- Economía Vault 1.7.3 + EssentialsX 2.21.2 ya tiene escenario de proveedor presente/ausente, límite, venta y ledger; no existe atomicidad/idempotencia compartida entre Vault y PlayerData. Un crash en la ventana pago externo/guardado puede dejar la venta ambigua. No se certifica exactly-once.
- Estado: los escenarios automatizados disponibles pasan en sus checkpoints probados, pero Bloque 3 y certificación de producción siguen abiertos hasta validar el último cambio de limpieza, ejecutar integraciones reales obtenibles y cerrar/documentar explícitamente las limitaciones no reproducibles (licencia/acceso y atomicidad Vault). Spigot tampoco está certificado.
- main intacta; no se fusionó, no se borró ninguna rama, no se abrió PR ni se publicó release.


> Estado vigente: 2026-12-29. La sección Validación resume las pruebas reales más recientes; las notas antiguas conservan el historial de desarrollo y no describen el estado actual.

## Hecho (escrito y revisado estáticamente)
- Todo el código fuente, configuraciones (10 archivos), recetas, comandos, listeners, GUI (18 menús), mensajes ES/EN.
- Revisión estática: claves de mensajes (todas las claves usadas existen en ambos idiomas), imports, firmas.
- Workflow de GitHub Actions para compilar/subir artefactos; las releases estables se publican solo tras la validación Paper.

## Validación

- **Build JDK 21:** GitHub Actions run #52538037401, resultado `success`, checkpoint validado `0828ec9f960aecbd9a8fa086414007814d7e3e73`.
- **Paper 1.21.8:** runtime GitHub Actions run #52538037241, resultado `success`, marcador final `PAPER_RUNTIME_RESULT=PASS`. Evidencia: https://github.com/Mine-Source/Source-Minions/actions/runs/52538037241.
- **Paper 1.21.4:** smoke/integration anterior aprobado en run #52260383551.
- **Persistencia y economía:** siguen aprobados los escenarios de colocación firmada, producción live, guardado/reinicio, catch-up offline, overflow DROP, recarga YAML con rollback y economía real Vault 1.7.3 + EssentialsX 2.21.2 (proveedor ausente, límite, venta de 256 objetos, multiplicador 2.0, impuesto 10%, neto 460.80 y ledger durable).
- **Bloque 3 avanzado:** contratos aislados de los cinco adaptadores de protección; logística de contenedor enlazado, filtros y presupuesto; eventos de chunk unload/load y reanudación; SIGKILL y recuperación del escenario; fallo parcial de DROP (64 creados, 66 pendientes y recuperados); benchmark funcional de 64 minions (64 produciendo, colocación 3.143 ms y limpieza completa).
- **Límite de la evidencia:** los adaptadores se probaron con fixtures aislados, no con las distribuciones reales de WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands. El test de chunks no demuestra descarga física con los tickets del servidor. El benchmark de 64 no certifica escala ni memoria a 128/256/512.
- **Pendiente de producción:** integraciones reales y matriz owner/member/non-member; descarga física de chunks; benchmarks 128/256/512 y memoria; recogida/colección; fallos/rechazos de proveedor Vault; repetir matriz en el JAR final, inspeccionar el artefacto y comprobar versión/tag/changelog. Spigot runtime tampoco está certificado.
- Las notas históricas que indican que no había pruebas de servidor describen checkpoints anteriores y quedan supersedidas por esta sección.

## Trabajo de gestión de versiones (rama work/update-system-v1)
- Añadido CHANGELOG.md y política de versiones semánticas.
- Añadido docs/RELEASE_PROCESS.md con el ciclo de desarrollo, compatibilidad de datos/configuración y checklist de publicación.
- Añadido docs/IMPLEMENTATION_PLAN.md con prioridades 1.1.x, paridad de mercado, diferenciación y fiabilidad.
- CI ajustado para compilar todas las ramas y PRs; las releases estables solo se crean con tags semánticos vMAJOR.MINOR.PATCH que coinciden con pom.xml.
- Los builds antiguos de la misma referencia se cancelan para evitar colas de CI innecesarias.
- A6 implementado y endurecido: comprobación asíncrona opcional de GitHub Releases cada 6 horas, avisos ES/EN para administradores y consulta desde /minions version; nunca descarga ni sustituye el JAR. El ciclo de vida evita tareas duplicadas y solicitudes HTTP solapadas, limita la respuesta a 64 KiB, aplica timeouts breves y tolera el apagado durante una petición. La comparación SemVer contempla prereleases/build metadata y números grandes sin overflow; versiones actuales malformadas fallan de forma segura. Pendiente validación runtime (sin red, rate limit y release más nueva).
- README enlaza los documentos de actualización.
- Añadido /minions version y alias /minions about, con versión del plugin, servidor y Java; mensajes ES/EN.
- Añadida cola persistente de excedentes live/offline para la política DROP; se generan solo con el chunk del minion cargado, con presupuesto por ejecución y drenaje central continuado (máximo configurado 256).
- /minions admin info <id> muestra el total de excedentes DROP pendientes; /minions admin perf muestra el tamaño de la cola de drenaje.
- El menú ya cubría todos los estados con descripciones ES/EN; registrado como requisito cerrado de la línea base.
- Player data format elevado a 2; format 1 sigue siendo legible sin migración destructiva.
- El drenaje se ejecuta tras catch-up y al cargar el chunk/iniciar con el chunk ya cargado.
- Recarga segura: valida sintaxis de todos los YAML editables, valida catálogos de minions/fuels/upgrades/procesamiento y prepara Settings, catálogos e idioma antes de sustituir el estado activo.
- Fase de recarga segura completada por CI: valida rangos escalares, catálogos y rollback transaccional de recetas; queda pendiente la validación funcional en servidor.
- La entrega DROP reconoce cada stack únicamente después de que Bukkit crea su entidad; los fallos parciales conservan el resto pendiente y marcan el archivo como dirty en finally. Las excepciones de spawn quedan contenidas para no interrumpir el tick del scheduler ni el conteo de producción; se registra un aviso por sesión y el resto se reintenta. El riesgo de duplicación entre spawn y guardado durable sigue documentado.
- La validación de recarga también comprueba secciones, IDs, materiales y slots de almacenes extra, además de tipos numéricos y booleanos de almacenamiento/logística.
- Pendiente: validación runtime de reinicios, entregas parciales, estadísticas y límites de entrega tras apagados abruptos.

## Protección B4
- Integración opcional con WorldGuard 7.0.13 como dependencia provided/softdepend, sin clases empaquetadas; toggle protection.worldguard.enabled.
- Integración opcional con GriefPrevention por reflexión; valida Build/Container trust con UUID para dueños offline y Player para online; toggle protection.griefprevention.enabled.
- Integración opcional con BentoBox por reflexión; valida BREAK_BLOCKS/PLACE_BLOCKS/CONTAINER y los world flags de wilderness; toggle protection.bentobox.enabled.
- Integración opcional con SuperiorSkyblock2 por reflexión; valida BREAK/BUILD/CHEST_ACCESS usando el wrapper SuperiorPlayer por UUID; toggle protection.superiorskyblock.enabled.
- Integración opcional con Lands por reflexión; valida BLOCK_BREAK/BLOCK_PLACE/INTERACT_CONTAINER, incluidos flags de wilderness y resolución LandPlayer por UUID; toggle protection.lands.enabled.
- Caché por minion, sin consultar chunks no cargados; si una API falla, bloquea la automatización y registra un aviso por sesión.
- Pendiente: Towny y pruebas runtime con cada plugin presente/ausente, owner/member/non-member.

## Controles de servidor B5
- Añadidos límites opcionales por jugador y mundo (minions.max-per-world) y por propietario dentro de cada chunk (minions.max-per-owner-per-chunk; 0 desactiva), validados en startup/reload.
- El límite cuenta únicamente minions colocados del propietario en el mundo correspondiente; sourceminions.bypass.limit omite el límite mundial y el de chunk.
- Los límites por jugador/slots, globales por chunk, permisos y listas de mundos habilitados/deshabilitados ya existían.
- Añadida GUI administrativa paginada con todos los minions; clic izquierdo abre inspección de solo lectura y clic derecho teletransporta al minion colocado. El permiso admin no concede recoger, insertar ni mejorar.
- Añadido /minions admin repair [id] (sin ID repara todos): normaliza fuel inválido/duración huérfana, tier/radio y entradas inválidas de DROP pendiente; nunca elimina ni reduce almacenes. Registra y guarda los registros modificados; reload también persiste saneamientos.
- Añadido límite opcional por propietario y por isla mediante BentoBox o SuperiorSkyblock2 (minions.max-per-island, 0 desactivado). La identidad se consulta por coordenadas guardadas, sin forzar carga de chunks; los fallos de API bloquean la colocación. CI #346 verificado.
- B5 UX de listas de mundos/tipos implementada: `/minions admin world list|allow|deny <mundo>` gestiona allowlist/denylist sin editar YAML manualmente; `/minions admin type list|enable|disable <tipo>` usa el flag `enabled` ya soportado por `minion-types.yml`. La desactivación se bloquea si existen minions registrados de ese tipo. Cambios aplicados mediante `reloadAll()` transaccional y mensajes ES/EN. La lista incluye también los tipos deshabilitados; no se permite desactivar el último tipo activo. Los YAML administrativos se escriben con reemplazo atómico y se restauran si la recarga falla. CI #400 también compila este conjunto de cambios; pendiente validar comandos y persistencia en servidor. El límite global por chunk sigue aplicándose además de los límites opcionales por propietario.

## Economía B3
- Añadidos multiplicadores combinables globales, por perfil y por tipo en economy.yml; afectan ventas manuales y automáticas antes del impuesto. Valores validados y predeterminados a 1.0. CI #334.
- Ledger global CSV asíncrono y acotado en data/economy-transactions.csv; registra ventas confirmadas con propietario, minion, importes e impuesto; drena al apagar. Es auditoría best-effort, no transacción atómica con Vault. CI #340.
- Endurecida la limpieza de ventas: valida material, cantidad y metadata de todos los slots antes de vaciar cualquiera; ante cambios conserva el almacén completo y exige reconciliación manual. CI #342.
- El destino configurable del impuesto queda aplazado: Vault no ofrece una operación atómica multi-cuenta; dividir depósitos podría pagar parcialmente y provocar duplicaciones. El impuesto actual se descuenta del pago del dueño (sink). CI #340 verificado.
- Puente opcional a Vault por Bukkit ServicesManager/reflection, sin dependencia compilada ni obligatoria; Vault solo aparece como softdepend.
- `economy.yml` separado, con validación estricta, precios por material, impuesto porcentual y tope por venta; desactivado por defecto.
- Venta manual desde GUI o `/minions sell <id-minion>`; solo dueño, abona al dueño y vende únicamente materiales de producción sin metadata.
- Se deposita una sola transacción por venta y solo se vacían los slots después de que el proveedor confirma éxito. Si Vault falta, falla o rechaza el pago, los objetos permanecen.
- Registro resumido de ventas en el historial del minion; textos ES/EN y recarga incluidos. Existe una ventana de duplicación si el servidor cae después de que Vault confirme el pago pero antes de guardar durablemente el almacén vacío; no se promete semántica exactly-once.
- Auto-venta configurable (apagada por defecto), limitada por intervalo y porcentaje de almacén ocupado; se ejecuta tras producción live y también acredita al dueño offline. El catch-up offline no llama proveedores externos.
- Pendiente: destinos de impuestos y validación runtime con/sin Vault. No se han ejecutado pruebas de servidor.

## Sistema de mejoras B2
- Presets con nombre configurables en `upgrades.yml`; validación estricta de ID, cantidad, referencias, duplicados y grupos exclusivos.
- Comando de jugador `/minions preset <minion-id> <preset-id>` con autocompletado de minions/presets y mensajes ES/EN.
- Aplicación aditiva y transaccional: conserva mejoras coincidentes, consume únicamente objetos firmados faltantes y valida categoría/tipo, tier, grupos y sockets antes de modificar inventario o minion.
- No retira ni devuelve automáticamente mejoras existentes; un preset incompatible falla sin mutaciones.
- Presets de ejemplo incluidos: `balanced_efficiency` y `automated_storage`.
- CI #227 completado: compilación JDK 21 y artefacto generados. Pendiente: validar el comportamiento en Paper y valorar selector GUI; no se han ejecutado pruebas de servidor.
- El arranque ahora valida todos los YAML editables, Settings y catálogos estrictos de tipos/mejoras/combustibles antes de iniciar servicios; un catálogo malformado no deja arrancar con un estado parcial.

## Progresión B1
- B1.1 implementado: hitos configurables de producción acumulada otorgan espacios adicionales de minions; se muestran en la GUI de colección y se pueden desactivar.
- Los hitos se derivan de total-produced ya persistido; no requieren migración de datos.
- La recarga segura valida que los hitos sean números enteros positivos y estrictamente crecientes.
- CI de B1.1 y las correcciones de límites de XP/producción completado con éxito: compilación Java 21 y artefacto generado (run #108).
- B1.2 implementado en código: niveles de colección por material, calculados desde el mapa `produced` ya persistido, sin migración de datos.
- Los hitos acumulados de niveles por material desbloquean espacios adicionales: configuración predeterminada `[5, 15, 30]`. Umbrales de niveles y recompensas estrictamente validados y sujetos al límite global `slots.max`.
- La GUI distingue el siguiente hito de producción total del siguiente hito agregado de niveles por material, evitando mostrar la colección como completada cuando aún quedan recompensas por desbloquear.
- `collection.enabled: false` desactiva los hitos y recompensas de colección.
- CI JDK 21 completado para la GUI de hitos (run #136); pendiente validar el nuevo sistema de restricciones de upgrades y la ejecución en servidor. Owner skill XP y recompensas más amplias quedan para una siguiente iteración.

## Mejoras B2 — sistema de upgrades
- Los upgrades admiten restricciones por categoría y, opcionalmente, por ID exacto de minion mediante types: [diamond, iron].
- La recarga valida que cada ID indicado exista en el catálogo de tipos habilitados que se está preparando; una referencia inválida rechaza la recarga completa.
- La instalación aplica ambas restricciones. La descripción del objeto muestra los tipos permitidos.
- Los grupos exclusivos y la prevención de duplicados siguen activos; hasta tres sockets configurables.
- Costes de adquisición: ya configurables mediante recetas shaped opcionales en recipes.yml; si se omite una receta, el upgrade queda disponible solo mediante /minions give.
- Pendiente: presets nombrados para instalar combinaciones guardadas de upgrades desde la GUI.

## Orden de ejecución acordado
1. Terminar primero las implementaciones pendientes de código y sus revisiones estáticas; mantener la rama actual y exigir CI Java 21 verde en cada checkpoint.
2. Completar B2 (presets de upgrades), B3 (economía/procesamiento), B4 (protecciones) y B5 (controles administrativos), junto con documentación, configuración y mensajes ES/EN.
3. Cerrar la revisión de persistencia, recuperación, seguridad de inventario y límites del scheduler sin ejecutar todavía pruebas de servidor.
4. Solo cuando el trabajo de código esté terminado, ejecutar la matriz final en Paper 1.21.x: colocación/recogida, combustible, mejoras, logística, offline, reinicios, protección, economía, recuperación y benchmarks.

**Restricción vigente:** no ejecutar pruebas de servidor, simulaciones de juego ni benchmarks antes de completar las implementaciones de código. La compilación CI Java 21 sí está permitida.


- Scheduler: corregido el camino de fallo de una acción normal: al alcanzar `MAX_ERRORS`, `fail()` pausa el minion y ahora el caller ya no vuelve a encolarlo. Los reintentos con backoff solo se programan si el minion sigue colocado, activo y sin cola. Commit `4f05493`; CI #393 completado correctamente sobre el HEAD actualizado.

## Endurecimiento de integridad — checkpoint actual
- DataStore ahora falla de forma cerrada si no puede enumerar `data/players` o leer un archivo/backup: desactiva el plugin en lugar de tratar un error de E/S como archivo ausente y poner un archivo válido en cuarentena. La lectura normal, recuperación `.bak` y cuarentena por corrupción real se mantienen.
- El scheduler reintenta tanto catch-ups por reactivación como catch-ups por retraso del tick con backoff exponencial acotado; un fallo temporal ya no deja al minion activo sin trabajo programado. Los contadores de errores consecutivos se reinician después de una acción/catch-up exitoso.
- Cuando un archivo principal y su backup están realmente corruptos, ambos se ponen en cuarentena con nombres distintos; el backup inválido no vuelve a disparar la misma recuperación fallida en cada reinicio.
- Los contadores de producción por minion saturan en Long.MAX_VALUE; el cálculo de eficiencia evita overflow al sumar tiempos.
- Los contadores de producción/estadísticas negativos encontrados en archivos de jugador se normalizan a cero al cargar.
- Semántica A4 documentada: DROP ofrece entrega al menos una vez después de persistir el excedente; un cierre abrupto entre spawn y guardado puede duplicar una tanda, y los cambios recientes aún no guardados pueden perderse. No se promete exactly-once.
- Estadísticas: STOP cuenta solo lo almacenado; DROP/DISCARD cuentan lo generado; offlineProduced es subconjunto de producción generada durante catch-up.
- Pendiente: validación runtime en Paper de reinicios, entregas parciales y estadísticas.

- CI #393: éxito confirmado para HEAD `8d6785175644d22d651f302d081bdbab7373d4e0`. Los runs #390–#392 fueron cancelados por pushes posteriores; #393 es el build válido del HEAD actual.
- Revisión estática posterior de LogisticsService, DataStore, ProtectionService, MinionListener, MinionScheduler, ProductionService, ActionRunner, MinionManager, MinionOps, Items, Vault y PlayerDataCodec. No se encontró en esta pasada un defecto nuevo demostrado que justifique modificar código de inventario/persistencia de forma especulativa. Se mantienen documentadas las ventanas conocidas de reconciliación Vault y entrega DROP.
- Sin pruebas de servidor, simulaciones ni benchmarks, conforme a la restricción vigente.
- Próxima revisión de código pendiente: adaptadores de protección y eventos de mundo/chunk, ciclo completo de apagado/recarga, menús y comandos administrativos; después, consolidar cualquier corrección demostrada en un único checkpoint y volver a exigir CI verde.

- Checkpoint actual: rama `work/update-system-v1`, HEAD `84ba352`; `main` intacta; no se ha abierto ningún PR.


## Auditoría de eventos de mundo — 2026-12-27
- Corregido un defecto de integridad en WorldListener: cuando protectWorkBlocks=false, las explosiones destruían bloques de trabajo pero no limpiaban placedMask ni el índice workBlocks. Ahora el listener libera únicamente los bloques que permanecen en la lista final de destrucción, actualiza el registro del minion y evita referencias obsoletas.
- Cuando protectWorkBlocks=true, los bloques se eliminan de la lista en prioridad HIGHEST; los handlers MONITOR solo observan y nunca modifican el evento.
- Commit de código: 84ba35257ef8f2affd5f342135b7e52170cf1be3.
- CI #393 verificó el HEAD anterior 8d67851. No se ha confirmado una ejecución CI para los commits creados mediante la actualización de contenidos; por tanto, el cambio de explosiones queda pendiente de compilación automatizada. No se ha ejecutado ninguna prueba de servidor.


## Integridad de bloques y chunks — checkpoint 2026-12-27
- Corregido WorldListener: el índice de work blocks ya solo se libera en MONITOR si el BlockBreakEvent sigue sin cancelar. La protección de rotura y pistones se aplica en HIGHEST; los eventos MONITOR no alteran los eventos.
- Corregido ActionRunner.evaluate: antes de inspeccionar el área, comprueba que todos los chunks de trabajo ya estén cargados. La evaluación de colocación/recuperación ya no consulta bloques de chunks no cargados.
- Corregido BlockCycleBehavior: los bits de placedMask que apuntan a bloques sustituidos/retirados se limpian y marcan como datos sucios, tanto en el ciclo de rotura como en la evaluación del área.
- Commits de código: b9914ea (rotura), 10cdd9a (chunk guard), 401ae19 (persistencia de máscara).
- CI #400: éxito, build JDK 21 y subida de artifact para HEAD 401ae19738eaa4a6dde434d4676429fd8bd872fc. CI #399 también pasó para 10cdd9a.
- Revisión estática complementaria de ProtectionService y adaptadores WorldGuard/GriefPrevention/BentoBox/SuperiorSkyblock2/Lands, MinionManager, StandManager, RecipeManager, MenuManager, MinionListener, BlockCycleBehavior, ProductionService, MinionOps y DataStore. No se añadió una corrección especulativa a esas áreas.
- Sin pruebas de servidor, simulaciones ni benchmarks; se reservan para la fase final solicitada.
- Estado: rama work/update-system-v1; HEAD 401ae19 antes de esta actualización documental; 400 commits ahead, 0 behind main; main intacta; sin PRs.


## Cierre de revisión estática — 2026-12-28
- Rama activa: `work/update-system-v1`. Se continúa sobre el checkpoint existente; no se crea PR ni se modifica `main`.
- HEAD documental anterior: `9511a6f26e8e9dbb1f2ddf1a7799941e8e5e3744`; el último checkpoint de código sigue siendo `401ae19738eaa4a6dde434d4676429fd8bd872fc`, compilado con éxito en CI #400 (JDK 21 + artifact upload).
- Comparación confirmada antes de esta actualización documental: 404 commits ahead, 0 behind; `main` intacta; no hay PRs abiertos ni cerrados en este repositorio.
- Revisión estática final adicional: OfflineSimulator, MinionScheduler, ProductionService, LogisticsService, Area, DataStore, WorldListener, SourceMinionsPlugin y MinionManager. Se verificaron rutas de catch-up, reintentos, carga/descarga de chunks, drenaje DROP, transferencia de inventario, persistencia y ciclo de vida. No apareció un defecto nuevo demostrado que justificara una modificación especulativa.
- Se consolidó `docs/IMPLEMENTATION_PLAN.md`: se eliminó una entrada duplicada del ledger y se documentó el cierre de la revisión estática, los aplazamientos y los límites de transacción conocidos.
- Código prioritario: en cierre de revisión estática. Mejoras opcionales y sistemas de Track C quedan planificados para versiones posteriores, no son bloqueos de esta entrega.
- No se han ejecutado pruebas de servidor, simulaciones ni benchmarks. La validación runtime en Paper, pruebas de reinicio/recuperación, matriz de integraciones y benchmarks siguen pendientes y son obligatorios antes de declarar producción.
- CI #400 valida el código, no la ejecución real del plugin. Los commits documentales actuales no modifican fuentes compiladas.


## Cierre definitivo de código y estado de validación — 2026-12-28
- Estado confirmado directamente en GitHub: rama `work/update-system-v1`, HEAD `4d4d276e399f0c5e4af7fe7297bea43b8d9ff9d6`; `main` permanece en `82be586adc59c43ab782c1fdee5fd3320c2eaf56` y no fue modificada.
- La rama está 406 commits por delante y 0 por detrás de `main`. No existen PRs abiertos ni cerrados en este repositorio; no se creó ninguno.
- CI #400: éxito para el último checkpoint de código `401ae19738eaa4a6dde434d4676429fd8bd872fc`, build JDK 21 y artefacto `SourceMinions` disponible.
- CI #406: éxito para HEAD documental `4d4d276e399f0c5e4af7fe7297bea43b8d9ff9d6`, build JDK 21 y artefacto `SourceMinions` disponible.
- La implementación prioritaria A1–A6 y B1–B5 y la revisión estática están cerradas. Se actualizaron los estados del roadmap para separar código implementado de aceptación runtime pendiente.
- Lo único que bloquea la certificación de producción es la matriz real en Paper: persistencia/reinicio/recuperación, DROP/offline, economía con y sin Vault, protecciones con y sin sus plugins, comandos/reload, chunks, inventario y benchmarks reproducibles.
- No se ejecutaron pruebas de servidor, simulaciones ni benchmarks. No hay una conexión a un servidor Paper disponible en este entorno para ejecutarlas de forma real; no se inventan resultados. Los sistemas Track C y extensiones opcionales siguen documentados para versiones futuras.
- No se modificó `main`, no se abrió PR y no se publicó una release/tag.


## Actualización de validación Paper (2026-12-29)

Esta sección sustituye las afirmaciones antiguas de que no existían pruebas de servidor. Los apartados históricos anteriores describen checkpoints anteriores y no el estado actual.

- HEAD validado antes de esta actualización: `97bdf16557fa0413d5f614e47f1e8536807c3964`.
- Build Maven/JDK 21: GitHub Actions run #52260383525, resultado `success`.
- Runtime: GitHub Actions run #52260383551, resultado `success`, servidor oficial Paper 1.21.4 descargado y verificado por SHA-256.
- El escenario automatizado con cliente Mineflayer verificó arranque, comando de versión, entrega y colocación de objeto firmado, producción real, persistencia tras apagado limpio, restauración tras reinicio, catch-up offline, economía deshabilitada sin Vault, aplicación/persistencia de preset firmado y recarga válida más rechazo/rollback de configuración inválida.
- Evidencia: https://github.com/Mine-Source/Source-Minions/actions/runs/52260383525 y https://github.com/Mine-Source/Source-Minions/actions/runs/52260383551.

### Bloque 3 — validación avanzada en Paper (2026-12-29)

- HEAD de validación: `f2666b40f39f9402e1bd05d1e2e656ab8135391e`.
- Build JDK 21: run `52535452483`, `success`.
- Runtime Paper 1.21.8: run `52535452486`, `success`; resultado final `PAPER_RUNTIME_RESULT=PASS`.
- Cinco adaptadores de protección pasaron contratos de permitir/denegar para construcción, área de trabajo y contenedor: WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands. Se verificó además la identidad de isla BentoBox y el contrato de fallo seguro. **Estos cinco adaptadores se probaron con fixtures aislados de sus APIs; todavía no equivale a probar las distribuciones reales de cada plugin ni sus matrices completas de propietario/miembro/no miembro.**
- Logística: enlace de contenedor, whitelist/blacklist, presupuesto de transferencia, no forzar carga de chunks y reanudación al cargar el destino.
- Chunks: eventos de descarga/carga, estacionamiento como `UNLOADED` y reanudación de producción. La prueba de ciclo de eventos no afirma que se haya descargado físicamente un chunk con tickets activos.
- Recuperación: apagado abrupto del proceso con `SIGKILL`, reinicio y recuperación durable de los datos/ledger cubiertos por el escenario.
- DROP: cancelación de una aparición parcial; se conservaron 66 objetos pendientes tras crear el primer stack de 64 y se entregaron en el siguiente intento. Se corrigió `ProductionService` para no reconocer como entregado un `Item` inválido/cancelado.
- Escala: 64 minions colocados, 64 produciendo; colocación en 2.414 ms en la última ejecución y limpieza completa. Es un benchmark funcional inicial, no una certificación de rendimiento/memoria para cientos o miles de minions.
- Evidencia: https://github.com/Mine-Source/Source-Minions/actions/runs/52535452483 y https://github.com/Mine-Source/Source-Minions/actions/runs/52535452486.

### Pendiente antes de certificar producción y publicar release

1. Ejecutar compatibilidad con las distribuciones reales de WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands; verificar presencia/ausencia y permisos de propietario, miembro y no miembro. Los fixtures actuales prueban el contrato aislado, no sustituyen esa matriz.
2. Validar la descarga física real de chunks bajo las condiciones/tickets del servidor objetivo, no solo el ciclo de eventos Bukkit.
3. Ampliar benchmarks reproducibles y medición de memoria con cargas crecientes (por ejemplo 128/256/512 minions) y definir umbrales aceptables para el servidor de destino.
4. Ejecutar matriz final de inventario/recogida, economía Vault/EssentialsX con proveedor real (éxito, rechazo, proveedor ausente, límites, multiplicadores y ledger) y reinicios DROP adicionales sobre el JAR final.
5. Repetir build/runtime en el commit candidato a release, inspeccionar el JAR distribuible y verificar que tag, versión Maven y changelog coincidan.

El Bloque 3 de pruebas avanzadas queda cerrado para los escenarios automatizados que sí se ejecutaron. El plugin **todavía no está certificado para producción**: los cinco puntos anteriores son aceptación pendiente, no se deben presentar como pruebas ya superadas. No modificar `main`, fusionar ramas ni publicar una release hasta cerrar esos bloqueos y completar la revisión final del artefacto.


## Cierre del Bloque 1 — auditoría documental y pipeline (2026-12-29)

- Se contrastaron README, CHANGELOG, PROGRESS, POM, plugin.yml, arquitectura, los 10 YAML de recursos y los workflows de build/runtime en `work/update-system-v1`.
- La configuración contiene 48 tipos, seis plantillas de categoría, 11 niveles por tabla de demora/almacenamiento y 10 costes de mejora de tier; los 10 YAML esperados están presentes. La comparación de idiomas no encontró claves españolas ausentes del inglés; las entradas `items.*` adicionales en inglés son overrides opcionales documentados, no claves obligatorias.
- Se alinearon README, CHANGELOG y el resumen vigente de PROGRESS con la evidencia real más reciente: build #52538037401 y Paper runtime #52538037241. Se separaron expresamente los contratos con fixtures de las pruebas con distribuciones reales y el ciclo de eventos de la descarga física de chunks.
- Hallazgo de proceso corregido: antes, `.github/workflows/build.yml` publicaba un GitHub Release al recibir cualquier tag semántico coincidente con Maven, lo que permitía saltarse la validación Paper del workflow `paper-runtime.yml`. El build workflow queda limitado a compilar/subir artefactos; la publicación estable queda reservada al workflow Paper tras superar la matriz runtime en `release/**`.
- La suite Paper dejó de ejecutarse automáticamente en cada push de desarrollo: `paper-runtime.yml` se activa por push en `release/**` o por `workflow_dispatch`. Así se reserva la validación de servidor para el cierre de código o una ejecución manual intencional; el build JDK 21 continúa en cada push.
- La versión Maven/plugin sigue en 1.1.0; no se creó tag ni release ni se modificó `main`.
- No se encontraron PRs en el repositorio durante esta auditoría. Ramas existentes: `main`, `release/v1.1.0` y `work/update-system-v1`; no se borró ninguna.
- Revisión final: arquitectura ya distingue Paper validado de Spigot no certificado; POM describe correctamente la dependencia opcional `provided`; `plugin.yml` conserva un solo autor y enlaza al repositorio exacto; el workflow de release rechaza reutilizar un tag que apunte a otro commit.
- Build JDK 21 del checkpoint de cierre `af2082a51d7d2ccb2763d60b00342399b49d50da`: run #52558272381, `success`, artefacto subido.
- El bloque se considera cerrado tras verificar el diff documental, los metadatos y el pipeline. La certificación de producción continúa pendiente de los gates enumerados arriba.

## Bloque 2 — correcciones de integraciones, economía e inventario (2026-12-29)

- Se contrastaron las firmas públicas de WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands contra sus fuentes/documentación disponibles. El documento `docs/PROTECTION_COMPATIBILITY.md` deja constancia de las APIs consultadas y diferencia revisión de firmas de certificación runtime.
- Hallazgo corregido en SuperiorSkyblock2: el adaptador anterior buscaba privilegios genéricos `Break`, `Build` y `CHEST_ACCESS` que no son privilegios integrados. Ahora consulta los requisitos configurados de las categorías de bloques para BREAK, PLACE e INTERACT, incluidos los flags de isla.
- Lands y SuperiorSkyblock2 reciben el material configurado que realmente trabaja el minion, evitando evaluar reglas por material contra el bloque temporal (por ejemplo AIR) que puede haber durante un ciclo.
- Hallazgo de inventario/lifecycle corregido: recoger un minion con chunks del área descargados podía desindexarlo y poner a cero su máscara dejando bloques de trabajo huérfanos. Ahora la recogida y `detach` exigen que todo el área esté cargada; el menú informa al jugador y no fuerza cargas.
- El borrado administrativo que entrega contenido comprueba cada entidad generada; si un evento cancela o modifica un stack, elimina los drops parciales y conserva el minion. Un minion guardado con contenido no se elimina por la ruta de drops del mundo.
- El caché del proveedor Vault se invalida al recargar economía para detectar proveedores sustituidos o registrados de nuevo.
- Se re-auditaron `PlayerDataCodec`, `DataStore`, `Vault`, recogida/retirada de slots y logística de contenedores: límites, backups, rollback y movimiento parcial ya están protegidos por el código existente; no se encontró una pérdida nueva que justificara cambiar el formato de datos.
- **Límite económico pendiente:** Vault no ofrece una transacción atómica/idempotente compartida con el archivo de datos. Un cierre del proceso entre el pago externo y el guardado durable puede dejar una venta ambigua; el ledger CSV es de auditoría y no sustituye esa atomicidad. No se certifica exactly-once. Este riesgo debe quedar explícito en la validación final y en la guía operativa.
- **Validación de código:** build JDK 21 del checkpoint de código `7c33c39dc52eb50cbab936d7a82134136e0dc359`, run #52564682060, resultado `success`. El checkpoint integrado de código y documentación `fbbdaf018bb791d67e9eaee4294b1ae61332404b` también compiló correctamente en el run #52565177601 (build #616, `success`).
- **No ejecutado en este bloque:** pruebas dentro de distribuciones reales de los cinco plugins, pruebas Paper de la recogida entre chunks, cancelación de drops de borrado administrativo, reinicios adicionales de economía e inventario. Se reservan para el Bloque 3, como validación final en servidor.
- No se cambió `main`, no se fusionaron ramas, no se borró trabajo ni se publicó una release. La certificación de producción sigue pendiente del Bloque 3.


## Revalidación del último checkpoint — 2026-12-30

- Los workflows #52817594127 (Build JDK 21) y #52817594192 (Paper 1.21.8), ambos sobre `8929e967d672c86c5f38d2d1f4f9c9c8f2ca63ae`, permanecieron en estado `pending` con sus jobs `queued`; no generaron logs ni resultados. No se consideran evidencia de aprobación.
- Se vuelve a solicitar una ejecución desde un nuevo checkpoint documental para desbloquear la validación automatizada. La corrección de cleanup por lotes de 32 continúa sin certificación hasta que el runtime termine y se inspeccionen sus logs/artefactos.
- El Bloque 3 permanece abierto. No se certifica producción ni exactly-once económico; las distribuciones reales de protección y la matriz owner/member/non-member tampoco están cubiertas por los fixtures actuales.


## Revalidación de escala y economía — 2026-12-31

- Commit validado: `cbbea40020a5ac5cdde69d38576c36f88e660894` en `qa/block3-scale`.
- Build JDK 21: run [52911638138](https://github.com/Mine-Source/Source-Minions/actions/runs/52911638138), `success`.
- Paper 1.21.8: run [52911638192](https://github.com/Mine-Source/Source-Minions/actions/runs/52911638192), `success`; `PAPER_RUNTIME_RESULT=PASS`.
- Benchmark Paper aislado: 128/256/512 minions colocados y produciendo; tiempos de colocación 97/158/244 ms; heap usado observado 800/813/837 MiB; cleanup de 512 completado por lotes de 32. Son medidas del runner CI con heap inicial/final configurado para la prueba, no una promesa de TPS/RAM en un servidor de producción.
- Se validó el ciclo real de producción, reload válido y rechazo/rollback de YAML inválido (el warning `categories.MINING.storage[0] must be numeric` corresponde al caso negativo inyectado intencionalmente, no a la configuración por defecto); protección de rollback, DROP parcial y borrado parcial, logística, economía con Vault 1.7.3 + EssentialsX 2.21.2, límites/impuestos/multiplicadores, persistencia del ledger y recuperación del escenario SIGKILL.
- **Protecciones: no certificadas con plugins reales.** Los JAR cargados fueron `FakeWorldGuard`, `FakeGriefPrevention`, `FakeBentoBox`, `FakeSuperiorSkyblock` y `FakeLands` (fixtures de API). Sus resultados prueban contratos de adaptador, no compatibilidad de distribuciones reales ni permisos owner/member/non-member.
- **Chunks:** el helper de QA comprueba eventos de unload/load y reanudación, pero no demuestra descarga física real de un chunk bajo una matriz real de tickets/entidades.
- **Economía:** el runtime valida depósitos y persistencia del escenario, pero Vault no ofrece idempotencia/transacción compartida con el almacén de SourceMinions. Sigue existiendo una ventana de crash entre el depósito externo y el guardado de la bóveda; el CSV es auditoría, no WAL ni garantía exactly-once. No se certifica exactly-once.
- Se observó además una excepción tardía de tarea asíncrona de EssentialsX al cerrar el proceso de prueba tras SIGKILL; el proceso principal había terminado abruptamente y el resultado de recuperación del plugin fue correcto. No es una excepción de SourceMinions, pero el harness debe evitar interpretar los mensajes de cierre de Essentials como defectos del plugin.
- **Estado:** el benchmark y los escenarios de runtime listados quedan validados. Bloque 3 sigue abierto hasta ejecutar distribuciones reales y la matriz de permisos de las integraciones disponibles, probar descarga física de chunks en condiciones controladas y cerrar/documentar operativamente la ventana transaccional de Vault. No declarar production-ready.
- No se modificó `main`, no se fusionaron ramas, no se borraron ramas ni se publicó tag/release.


## Bloque 3 — cierre acelerado, actualización 2026-12-31

- Confirmadas como exitosas las ejecuciones Build JDK 21 y Paper 1.21.8 del checkpoint anterior (`349e9aee`): benchmark 128/256/512 y limpieza por lotes; reload válido y rollback de YAML inválido; Vault 1.7.3 + EssentialsX 2.21.2; logística y escenarios de fallo DROP.
- Añadido `EconomyJournal`: crea marcador durable antes del depósito Vault; un marcador existente impide volver a vender el mismo contenido.
- Añadido `DataStore.saveDurablyNow`: drena primero escrituras asíncronas anteriores y persiste el snapshot del jugador antes de retirar el marcador de venta.
- El marcador se conserva si el proveedor arroja una excepción, el almacén cambia durante el callback o falla el guardado durable. Es una protección fail-closed; no convierte Vault en una transacción exactly-once. La reconciliación de marcadores pendientes es manual y está documentada en README.
- Pendiente de ejecutar build y Paper sobre el nuevo código económico, añadir pruebas automatizadas específicas del journal, completar pruebas con distribuciones reales de protección y cerrar la validación de descarga física de chunks. No declarar Bloque 3 terminado hasta resolver/verificar esos puntos.
- `main` permanece intacta; no se han fusionado PRs ni eliminado ramas.


## Bloque 3 — hardening económico y QA de recuperación, 2026-12-31

- `EconomyJournal` escribe marcador temporal, fuerza el contenido, hace rename atómico y sincroniza metadatos del directorio antes de llamar a Vault. El guardado del jugador drena escrituras asíncronas anteriores y persiste de forma durable el snapshot sin los objetos vendidos antes de retirar el marcador.
- Los marcadores ambiguos bloquean nuevas ventas, retiro de slots, recogida completa y pickup del minion. La interfaz informa del bloqueo en español e inglés. La reconciliación sigue siendo manual porque Vault no admite idempotency keys ni transacción distribuida.
- Añadida prueba Paper `paperqa journal`: crea un marcador, verifica que los caminos de extracción/pickup quedan bloqueados, provoca SIGKILL y comprueba en el siguiente arranque que el marcador persiste; después verifica y ejecuta la limpieza de reconciliación. La ejecución final del harness sobre el último commit está pendiente.
- La compilación JDK 21 del commit `998af590` pasó; el cambio posterior de fsync de directorio y la prueba de recuperación necesitan su ejecución final.
- Integraciones reales de protección y descarga física de chunks continúan sin certificación. Los fixtures actuales no prueban roles owner/member/non-member ni sustituyen distribuciones reales. No declarar production-ready hasta cerrar esas validaciones o mantenerlas como limitaciones explícitas aceptadas.
- `main`, PRs, ramas y releases permanecen sin cambios.
