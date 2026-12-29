# Changelog

All notable changes to SourceMinions are documented here. This project follows Semantic Versioning: MAJOR for incompatible changes, MINOR for backwards-compatible features, and PATCH for backwards-compatible fixes.

## Unreleased

### Added
- Optional SuperiorSkyblock2 island Break/Build/Chest Access privilege checks for placement, automation and linked containers.
- Optional BentoBox island rank and wilderness flag checks for minion placement, work areas and linked containers.
- Optional GriefPrevention claim Build/Container trust checks using UUID-aware permission checks for offline owners.
- Safe single/bulk admin repair for malformed minion metadata without shrinking or deleting storage.
- Optional per-owner per-chunk placement cap alongside per-player world caps.
- Paginated admin minion overview with read-only inspection and teleport shortcuts.
- Admin commands to list/allow/deny worlds and list/enable/disable minion types; disabled types remain visible for re-enabling.
- Optional WorldGuard region checks for minion placement, automation work areas and linked-container access.
- Optional Vault manual sales and configurable per-player per-world placement limits.
- Optional Vault manual and automatic minion sales: configurable prices, tax, fill threshold and payout cap; owner payout and inventory-safe failure handling; disabled by default.
- Configurable named upgrade presets with strict reload validation and an additive, transactional `/minions preset` command (Spanish/English help and feedback).
- Versioned implementation roadmap and release process documentation.
- Persistent, bounded pending-drop delivery for live and offline DROP-policy overflow.
- /minions version (alias: /minions about) showing plugin, server and Java versions.

### Changed
- DROP spawn-hook exceptions no longer abort the scheduler tick; successfully spawned stacks remain acknowledged and the unspawned remainder is retried.
- Admin YAML edits now use atomic replacement and restore the previous file if staged reload fails; disabling the final enabled minion type is blocked.
- Player-data startup fails closed on unreadable files/backups instead of treating I/O errors as missing data and quarantining valid files; when both primary and backup are genuinely corrupt, both are quarantined to avoid retry loops. A valid backup used for recovery is preserved during the following main-file rewrite.
- Scheduler catch-up failures (wake-up and lag-triggered) retry with bounded exponential backoff; successful work clears the consecutive-error streak.
- Failed scheduler catch-ups retry with bounded exponential backoff; successful work resets consecutive error counts.
- Update checker now has bounded HTTP response handling, lifecycle-safe scheduling, overlap protection and SemVer-aware comparisons.
- GitHub Actions now creates releases only from explicit version tags (v*).
- Player data format 2 persists overflow drops; format 1 remains readable.
- Configuration reload validates YAML syntax, Settings ranges and minion/fuel/upgrade/processing catalogs; recipe changes are validated and rolled back together with the staged plugin snapshot.
- `/minions admin info <id>` reports pending DROP overflow; `/minions admin perf` reports its scheduler queue.
- Ordinary pushes and pull requests build and upload an artifact without creating releases.
- Release tags are checked for semantic-version format and exact `pom.xml` version match; superseded CI runs on the same ref are cancelled.

### Validation still pending before a stable release
- Exercise Vault with a real economy provider, including successful, rejected and unavailable deposits.
- Exercise WorldGuard, GriefPrevention, BentoBox, SuperiorSkyblock2 and Lands with owner/member/non-member cases.
- Validate live/offline DROP overflow, partial spawn failures and abrupt-shutdown recovery.
- Validate inventory movement, pickup/collection, linked-container logistics and chunk load/unload boundaries.
- Record repeatable scheduler and memory measurements at increasing minion counts.

### Deferred to later versions
- PlaceholderAPI integration and further progression/reward expansion.
- GUI preset selector, Towny adapter pending reliable offline-owner authorization, tax destination routing pending idempotent multi-recipient payout, and Track C systems.

## 1.0.0 — Initial project baseline

- Initial SourceMinions implementation.
- Six minion categories, configurable minion types and tier tables.
- Offline production simulation, storage, fuel, upgrades, logistics and GUI.
- Spanish and English messages.
- Adaptive scheduler and player-data persistence.

> The 1.0.0 baseline is source-reviewed but has not yet been compiled or runtime-validated.


## Unreleased — reliability hardening
- Reject malformed fuel/upgrade/specialization effect sections, unknown effect keys, invalid boolean flags, non-finite or out-of-range bonus values, invalid catalog IDs, duplicate/conflicting category declarations and unreasonable fuel durations before applying a reload.
- Validate storage sections, extra-storage IDs/materials/slot counts and storage/logistics scalar types before applying a reload.
- Aggregate repeated material costs before charging a specialization, preventing duplicate cost lines from bypassing inventory checks; strictly validate specialization cost entries, minimum tiers and cooldown bounds during config reload.
- Stop player-file parsing immediately when a future data format is found, and suppress all shutdown writes during that failed startup so recovered files are not rewritten.
- Move player-file existence checks off the server thread; force temporary save files and backup copies before replacing their targets, and clean stale temporary files after writes.
- Refuse startup when a player file uses a newer unsupported data format, preventing a downgrade from silently stripping fields and overwriting the original file.
- Prevent per-minion production statistics from wrapping on long counter overflow; calculate efficiency without overflowing the time sum.
- Clamp negative persisted production/statistics counters to zero during player-data loading.
- Acknowledge each DROP stack only after Bukkit successfully creates its item entity; partial spawn failures preserve the unspawned remainder in the in-memory queue and mark successfully spawned items dirty for persistence.
- Clarify DROP delivery crash semantics and production-statistics accounting in the implementation roadmap.


## Runtime validation evidence (development checkpoint 97bdf16)

- JDK 21 Maven build passed in GitHub Actions run #52260383525.
- An isolated server using the official checksum-verified Paper 1.21.4 build passed in GitHub Actions run #52260383551.
- The automated player-driven scenario verified plugin startup, signed minion placement, live cobblestone production, durable player/minion save, restart recovery, offline catch-up, signed upgrade preset persistence, safe rejection of sales while economy is disabled, and valid/invalid configuration reload with rollback.
- These checks are a focused runtime smoke/integration suite, not a complete compatibility or scale certification. The remaining matrix above is still required before publishing a stable release.
