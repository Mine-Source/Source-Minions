# SourceMinions — SuperiorSkyblock2 real Paper island-role validation

**Date:** 2027-01-02  
**Plugin:** SuperiorSkyblock2 2026.4, official BG-Software Jenkins stable build #12  
**Server:** Paper 1.21.8  
**Java:** 21  
**Source branch:** `qa/worldguard-container-policy`  
**Source commit:** `3ef8f0636bcfcc2da59841152ebb5dc308198e09`  
**GitHub Actions:** [run 53308830189](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830189)  
**Result:** PASS

## Verified

- Downloaded the official stable artifact from BG-Software Jenkins and validated its `plugin.yml` name and version.
- Paper loaded and enabled real `SuperiorSkyblock2 v2026.4`.
- SourceMinions loaded its reflection-only `SuperiorSkyblockHook` against the real plugin API.
- The QA harness created a real test island with the official island creation API and schematic `normal`.
- The test configured the Member role for BUILD, BREAK and CHEST_ACCESS; an untrusted test player remained a Visitor.
- The test waited for the island to be registered in SuperiorSkyblock2's GridManager before resolving positions. This avoids the earlier false-negative caused by checking the geometry/world before the grid index was ready.
- Real adapter decisions passed: owner allow, member allow, visitor deny for build/work/container operations.
- The test deleted its temporary island after completion.
- The Paper log recorded `PAPER_QA_SUPERIORSKYBLOCK_ISLAND_ROLES_PASS owner=allow member=allow visitor=deny privileges=[BUILD, BREAK, CHEST_ACCESS]`.
- The full suite completed with `PAPER_RUNTIME_RESULT=PASS`.

## What this does not certify

The test covers the public configured privileges and role types used by the scenario. It does not claim to test every custom privilege, every island category, coop roles, every addon or every server-specific SuperiorSkyblock2 configuration.
