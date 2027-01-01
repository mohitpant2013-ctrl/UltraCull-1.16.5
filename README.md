# UltraCull 0.7.4 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side addon. Sodium already performs frustum and face culling, so extra occlusion tests can cost more CPU time than they save on some systems.

## Performance-first defaults

- Progressive background chunk-mesh uploads: **ON by default** (press U to toggle); at most 12 completed section-mesh results are handed to Sodium's background upload backend per pass. Unconsumed results remain queued for later frames.
- Section occlusion culling: **OFF by default** (press O to enable).
- Per-block mesh suppression: **OFF by default** (press B to enable; experimental).
- Default quality: **Fast**.
- Fast section budget: 24 ray tests/frame and a best-effort 0.12 ms time ceiling.
- Balanced: 48 ray tests/frame and a best-effort 0.20 ms ceiling.
- Precise: 80 ray tests/frame and a best-effort 0.35 ms ceiling.
- Uncertain or over-budget visibility checks always fail open.

Progressive uploads apply to Sodium's completed background mesh-upload queue, not network chunk packets or server-side chunk generation. Sodium's separate important/nearby rebuild path is left untouched. The trade-off is that distant terrain can appear more gradually during heavy chunk streaming; press U to restore unlimited uploads if the upload backlog becomes noticeable. This feature smooths bursts of render-thread upload work; it is not a measured average-FPS claim.

Section visibility uses the shared allocation-free voxel DDA instead of constructing a \`RaycastContext\`, endpoint \`Vec3d\`, and \`BlockHitResult\` for every sample. It checks loaded chunks and the camera's starting voxel, and fails open when the path is uncertain. The adapter is only initialized while section culling is enabled, so the default OFF path adds no per-frame block-state lookup. Per-block mode also performs DDA checks during mesh builds and may cause extra rebuild work; leave it off unless testing shows a benefit.

## Compatibility targets

- Minecraft 1.16.5
- Fabric Loader 0.14.x or newer
- Fabric API 0.42.0+1.16
- Sodium mc1.16.3-0.1.0
- Sodium mc1.16.5-0.2.0

These are intended targets. CI compilation does not prove runtime compatibility with both Sodium versions.

## Controls

| Key | Action |
|---|---|
| U | Toggle progressive background chunk-mesh uploads |
| O | Toggle section occlusion |
| P | Cycle Fast / Balanced / Precise |
| H | Toggle HUD |
| B | Toggle experimental per-block mesh suppression |

## Benchmark

Use the same world, camera position, render distance, graphics settings, and other mods. Compare:
- average FPS after the scene settles,
- 1% lows / frame-time spikes while new chunks stream in,
- CPU usage while looking around and moving,
- visual correctness around caves, tunnels, glass, leaves, and modded blocks.

Test these configurations separately:
1. UltraCull installed, U on, O off, B off (progressive-upload baseline).
2. U off, O off, B off (unlimited-upload comparison).
3. O on, B off.
4. O off, B on (experimental; copied world only).

Keep whichever configuration gives better frame times. Do not assume more culling is automatically faster.


## 0.7.0 — Mesh rebuild and worker overhead reduction

- Skip per-build ThreadLocal state creation when experimental block-mesh culling is disabled.
- Reduce per-section DDA budgets substantially (Fast 96, Balanced 128, Precise 192) and cap build-time culling work more tightly.
- Change camera invalidation buckets from quarter-block to whole-block movement to reduce rebuild waves.
- Limit scheduled section rebuilds to four per frame.
- Only enqueue the nearby 3×3×3 section region when block-mesh culling is enabled; disabling the feature restores only sections previously recorded as culled.

These changes reduce overhead and rebuild churn; they are not an FPS guarantee. Compare frame-time percentiles in the same scene.

## 0.7.1 — Runtime crash fix and bounded mesh work

- Remove the unsupported Mixin \`@At("THROW")\` injection that caused startup failure on the supplied Mixin runtime.
- Keep build-state cleanup on normal returns; if a worker build throws, the next build replaces and accounts for stale thread-local state.
- Enforce the existing per-build time ceiling inside the block-ray loop, so experimental culling stops when its CPU budget is exhausted and fails open.


## 0.7.2 — Renderer update-loop allocation reduction

- Replace the per-update \`CameraBucket\` object allocation and equality/hash work with three primitive coordinate comparisons.
- Preserve the same whole-block camera bucket boundaries and refresh behavior; this is a small CPU/allocation reduction, not a promised FPS increase.


## 0.7.3 — Section-ray allocation reduction

- Replace per-sample Minecraft \`world.raycast\` calls with the existing allocation-free voxel DDA traversal.
- Reuse one mutable block position for voxel reads, avoiding per-step \`BlockPos\` allocation.
- Check loaded chunks and fail open across unknown/unloaded data; do not cull when the camera starts inside an opaque full cube.
- Extend the section DDA traversal ceiling to 128 steps so long candidate rays are not prematurely abandoned.
- Add regression checks for long-distance DDA traversal. This is an implementation optimization, not a measured FPS claim.

## 0.7.4 — Progressive background chunk-mesh uploads

- Limit Sodium's completed background mesh-upload iterator to 12 section results per upload pass.
- Leave unconsumed completed results in Sodium's existing queue for subsequent frames; no completed result is discarded or reordered.
- Preserve Sodium's separate important/nearby rebuild-future upload path.
- Add U key toggle and HUD status line so the upload cap can be disabled if gradual terrain pop-in is undesirable.
- Add standalone regression checks for bounded batching, FIFO order, and no loss across successive frames.
- This targets render-thread upload bursts and frame-time consistency, not a guaranteed average-FPS increase.
