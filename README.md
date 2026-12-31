# UltraCull 0.4.1 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side optimization addon for Minecraft 1.16.5.
It has two separate rendering paths:

1. **Section occlusion culling** — tests whether a complete 16×16×16 Sodium
   render section is hidden behind opaque terrain.
2. **Per-block mesh suppression** — an opt-in experiment that checks individual
   vanilla full-cube blocks while Sodium is building a chunk-section mesh. If
   every conservative sight-line sample to a block is blocked by another opaque
   full cube, UltraCull tells Sodium not to add that block's model geometry.

It never deletes blocks or changes world state, collision, mining, lighting,
block entities, or chunk block data.

## Compatibility

- Minecraft 1.16.5
- Fabric Loader 0.14.x or newer
- Fabric API 0.42.0+1.16
- Sodium `mc1.16.3-0.1.0` (the old 0.1.0 branch/build line)
- Sodium `mc1.16.5-0.2.0`

The addon has version-specific optional hooks for Sodium's `updateGraph(...)`
(0.1.0) and `update(...)` (0.2.0). Both releases share the
`BlockRenderer.renderModel(...)` entry point used during block mesh generation.

## Controls

| Key | Action |
|---|---|
| **O** | Enable / disable section culling |
| **P** | Cycle quality: Fast → Balanced → Precise |
| **H** | Show / hide the live stats HUD |
| **B** | Enable / disable experimental per-block mesh suppression |

Per-block mesh suppression is **off by default**. Try it in a copied world
before using it in a main save.

## Per-block mesh suppression

- Runs on Sodium's mesh-build worker thread, at the shared block-model render
  entry point.
- Uses a voxel DDA ray traversal between the camera eye and sample points on
  the target block's camera-facing faces.
- Fast / Balanced / Precise modes use 5 / 9 / 25 samples per tested face.
- Each section mesh build has a bounded budget of 1536 / 3072 / 6144 rays
  respectively. A candidate that exceeds the budget is rendered normally.
- Ray traversal is limited to 64 voxel steps and fails open on any unknown or
  out-of-snapshot access.
- Only vanilla (`minecraft:`) opaque full-cube model blocks are eligible. Blocks
  with block entities, fluids, partial shapes, transparent states, or modded
  namespaces remain on Sodium's normal path.
- The camera position and quality are captured once per mesh build. A generation
  guard stops stale worker builds from making further culling decisions after a
  camera/world refresh.
- Camera position changes are tracked by block coordinate. Looking around in
  place does not trigger mesh rebuilds because geometric occlusion from a fixed
  eye position does not depend on yaw or pitch.
- Previously affected sections are queued for rebuild when the camera moves,
  the feature is toggled, quality changes, blocks change, or an occluding chunk
  unloads.

### Important limitations

This is **camera-dependent mesh generation**, not a GPU occlusion query. A block
omitted from a mesh must be restored by rebuilding that section when the camera
position or world geometry changes. That can cause temporary popping and extra
CPU work, especially while moving quickly. The feature is experimental and may
not improve FPS in every scene; mesh rebuilding itself can cost more than it
saves. Finite sampling can miss narrow openings. Keep B disabled if blocks
appear to pop or disappear incorrectly.

## DeftFastMath helper integration

The uploaded archive was reviewed. The safe scalar distance, AABB, and vector
helpers have been ported into `dev.mohit.ultracull.math` and used by the section
occlusion calculations. Its approximate trig lookup table was not substituted
for Minecraft's camera math, and its empty mixins / hard-coded entity and chunk
range policies were not merged. See [DEFTFASTMATH-AUDIT.md](DEFTFASTMATH-AUDIT.md).

These small helper methods improve code reuse; they are not evidence of an FPS
increase by themselves.

## Build and install

The GitHub Actions workflow uses Java 17 and Gradle 8.7, runs
`gradle --no-daemon clean build verifyDda`, and uploads the remapped mod JAR as
a 14-day artifact. Open the repository's Actions tab, select the latest green
**Build UltraCull** run, and download its artifact ZIP. The ZIP contains the
installable mod JAR.

For local Windows builds, run `build.bat`; the output is in `build/libs/`.

## Benchmarking

No FPS gain is guaranteed. Test the same world, location, camera angle, render
distance, and graphics settings with UltraCull disabled and enabled. Compare
average FPS and frame-time consistency, and watch the HUD counters. Keep B off
unless the block-mesh experiment improves results without visual errors.

A green CI build confirms compilation and the automated math/DDA checks. It
does not replace in-game launch and visual testing with both supported Sodium
versions.

## Sodium source references

- Sodium 0.1.0 BlockRenderer:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.3-0.1.0/src/main/java/me/jellysquid/mods/sodium/client/render/pipeline/BlockRenderer.java
- Sodium 0.2.0 BlockRenderer:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.5-0.2.0/src/main/java/me/jellysquid/mods/sodium/client/render/pipeline/BlockRenderer.java
- Sodium 0.1.0 ChunkRenderRebuildTask:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.3-0.1.0/src/main/java/me/jellysquid/mods/sodium/client/render/chunk/tasks/ChunkRenderRebuildTask.java
- Sodium 0.2.0 ChunkRenderRebuildTask:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.5-0.2.0/src/main/java/me/jellysquid/mods/sodium/client/render/chunk/tasks/ChunkRenderRebuildTask.java
