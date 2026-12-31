# Source-Minions — informe de validación del Bloque 3

Fecha: 2026-12-31  
Rama: `qa/block3-scale`  
Commit validado: `ae43a299c8b43364cf204bc6c1e398e65f7bb76c`

## Resultado del checkpoint

- Build JDK 21: **SUCCESS**, workflow run [52936551967](https://github.com/Mine-Source/Source-Minions/actions/runs/52936551967).
- Paper runtime 1.21.8: **SUCCESS**, workflow run [52936551973](https://github.com/Mine-Source/Source-Minions/actions/runs/52936551973).
- Marcador final: `PAPER_RUNTIME_RESULT=PASS`.
- Artefacto de logs/datos: [sourceminions-paper-runtime-264](https://github.com/Mine-Source/Source-Minions/actions/runs/52936551973/artifacts/18317992543).
- No se creó tag ni GitHub Release: ambos pasos de publicación quedaron omitidos porque el run no provenía de una rama `release/**`.

## Evidencia Paper

- Recarga: recarga válida y rechazo/rollback de YAML inválido. El warning `categories.MINING.storage[0] must be numeric` es el caso negativo deliberado del harness.
- Chunks: eventos unload/load y reanudación; además, descarga física confirmada con `PAPER_QA_CHUNK_PHYSICAL_UNLOAD_PASS` y recarga con `PAPER_QA_CHUNK_PHYSICAL_RELOAD_PASS`.
- Protección por contratos: los cinco adaptadores (WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 y Lands) pasaron sus fixtures de allow/deny para build/work/container.
- Distribuciones reales arrancadas en Paper: WorldEdit 7.3.16, WorldGuard 7.0.14, GriefPrevention 16.18.4, BentoBox 3.7.4 y addon BSkyBlock 1.19.1. El marcador `PAPER_QA_REAL_PROTECTION_PASS` confirma que los adaptadores se inicializaron y que se evaluó el mundo libre. En esa prueba, WorldGuard denegó container en wilderness; GriefPrevention y BentoBox permitieron según su política/configuración.
- Economía: Vault 1.7.3 + EssentialsX 2.21.2, proveedor, depósito, límites, impuestos, multiplicador, ledger y persistencia; `PAPER_QA_ECONOMY_JOURNAL_RECOVERY_PASS` confirmó recuperación del marcador fail-closed después de SIGKILL.
- Logística, recogida con área descargada, protección de inventario y rollback de drops: marcadores PASS presentes.
- Escala: 128/256/512 minions colocados y produciendo; tiempos de colocación medidos 193/323/476 ms; heap observado 662/683/709 MiB; limpieza de 512 en lotes de 32 completada. Son mediciones del runner CI, no objetivos garantizados para producción.

## Límites que siguen abiertos

1. El smoke test con distribuciones reales se ejecutó en wilderness. **No certifica claims reales ni la matriz owner/member/non-member** para WorldGuard, GriefPrevention o BentoBox/BSkyBlock.
2. SuperiorSkyblock2 y Lands solo pasaron fixtures contractuales; sus distribuciones reales no se instalaron, por requerir acceso/licencia.
3. La integración de chunks prueba descarga física en el fixture Paper y reanudación, pero no certifica todos los patrones de tickets/carga del servidor de destino.
4. Vault no proporciona idempotency keys ni una transacción compartida con PlayerData. El journal bloquea operaciones ambiguas y requiere reconciliación manual; no se promete exactly-once.
5. Paper 1.21.8 está validado; Spigot no está certificado.
6. Durante el apagado de la prueba, BentoBox emitió una excepción tardía de una tarea asíncrona que intentó acceder a su JAR después del cierre del classloader. El proceso Paper terminó con código 0 y `PAPER_RUNTIME_RESULT=PASS`; se registra como ruido del cierre del harness/plugin externo, no como fallo de SourceMinions.

## Decisión

El checkpoint de código, build y escenarios Paper automatizados disponibles queda validado. **No declarar Source-Minions production-ready todavía** ni publicar release: falta la matriz de permisos en claims reales y la validación de los dos plugins premium con distribuciones autorizadas. Mantener `main`, PRs, ramas y tags sin cambios hasta completar la aceptación final.
