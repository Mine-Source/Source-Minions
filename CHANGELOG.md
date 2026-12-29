# Changelog

All notable changes to SourceMinions are documented here. This project follows Semantic Versioning.

## Unreleased

### Fixed
- Bound persisted depot and minion-vault sizes and minion upgrade-socket arrays during player-data loading; malformed oversized values and out-of-range slot keys can no longer trigger unbounded allocations. Valid minion capacity up to the configured maximum remains supported.
- Admin deletion now waits for pending DROP overflow to be delivered and requires the complete work area to be loaded before removing a placed minion, preventing lost overflow and orphaned work blocks.

### Validation
- Added Paper restart regression scenarios for an oversized persisted depot, an upgrade-socket list above the three-slot limit, and a minion-vault item at slot 50000 outside its declared four-slot size; recovery clamps or skips only the invalid data and preserves valid contents.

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

### Not covered by this release's runtime matrix
- WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 and Lands owner/member/non-member scenarios have been statically reviewed but not individually run with each external plugin installed.
- Spigot runtime, linked-container logistics, minion pickup/collection, chunk unload/reload boundaries, partial item-spawn failure, abrupt power-loss recovery and repeatable large-scale memory/scheduler benchmarks are not certified.
- Vault deposit is validated with EssentialsX; other economy providers are not individually certified. The documented non-atomic window between provider payment and durable storage save remains.

### Deferred
- PlaceholderAPI integration, GUI preset selector, Towny adapter, tax destination routing and Track C progression systems.

## 1.0.0 — Initial project baseline
- Initial SourceMinions implementation with six minion categories, configurable types and tier tables.
- Offline production simulation, storage, fuel, upgrades, logistics and GUI.
- Spanish and English messages, adaptive scheduler and player-data persistence.
