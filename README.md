# UltraCull 0.8.0 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side rendering addon for Minecraft 1.16.5.

## Aggressive horizontal chunk cap

The default performance profile caps Sodium's rendered/rebuilt chunk sections to a square radius of 8 chunks around the camera.

- Press **G** to toggle the cap at runtime.
- Configure with `horizontal_rendering=true` and `horizontal_render_radius=8` in `.minecraft/config/ultracull.properties`.
- A radius of 8 keeps chunk coordinates within ±8 chunks on both X and Z.
- At vanilla render distance 16, the theoretical grid falls from 33×33 (1,089 columns) to 17×17 (289 columns), before frustum/occlusion culling. This is a potential workload reduction, not a promised FPS percentage.
- It skips Sodium's section submission and rebuild scheduling outside the cap. It does **not** unload client/server chunk data or reduce network loading.
- Distant terrain will not render beyond the cap. Set `horizontal_rendering=false` or press **G** to restore full configured view distance.
- If Minecraft render distance is already 8 chunks or lower, this cap will not remove additional horizontal columns.

## Idle render-path cleanup

The normal configuration leaves section occlusion and per-block mesh suppression OFF. The previous implementation still did unnecessary work in that state: it cleared the full section-visibility cache as the camera moved, created a block-culling camera snapshot every renderer update, and requested cache invalidation for ordinary block changes.

- Skip section-cache clears when section culling is OFF; enabling/disabling the feature still invalidates cached results.
- Skip cache clears when the cache is empty.
- Do not allocate a block-culling camera snapshot while that feature is OFF and no previously omitted meshes need restoration.
- Ignore world-block invalidations when block-mesh culling is idle and there are no omitted meshes to restore.

These are CPU-side overhead removals, not a guaranteed FPS multiplier. The optional culling features remain opt-in because ray testing can cost more CPU than it saves in open areas.

## Vertex precision compatibility

Sodium 1.16.5 can use a compact chunk vertex format with 16-bit position and texture coordinates, or a larger single-precision format. Reduced precision can cause z-fighting or shimmer with some resource packs.

Add this line to .minecraft/config/ultracull.properties:

    high_precision_vertices=true

- This disables Sodium's compact chunk vertex format before Sodium creates or recreates its world renderer.
- It is a visual precision workaround, not MSAA or edge anti-aliasing.
- The compact format has a 20-byte vertex stride; the full-precision format has a 32-byte stride. Expect more GPU memory use and vertex bandwidth, so this is OFF by default and may reduce FPS on bandwidth-limited systems.
- Restart Minecraft after changing this setting. With it enabled, the UltraCull HUD reports the actual hook status.

## Vertical section render window

Minecraft 1.16.5 has 16 vertical render sections per chunk column, each 16 blocks tall. UltraCull can restrict Sodium's section rebuild scheduling and render-list insertion to a moving vertical window around the camera.

- Default: OFF; press V to toggle.
- Default window: 8 of 16 sections (128 blocks).
- The window follows camera Y. When descending, the window moves down: lower sections enter the render/build set and upper sections outside the band are skipped. Ascending moves it upward.
- A 2-block hysteresis avoids rapid window changes when hovering on section boundaries.
- The feature only suppresses rendering and mesh rebuild scheduling. It does not unload client-world chunk data, alter server/network chunk loading, or delete meshes.
- Sections outside the active band may disappear abruptly at its boundary. Use full vertical rendering when you need to see far above and below (press V again).

The settings are:

    vertical_rendering=false
    vertical_render_sections=8

Set vertical_rendering=true to enable it on launch. vertical_render_sections accepts 1–16; 16 means the full vertical range and effectively disables vertical skipping. Restart the game after editing the file.

This is vertical render-distance reduction, not true half-chunk network loading. It can reduce mesh work and GPU-visible section count in tall worlds, but it does not guarantee higher average FPS and can hide distant terrain.

## Sodium chunk drawing fast paths

- Sodium's reusable ChunkRenderList now clears live graphics-state references without also zeroing the primitive face-mask array. The list's size makes old masks unreachable, and each new list insertion overwrites its mask.
- On Sodium 0.2.0's multi-draw backend, region cleanup still runs, but empty render layers skip batch construction and empty uniform/indirect-command buffer uploads.
- Non-empty visible chunk submissions are left unchanged. Sodium's one-shot backend is not patched because its empty iterator already skips per-section work.
- This targets CPU/driver submission overhead; it does not promise a particular FPS gain and still needs an in-game benchmark.

## Sodium worker configuration

The config file also contains:

    chunk_workers=auto

- auto: preserve Sodium's own optimal worker count, capped at available processors minus one.
- all: override Sodium's optimal count and use every logical processor.
- A positive integer such as 2 or 3: override Sodium's optimal count with that many workers, clamped to available processors.
- Use `all` carefully on low-core CPUs: chunk workers compete with the render thread, so more workers can lower gameplay FPS even if chunks rebuild faster.

Restart Minecraft after editing. This tunes Sodium's existing worker pool; it does not create a second executor. Mesh generation remains on Sodium's workers, and OpenGL uploads remain on the render thread.

## Other performance features

- Progressive background chunk-mesh uploads: ON by default (press U to toggle), up to 12 completed section results per upload pass.
- Section occlusion culling: OFF by default (press O to enable).
- Per-block mesh suppression: OFF by default (press B to enable; experimental).
- Default culling quality: Fast; P cycles quality.
- H toggles the UltraCull HUD.

Section visibility uses an allocation-free voxel DDA and bounded CPU/ray budgets. Uncertain visibility checks fail open.

## Compatibility targets

- Minecraft 1.16.5
- Fabric Loader 0.14.x or newer
- Fabric API 0.42.0+1.16
- Sodium mc1.16.3-0.1.0
- Sodium mc1.16.5-0.2.0

These are intended targets; CI compilation does not prove runtime compatibility with both Sodium versions.

## Benchmark

For FPS comparisons, use the same world, camera position, render distance, graphics settings and other mods. Record average FPS, 1% lows and frame-time spikes. Compare full vertical rendering and vertical-window mode; evaluate vertex precision only as a separate visual-quality check. Keep high precision off when it is not needed for artifact mitigation.
