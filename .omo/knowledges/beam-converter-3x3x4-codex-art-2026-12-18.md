# 3x3x4 Beam Converter: Codex art and the 1 + N length rule (2026-12-18)

## Owner decisions

- Converter length is 1 + N: a one-block converter body at the rear plus a head as long as the front is wide
  (1x1x2, 2x2x3, 3x3x4). `CableCrossSection.converterLength()` is now `1 + wide` for every section, so the unbuilt
  1x2/1x3/2x3 are 3/4/4 long. 3x3x6 no longer forms (`beamconvertershapes` checks it, 12 assertions).
- The 3x3x4 art is drawn by Codex (gpt-6.3-astra, medium effort, art only) until the artist replaces it. The owner
  asked to see renders before anything was implemented.
- Back face rule from the artist's 1x1 and 2x2: one FE socket per block of the back, all the same size, joined by
  magenta links. A big central ring was rejected.

## How it loads

- `tools/blockbench/projects/huge_beam_converter.bbmodel` (x, y -16..32, z -16..48, 128-px sheet
  `huge_beam_converter.png`). `export_beam_converter_models.py` cuts it into 36 slices
  `block/beam_converter_huge_{x}{y}{layer}` and refuses any exported element outside -16..32.
- A 3x3x4 corner has the same connections as a 2x2x3 member, so no blockstate can pick its slice.
  `RefinedDeviceBakedModel` registers the slices as standalone models (`ModelEvent.RegisterAdditional`), finds the
  member's place from `RefinedDeviceBody`, and turns the slice's quads to the body's facing with
  `QuadTransformers.applying(BlockModelRotation...blockCenterToCorner())`, fixing each quad's direction with
  `rotateTransform`. Rotations match the blockstate's x/y rotations (south 0/0, west 0/90, north 0/180, east 0/270,
  up 90/0, down 270/0).
- The Blender `laser-3` mesh and its export are gone; only the Quantum Cube still uses Blender meshes.

## Iterations (renders in build/converter-3x3-check/)

1. 3x3x6, a scaled-up 2x2 look (rejected: "2x2拉伸").
2. 3x3x6 redesign with a Beam Former style front grille (direction kept).
3. 3x3x4 after the length rule.
4. Texture consistency pass: Codex compared palettes and pixel patterns with the 2x2 and copied its pixels
   (`build/converter-3x3-art/consistency.md`).
5. Back face: nine equal sockets. Accepted ("这个不错，先用这个").

Tools: `build/converter-3x3-check/tools/shoot.sh` (fixed views), `orbit.sh` + `gif.py` (48-frame orbit of the three
sizes), `compare.py` (side-by-side sheets), on Xvfb :95 with a copy of the guidetest save.

## Checks

Strict `:neoforge-1.21.1:check :build`, all unit tests, `validate_assets.py`, the six converter GameTests and the
full manifest (337/337) passed before commit.
