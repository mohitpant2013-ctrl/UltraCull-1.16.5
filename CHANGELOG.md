# Changelog

## 0.7.5 — Configurable Sodium worker scheduling

- Added an optional Mixin for Sodium's existing `ChunkBuilder.getOptimalThreadCount()` method.
- Default `chunk_workers=auto` leaves one logical processor available to Minecraft's client/render thread while retaining at least one chunk-mesh worker.
- Support `all` or a fixed positive thread count in `.minecraft/config/ultracull.properties`.
- Display the selected worker limit and whether the Sodium hook attached in the HUD.
- No competing executor is created; mesh generation continues on Sodium's worker pool and OpenGL uploads remain on the render thread.
- Added regression tests for auto, all, fixed, invalid, and low-core worker-count policies.
- This tunes CPU scheduling; it is not a guaranteed FPS increase.

## 0.7.4 — Progressive background chunk-mesh uploads

- Added an optional Mixin hook to Sodium's `ChunkBuilder.performPendingUploads()` path.
- Limit each background completed-upload pass to 12 section-mesh results; pending results carry over to later frames.
- Leave Sodium's separate important/nearby rebuild-future upload path unchanged.
- Added the U key toggle and HUD status.
- Added regression checks for bounded batches, FIFO ordering, and preserving all pending items across successive frames.
- This spreads render-thread upload work during chunk streaming; it does not throttle network chunk data or server chunk generation and does not claim a measured FPS gain.

## 0.7.3 — Section-ray allocation reduction

- Replaced per-sample `World.raycast` calls with the existing allocation-free voxel DDA for section visibility checks.
- Reused a single mutable `BlockPos` and scalar endpoints instead of allocating `Vec3d`, `RaycastContext`, and `BlockHitResult` objects for every ray.
- Added loaded-chunk and camera-voxel guards; uncertain or unloaded ray paths fail open.
- Raised the section-ray traversal cap to 128 voxel steps and added long-ray DDA regression checks.
- Keep the new camera-voxel lookup behind the section-culling toggle so the default OFF path adds no world-state lookup.
- No FPS gain is claimed until the same-scene in-game benchmark is run.

## 0.5.0 — Earlier visibility-cache and budget improvements

- Added a primitive visibility cache, distance/AABB filters, and bounded CPU-time budgets.
- Added worker build cleanup, visibility invalidation, and block-entity protections.
- Kept camera-dependent per-block mesh suppression experimental and disabled by default.

## 0.4.1

- Fixed the Yarn 1.16.5 keybinding package import.
- Ported reviewed DeftFastMath geometry helpers.
- Added geometry helper regression checks and retained the upstream MIT notice.

## 0.6.0 — Performance-first defaults

- Disabled section occlusion and per-block mesh suppression by default because additional culling can cost more CPU time than it saves on some systems.
- Reduced ray budgets and best-effort CPU time ceilings.

## 0.7.0 — Mesh rebuild reduction

- Skip ThreadLocal build-state creation while per-block culling is disabled.
- Use whole-block camera buckets and reduce rebuild churn.
- Limit scheduled section rebuilds to four per frame.

## 0.7.1 — Runtime crash fix

- Removed the unsupported `@At("THROW")` injection.
- Enforced the per-build nanosecond budget inside the block-mesh ray loop.

## 0.7.2 — Renderer update-loop allocation reduction

- Removed per-update camera bucket object allocation and replaced it with primitive coordinate comparisons.
