# Quantum Cube art by Codex (2026-12-18)

The owner asked for Codex designs to compare and pick. Three rounds, one Codex session (gpt-6.3-astra, medium), art
only; I wired the loader and shot each round in game with the same cameras.

- Round 1 (A truss, B chamfered ring cage, C vanes): rejected, "丑爆了，而且还有密集恐惧症". The brief's rule "every surface
  block shows geometry" (carried over from the converter) turned 5x5x5 faces into lattices and repeated sockets.
- Round 2 (slim rails, floating collars, orbit): rejected, "过于透明也有点丑，风格要参考之前已有的方块".
- Round 3: A3 closed casing (would hide the core and block light), B3 casing with windows, C3 heavy frame. The owner
  picked C3: bevelled beams about a block thick, corner blocks, one teal-edged socket per face, open between beams.
- Lessons for future art briefs: ask for solid, calm parts in the Router/Switch/converter construction; forbid lattices,
  rows of small holes and per-block repetition; one socket per face whatever the size; keep part sizes across sizes.

## Loading

- `tools/blockbench/export_quantum_cube_models.py` cuts `quantum_cube_{3,4,5}.bbmodel` (a body spans 0..16K) into
  `quantum_cube_{edge}_{x}{y}{z}` and the core project's top-level groups `centre`/`outer`/`inner` into
  `quantum_cube_core_*`. Turned elements may turn about any one axis; `export_elements` now finds the turned centre
  for any axis (converter and former output unchanged).
- `RefinedDeviceBakedModel` registers all 219 as standalone models; a Quantum member's model data is its edge and
  offset from `RefinedDeviceBody.min()`. The cube has no facing, so no rotation.
- `RefinedDeviceRenderer` draws the core layers with `ModelBlockRenderer.renderModel` on `Sheets.cutoutBlockSheet()`,
  full bright, scaled 0.75/1/1.25, outer and inner turning opposite ways about Y.
- Removed the Blender runtime path: `device_meshes/`, `refined_devices/` atlases, `RefinedDeviceAssets`,
  `RefinedDeviceMesh` (+ test), `export_refined_devices.py`, `pack_device_atlas.py`, `build_device_block_textures.py`.
  The Blender study scripts stay (old-art cleanup is deferred by the owner).

## In-game shots

`build/quantum-cube-art-check/tools/`: `shoot.sh <worktree> <label>` (guide test world on Xvfb :95), `cameras.sh`,
`variant.sh`. Use spectator mode: in creative the player falls after `/tp`, so high cameras end up at floor level.
A killed client's gradle wrapper can append "BUILD FAILED" to the next run's log; wait before reusing a log name.
