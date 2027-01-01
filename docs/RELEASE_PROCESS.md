# SourceMinions — versioning and release process

## Goals

Every update must be traceable, reproducible and safe for existing servers. No release is published merely because code was pushed. A release is an intentional, reviewed version with a changelog and compatibility statement.

## Version format

Use MAJOR.MINOR.PATCH.

- MAJOR: incompatible changes to config/data/API or migrations that change behaviour.
- MINOR: new features that preserve existing configs and player data.
- PATCH: bug fixes, performance improvements and documentation corrections.

The Maven version in pom.xml, generated plugin metadata and Git tag must match. Tags use vMAJOR.MINOR.PATCH, for example v1.1.0.

## Development lifecycle

1. Record each request in docs/IMPLEMENTATION_PLAN.md with priority, scope and acceptance criteria.
2. Inspect the current branch and latest commit before implementation. Continue existing work when one exists; do not duplicate completed work.
3. Implement one coherent change-set. Keep unrelated changes separate.
4. Update CHANGELOG.md, configuration comments, README and architecture docs when behaviour changes.
5. Build through GitHub Actions. Resolve build failures before calling the change complete.
6. For changes affecting persistence, production, inventory, economy or world blocks, require targeted Paper runtime validation before release; the release matrix must record exactly which external integrations and server versions were exercised.
7. Review the diff and compatibility impact. Do not merge or publish without an explicit release decision.
8. Bump Maven to the intended version and push the completed checkpoint to release/vX.Y.Z. The Paper workflow validates that branch, runs the full runtime suite, and only after success creates the matching vX.Y.Z tag and publishes the GitHub Release with the built JAR in that same workflow. Do not rely on a tag push to trigger another workflow when the tag was created with GITHUB_TOKEN.

## Release channels

- Development: branch/PR/tag builds in `build.yml` compile and upload artifacts only; a tag by itself must never publish a stable release. Superseded runs on the same ref are cancelled to avoid wasting build capacity.
- Stable: `release/vX.Y.Z` branch -> successful Paper validation in `paper-runtime.yml` -> matching semantic-version tag -> GitHub Release with JAR and generated notes. This is the only workflow authorized to publish a stable release. An existing immutable tag may be reused only when it points to the exact commit just validated; a newer branch commit must never publish a different JAR under an older tag.
- No automatic download or replacement of a server JAR. Administrators stay in control of installation and backups.

## Data and configuration compatibility

- Never silently delete or overwrite player data.
- Any player-data schema change must increment its format version and include a deterministic migration.
- Config changes must preserve existing user values. Add missing defaults without resetting existing files.
- Document new, renamed and deprecated keys, including a migration path for removals.
- Keep a backup before any destructive migration.
- A release must state the supported Minecraft, Paper/Spigot and Java versions.

## Release checklist

- [ ] Version is consistent in Maven, plugin metadata, changelog and tag.
- [ ] Changelog describes user-visible changes and breaking changes.
- [ ] README and configuration documentation match the implementation.
- [ ] CI build succeeds and the JAR artifact exists.
- [ ] Relevant Paper runtime checks have been completed and recorded, including external-provider tests where enabled.
- [ ] Spigot runtime smoke test passes for every Spigot version claimed as supported; do not interpret a smoke test as a complete feature matrix.
- [ ] Unavailable integrations, unsupported server variants and unmeasured scale limits are listed explicitly in release notes.
- [ ] Player-data and config migration paths are reviewed.
- [ ] No secrets, debug files, server data or temporary artifacts are included.
- [ ] Release notes list compatibility and known limitations.
- [ ] Release is published only from the approved version tag.
