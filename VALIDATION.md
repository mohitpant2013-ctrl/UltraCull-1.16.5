# UltraCull 0.5.0 validation notes

## Previously verified

- UltraCull 0.4.1 GitHub Actions run `52995264978` completed successfully.
- The 0.4.1 build completed `compileJava`, `jar`, `remapJar`, `verifyDda`, and `build`.
- All 15 0.4.1 DDA/geometry checks passed and the remapped JAR artifact was uploaded.

## 0.5.0 changes awaiting CI

- Primitive direct-mapped visibility cache.
- Position-only cache invalidation (yaw/pitch no longer invalidate).
- AABB distance broadphase.
- Per-frame section-culling CPU/ray budgets.
- Per-build experimental block-mesh CPU/ray budgets.
- Quarter-block camera buckets, bounded restoration tracking, and a deduplicated rebuild queue capped at 24 scheduling requests per manager update.
- Runtime fail-open behavior and worker ThreadLocal cleanup.
- Additional cache regression checks.

The 0.5.0 source is not considered CI-verified until the new Actions run passes.

## Not verified

- Minecraft has not been launched with either Sodium target.
- Visual correctness in caves, tunnels, moving terrain, modded block packs, or long sessions has not been tested.
- No FPS or CPU benchmark has been run. No performance uplift is claimed until measured on target hardware.

Per-block mesh suppression is experimental and OFF by default. Disable it with **B** if any blocks pop, disappear, or cause stutter.
