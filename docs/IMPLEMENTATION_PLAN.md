# SourceMinions — implementation and update roadmap

**Baseline:** 1.1.0 published stable release  
**Planning target:** 1.1.x quality release, followed by feature releases  
**Principle:** deliver quick, low-risk improvements first; defer large systems with explicit designs.

This roadmap is a living source of truth. Each item must be marked DONE, IN PROGRESS, BLOCKED or PLANNED. Do not mark an item done from documentation or static inspection alone when it requires runtime validation.

## Current baseline assessment

The codebase already has a broad foundation: six categories, configurable type/tier tables, offline simulation, fuel, upgrades, specializations, profiles, storage, logistics, GUI, signed items, adaptive scheduling and ES/EN messages.

The published 1.1.0 release has successful JDK 21 builds and Paper 1.21.4/1.21.8 runtime evidence. Paper 1.21.8 validation includes a real Vault 1.7.3 + EssentialsX 2.21.2 provider and offline DROP overflow from full storage. The first release goal remains reliability and usability, not simply adding more minion types.

## Track A — low effort / high value (1.1.x)

### A1. Release and update discipline — DONE
- Explicit semantic versions and a changelog.
- CI artifacts on ordinary pushes/PRs.
- GitHub Releases only from explicit vX.Y.Z tags.
- Release checklist and data/config compatibility rules.
- Acceptance: a normal push cannot create a stable release; a version tag can.

### A2. Operator diagnostics — DONE
- Added /minions version (also /minions about) with plugin version, server implementation/version and Java version.
- Existing `/minions admin info` reports plugin version, type/minion counts, placed minions, loaded players, dirty saves and written files.
- Existing `/minions admin perf` reports TPS, performance factor, run timing, actions, catch-ups, scheduler queues (including pending DROP delivery), deferred work and backlog.
- `/minions version` and `/minions about` expose plugin, server and Java versions; admin diagnostics remain permission-protected and read-only.
- Acceptance: operators can identify the build and inspect scheduler/persistence health without exposing player inventory or private data.

### A3. Safer configuration reload — DONE
- Validate syntax of all existing editable YAML files both during startup and before changing live settings; strictly validate enabled minion types, fuel/upgrade materials, categories, processing rules and durations; stage Settings, type/item registries and language before committing the new snapshot.
- Report invalid keys/materials/IDs with file and path.
- Keep the previous working configuration if YAML validation fails or the staged type catalog contains no valid types.
- Settings ranges and schema types are validated, including profile identifiers/values, specialization identifiers/tier/cooldown, every specialization cost entry and all specialization bonus effects. Storage sections, extra-storage IDs/materials/slot counts, and storage/logistics numeric and boolean options are also validated before reload. Fuel and upgrade catalogs reject malformed IDs, duplicate/conflicting categories, malformed effect sections, unknown effect keys, non-boolean flags, non-finite/out-of-range bonuses and invalid fuel durations before replacing the live registry. Specialization effects use the same bounded validation; specialization costs are aggregated by material before deduction so duplicate cost lines cannot bypass inventory checks. Invalid recipe candidates are rejected before old recipes are removed, and unexpected registration failures restore the previous recipe set and plugin snapshot.
- Acceptance: malformed or semantically invalid config cannot leave the plugin half-reloaded; invalid reload preserves current settings, registries, language and recipes.

### A4. Overflow delivery correctness — IMPLEMENTED / OFFLINE DROP RUNTIME-VALIDATED; CRASH RECOVERY PENDING
- Define explicit offline semantics for STOP, DISCARD and DROP.
- Never spawn entities or modify unloaded worlds during catch-up.
- Persist live and offline DROP overflow per material on the minion and drain it only when the minion's own chunk is loaded, with a per-call spawn budget and central scheduler queue.
- Keep production statistics tied to generated output; pending delivery remains separately visible in persistent state.
- Crash semantics are explicitly at-least-once after the pending amount has reached a durable player-file save: a crash after spawning but before the cleared queue is saved can duplicate a batch. A crash before the new pending amount is saved can still lose recent in-memory progress, as with other player data; exactly-once world delivery is not claimed.
- Implemented: pending DROP items are serialized in player YAML (format 2), accumulated with saturating arithmetic, delivered in bounded batches (hard cap 256 items per minion per pass), and drained after catch-up, on chunk load, after placement and through the central scheduler. Each stack is now removed from the in-memory pending amount only after Bukkit successfully creates its item entity; if a spawn hook fails midway, already-created stacks are acknowledged and the unspawned remainder stays queued. Runtime spawn failures are contained inside the delivery service so they cannot abort the scheduler tick or skip production accounting; a warning is emitted once per plugin session and the remaining queue is retried. The dirty save is marked in a finally block so partial delivery is not silently left untracked. All per-minion production, action, work-time, idle-time and fuel-time counters use saturating arithmetic; malformed negative persisted counters are clamped to zero. Player saves serialize Bukkit-owned state on the main thread, then perform filesystem checks and writes on the dedicated IO thread; temp files and backups are forced before replacement, with atomic moves where supported. Files written by a newer data format now fail closed: the plugin stops the load queue immediately, refuses startup rather than loading a partial snapshot, and suppresses shutdown flushes so even previously recovered players cannot be rewritten during the failed startup.
- Statistics semantics: generated output is counted even when DROP is pending or DISCARD is applied; STOP counts only the amount accepted into storage. The offline counter is a subset of generated output produced during catch-up.
- Runtime-validated on Paper 1.21.8: a full four-slot vault overflowed during offline catch-up, the pending amount survived restart, the item was delivered when the minion chunk loaded, and the queue cleared without reducing stored stacks. Remaining: partial spawn failure, repeated chunk-load cycles and abrupt power-loss recovery. The save-to-world crash window remains at-least-once and can duplicate a successfully spawned stack if the server crashes before the updated player file is durable. A durable exactly-once journal would require a separate world-item idempotency protocol and is not part of this implementation.
- Acceptance: no world mutation during offline catch-up; valid pending amounts survive normal saves/restarts and are drained in bounded batches when the minion chunk is loaded. Crash-window duplication/loss is documented rather than hidden.

### A5. Player-facing clarity — DONE (baseline coverage)
- Existing minion menu shows a localized status and matching explanation for every `MinionStatus` value.
- Storage-full, blocked-area, missing-requirement, entity-limit, owner-offline, unloaded-area and scheduler-throttling states have Spanish and English descriptions.
- Both language bundles contain the same status keys.
- Future status additions must add both translations and an actionable explanation.

### A6. Update availability notifications — IMPLEMENTED / NETWORK FAILURE-MODE VALIDATION PENDING
- Added an optional asynchronous check of the latest stable GitHub Release, scheduled after startup and repeated every six hours.
- Uses short connect/read timeouts; network failures and rate limits are silent and never block the server thread.
- Notifies online administrators with `sourceminions.admin`; `/minions version` repeats the notice when an update is available.
- Controlled by `updates.enabled` in config.yml (enabled by default).
- Uses GitHub's latest-release endpoint, which excludes drafts and prereleases. It never downloads, replaces or restarts the server JAR.
- Hardening: lifecycle-safe/idempotent start-stop, no overlapping HTTP requests, bounded 64 KiB response reads, redirects/cache disabled, short connect/read timeouts, and safe shutdown handling when an async request finishes while the plugin is disabling. Semantic-version comparison now handles prereleases/build metadata and arbitrarily large numeric components without integer overflow; malformed current versions fail closed. GitHub latest-release tags remain restricted to stable `v?MAJOR.MINOR.PATCH` values.
- CI verification: JDK 21 compilation and artifact upload are required for this code change. Remaining: runtime verification with network disabled, rate-limited and with a newer stable release available.
- Acceptance: no network request blocks the server thread; feature can be disabled; prereleases are ignored.

## Track B — market-average parity (1.2.x)

### B1. Progression that rewards play — IMPLEMENTED / OPTIONAL EXPANSIONS DEFERRED
- Existing baseline: per-minion XP/levels, discovered type/tier collection and discovery-based slot progression.
- B1.1 implemented and CI-verified (run #108, JDK 21 build + artifact): cumulative lifetime production milestones grant additional minion slots; thresholds are configurable, strictly validated, visible in the collection GUI and can be disabled. No new player-data fields or migration are needed because rewards derive from the persisted production total.
- Progression hardening: XP gains reject non-finite values and saturate safely at the long limit; lifetime and per-material production counters also saturate instead of wrapping negative.
- B1.2 implemented in code: configurable per-material collection tiers derived from the existing persisted `produced` map; default thresholds are 64, 256, 1,024, 4,096 and 16,384 items per material.
- Aggregate material-tier milestones grant additional minion slots; defaults `[5, 15, 30]` grant three bounded unlocks. Both tier thresholds and reward milestones are configurable and strictly validated. The collection GUI shows the earned slot count and separate next milestones for lifetime production and aggregate material tiers. Rewards derive from existing persisted production counts; no player-data migration is required.
- Collection progression can be disabled globally. The additional reward path is bounded by the configured milestone list and the existing global `slots.max` cap.
- Remaining: optional owner skill XP and broader reward definitions. Collection progression and its separate milestone indicators compile successfully in JDK 21 CI (run #136); runtime validation is not performed.
- Acceptance: progression is configurable, data-driven and can be disabled by server owners.

### B2. Better upgrade system — IMPLEMENTED / GUI PRESET SELECTOR DEFERRED
- Existing modular YAML upgrades support effects, category restrictions, minimum tier, duplicate prevention and exclusive groups; up to three sockets are configurable.
- Added optional exact minion-type allow-lists (for example, `types: [diamond, iron]`) alongside category restrictions. Type IDs are strictly validated against the staged enabled minion catalog during reload, including list shape and duplicate IDs; installation enforces both restrictions, and item lore displays the allow-list.
- Existing exclusive groups prevent conflicting upgrades from stacking; upgrades without a group may coexist, subject to socket count and global bonus clamps.
- Acquisition costs are already configurable through optional shaped recipes in `recipes.yml`; when a recipe is omitted, the upgrade is admin-only via `/minions give`. No Vault dependency is required.
- Named presets now live in `upgrades.yml` under `presets`, with strict validation for IDs, 1-3 entries, known upgrades, duplicates and exclusive-group conflicts. Players can apply them with `/minions preset <minion-id> <preset-id>`; tab completion lists minions and presets.
- Application is additive and transactional: matching installed upgrades are kept, missing signed upgrade items must be present in inventory, type/category/tier/group/socket rules are checked first, and neither inventory nor minion state changes if any requirement fails. Existing upgrades are never silently removed or refunded.
- Default examples: `balanced_efficiency` and `automated_storage`. ES/EN command help and feedback are included.
- Remaining: optional GUI-based preset selection and runtime validation on Paper. The command path is complete in code and JDK 21 CI run #227 passed.
- Acceptance: admins can add an upgrade and named preset in YAML without editing Java; invalid presets fail reload before replacing the live registry.

### B3. Economy and processing — IMPLEMENTED / PAPER RUNTIME-VALIDATED WITH VAULT + ESSENTIALSX
- Optional Vault bridge implemented through Bukkit's ServicesManager and reflection; no Vault API dependency is compiled or shaded. Vault is declared as a soft dependency only.
- Added `economy.yml` with strict validation, disabled-by-default manual selling, material prices, tax percentage and a per-sale payout ceiling.
- Owners can sell configured plain production materials from a minion using `/minions sell <minion-id>` or the minion GUI. The full payout is deposited to the minion owner in one Vault transaction; inventory slots are cleared only after the provider confirms success. Failed/unavailable transactions leave resources untouched. Custom-metadata items are never sold.
- Each sale is recorded in the minion's bounded history with item count, gross, tax and net; Spanish/English messages and reload support are included. A crash after Vault accepts the deposit but before the player file durably saves the cleared storage can still duplicate the sale; exactly-once payment/storage semantics are not claimed.
- Existing smelting and compacting rules remain configurable in `upgrades.yml`.
- Automatic selling is now configurable under economy.yml (disabled by default), with a per-minion interval and minimum occupied-slot threshold. It runs after live production actions, shares the same one-deposit/clear-on-success transaction path, and credits owners even while offline. Offline catch-up does not invoke external economy transactions; accumulated items remain available for manual sale.
- Implemented: multiplicador global, multiplicadores por perfil de automatización y por tipo de minion; se combinan multiplicativamente antes del impuesto y se aplican a ventas manuales y automáticas. Los valores se validan estrictamente (0.01–100) y los perfiles deben existir. Los tipos no configurados usan 1.0. Verificado por CI #334.
- Added a bounded asynchronous append-only CSV audit ledger at plugins/SourceMinions/data/economy-transactions.csv. It records successful sales (timestamp, minion, owner UUID, item count, gross, tax, multiplier and net), drains on shutdown and never performs file I/O on the server thread. The ledger is best-effort, independent of Vault payout, and not atomic with Vault/player-file persistence.
- Tax destination routing is intentionally deferred: Vault exposes separate account/bank deposits, not an atomic multi-recipient transaction. Splitting owner and tax deposits can pay one recipient while the other fails, leaving the minion vault in an ambiguous state. Current tax is deducted from owner payout (sink/burn); routing requires a provider-independent escrow/idempotency design.
- Runtime-validated with Vault 1.7.3 + EssentialsX 2.21.2 on Paper 1.21.8: provider unavailable, payout cap, successful 256-item sale, tax/multiplier, balance deposit and durable CSV ledger. Remaining: other Vault providers, explicit provider rejection/failure injection, and the documented payout-vs-player-save crash window.
- Acceptance: disabled/missing integrations never prevent startup; prices and payouts are validated; failed transactions cannot consume resources.

### B4. Server protection integrations — IMPLEMENTED / RUNTIME VALIDATION PENDING
- Added optional WorldGuard 7.0.13 integration using a provided API dependency and softdepend; no WorldGuard classes are bundled. Toggle: protection.worldguard.enabled.
- Added optional GriefPrevention integration through reflection only; no compile-time dependency. It checks ClaimPermission.Build for work areas and Container trust for linked containers, using UUID checks for offline owners and Player checks for online owners. Toggle: protection.griefprevention.enabled.
- Added optional BentoBox integration through reflection only. It checks BREAK_BLOCKS and PLACE_BLOCKS ranks for work areas, CONTAINER for linked containers, and honors world protection flags outside islands. Online and offline User wrappers are used. Toggle: protection.bentobox.enabled.
- Added optional SuperiorSkyblock2 integration through reflection only. It checks BREAK and BUILD privileges for work areas, BUILD for placement and CHEST_ACCESS for linked containers, using the API's UUID-aware SuperiorPlayer wrapper. Toggle: protection.superiorskyblock.enabled.
- Added optional Lands integration through reflection only. It checks BLOCK_BREAK/BLOCK_PLACE for work areas, BLOCK_PLACE for placement and INTERACT_CONTAINER for linked containers, using UUID-based LandPlayer resolution and Lands wilderness flags. Toggle: protection.lands.enabled. CI-verified in run #338; runtime validation remains pending.
- Work-area decisions are cached per minion for the configured rescan interval. Queries never touch unloaded area chunks. If an optional API fails, automation fails closed and logs one warning.
- Remaining: Towny adapter (only if offline-owner checks can be made reliable), separate use/pickup/automation policy flags, and runtime checks with each plugin absent/present plus owner/member/non-member cases.
- Acceptance: minions cannot bypass supported region/island protection; missing integrations do not prevent startup.

### B5. Better server-owner controls — IMPLEMENTED / RUNTIME VALIDATION PENDING
- Existing per-player slot limits (discovery rewards, admin slot overrides and permission nodes), global per-chunk cap, world allow/deny lists and type enable/disable controls remain active.
- Added optional per-player per-world caps in config.yml under minions.max-per-world and per-owner per-chunk caps under minions.max-per-owner-per-chunk (0 disables); both are bypassed by sourceminions.bypass.limit. The global per-chunk cap still applies.
- Existing admin diagnostics include /minions admin info, near, tp, open, wake and stands; no player YAML editing is required for common inspection/recovery.
- Added a paginated administrator GUI listing all minions. Left-click opens a read-only inspection menu; right-click teleports to a placed minion. Admins receive VIEW access only, not collection, insertion or upgrade rights.
- Added /minions admin repair [id] (or no ID for all records): normalizes invalid fuel metadata, tier/radius bounds, orphaned fuel duration and invalid pending-drop entries. Storage is only expanded, never deleted or shrunk. Changed records are logged and marked dirty; reload also persists sanitization changes.
- Added optional per-owner island cap via BentoBox or SuperiorSkyblock2 (minions.max-per-island, 0 disables). Island identity is resolved from stored coordinates without loading chunks; API failures fail closed for placement. CI-verified in run #346.
- Added `/minions admin world list|allow|deny <world>` to manage the existing allowlist/denylist without manual YAML edits. `/minions admin type list|enable|disable <type>` toggles the existing `enabled` field; disabling is refused while any stored minion uses that type. Changes are persisted through atomic file replacement and applied through the staged reload; a rejected reload restores the previous file. The list includes disabled types so they can be re-enabled, and disabling the last enabled type is blocked. ES/EN messages and JDK 21 CI run #387 are verified; subsequent code checkpoint #400 also compiles. Runtime command/persistence validation remains pending.
- Acceptance: invalid world cap configuration fails before startup/reload commit; operators can locate and diagnose minions through commands.

## Track C — differentiation (1.3.x+)

### C1. Automation networks
- Minion-to-minion pipelines, shared storage and routing rules.
- Filter, priority, overflow and failover rules.
- Bounded work per tick and cycle-safe routing.
- Acceptance: networks cannot create item duplication loops or unbounded scheduler work.

### C2. Advanced production
- Environmental requirements, biome/height modifiers and custom resource tables.
- Tool durability/enchantments where meaningful and configurable.
- Custom blocks/items integration adapters.
- Acceptance: integrations are optional and have safe fallbacks.

### C3. Presentation and customization
- Configurable skins, names, holograms, particles and animations.
- Cosmetic-only options separated from production logic.
- Acceptance: cosmetics automatically degrade or disable under server load.

### C4. Developer ecosystem
- Stable public API, events, service registration and examples.
- PlaceholderAPI adapter and documented placeholders.
- Optional integrations isolated behind adapters.
- Acceptance: external plugins can inspect and extend minions without depending on internal classes.

## Track D — reliability and scale (required before stable production claims)

- Resolve all known correctness issues, including offline overflow.
- Validate save/load, backup recovery, corrupt files and shutdown persistence. Startup now fails closed if the player-data directory cannot be enumerated or a player/backup file cannot be read, rather than treating I/O failure as a missing/corrupt file; runtime recovery/restart validation remains pending. Failed scheduler catch-ups (both wake-up and lag-triggered) retry with bounded exponential backoff, and consecutive error counters reset after successful work. When both a player file and its backup are corrupt, both are quarantined so the same unusable backup is not retried on every restart. When a valid `.bak` is used for recovery, the subsequent rewrite preserves that known-good backup instead of copying the corrupt main file over it.
- Measure scheduler cost with increasing minion counts and report reproducible results.
- Verify chunk-unload/load and server restart behaviour.
- Verify supported Paper and Spigot versions; do not claim Folia support until scheduler and entity/world access are implemented with Folia-safe schedulers.
- Review inventory movement, item signing, crafting, pickup and duplication boundaries.
- Add targeted automated tests where feasible and a repeatable manual test matrix.

## Priority order and current closure

1. Code implementation A1–A6 and B1–B5: implemented; static review closed and core Paper runtime paths now partially validated.
2. Track D: remaining protection-plugin matrix, pickup/linked-container logistics, chunk unload/reload, abrupt/partial-spawn recovery and reproducible scale benchmarks.
3. Track C and explicitly optional extensions (owner skill XP, preset GUI, Towny, tax routing): deferred to later versions/designs; not blockers for closing this code track.

## Definition of done

An item is complete only when its code, configuration defaults, language messages, documentation, compatibility notes and relevant validation evidence agree. A feature is not complete merely because it compiles or because its GUI exists.


## Latest static-integrity checkpoint (2026-12-27)
- CI #400 passed for code HEAD `401ae19738eaa4a6dde434d4676429fd8bd872fc` (JDK 21 build and artifact upload). Documentation-only commits after that code checkpoint do not alter compiled sources.
- World event handling now releases work-block ownership only after a BlockBreakEvent remains uncancelled at MONITOR; protection for player breaks and piston movement is enforced at HIGHEST. Explosion protection mutates the affected list at HIGHEST, while MONITOR only observes and releases blocks when protection is disabled.
- ActionRunner refuses area evaluation until all relevant chunks are already loaded, preventing the placement/recovery path from reading blocks in unloaded chunks.
- BlockCycleBehavior marks player data dirty when it removes stale placedMask bits after detecting that a work block was externally replaced or removed.
- Static review covered protection adapters, lifecycle/indexing, stand lifecycle, recipe reload, menu event routing, player interaction, production delivery, operation transactions and DataStore shutdown. No further proven code defect was found in this pass; deferred transactional limitations and optional features remain listed above.
- No server tests, simulations or benchmarks have been run, as required. Track D runtime validation remains outstanding and the project is not yet a production-validated release.


## Code-track closure review (2026-12-28)
- Final static pass revisited scheduler catch-up/retry paths, offline production, pending DROP delivery and chunk-load recovery, logistics transfers, DataStore load/save/shutdown, plugin lifecycle/reload, placement/pickup/deletion, and world-event tracking.
- The review found no additional demonstrated defect warranting a speculative code change. Known crash windows are explicitly documented: DROP delivery is at-least-once across spawn/save; Vault payout and player-file persistence are not an atomic transaction.
- The following are intentionally deferred to later versions or a separate design: owner skill XP and expanded rewards, GUI preset selector, Towny support until offline-owner authorization can be reliable, tax routing until multi-recipient payout can be made idempotent, and Track C systems.
- Implementation code is therefore at a static-review closure checkpoint, not a production-ready sign-off. Paper runtime validation, restart/recovery checks, integration matrix, and reproducible performance benchmarks remain mandatory before a stable production claim.
- User-requested sequencing respected: no live server tests, gameplay simulations, or benchmarks were run during code work.


## Final code-track status (2026-12-28)

- A1–A6 and B1–B5 implementation work is at a code/static-review closure checkpoint. This does not mean every feature has passed runtime acceptance.
- CI #400 passed the latest compiled code checkpoint (`401ae19738eaa4a6dde434d4676429fd8bd872fc`), including JDK 21 build and JAR artifact upload. CI #406 also passed the latest documentation checkpoint (`4d4d276e399f0c5e4af7fe7297bea43b8d9ff9d6`) and uploaded the artifact.
- Optional additions deferred: owner skill XP and broader reward definitions, GUI preset selection, Towny until offline-owner authorization is reliable, tax destination routing until payouts can be idempotent, and all Track C systems.
- Required remaining work is exclusively the final runtime/release validation track: Paper startup and compatibility; placement/pickup/fuel/upgrades/logistics; offline catch-up and DROP; save/load/restart/backup/corruption recovery; Vault present/absent and payment-failure cases; protection adapters present/absent with owner/member/non-member; admin commands/reload persistence; chunk load/unload; inventory/item-signing boundaries; and repeatable performance measurements at increasing minion counts.
- These tests require an actual Paper test server and the relevant optional plugins/providers. No server tests, simulations or benchmarks have been run. Until evidence is recorded, do not call this a production-validated release.


## Runtime validation update — 2026-12-29

- Build JDK 21 and Paper 1.21.8 runtime passed on checkpoint 1d467d721a4ecb416fe221af3f02df84a4f27c0b (runs #52495725476 and #52495725449). Earlier Paper 1.21.4 runtime passed in run #52260383551.
- Paper runtime exercised signed minion placement, live production, player-data persistence, clean restart, offline catch-up, upgrade presets, valid/invalid config reload and rollback.
- A four-slot full cobblestone vault generated actual offline DROP overflow. The pending drop survived restart, delivered when the minion chunk loaded and cleared without altering the four stored stacks.
- Vault 1.7.3 + EssentialsX 2.21.2 exercised unavailable-provider handling, payout cap, a successful sale of 256 items, 2.0 multiplier, 10% tax, owner deposit 460.80 and durable CSV ledger (gross 512.00, tax 51.20, net 460.80).
- Still not runtime-certified: WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 and Lands owner/member/non-member cases; Spigot runtime; pickup/collection and linked containers; chunk unload/reload; partial spawn failure; abrupt shutdown/power-loss recovery; increasing-load performance and memory benchmarks.
- The older "no server tests" and "no live validation" notes below are historical checkpoints and are superseded by this section.
