# Changelog

## 0.8.0 — Aggressive chunk workload reduction

- Add an 8-chunk square horizontal render cap by default; skip Sodium section submission and rebuild scheduling outside the configured radius.
- Add G toggle and HUD counters to restore full configured view distance instantly.
- Use a direct Mixin accessor for RenderSection X/Z instead of reflection in the section hot path; accessor mismatch fails open.
- Fix worker policy: explicit "all"/"max" and positive fixed counts override Sodium's optimal count, while "auto" preserves Sodium's default with an available-processors-minus-one ceiling.
- Add regression coverage for radius boundaries, negative coordinates, worker overrides and auto ceilings.
- Does not unload chunk data or change networking. Distant terrain is intentionally hidden outside the cap.
- No benchmark FPS multiplier is claimed; actual gain depends on configured render distance and whether chunk drawing is the bottleneck.

## 0.7.9 — Remove idle culling overhead

- Avoid clearing the section-visibility cache while section culling is disabled; still invalidate it whenever the feature is active and the camera/world changes.
- Skip no-op invalidation when the section cache is empty, including ordinary world block updates.
- Avoid allocating a per-frame block-culling camera snapshot while block-mesh culling is disabled and there are no previously omitted meshes to restore.
- Skip block-visibility invalidation for world edits when block-mesh culling is idle and no restoration work exists.
- No FPS multiplier is claimed; this removes work from the normal default render path and needs in-game frame-time measurement.

## 0.7.8 — High-precision Sodium chunk vertices

- Add opt-in high_precision_vertices=true for Sodium 0.1.0 and 0.2.0.
- Before Sodium creates its world renderer, disable the compact 16-bit chunk vertex format and select the single-precision position/texture format.
- This can reduce precision-related z-fighting/shimmer with some resource packs. It is not an anti-aliasing/MSAA switch.
- Full-precision vertices use a larger 32-byte stride instead of the compact 20-byte stride, increasing mesh memory and GPU bandwidth; default remains OFF.
- Add HUD status and fail-open reflection handling. No FPS gain is claimed for this visual compatibility mode.

## 0.7.7 — Sodium chunk-draw fast paths

- Optimize Sodium's reusable chunk render-list reset: clear live graphics-state references but skip zeroing the primitive face-mask array; list size prevents stale values from being read and every new entry overwrites its mask.
- In Sodium 0.2.0's multi-draw backend, retain region cleanup but skip empty-layer batch construction and empty uniform/indirect-command uploads.
- Keep all non-empty visible chunk submissions unchanged. The empty-layer hook fails open on implementations without the iterator bridge.
- No FPS gain is claimed until an in-game benchmark measures it.

## 0.7.6 — Camera-following vertical section window

- Added optional camera-relative vertical section window for Minecraft 1.16.5's 16 vertical sections.
- Default window: 8 sections (128 blocks); follows camera Y as the player descends or ascends.
- Skip outside-window chunk rebuild scheduling via Sodium's render-manager addChunk path; retain a render-list fallback hook for Sodium variants without that method.
- Added 2-block hysteresis to reduce switching at section boundaries.
- Added V toggle, ultracull.properties settings and HUD counters.
- Does not unload world chunks or change network loading; it suppresses mesh building and rendering outside the active vertical band.
- Added vertical window math regression checks. No FPS gain is claimed until in-game profiling.

## 0.7.5 — Configurable Sodium worker scheduling

- Added optional Mixin for Sodium's existing ChunkBuilder.getOptimalThreadCount() method.
- Default chunk_workers=auto leaves one logical processor available to Minecraft's client/render thread while retaining at least one chunk-mesh worker.
- Support all or a fixed positive thread count in ultracull.properties.
- Display selected worker limit and hook status in the HUD.
- No competing executor is created; mesh generation remains on Sodium's worker pool and OpenGL uploads remain on the render thread.
- Regression tests cover auto, all, fixed, invalid and low-core policies.

## 0.7.4 — Progressive background chunk-mesh uploads

- Limit Sodium's completed background mesh-upload iterator to 12 section results per upload pass; pending results carry over to later frames.
- Preserve the separate important/nearby rebuild-future path.
- Add U toggle and FIFO/no-loss regression checks.

## 0.7.3 — Section-ray allocation reduction

- Replace per-sample world raycasts with allocation-free voxel DDA and reuse mutable block position.
- Add loaded-chunk/camera-voxel guards and long-ray checks.

## 0.7.2 — Renderer update-loop allocation reduction

- Remove per-update camera bucket allocation with primitive coordinate comparisons.

## 0.7.1 — Runtime crash fix

- Remove unsupported At.THROW injection and enforce per-build time budget.

## 0.7.0 — Mesh rebuild reduction

- Skip per-build ThreadLocal state creation when experimental block-mesh culling is disabled.
- Reduce DDA budgets, whole-block camera buckets and per-frame rebuild scheduling.
