# Trinity Data Core CPU lifecycle adapter (2026-12-20)

`compat/data_energistics/DataEnergisticsCraftingCpus` (+ `DataEnergisticsCraftingCpusDirect`,
`DataEnergistics335CraftingCpusDirect`) makes Trinity jobs watched by core position and crafting id instead of
"unknown CPU". Test: `DataEnergisticsCompatGameTests.trinityDataCoreRetirement` (group `data-energistics`).

## What Data Energistics does (read from 3.3.5 and 3.4.0 bytecode, same in both)
- A core's `TrinityDataCoreCraftingRuntime` publishes a reserved coordinator CPU (number 0, never busy, no job) plus
  one `TrinityDataCoreVirtualCpu` worker per busy job. `submitJob` on the coordinator makes a new worker.
- `setPaused(true)` keeps `retainedWorkers` but publishes an empty CPU list. `onLoad` and `onChunkUnloaded` always
  pause, so the Trinity vanishes from the Grid CPU list after every load until its access lease binds, not only
  while unloaded. That was the trigger for the sweep's `resolveUnknown` sending late output to storage.
- Worker `isBusy` = logic has a `job`, unsettled reusable ledger, or quarantined reusable state.
- `finishJob(true)` calls `job.link.markDone()`, `finishJob(false)` and `abortFailedSubmission` call
  `link.cancel()`. So the CPU-side link in `jobLinks` resolves DONE/CANCELLED in memory; the anchor matters only
  after a restart (or when the link was dropped). `finishJob(true)` with an unsettled reusable ledger returns early and
  keeps `job`.
- `hasBusyJobs()` counts retained workers that are busy and `pendingWorkerLogic` tags with a `job` (saved logic not yet
  restored; restore happens in `setLevel`/`readFromTag`).
- Removal: `onPermanentRemoval` cancels all jobs, writes the remaining runtime to `TrinityDataCoreStorageSavedData` as
  a detached snapshot and sets `cpuRemovalPrepared`. Placing the item back calls `restoreDetachedCpuRuntime`; when the
  claim fails, `cpuRecoveryQuarantined` is set and the runtime can be empty while state sits in the journal. `onLoad`
  also sets quarantine when the saved data asks for reconciliation. Hence the anchor's two private-flag guards.
- `isOnline()` is `hasActiveInformationExchangeDepot()`: not needed for custody, kept as a conservative guard.
- Private members read by reflection: CPU `host`, `logic`; logic `job`; job `link` (logic and job classes are not
  public, so the fields come from the field types). Core flags `cpuRemovalPrepared`, `cpuRecoveryQuarantined`.
  Public calls go through the Direct classes: `getWaitingFor` (BigInteger, capped), `isOnline`,
  `getCraftingRuntime().hasBusyJobs()`.
- 3.4.0 moved the core from `blockentity.trinity` to `common.blockentity.trinity`; CPU, logic, job and runtime
  classes kept their names. Gradle: `dataEnergistics340Api` (curse.maven 9449535) beside `dataEnergisticsApi` 3.3.5.

## Known limit
`hasBusyJobs` is per core: while any other job runs on the same core, an ended job whose link was lost stays
unresolved (debts held), as with Lightning Tech's pool check.

## Verification (2026-12-20)
- Before the adapter the new test failed: "The Trinity job must be watched by its core, not as an unknown CPU's;
  watched: []". Mutations of the 3.3.5 anchor: `return false` -> `end` gives null; `return true` -> "The running job has
  not ended".
- `data-energistics` (3.3.5) 30/30. A local copy with `data-energistics@3.4.0` needs `ae2wtlib@19.5.1` (3.4.0 requires
  it); there 29/30, all four Trinity tests pass, `adaptiveupgradeinplace` fails with the known 3.4.0 upstream
  `ConnectorMode.valueOf` regression (compat-newest-pins-2026-11-07.md).
- `-p 1` serial: addons-all 131/131 in 1161 s, useless-mod-addons 118/118 in 995 s. Both exceed the default 900 s
  profile timeout, so a serial run needs a local profile copy with a larger `"timeout"`.
