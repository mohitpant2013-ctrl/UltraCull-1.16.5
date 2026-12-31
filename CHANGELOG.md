# Changelog

## 0.4.1

- Fixed the Yarn 1.16.5 keybinding package import (`client.option.KeyBinding`).
- Ported the reviewed, safe distance, AABB, and vector helper routines from the
  uploaded DeftFastMath source into UltraCull's math package.
- Reused the helper methods in section ray/AABB and sample-coordinate code.
- Added regression checks for distance, AABB, ray-entry, lerp, and vector
  normalization helpers.
- Added `DEFTFASTMATH-AUDIT.md` documenting which uploaded components were and
  were not suitable for integration.
- Preserved the uploaded DeftFastMath MIT license notice.

## 0.4.0

- Added opt-in per-block mesh suppression at Sodium's shared
  `BlockRenderer.renderModel(...)` entry point, targeting Sodium 0.1.0 and 0.2.0.
- Added allocation-free voxel DDA traversal with conservative multi-sample tests.
- Restricted target blocks to vanilla opaque full cubes without block entities or
  fluids; modded and uncertain blocks fail open.
- Added per-section-build ray budgets and per-build camera/quality snapshots.
- Added camera-generation checks so old worker builds stop making new culling
  decisions after a refresh.
- Rebuilds affected sections when the camera crosses a block coordinate, when
  toggled, when quality changes, after block changes, and when an occluder chunk
  unloads. Rotation alone does not invalidate the mesh.
- Changed hot-path counters to accumulate locally and publish once per mesh build.
- Added a cached camera-voxel safety check, bounded world-slice checks, and
  transactional restoration tracking for previously culled sections.
- Added standalone DDA smoke tests for blocked/clear rays, target-cell handling,
  corner crossings, out-of-snapshot access, zero-length rays, and step limits.
- Kept per-block mesh suppression disabled by default; press B to enable it.

## 0.3.0

- Added Fast, Balanced, and Precise quality profiles with separate sampling grids,
  ray budgets, culling ranges, and safety margins.
- Added an optional live HUD (H) showing section and block-mesh counters.
- Added a quality-cycle key (P); changing quality clears view-dependent results.
- Removed the four-phase section gate and added edge/corner sampling.
- Replaced clear-all cache overflow behavior with bounded LRU eviction.
- Preserved both local and global block entities, animated sprites, and Sodium
  0.1.0 / 0.2.0 section-culling hook paths.

## 0.2.0

- Added Sodium 0.1.0 support through its `updateGraph(...)` frame hook.
- Kept Sodium 0.2.0 support through its `update(...)` frame hook.
- Increased section occlusion sampling and expanded tested section bounds.

## 0.1.0

- Initial experimental Sodium 0.2.0 section-level occlusion prototype.

## GitHub CI

- GitHub Actions installs Java 17 and Gradle 8.7.
- CI runs `clean build verifyDda` and uploads the remapped JAR as an artifact.
