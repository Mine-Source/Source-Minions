# SourceMinions — Spigot runtime smoke test

**Date:** 2027-01-01  
**Minecraft server:** Spigot 1.21.8 (generated with the official BuildTools)  
**Java:** 21  
**Source commit:** `8e0065888b148679d20900dda92c44e7e56be22c`  
**GitHub Actions:** [run 53101061597](https://github.com/Mine-Source/Source-Minions/actions/runs/53101061597)  
**Result:** PASS

## Verified

- Official BuildTools completed and produced `spigot-1.21.8.jar`.
- The server started and loaded SourceMinions.
- The SourceMinions QA helper loaded.
- A test player executed `/minions version` and received version `1.1.0`.
- The player received a signed cobblestone minion item and placed it into the world.
- The QA helper refreshed the placed ArmorStand and verified `ArmorStand.isSmall() == true` with `minions.stand-small: true`.
- The test logged `SPIGOT_RUNTIME_RESULT=PASS`; the workflow uploaded server/test logs and artifacts as `sourceminions-spigot-runtime-6`.

## Scope and limits

This is a real Spigot startup and core-interaction smoke test. It demonstrates that the tested SourceMinions build starts on Spigot 1.21.8 and can execute the covered command, placement, and visual path.

It is **not** a complete Spigot feature matrix. It does not certify all minion behaviors, economy providers, chunk edge cases, protection integrations, or every interaction under a production server load. Paper 1.21.8 remains the server runtime used for the broader integration suite.

The test was run on the consolidated candidate commit before the final Lands offline-owner fallback was added. That change is reflection-only and is covered by a separate Paper regression fixture; this Spigot smoke test does not establish full Lands integration certification.
