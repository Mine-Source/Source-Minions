# SourceMinions — SuperiorSkyblock2 real Paper runtime smoke

**Date:** 2027-01-01  
**Plugin:** SuperiorSkyblock2 2026.4, official BG-Software Jenkins stable build #12  
**Server:** Paper 1.21.8  
**Java:** 21  
**Source commit:** `8e0065888b148679d20900dda92c44e7e56be22c`  
**GitHub Actions:** [run 53101061579](https://github.com/Mine-Source/Source-Minions/actions/runs/53101061579)  
**Result:** PASS — limited scope

## Verified

- Downloaded the official stable artifact from BG-Software Jenkins and validated its `plugin.yml` name and version.
- Paper loaded and enabled `SuperiorSkyblock2 v2026.4`.
- SourceMinions loaded its reflection-only `SuperiorSkyblockHook` against the real plugin API.
- The real integration smoke exercised wilderness build/work/container checks.
- The Paper QA log recorded `PAPER_QA_REAL_PROTECTION_PASS` with `superiorskyblock=2026.4` and `container-superiorskyblock=true`.
- The full Paper harness completed with `PAPER_RUNTIME_RESULT=PASS`.

## What this does not certify

The harness did not create a SuperiorSkyblock island and did not test the real island-role matrix for owner, member, visitor, coop, or custom roles. It confirms real plugin startup, adapter loading, and the wilderness path only. Do not present this as full SuperiorSkyblock2 protection certification.
