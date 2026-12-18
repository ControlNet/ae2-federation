# Beam Converter and Quantum Cube models in Minecraft

Both devices started as Blender studies ([the Blender refinement](refined-device-art.md)). Neither uses Blender output
any more: the Beam Converters use the artist's Blockbench models (3x3x4 drawn by Codex), and the Quantum Cube uses
Blockbench models drawn by Codex (2026-12-18), until the artist replaces them.

## Shipped behaviour

| Cable section | Converter: front width x height x length | Quantum Cube |
| --- | --- | --- |
| 1x1 | 1x1x2 | 3x3x3 |
| 2x2 | 2x2x3 | 4x4x4 |
| 3x3 | 3x3x4 | 5x5x5 |

- Converters: see [operating power](../features/operating-power.md). All six facings rotate both the chassis and the
  internal carrier. FE is exposed only by members on the rear exterior plane, on their outward rear side. Front,
  sides, internal faces and unsided queries expose no FE input. Cached old input objects reject insertion after
  rotation or removal. Rear input still fills the whole body's existing shared buffer.
- Quantum Cubes: a heavy frame of bevelled beams and corner blocks with one teal-edged socket per face, open between
  the beams so the core and the carriers show. The core has a still centre and two layers that turn opposite ways; it
  is drawn full bright, at 0.75, 1 and 1.25 of its drawn size for the three cubes. Connected ordinary and bundled cable
  carriers continue to the core centre; the cable beam renderer supplies their geometry and alarm/load style.
- Unformed Quantum Cubes and their items use a native six-face cube model with an opaque 16x16 texture.
- Each formed member draws its slice of the size's model, cached and baked into the chunk mesh; the dynamic renderer
  draws only the core and optical carriers, once per structure from its lowest member.
- Formed open devices retain neighbouring faces, transmit skylight and do not cast the old solid cuboid shadow.
  Unformed construction blocks retain normal opaque block lighting.

Construction, recipes, capacity, binding and collision semantics remain the existing solid-volume multiblock rules.
The open appearance does not make the occupied volume walk-through. Core rotation is visual and does not indicate
whether a remote Quantum partner is bound; Jade remains the source of binding status.

## Source files

- `tools/blockbench/projects/quantum_cube_{3,4,5}.bbmodel`, `quantum_cube_core.bbmodel`: the Quantum Cube, on
  `textures/block/quantum_cube/quantum_cube.png`; `quantum.png` is the unformed face.
- `tools/blockbench/export_quantum_cube_models.py`: writes `models/block/quantum_cube_{edge}_{x}{y}{z}.json` (one per
  member, by offset from the body's lowest block) and `quantum_cube_core_{centre,outer,inner}.json`. The core
  project's top-level groups name the layers.
- `tools/blockbench/export_beam_converter_models.py`: the converter models and blockstate.
- `RefinedDeviceBakedModel`, `RefinedDeviceBody`: pick each member's slice from synchronized formation state.
- `RefinedDeviceRenderer`: turning core and cable-to-core carriers, with structure-sized frustum bounds.

## Build and verification

Run from the repository root:

```sh
./gradlew :neoforge-1.21.1:build --dependency-verification=strict --console=plain
pixi run --manifest-path tools/visual/pixi.toml python tools/visual/validate_assets.py
python3 tools/dev_gametests.py \
  beamconvertershapes beamconverterlinksthroughitsfront beamconverterturnswithawrench \
  beamconverterbodysharesonebuffer beamconverterrearportseveryorientation \
  operatingpowerrunsadomain operatingpowerneedsamatchingconverter operatingpowerconvertersaddup \
  operatingpowerfeedsstatistics operatingpowergaugeholdssteady \
  quantumcubeshapes quantumcubelinksinsideitsfacecentres quantumcubepairbindswithamemorycard \
  quantumcubepairlinksacrossdimensions quantumcubepairneedsitssizeofconverter --ci
```

The orientation test covers all 18 size/facing combinations and is included in the scenario manifest.
`RefinedDeviceResourcesTest` checks that every Quantum Cube member and core layer has its model and that the
converter blockstate picks exactly one model for every state.

The development JAR is `neoforge-1.21.1/build/libs/ae2federation-0.0.10-dev.jar`.

## Real-client review

```sh
./gradlew :neoforge-1.21.1:runRefinedDeviceClient \
  -PrefinedDeviceOut=build/refined-devices-standalone --console=plain
```

This testmod-only run creates its own flat review world in `neoforge-1.21.1/run-refined-devices/`; it does not open a
player world. It constructs all three sizes with real ordinary/2x2/3x3 cable connections, vertical converters and
unformed blocks. It also captures native inventory icons and first-person held items for both blocks,
plus a formed 2x2x3 converter (`converter-large`). The largest bodies straddle a chunk boundary. The review world
switches operating power off, so its domains run without FE.
The first run removes/replaces a Quantum member and reloads resources. Running the same command again reopens the
saved world and captures it without rebuilding. Expect `REFINED_DEVICE_SCENE_OK`, automatic exit and screenshots in
`first-run/` or `reopened/`. The run fails if the final server-side formation check did not pass.

Both the first run and saved-world reopen reported `REFINED_DEVICE_SCENE_OK` and exited successfully.
The review uses native Minecraft rendering without external shaders. Third-party shader-pack rendering and large
installations have not been profiled as part of this change.

## Re-export the models

```sh
python3 tools/blockbench/export_quantum_cube_models.py
python3 tools/blockbench/export_beam_converter_models.py
```

Expect "Exported 219 Quantum Cube models." and "Exported 50 Beam Converter models and 96 multipart cases.";
`tools/visual/validate_assets.py` fails if the checked-in models are stale.
