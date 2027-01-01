# UltraCull 0.7.5 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side addon. Sodium already performs frustum and face culling, so extra occlusion tests can cost more CPU time than they save on some systems.

## Performance-first defaults

- Sodium chunk-mesh workers: **Auto** by default; reserve one logical processor for Minecraft's client/render thread and use the remaining processors for Sodium mesh builds (minimum one worker).
- Progressive background chunk-mesh uploads: **ON by default** (press U to toggle); at most 12 completed section-mesh results are handed to Sodium's background upload backend per pass. Unconsumed results remain queued for later frames.
- Section occlusion culling: **OFF by default** (press O to enable).
- Per-block mesh suppression: **OFF by default** (press B to enable; experimental).
- Default quality: **Fast**.
- Fast section budget: 24 ray tests/frame and a best-effort 0.12 ms time ceiling.
- Balanced: 48 ray tests/frame and a best-effort 0.20 ms ceiling.
- Precise: 80 ray tests/frame and a best-effort 0.35 ms ceiling.
- Uncertain or over-budget visibility checks always fail open.

## Sodium worker configuration

On first launch, UltraCull creates `.minecraft/config/ultracull.properties`:

```properties
chunk_workers=auto
```

Supported values:

- `auto`: reserve one logical processor for Minecraft's client/render thread (default).
- `all`: use Sodium's full available-processor worker count.
- A positive integer such as `2` or `3`: use that many Sodium chunk workers, clamped to the available processor count.

Restart Minecraft after editing this setting. Sodium creates its worker pool when its chunk renderer is constructed, so changing the file while a world is open does not resize live worker threads. The HUD shows the selected worker limit and whether the Sodium hook attached successfully.

This feature tunes Sodium's existing multithreaded chunk-mesh builder. It does not create a competing second pool. Mesh generation remains on Sodium's worker threads; OpenGL/GPU uploads stay on the render thread. More workers are not always faster: too many can compete with Minecraft's main thread, while too few can slow chunk rebuilds.

## Progressive chunk-mesh uploads

Progressive uploads apply to Sodium's completed background mesh-upload queue, not network chunk packets or server-side chunk generation. Sodium's separate important/nearby rebuild path is left untouched. The trade-off is that distant terrain can appear more gradually during heavy chunk streaming; press U to restore unlimited uploads if the upload backlog becomes noticeable. This feature smooths bursts of render-thread upload work; it is not a measured average-FPS claim.

## Visibility checks

Section visibility uses the shared allocation-free voxel DDA instead of constructing a `RaycastContext`, endpoint `Vec3d`, and `BlockHitResult` for every sample. It checks loaded chunks and the camera's starting voxel, and fails open when the path is uncertain. The adapter is only initialized while section culling is enabled, so the default OFF path adds no per-frame block-state lookup. Per-block mode also performs DDA checks during mesh builds and may cause extra rebuild work; leave it off unless testing shows a benefit.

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
1. `chunk_workers=auto`, U on, O off, B off.
2. `chunk_workers=all`, U on, O off, B off.
3. A fixed worker count, U on, O off, B off.
4. U off, O off, B off (unlimited-upload comparison).
5. O on, B off.
6. O off, B on (experimental; copied world only).

Keep whichever configuration gives better frame times. Do not assume more workers or more culling is automatically faster.

## 0.7.0 — Mesh rebuild and worker overhead reduction

- Skip per-build ThreadLocal state creation when experimental block-mesh culling is disabled.
- Reduce per-section DDA budgets substantially and cap build-time culling work more tightly.
- Change camera invalidation buckets from quarter-block to whole-block movement to reduce rebuild waves.
- Limit scheduled section rebuilds to four per frame.
- Only enqueue the nearby 3×3×3 section region when block-mesh culling is enabled.

## 0.7.1 — Runtime crash fix and bounded mesh work

- Remove the unsupported Mixin `@At("THROW")` injection that caused startup failure on the supplied Mixin runtime.
- Enforce the existing per-build time ceiling inside the block-ray loop, so experimental culling stops when its CPU budget is exhausted and fails open.

## 0.7.2 — Renderer update-loop allocation reduction

- Replace per-update camera bucket allocation with primitive coordinate comparisons.

## 0.7.3 — Section-ray allocation reduction

- Replace per-sample Minecraft world-raycast calls with allocation-free voxel DDA traversal.
- Reuse one mutable block position and add loaded-chunk/camera-voxel guards.
- Add long-distance DDA regression checks.

## 0.7.4 — Progressive background chunk-mesh uploads

- Limit Sodium's completed background mesh-upload iterator to 12 section results per upload pass.
- Leave unconsumed results queued and preserve the separate important/nearby rebuild-future path.
- Add U key toggle and regression checks for bounded batches, FIFO order and no lost results.

## 0.7.5 — Configurable Sodium worker scheduling

- Hook Sodium's existing `ChunkBuilder.getOptimalThreadCount()` rather than creating a competing executor.
- Default to `auto`, reserving one logical processor for the Minecraft client/render thread while keeping at least one mesh worker.
- Support `all` and a fixed positive worker count through `.minecraft/config/ultracull.properties`.
- Show the selected worker limit and hook attachment status in the HUD.
- Add regression checks for worker-count clamping and low-core edge cases.
- This is a CPU scheduling policy, not a guaranteed FPS increase; compare frame times on the target machine.
