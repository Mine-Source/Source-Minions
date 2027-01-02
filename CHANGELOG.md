# Changelog

All notable changes to SourceMinions are documented here. This project follows Semantic Versioning.

## Unreleased

### Fixed
- Use WorldGuard `RegionQuery.testBuild(..., Flags.CHEST_ACCESS)` for linked containers so BUILD membership is honored while explicit CHEST_ACCESS overrides remain effective.
- Apply the compact armor-stand size setting consistently to newly spawned, refreshed, and re-adopted minion visuals; default `minions.stand-small: true` reduces the rendered minion model.
- Use Lands' UUID role-flag API when the minion owner is offline and the installed Lands API provides the overload; keep the material-aware LandPlayer path for online owners and fail closed on old APIs without UUID support.
- Corrected SuperiorSkyblock2 protection checks to use the public configured block-category privileges and flags for BREAK, PLACE and INTERACT instead of assuming non-existent built-in privilege names.
- Pass the minion's configured work material to Lands and SuperiorSkyblock2 so material-specific protection rules are evaluated against the actual output.
- Minion pickup now refuses to detach while any work-area chunk is unloaded; work blocks and their persisted mask are kept intact.
- Administrative deletion verifies every spawned vault stack and rolls back already spawned entities if a later spawn is cancelled or modified. Stored minions with contents cannot be permanently removed through the world-drop path.
- Refresh the cached Vault economy provider after a plugin reload, allowing a replaced/re-registered provider to be detected.
- Bound persisted depot and minion-vault sizes and minion upgrade-socket arrays during player-data loading; malformed oversized values and out-of-range slot keys can no longer trigger unbounded allocations. Valid minion capacity up to the configured maximum remains supported.
- Admin deletion now waits for pending DROP overflow to be delivered and requires the complete work area to be loaded before removing a placed minion, preventing lost overflow and orphaned work blocks.

### Validation — current authoritative checkpoint (2027-01-02)

- `main` remains at `d620bb9c623927c1cb6f5e26096eaac4fe3ed295`. Final WorldGuard container-policy correction is isolated on `qa/worldguard-container-policy` at `3ef8f0636bcfcc2da59841152ebb5dc308198e09`; the validated code checkpoint is `3ef8f0636bcfcc2da59841152ebb5dc308198e09`; later commits on the same branch only synchronize its documentation. It has not been merged. Existing tags/releases `v1.1.0` and `build-4` were preserved; no new release was published.
- Build JDK 21: **PASS**, run [53308830146](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830146).
- Paper 1.21.8 runtime: **PASS**, run [53308830189](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830189). Real plugins loaded: WorldEdit 7.3.16, WorldGuard 7.0.14, GriefPrevention 16.18.4, BentoBox 3.7.4 + BSkyBlock 1.19.1 and SuperiorSkyblock2 2026.4.
- WorldGuard regression: the adapter now calls `RegionQuery.testBuild(..., Flags.CHEST_ACCESS)` for linked containers. Real Paper QA logged `PAPER_QA_WORLDGUARD_CHEST_ACCESS_PASS default-build-fallback=true explicit-deny=true`; owner/member are allowed by BUILD membership, visitors denied, and an explicit CHEST_ACCESS DENY still overrides membership.
- Real protection matrices passed: WorldGuard owner/member/visitor; GriefPrevention claim owner/member/visitor with build/container; BentoBox/BSkyBlock island owner/member/visitor with build/container; SuperiorSkyblock2 2026.4 real island owner/member/visitor using configured BUILD, BREAK and CHEST_ACCESS privileges. The final marker records `container-worldguard=true` and `superiorskyblock-island-roles=owner-member-visitor`.
- Spigot 1.21.8 runtime smoke: **PASS**, run [53308830260](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830260). Official BuildTools produced Spigot; the test verified server/plugin startup, `/minions version`, signed minion delivery and placement, and compact ArmorStand visuals. This is not a full Spigot feature matrix.
- Lands remains a fixture/API-only integration. Its UUID offline-owner fallback has contract tests, but the real premium distribution was not installed. Lands 9.8.1 is the candidate for Paper 1.21.8 because its release notes list Minecraft 1.21–1.21.10 support; an authorized JAR is required for runtime certification.
- The broader Paper suite also covers physical chunk unload/reload, Vault 1.7.3 + EssentialsX 2.21.2, fail-closed journal recovery, logistics, pickup guard, inventory protection, DROP rollback and 128/256/512 isolated scale tests. CI runner measurements are not production TPS or memory guarantees.
- Known limits: Vault and PlayerData do not share an atomic/idempotent transaction; ambiguous operations require manual reconciliation using [the recovery procedure](docs/ECONOMY-RECONCILIATION.md), so exactly-once is not promised. Offline DROP delivery remains at-least-once across the spawn/save crash window; economy is disabled by default.
- **Production release gate remains open** until Lands is tested with an authorized compatible distribution and the documented Vault/DROP operating limits are explicitly accepted. SuperiorSkyblock2's real island matrix is no longer pending. No new stable release was published.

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
