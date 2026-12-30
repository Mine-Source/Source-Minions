# Changelog

All notable changes to SourceMinions are documented here. This project follows Semantic Versioning.

## Unreleased

### Fixed
- Corrected SuperiorSkyblock2 protection checks to use the public configured block-category privileges and flags for BREAK, PLACE and INTERACT instead of assuming non-existent built-in privilege names.
- Pass the minion's configured work material to Lands and SuperiorSkyblock2 so material-specific protection rules are evaluated against the actual output.
- Minion pickup now refuses to detach while any work-area chunk is unloaded; work blocks and their persisted mask are kept intact.
- Administrative deletion verifies every spawned vault stack and rolls back already spawned entities if a later spawn is cancelled or modified. Stored minions with contents cannot be permanently removed through the world-drop path.
- Refresh the cached Vault economy provider after a plugin reload, allowing a replaced/re-registered provider to be detected.
- Bound persisted depot and minion-vault sizes and minion upgrade-socket arrays during player-data loading; malformed oversized values and out-of-range slot keys can no longer trigger unbounded allocations. Valid minion capacity up to the configured maximum remains supported.
- Admin deletion now waits for pending DROP overflow to be delivered and requires the complete work area to be loaded before removing a placed minion, preventing lost overflow and orphaned work blocks.

### Validation
- Paper 1.21.8 run #52738369378 passed the deterministic unloaded-area pickup guard, five protection adapter contract fixtures, linked-container logistics, partial DROP cancellation/recovery, and emitted PAPER_RUNTIME_RESULT=PASS. Build JDK 21 #52738369392 also passed.
- Scale run #52566628287 passed 128/256/512 placed-and-producing minions (observed heap 489/503/531 MiB; cumulative placement 7,913/8,001/8,081 ms). The run emitted server-thread dumps during single-tick cleanup. QA cleanup was changed to batches of 32 per tick with one final player-data save; commits f8bbc36 and dec65a4 still require fresh CI/runtime validation.
- These runs use protection API fixtures, not all five real plugin distributions. They do not certify physical chunk unloading, owner/member/non-member integration matrices, or exactly-once Vault transactions. Production certification remains open.

- Added Paper restart regression scenarios for an oversized persisted depot, an upgrade-socket list above the three-slot limit, and a minion-vault item at slot 50000 outside its declared four-slot size; recovery clamps or skips only the invalid data and preserves valid contents.
- Latest Block 3 Paper 1.21.8 run (#52538037241) passed protection-adapter contract fixtures, linked-container logistics, chunk load/unload event handling, the covered SIGKILL recovery scenario, partial DROP-spawn recovery, and a 64-minion functional benchmark (64 producing; 3,143 ms placement; cleanup verified). Build JDK 21 run #52538037401 also passed.

## 1.1.0 — 2026-12-29

### Added
- Optional protection adapters for WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 and Lands, including offline-owner checks and fail-closed behaviour when an adapter errors.
- Optional Vault manual/automatic sales with per-material prices, multipliers, tax, fill threshold and payout cap; disabled by default and with no hard Vault dependency.
- Persistent, bounded pending-drop delivery for live and offline DROP-policy overflow.
- Named, validated upgrade presets and transactional /minions preset application.
- Per-player, per-world, per-chunk and per-island placement limits, plus admin world/type controls and paginated admin inspection.
- /minions version and /minions about, with plugin/server/Java versions.
- Versioned data format 2 with format 1 read compatibility, strict config validation and transactional reload/rollback.
- Admin repair, durable player-file backups, atomic writes and improved scheduler retry/backoff.

### Reliability changes
- DROP spawn-hook exceptions no longer abort scheduler ticks; successfully spawned stacks are acknowledged and the remainder is retried.
- Player-data startup fails closed on unreadable or future-format files rather than silently overwriting them.
- Config reload validates YAML syntax, Settings ranges, minion/fuel/upgrade/processing catalogs, storage/logistics values and recipe changes before swapping active state.
- Scheduler catch-up failures retry with bounded exponential backoff; successful work resets consecutive-error counts.
- Update checking uses bounded HTTP responses, lifecycle-safe scheduling, overlap protection and SemVer-aware comparisons.
- GitHub Actions cancels superseded runs and only publishes stable releases from a validated semantic-version tag.

### Runtime validation
- JDK 21 Maven build and isolated official Paper 1.21.8 runtime passed in GitHub Actions run #52495725449 on commit 1d467d721a4ecb416fe221af3f02df84a4f27c0b; the earlier Paper 1.21.4 runtime also passed in run #52260383551.
- The Paper 1.21.8 scenario verifies signed minion placement, live production, durable save/restart, offline catch-up, signed upgrade presets and strict valid/invalid config reload with rollback.
- A full four-slot storage fixture triggers real offline DROP overflow. The overflow is persisted, delivered after the minion chunk loads, and the queue is acknowledged without losing the stored stacks.
- Economy checks use Vault 1.7.3 and EssentialsX 2.21.2: provider-unavailable handling, payout-cap rejection, successful sale of 256 items, 10% tax, 2.0 multiplier, owner balance deposit of 460.80 and durable CSV ledger record (gross 512.00, tax 51.20, net 460.80).
- The controlled runtime fixture also verifies economy-disabled behaviour and clean server shutdown.

### Remaining runtime gates (not yet production-certified)
- The five protection adapters (WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 and Lands) passed isolated API-contract fixtures; the real plugin distributions and owner/member/non-member matrices are not yet certified.
- Chunk load/unload event handling passed, but physical chunk unloading under the target server's ticket conditions is not yet demonstrated. Spigot runtime and minion pickup/collection remain unverified.
- Partial DROP-spawn failure and the covered SIGKILL recovery scenario passed; this does not eliminate the documented at-least-once spawn/save window or certify every power-loss timing.
- The 64-minion run is a functional benchmark only. Repeatable scheduler and memory measurements at 128/256/512 minions remain pending.
- Vault deposit is validated with EssentialsX for provider absence, payout-cap rejection and successful sale; explicit provider-side rejection/failure injection and other Vault providers remain unverified. The non-atomic window between provider payment and durable storage save remains.

### Deferred
- PlaceholderAPI integration, GUI preset selector, Towny adapter, tax destination routing and Track C progression systems.

## 1.0.0 — Initial project baseline
- Initial SourceMinions implementation with six minion categories, configurable types and tier tables.
- Offline production simulation, storage, fuel, upgrades, logistics and GUI.
- Spanish and English messages, adaptive scheduler and player-data persistence.
