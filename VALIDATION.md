# UltraCull 0.4.0 validation notes

## Checks completed

- Confirmed against the upstream Sodium source that 0.1.0 and 0.2.0 both expose
  `BlockRenderer.renderModel(...)` with the same seven logical arguments and a
  boolean return. The fifth buffer argument differs between versions, so the
  shared mixin uses a coerced reference parameter for that argument.
- Confirmed both versions call the block renderer from their chunk-section mesh
  rebuild task, and that Sodium 0.1.0 and 0.2.0 have different frame-update names
  (`updateGraph(...)` and `update(...)`).
- Compiled the new DDA, per-block mesh-culling core, and relevant Sodium mixins
  using `javac -source 8 -target 8` against lightweight API stubs. This checks
  Java syntax and the modeled signatures, not linkage against the real game jars.
- Ran the standalone voxel DDA smoke test suite: **8/8 checks passed**.
- Parsed `fabric.mod.json`, `ultracull.mixins.json`, and `en_us.json` as valid JSON.

## Not completed

- A real Fabric Loom / Gradle build. Gradle is not installed in this authoring
  environment, and the earlier Gradle distribution download attempt failed.
- A Minecraft launch with either Sodium build.
- Visual correctness checks in caves, tunnels, moving terrain, modded block
  packs, or a long play session.
- FPS or CPU benchmark. No performance improvement is claimed until measured.

No compiled JAR is included. Per-block mesh suppression is experimental and is
off by default. Use a copied world and disable it with **B** if blocks appear to
pop or disappear incorrectly.
