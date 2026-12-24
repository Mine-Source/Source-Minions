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
6. For changes affecting persistence, production, inventory, economy or world blocks, require targeted server validation before release.
7. Review the diff and compatibility impact. Do not merge or publish without an explicit release decision.
8. When approved, update Maven version and create a matching vX.Y.Z tag. The tag workflow builds the JAR and attaches it to a GitHub Release.

## Release channels

- Development: branch/PR builds; CI artifact only. Superseded runs on the same ref are cancelled to avoid wasting build capacity.
- Stable: explicit semantic-version tag; GitHub Release with JAR and generated notes.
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
- [ ] Relevant runtime checks have been completed and recorded.
- [ ] Player-data and config migration paths are reviewed.
- [ ] No secrets, debug files, server data or temporary artifacts are included.
- [ ] Release notes list compatibility and known limitations.
- [ ] Release is published only from the approved version tag.
