# Merging dev into feature/function-system (2026-12-18)

Asked by the owner ("把这个 dev branch 重新 merge 进来吧"). dev had 14 new commits since the last merge (739723b5):
the 0.0.10 release, Neo ECO 21.3 support (12889f09), Blockbench models for the Quantum Cube and the 3x3x4 Beam
Converter (refined device meshes removed), GUI scale left alone on other mods' screens, compat tests skipped when an
add-on is missing.

## Conflicts

- `NeoForgeClientEntrypoint`: the branch's `FacePlateBakedModel::bake` (ECO - N face plates) and dev's
  `RefinedDeviceBakedModel::registerSlices`; both kept.
- `docs/compatibility/production-runs.md`: dev's Neo ECO 21.3.1 pins with the branch's ECO - N groups and counts.

## ECO - N on Neo ECO 21.3

dev's `neoecoae` profile moved to Neo ECO 21.3.1, and `addonApi` now compiles against 21.3.1 with 21.2.15 beside it
(`neoEco212Api`). A class missing from 21.3.1 still compiles, from the 21.2.15 jar, so a clean build proves nothing.

- How it was checked: list every `cn/dancingsnow` class and member our compiled classes refer to (`javap -v`, constant
  pool), then look each one up in both jars with `javap -s -p`. Inherited members show up as "missing" in both jars;
  only differences between the two lists matter.
- Result: of what the ECO - N package calls, 21.3.0 moved only `NEByteFormatter`
  (`crafting.display.format` to `grid.crafting.display.format`). The controller panel called it, so opening an N
  controller on 21.3.1 crashed the client (`NoClassDefFoundError`). Server-side compat tests open the menu but never
  draw the panel, so `neoecoae` passed 59/59 with the crash in place.
- Fix: `NeoEcoBytes` picks the formatter by the loaded Neo ECO version (21.3.0 or later), each call in its own nested
  holder class so only the present one loads. No mixin targets a Neo ECO class.
- Evidence: `build/neoeco-21.3-check/n4-on-21.3.1-before-after.png` (production server and client, Neo ECO 21.3.1 +
  LDLib2 2.2.45, `run.sh start|look|shot|stop`): before, the client crash; after, the N4 screen with "0 B/s / 0 B/s".
  The same jar on 21.2.15 + Prototype 1.4.6 opens N1 normally (`build/merge-dev-check/shots/after-2026-12-18/`).

## Checks

- Unit 2261/2261 (dev removed `RefinedDeviceMeshTest`).
- GameTest manifest 414/414 (`dev_gametests.py --manifest --ci`).
- Compat, local: neoecoae (21.3.1) 59/59, neoecoprototype (21.2.15) 76/76, addons-all 153/153.
