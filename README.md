# UltraCull 0.7.6 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side rendering addon for Minecraft 1.16.5.

## Vertical section render window

Minecraft 1.16.5 has 16 vertical render sections per chunk column, each 16 blocks tall. UltraCull can restrict Sodium's section rebuild scheduling and render-list insertion to a moving vertical window around the camera.

- Default: **OFF**; press **V** to toggle.
- Default window: **8 of 16 sections** (128 blocks).
- The window follows camera Y. When descending, the window moves down: lower sections enter the render/build set and upper sections outside the band are skipped. Ascending moves it upward.
- A 2-block hysteresis avoids rapid window changes when hovering on section boundaries.
- The feature only suppresses rendering and mesh rebuild scheduling. It does not unload client-world chunk data, alter server/network chunk loading, or delete meshes.
- Sections outside the active band may disappear abruptly at its boundary. Use full vertical rendering when you need to see far above and below (press V again).

The setting can also be configured in `.minecraft/config/ultracull.properties`:

```properties
vertical_rendering=false
vertical_render_sections=8
```

Set `vertical_rendering=true` to enable it on launch. `vertical_render_sections` accepts 1–16; 16 means the full vertical range and effectively disables vertical skipping. Restart the game after editing the file.

This is vertical render-distance reduction, not true half-chunk network loading. It can reduce mesh work and GPU-visible section count in tall worlds, but it does not guarantee higher average FPS and can hide distant terrain.

## Sodium worker configuration

The config file also contains:

```properties
chunk_workers=auto
```

- `auto`: reserve one logical processor for Minecraft's client/render thread.
- `all`: use Sodium's full available-processor worker count.
- A positive integer such as `2` or `3`: use that many Sodium chunk workers, clamped to available processors.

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

Compare the same world, camera position, render distance, graphics settings and other mods. Record average FPS, 1% lows and frame-time spikes in:
1. Full vertical rendering (V off).
2. Vertical window on (8 sections).
3. Vertical window on (12 sections).
4. Vertical window on (16 sections, effectively full height).

Also verify that terrain reappears correctly when moving above and below the window.

## 0.7.6 — Camera-following vertical section window

- Added an optional camera-relative vertical render window over the 16 sections in Minecraft 1.16.5.
- Default window is 8 sections (128 blocks), follows the player's camera Y and shifts as the player ascends/descends.
- Skip outside-window Sodium section scheduling before mesh rebuild and also guard render-list insertion as a compatibility fallback.
- Add 2-block hysteresis to reduce rapid boundary flipping.
- Add V key toggle, config properties and HUD visibility counters.
- Preserve client-world chunk data; this is a render/build suppression feature, not network chunk loading.
- Add pure regression tests for window sizing, world-boundary clamping and window membership.
