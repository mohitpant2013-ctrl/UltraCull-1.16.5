# UltraCull 0.4.1 validation notes

## Verified in GitHub Actions

- GitHub Actions run `52994719617` for commit
  `2ef2a3de12d49710b97ec2806cd2ed0983839dde` completed successfully for
  UltraCull 0.4.0.
- The real Fabric Loom 1.6.12 / Gradle 8.7 pipeline completed
  `compileJava`, `jar`, `remapJar`, `verifyDda`, and `build`.
- All 8 voxel-DDA smoke tests passed on that build.
- The remapped JAR was uploaded as GitHub Actions artifact
  `UltraCull-1.16.5-2ef2a3de12d49710b97ec2806cd2ed0983839dde`.
- The initial 0.4.0 build had one compile error in the keybinding import. It was
  corrected from `net.minecraft.client.options.KeyBinding` to
  `net.minecraft.client.option.KeyBinding`.

## 0.4.1 additions awaiting the next CI run

- Added ported distance, AABB, and vector helper classes adapted from the
  uploaded DeftFastMath source.
- The section culling engine now uses the shared distance, interpolation, and
  ray/AABB helpers.
- Added additional smoke checks for the helper routines.
- The next push workflow must pass before 0.4.1 is considered CI-verified.

## Not completed

- Minecraft has not been launched with either Sodium build.
- Visual correctness in caves, tunnels, open terrain, moving terrain, modded
  block packs, and long play sessions has not been tested.
- No FPS or CPU benchmark has been run. No performance increase is claimed
  until measured on the target hardware.

Per-block mesh suppression is experimental and off by default. Test it in a
copied world and disable it with **B** if blocks pop, disappear, or stutter.
