# Neo ECO 21.3 (2026-12-17)

The weekly "Newest modpacks" run failed for NAST from 2026-11-29: NAST 2.2.3 ships Neo ECO 21.3.0, released 2026-11-25.
21.3.0 moved most classes outside `api` to `cn.dancingsnow.neoecoae.grid.*`. Our adapters then stopped matching.

## What players saw

- Batches through Federation were gone: crafting 256 times with a crafting system on another network took over 2400 ticks
  instead of about 160. `ECOFastPathDispatchProvider.Preparation` is in `api`, but the type of its
  `statefulCalculator` component moved, so our constructor call threw a `LinkageError`, which means "no batch".
- The CPU was unknown: after a cancelled job, late outputs stayed owed instead of reaching the consumer's storage.

## What we do now

- `NeoEcoCraftingCpus` recognises the CPU class of 21.3 (`grid.crafting.execution.cpu.ECOCraftingCPU`) and of 21.2
  (`crafting.execution.ECOCraftingCPU`), each with its own Direct class. The threading core's class kept its name;
  `getCpus`'s component type tells the version.
- `NeoEcoBatchingDirect` copies a `Preparation` through its record components, as our Data Energistics plugin does, so
  one class links against both versions.
- 21.3's `ECOCraftingJobLifecycle.isTerminated` forgets an ended job at the end of the tick, unless a worker or a save held
  it. It is no proof later. Instead: the core is formed, no slot has `deferredInit` state, and no CPU in `getCpus` has
  the job's link. Every running job is in one of those two places (`ECOComputationThreadingCoreBlockEntity`).
- Build: `addonApi` has 21.3.1 and `neoEco212Api` has 21.2.15; one configuration would keep only one version.

## Comparing two versions of an add-on

Compare `javap -s` output with full package names. A comparison that drops the packages hides exactly this kind of
break. A public `api` class can still have a moved type in its signature.

## Still failing on NAST 2.2.3, not ours

- `adaptiveupgradeinplace`: Data Energistics 3.4.0 (DataEnergistics#431, closed as completed; no newer file on CurseForge on
  2026-12-17).
- `aelisplannercycle`: the pack no longer contains Applied Enhancements, and the profile still runs its test.

## Pins

`neoecoae` and `neoecoae-advanced-ae` run 21.3.1. 21.2 stays covered by `neoecoae-21.2.0`, `neoecoprototype`,
`addons-all`, `useless-mod-addons` (21.2.15) and `nast` (21.2.9). 21.3 needs AE2 Lightning Tech 2.1.4-beta3 or newer.

```bash
python3 tools/compat_run.py --accept-eula neoecoae neoecoae-21.2.0 neoecoae-advanced-ae neoecoprototype -j 4
```
