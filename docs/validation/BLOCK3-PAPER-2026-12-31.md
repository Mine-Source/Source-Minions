# Source-Minions — informe de validación del Bloque 3

Fecha: 2026-12-31  
Rama: `qa/block3-scale`  
Commit validado: `cf4c9e96bd70941174fa6fb59317f46605720ebf`

## Resultado del checkpoint

- Build JDK 21: **SUCCESS**, workflow run [52945129917](https://github.com/Mine-Source/Source-Minions/actions/runs/52945129917), commit `cf4c9e96`.
- Paper runtime 1.21.8: **SUCCESS**, workflow run [52945129861](https://github.com/Mine-Source/Source-Minions/actions/runs/52945129861), commit `cf4c9e96`.
- El runtime terminó con código de proceso 0 y marcador `PAPER_RUNTIME_RESULT=PASS`.
- Artefacto de logs/datos: [sourceminions-paper-runtime-272](https://github.com/Mine-Source/Source-Minions/actions/runs/52945129861/artifacts/18322291113).
- No se creó tag ni GitHub Release: ambos pasos quedaron omitidos porque el run no provenía de una rama `release/**`.

## Evidencia Paper

- Recarga: recarga válida y rechazo/rollback de YAML inválido. El warning `categories.MINING.storage[0] must be numeric` es el caso negativo deliberado del harness.
- Chunks: eventos unload/load y reanudación; además, descarga física confirmada con `PAPER_QA_CHUNK_PHYSICAL_UNLOAD_PASS` y recarga con `PAPER_QA_CHUNK_PHYSICAL_RELOAD_PASS`.
- Protección por contratos: los cinco adaptadores (WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands) pasaron sus fixtures de allow/deny para build/work/container.
- Distribuciones reales arrancadas en Paper: WorldEdit 7.3.16, WorldGuard 7.0.14, GriefPrevention 16.18.4, BentoBox 3.7.4 y addon BSkyBlock 1.19.1.
- **WorldGuard claim real:** `PAPER_QA_WORLDGUARD_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny`. Se creó una región real temporal y se verificaron owner/member/visitor a través del hook de Source-Minions.
- **GriefPrevention claim real:** `PAPER_QA_GRIEFPREVENTION_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny build=true container=true`. Se creó un claim real y se comprobaron build y container para owner/member/visitor.
- **BentoBox/BSkyBlock isla real:** `PAPER_QA_BENTOBOX_ISLAND_ROLES_PASS owner=allow member=allow visitor=deny build=true container=true world=bskyblock_world`. Se creó una isla temporal, se asignaron rangos/flags y se comprobaron build/container para owner/member/visitor.
- Marcador combinado: `PAPER_QA_REAL_PROTECTION_PASS`; confirma inicialización de las distribuciones reales y evaluación de wilderness. WorldGuard denegó container en wilderness; GriefPrevention y BentoBox permitieron según su política/configuración.
- Economía: Vault 1.7.3 + EssentialsX 2.21.2, proveedor, depósito, límites, impuestos, multiplicador, ledger y persistencia; `PAPER_QA_ECONOMY_JOURNAL_RECOVERY_PASS` confirmó recuperación del marcador fail-closed después de SIGKILL.
- Logística, recogida con área descargada, protección de inventario y rollback de drops: marcadores PASS presentes.
- Escala: 128/256/512 minions colocados y produciendo; tiempos de colocación medidos 193/323/476 ms; heap observado 662/683/709 MiB; limpieza de 512 en lotes de 32 completada. Son mediciones del runner CI, no objetivos garantizados para producción.

## Límites que siguen abiertos

1. SuperiorSkyblock2 y Lands solo pasaron fixtures contractuales; sus distribuciones reales no se instalaron por requerir acceso/licencia. No se declara certificación real de esas integraciones.
2. La integración de chunks prueba descarga física en el fixture Paper y reanudación, pero no certifica todos los patrones de tickets/carga del servidor de destino.
3. Vault no proporciona idempotency keys ni una transacción compartida con PlayerData. El journal bloquea operaciones ambiguas y requiere reconciliación manual; no se promete exactly-once.
4. Paper 1.21.8 está validado; Spigot no está certificado.
5. Durante el apagado, BentoBox emitió una excepción tardía de una tarea asíncrona que intentó acceder a su JAR después del cierre del classloader. Paper terminó con código 0 y `PAPER_RUNTIME_RESULT=PASS`; se registra como ruido de cierre del plugin externo/harness, no como fallo de SourceMinions.

## Decisión

El build y los escenarios Paper automatizados disponibles, incluidas las matrices reales de claims/islas para WorldGuard, GriefPrevention y BentoBox/BSkyBlock, quedan validados en el commit indicado. **No declarar Source-Minions production-ready todavía** ni publicar release: faltan la validación de SuperiorSkyblock2 y Lands con distribuciones autorizadas y la aceptación final de los límites de compatibilidad/operación documentados. Mantener `main`, PRs, ramas y tags sin cambios hasta completar la aceptación final.
