# Changelog

## 0.7.4 — Progressive background chunk-mesh uploads

- Added an optional Mixin hook to Sodium's \`ChunkBuilder.performPendingUploads()\` path.
- Limit each background completed-upload pass to 12 section-mesh results; the underlying queue is only advanced for results consumed by the backend, so pending results carry over to later frames.
- Leave Sodium's separate important/nearby rebuild-future upload path unchanged.
- Added the U key toggle and HUD status.
- Added regression checks for bounded batches, FIFO ordering, and preserving all pending items across successive frames.
- This spreads render-thread upload work during chunk streaming; it does not throttle network chunk data or server chunk generation and does not claim a measured FPS gain.

## 0.7.3 — Section-ray allocation reduction

- Replaced per-sample \`World.raycast\` calls with the existing allocation-free voxel DDA for section visibility checks.
- Reused a single mutable \`BlockPos\` and scalar endpoints instead of allocating \`Vec3d\`, \`RaycastContext\`, and \`BlockHitResult\` objects for every ray.
- Added loaded-chunk and camera-voxel guards; uncertain or unloaded ray paths fail open.
- Raised the section-ray traversal cap to 128 voxel steps and added long-ray DDA regression checks.
- Keep the new camera-voxel lookup behind the section-culling toggle so the default OFF path adds no world-state lookup.
- No FPS gain is claimed until the same-scene in-game benchmark is run.

## 0.5.0 — 23 targeted enhancements

1. Replaced boxed \`Long\`/\`Boolean\` visibility entries with a fixed-size primitive cache.
2. Added collision-safe direct-mapped cache semantics (a collision only drops a hint).
3. Stopped invalidating section visibility just because the player looks around.
4. Kept position/world changes as the cache invalidation triggers.
5. Added nearest-point-to-AABB distance filtering before raycasts.
6. Added a hard per-frame CPU-time ceiling for section occlusion tests.
7. Reduced section ray budgets to Fast 128, Balanced 224, and Precise 320 rays per frame.
8. Added time-budget abort counters to the HUD.
9. Avoided caching an incomplete result when the time budget expires.
10. Added cache hit/miss counters.
11. Added cache capacity/occupancy telemetry.
12. Added a separate CPU-time ceiling for experimental per-block mesh tests.
13. Reduced per-build block-mesh ray budgets to 768 / 1024 / 1536 by quality.
14. Changed block-mesh camera buckets to quarter-block resolution to refresh more promptly during movement.
15. Added a hard cap of 4096 sections whose meshes may have omitted block models.
16. Fail open rather than omit geometry when the restoration-tracking cap is full.
17. Replaced bulk restoration scheduling with a deduplicated pending queue.
18. Limited restoration scheduling to 24 section rebuild requests per manager update.
19. Kept queued restoration work alive across frames instead of flooding one frame.
20. Added pending rebuild queue telemetry.
21. Made the block-renderer mixin fail open on compatibility/runtime errors.
22. Added ThreadLocal cleanup if Sodium's mesh build exits by throwing.
23. Invalidated camera-dependent mesh visibility on chunk load as well as block/chunk changes, and expanded the DDA/cache regression checks.

Other changes:
- Section block-entity protection now recognizes collections, maps, and arrays.
- Sodium's section-list injection uses optional matching so a missing hook does not crash startup.
- Per-block mesh suppression remains **OFF by default** because it is camera-dependent and experimental.

## 0.4.1

- Fixed the Yarn 1.16.5 keybinding package import.
- Ported the reviewed DeftFastMath distance, AABB, and vector helpers.
- Added geometry helper regression checks and documented the archive audit.
- Retained the upstream MIT notice.


## 0.6.0 — SmoothCore performance-first defaults

- Disabled section occlusion by default because Sodium already performs baseline culling and extra raycasts can regress CPU-bound systems.
- Kept experimental per-block mesh suppression disabled by default.
- Reduced section ray budgets and best-effort CPU time ceilings substantially.
- Switched the default quality profile to Fast.
- Updated benchmark guidance to compare average FPS and frame-time consistency rather than assuming culling helps.


## 0.7.0 — SmoothCore mesh rebuild reduction

- Skip ThreadLocal build-state creation while per-block culling is disabled.
- Reduce DDA ray budgets and per-build time ceilings by roughly 4–8×.
- Use whole-block camera buckets instead of quarter-block buckets.
- Limit scheduled rebuilds to four sections per frame.
- Avoid enqueueing the nearby 3×3×3 region when disabling block-mesh culling.


## 0.7.1 — Runtime crash fix and bounded mesh work

- Removed the unsupported \`@At("THROW")\` injection from the Sodium mesh-task mixin; this was the direct cause of the reported startup failure.
- Enforced the per-build nanosecond budget inside the block-mesh ray loop. When the budget expires, the candidate is left visible (fail-open) and no more rays are cast for that check.
- Kept the worker state lifecycle bounded: a failed build's stale state is replaced at the next build start.


## 0.7.2 — Renderer update-loop allocation reduction

- Removed the per-update \`CameraBucket\` allocation from Sodium's manager update path.
- Compare the camera's whole-block bucket using primitive coordinates while preserving the existing rebuild-trigger semantics.
