# UltraCull 0.5.0 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side optimization addon for Minecraft 1.16.5.
It offers two separate rendering paths:

1. **Section occlusion culling** — tests whether a complete 16×16×16 Sodium render section is hidden behind opaque terrain.
2. **Per-block mesh suppression** — an optional experiment that omits selected vanilla full-cube block models while Sodium builds a section mesh.

It never deletes blocks or changes world state, collision, mining, lighting, or block data.

## Compatibility targets

- Minecraft 1.16.5
- Fabric Loader 0.14.x or newer
- Fabric API 0.42.0+1.16
- Sodium `mc1.16.3-0.1.0`
- Sodium `mc1.16.5-0.2.0`

These are the intended targets. CI verifies compilation and standalone math/DDA tests; it does not launch Minecraft or prove both Sodium versions visually at runtime.

## Controls

| Key | Action |
|---|---|
| **O** | Toggle section culling |
| **P** | Cycle Fast / Balanced / Precise |
| **H** | Toggle HUD |
| **B** | Toggle experimental per-block mesh suppression |

**B is OFF by default.** Test it only in a copied world first.

## The 23 targeted enhancements in 0.5.0

1. Primitive fixed-size visibility cache (no boxed keys/values).
2. Direct-mapped cache collisions only evict a hint; they do not affect world state.
3. Looking around no longer flushes position-based section visibility.
4. Cache still clears on camera position or world changes.
5. AABB nearest-distance broadphase avoids raycasts for distant sections.
6. Hard CPU-time ceiling for section visibility work.
7. Lower per-frame ray budgets across all three quality levels.
8. Time-budget skip counter.
9. Incomplete time-budget checks are not cached as visible.
10. Cache hit/miss counters.
11. Cache occupancy/capacity display.
12. Per-section-build CPU-time ceiling for experimental block mesh checks.
13. Lower bounded block-mesh ray budgets.
14. Quarter-block camera buckets for more prompt geometry restoration.
15. Cap of 4096 tracked sections with omitted models.
16. Fail-open when there is no room to track restoration.
17. Deduplicated rebuild queue.
18. At most 24 restore rebuild requests per manager update.
19. Pending rebuild queue drains over later frames.
20. Pending restore/rebuild telemetry.
21. Block-render mixin fails open on runtime/linkage errors.
22. Mesh worker ThreadLocal state is cleaned up on thrown builds.
23. Chunk-load and block-change invalidation plus expanded DDA/cache regression coverage.

Section block-entity protection also recognizes collection, map, and array containers.

## Performance behavior

Section culling now has three bounded work profiles:

| Quality | Ray budget/frame | CPU ceiling |
|---|---:|---:|
| Fast | 128 | 0.35 ms |
| Balanced | 224 | 0.65 ms |
| Precise | 320 | 0.95 ms |

The time ceiling is a best-effort cap checked between ray tests; it is not a real-time guarantee.

The per-block path has separate ray/time budgets and remains disabled by default. It can reduce submitted block geometry in dense solid terrain, but it also spends CPU time testing and rebuilding meshes. It can therefore lower FPS or cause popping in some scenes. No fixed FPS uplift is claimed.

## Build / install

Open the repository's **Actions** tab and download the artifact from the latest green **Build UltraCull** run. The workflow builds the remapped JAR and runs the standalone DDA/geometry/cache tests.

For a local Windows build, install Java 17 and run `build.bat`; the JAR appears in `build/libs/`.

## Benchmark fairly

Use the same world, camera position, render distance, graphics settings, and other mods. Compare:
- average FPS after the scene settles,
- frame-time consistency (not just peak FPS),
- CPU use during camera movement,
- visual correctness in caves/tunnels and around glass/leaves.

Start with O enabled and B disabled. Try B only after confirming the section path behaves correctly.
