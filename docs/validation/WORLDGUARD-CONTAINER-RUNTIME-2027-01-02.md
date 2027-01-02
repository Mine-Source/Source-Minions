# SourceMinions — WorldGuard linked-container policy regression

**Date:** 2027-01-02  
**WorldGuard:** 7.0.14  
**WorldEdit:** 7.3.16  
**Server:** Paper 1.21.8 / Java 21  
**Source branch:** `qa/worldguard-container-policy`  
**Source commit:** `3ef8f0636bcfcc2da59841152ebb5dc308198e09`  
**GitHub Actions:** [Paper run 53308830189](https://github.com/Mine-Source/Source-Minions/actions/runs/53308830189)  
**Result:** PASS

## Root cause

The former container check evaluated `CHEST_ACCESS` in isolation. WorldGuard documents `RegionQuery.testBuild(location, player, actionFlag...)` for actions tied to building: BUILD membership is honored, while the specific action flag can override it. In a region where owners/members have BUILD access but no CHEST_ACCESS flag is explicitly set, querying CHEST_ACCESS alone can reject a container interaction that WorldGuard would consider permitted.

## Correction

`WorldGuardHook.canAccessContainer` now calls:

```java
query().testBuild(
    BukkitAdapter.adapt(block.getLocation()),
    actor,
    Flags.CHEST_ACCESS
);
```

The method is part of the public WorldGuard 7.0.13 and 7.0.14 API used by the project. The fake WorldGuard fixture was updated to expose the method, so isolated contract tests model the same call rather than failing with a missing-method error.

## Runtime checks

The real Paper test created a WorldGuard region with owner/member/visitor identities and checked:
- Owner and member can access a linked container using their BUILD membership when CHEST_ACCESS is unset.
- Visitor is denied.
- An explicit `CHEST_ACCESS: DENY` blocks owner/member even though they have BUILD membership.
- Removing the explicit flag restores the BUILD fallback.

The log contains:
- `PAPER_QA_WORLDGUARD_CHEST_ACCESS_PASS default-build-fallback=true explicit-deny=true`
- `PAPER_QA_WORLDGUARD_CLAIM_ROLES_PASS owner=allow member=allow visitor=deny`
- The final real-protection marker reports `container-worldguard=true`.

This verifies the linked-container adapter policy against real WorldGuard 7.0.14. It does not test every possible WorldGuard flag-group configuration or region priority combination.
