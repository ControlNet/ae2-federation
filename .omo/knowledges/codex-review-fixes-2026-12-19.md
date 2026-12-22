# Codex review of v0.0.9..dev and its fixes (2026-12-19)

One Codex review (gpt-6.3-astra, correctness only, `git diff v0.0.9..HEAD`) gave 22 findings. Each was checked
against the code before fixing; 19 were fixed on dev, #2 and #18 held for the owner, #20 declined.

## What was fixed

- Operating power: `PowerLedger.drain` compared a float sum strictly, so input equal to the use never paid
  (now within 1e-9 of the use); a plan holding an unloaded converter body (`DeviceStructure.Unknown`) was cached
  until topology changed (now re-planned once a second); converters counted input while the rule was off.
- Large domains (1000 networks): the Provider screen sent every member network and got `"{}"` from about 700;
  Provider and Endpoint indices pointed into the untrimmed networks list; target lookups re-sorted all bindings per
  target; the statistics page charted only the trimmed choices, so the all-networks totals left most networks out;
  topology cards outside the 256-member graph read "Waiting for domain status" forever.
- Crafting projection: byproducts went to a projection's remembered last pusher, rebuilt on every refresh and
  scanned per insert; now an identity map from the real provider (and its action source) to the consumer. Ended jobs
  of a consumer that always has one CPU waiting were never forgotten.
- Quantum Cube: a copy made while the partner was unloaded linked to its original (pairs now need mutual
  `boundTo`); a stale index entry could unbind a fresh binding; card binds and converter wrench turns now check
  permission for every block they write.
- Mutual Storage Bus loops: a projection reads the source drives directly, so AE2's recursion flag on the source
  `NetworkStorage` was never set and a loop counted drives twice (14 of 7). `NetworkStorageReentryMixin` wraps
  insert/extract/getAvailableStacks and answers nothing while a projection of that network runs on this thread.
- Snapshot/delta observation payloads changed layout in 0.0.10 without a registrar version bump (now "2").
- Spectators could extend bundles (NeoForge posts RightClickBlock before the spectator check); the asset validator
  checked textures only for cable models; the Quantum Cube exporter dropped a duplicate core group silently.

## Gotchas found on the way

- AE2's `Platform.hasPermissions(DimensionalBlockPos, Player)` returns false for any block outside the player's own
  level. A check on a remote block (a cube in the nether bound from the overworld) must ask that block's level:
  `level.mayInteract(player, pos)`. The first permission fix broke `quantumcubepairlinksacrossdimensions`, and its
  failure left nether chunks forced, which made `endpointacrossdimensionsunloaded` and
  `projectionnetherproviderunloaded` fail in the batch only.
- The mutual `boundTo` check compared the partner's lowest block, which moves when a cube is built out in place (3x3x3 to
  4x4x4): an enlarged pair never linked again and said its partner was not loaded. Since 2026-12-22 a cube names its
  partner by any block of the partner's body (`QuantumPairIndex.Cube.names`); GameTest
  `quantumcubepairsurvivesenlarging`. A cube cut down past its old lowest block still has to be bound again.
- LDLib2 UI scenarios: wait with `waitMs`, not `frames`, when comparing two builds. The pre-fix build drew a
  1000-network statistics page at about 2.5 fps, so 400 frames meant a minute there and a few seconds after the fix,
  and the "after" shot showed "Waiting for the server".
- `DomainFarmScene` runs in a UI scenario through a `GameTestHelper` subclass that answers `getLevel`,
  `absolutePos`, `getBounds` and `setBlock` for a plain base position (`LargeDomainScreensScenario.LevelHelper`,
  test only). The 1000-subnet domain builds in about a minute in the client's integrated server.
- Run before/after UI shots in two detached worktrees (old commit and HEAD, scenario files copied in) while the
  manifest runs in the main tree: the GameTest server loads classes from `build/classes`, so do not compile there.

## Evidence

- In game: `ui.large-domain-screens` before (433523f9) and after; `build/large-domain-review-check/*-before-after.png`
  (Provider screen, statistics totals, topology status).
- Tests: `PowerLedgerTest`, `LargeDomainChoicesTest`, `QuantumPairIndexTest`, GameTest
  `storagebusmutualloopcountsonce` (failed 14 vs 7 before the mixin), full manifest.
