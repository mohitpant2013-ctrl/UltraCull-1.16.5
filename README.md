# UltraCull 0.4.0 — Minecraft 1.16.5 Fabric + Sodium

UltraCull is an experimental client-side optimization addon for Minecraft 1.16.5.
It has two separate paths:

1. **Section occlusion culling** — the earlier Sodium render-list optimization.
2. **Per-block mesh suppression** — a new opt-in path that checks individual
   vanilla full-cube blocks while Sodium is building a chunk-section mesh. If
   every conservative sight-line sample to a block is blocked by another opaque
   full cube, UltraCull tells Sodium not to add that block's model geometry to
   the mesh.

It never deletes blocks or changes world state, collision, mining, lighting,
block entities, or the chunk's actual block data.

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

Per-block mesh suppression is **off by default**. Test it in a copied world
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
saves. It does not perform arbitrary per-pixel hidden-surface proof, and finite
sampling can miss narrow openings. Unknown block types and uncertain slice
bounds fail open. Keep B disabled if you notice missing terrain or stutter.

## Section-culling quality profiles

The original section-level engine remains separate and retains its quality
profiles, bounded cache, conservative sampling, and block-entity safeguards.
These settings also select the per-block sampling density and ray budget above.
FPS gains depend on the scene, CPU, GPU, Sodium version, and other mods. No fixed
FPS increase is guaranteed.

## Build

Use Java 17 and Gradle 8.7 (the output bytecode targets Java 8). On Windows, run
`build.bat` from this directory. If Gradle is installed, the script uses it; if
not, it attempts to download Gradle 8.7. The JAR should appear in `build/libs/`.

To run the standalone DDA regression checks, execute
`verification\\run-dda-tests.bat` with a JDK installed.

A source archive is not the same as a tested JAR. This authoring run has not
completed a real Fabric Loom build or launched Minecraft; see `VALIDATION.md`.

## GitHub Actions build

The repository includes `.github/workflows/build.yml`. Push to `main`, open a
pull request, or manually run **Build UltraCull** from the Actions tab. The
workflow installs Java 17 and Gradle 8.7, runs `clean build verifyDda`, and
uploads the resulting non-sources JAR as a 14-day workflow artifact. A green
workflow means the source compiled and DDA smoke checks passed; it does not
replace an in-game launch/visual test with Sodium 0.1.0 and 0.2.0.

## Upstream API references

- Sodium 0.1.0 BlockRenderer:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.3-0.1.0/src/main/java/me/jellysquid/mods/sodium/client/render/pipeline/BlockRenderer.java
- Sodium 0.2.0 BlockRenderer:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.5-0.2.0/src/main/java/me/jellysquid/mods/sodium/client/render/pipeline/BlockRenderer.java
- Sodium 0.1.0 ChunkRenderRebuildTask:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.3-0.1.0/src/main/java/me/jellysquid/mods/sodium/client/render/chunk/tasks/ChunkRenderRebuildTask.java
- Sodium 0.2.0 ChunkRenderRebuildTask:
  https://github.com/CaffeineMC/sodium-fabric/blob/mc1.16.5-0.2.0/src/main/java/me/jellysquid/mods/sodium/client/render/chunk/tasks/ChunkRenderRebuildTask.java
