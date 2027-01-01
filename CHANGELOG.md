# Changelog

All notable changes to SourceMinions are documented here. This project follows Semantic Versioning.

## Unreleased

### Fixed
- Apply the compact armor-stand size setting consistently to newly spawned, refreshed, and re-adopted minion visuals; default `minions.stand-small: true` reduces the rendered minion model.
- Use Lands' UUID role-flag API when the minion owner is offline and the installed Lands API provides the overload; keep the material-aware LandPlayer path for online owners and fail closed on old APIs without UUID support.
- Corrected SuperiorSkyblock2 protection checks to use the public configured block-category privileges and flags for BREAK, PLACE and INTERACT instead of assuming non-existent built-in privilege names.
- Pass the minion's configured work material to Lands and SuperiorSkyblock2 so material-specific protection rules are evaluated against the actual output.
- Minion pickup now refuses to detach while any work-area chunk is unloaded; work blocks and their persisted mask are kept intact.
- Administrative deletion verifies every spawned vault stack and rolls back already spawned entities if a later spawn is cancelled or modified. Stored minions with contents cannot be permanently removed through the world-drop path.
- Refresh the cached Vault economy provider after a plugin reload, allowing a replaced/re-registered provider to be detected.
- Bound persisted depot and minion-vault sizes and minion upgrade-socket arrays during player-data loading; malformed oversized values and out-of-range slot keys can no longer trigger unbounded allocations. Valid minion capacity up to the configured maximum remains supported.
- Admin deletion now waits for pending DROP overflow to be delivered and requires the complete work area to be loaded before removing a placed minion, preventing lost overflow and orphaned work blocks.

### Validation — current authoritative checkpoint (2027-01-01)

- Consolidation: PR [#1](https://github.com/Mine-Source/Source-Minions/pull/1) merged to `main` by squash. Obsolete work branches removed; only `main` remains, with no open PRs. Existing tags/releases `v1.1.0` and `build-4` were preserved; no new release was published.
- Source commit: `8e0065888b148679d20900dda92c44e7e56be22c`.
- Build JDK 21: **PASS**, run [53101061589](https://github.com/Mine-Source/Source-Minions/actions/runs/53101061589).
- Paper 1.21.8 runtime: **PASS**, run [53101061579](https://github.com/Mine-Source/Source-Minions/actions/runs/53101061579). Real plugins loaded: WorldEdit 7.3.16, WorldGuard 7.0.14, GriefPrevention 16.18.4, BentoBox 3.7.4 + BSkyBlock 1.19.1 and SuperiorSkyblock2 2026.4. The QA marker `PAPER_QA_REAL_PROTECTION_PASS` records that the real SuperiorSkyblock2 adapter allowed the configured wilderness checks and the real plugin started/enabled. This does **not** certify island owner/member/visitor permissions for SuperiorSkyblock2.
- Paper Lands regression: `PAPER_QA_LANDS_OFFLINE_OWNER_PASS allow-deny=true uuid-fallback=true`. This tests the UUID fallback with the local contract fixture only; the real Lands distribution remains untested.
- Spigot 1.21.8 runtime smoke test: **PASS**, run [53101061597](https://github.com/Mine-Source/Source-Minions/actions/runs/53101061597). Official BuildTools produced the server; the smoke test verified server/plugin startup, `/minions version`, signed minion delivery and placement, and the compact ArmorStand model. This is a focused compatibility smoke test, not a full Spigot feature matrix.
- Earlier Paper scenarios also cover physical chunk unload/reload, Vault 1.7.3 + EssentialsX 2.21.2, fail-closed journal recovery, logistics, pickup guard, inventory protection, DROP rollback and the 128/256/512 isolated scale checkpoint. CI runner measurements are not production TPS or memory guarantees.
- Known limits: Vault and PlayerData do not share an atomic/idempotent transaction; ambiguous operations require manual reconciliation using [the recovery procedure](docs/ECONOMY-RECONCILIATION.md), and exactly-once is not promised. Offline DROP delivery remains at-least-once across the spawn/save crash window.
- **Production release gate remains open** until Lands is tested with an authorized distribution compatible with the intended Java/Minecraft version and the documented Vault limitation is explicitly accepted. SuperiorSkyblock2 still needs an actual island owner/member/visitor matrix. No new stable release was published.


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
