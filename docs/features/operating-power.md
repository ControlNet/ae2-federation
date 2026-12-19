# Federation operating power

Status: the rule, the ME Federation Beam Converter, the power service, the red beam, the topology gauge, Jade, the
guide page and the statistics metric are implemented on `dev` (2026-10-17). Design
decisions: [operating power idea](../archive/ideas/federation-operating-power.md); plan: `.omo/plans/beam-converter.md`.
The converter's single block and its 1x1x2 body use the artist's models (2026-10-30, PR #8): the rear block
is the converter with its rear FE port, the front block the spiked emitter head that faces the cable. They are
exported by `tools/blockbench/export_beam_converter_models.py` into a multipart blockstate that tells the two apart by
their connections. The 2x2 body is the artist's 2x2x3 model (2026-11-10, PR #10): a converter layer at the rear and a
two-layer head; the exporter cuts it into twelve one-block slices that the blockstate picks by connections, and
`RefinedDeviceBakedModel` lets a member draw its slice only when its body is 2x2 (a 3x3x4 corner has the same
connections). The 3x3x4 body (2026-12-18) is a Blockbench model drawn by Codex, `huge_beam_converter.bbmodel`: a
converter layer at the rear and a three-layer head. The exporter cuts it into 36 slices, `beam_converter_huge_*`,
which no blockstate can tell apart, so `RefinedDeviceBakedModel` picks each member's slice from its place in the body
and turns it to the body's facing.
There is no creative converter (removed 2026-10-31): other mods' creative FE sources feed an ordinary one.
FE input is restricted to the formed body's rear exterior plane; side, front, interior and unsided queries expose no FE input.

## Behavior

- **Rule.** `power.requireOperatingPower` (on by default) and `power.operatingCostMultiplier` (1.0, 0 to 64) in
  `config/ae2federation-server.toml`. With the rule off no domain needs a converter and nothing is drawn.
- **Costs** (FE/t per block, times the multiplier, `OperatingPowerCosts`): Federation Cable 0.5; Router, Switch,
  Processing Endpoint and Federation Pattern Provider 2; Federation P2P tunnel and Beam Converter 0 (AE2 already
  charges the tunnel). A Beam Former block costs 0; each linked pair costs M·N × max(2, L)^1.05 AE/t once
  ([Beam Former](beam-former.md)). A formed Quantum Cube block costs 44 FE/t (22 AE/t, as AE2's bridge), linked or
  not; an unformed one costs 0 ([Quantum Cube](quantum-cube.md)).
- **Converter.** `beam_converter`: solid-cuboid devices like Router and Switch
  (`FormableDevice`), its members facing any way. The front's M x N must be a cable cross-section and the body its
  `CableCrossSection.converterLength()` long toward it (`BeamConverterShape`), of a cross-section players can build today
  (`CableCrossSection.BUILDABLE`): 1x1x2, 2x2x3, 3x3x4. A converter is one block of body at the rear plus a head as
  long as its front is wide (owner, 2026-12-18); before that it was twice the wider side, then 2x2x3 from 2026-11-10
  to fit the artist's model while 3x3 stayed 6 long. The 1x2x3, 1x3x4 and 2x3x4 sizes stay in the code but do
  not form until their bundles are buildable again (2026-10-17). The size alone gives the axis. Other shapes do not form (`WRONG_SHAPE`). Forming turns every member toward one end of the axis
  (`FormableDevice.forming`): the end most members face, else the one end touching Federation cable, else the positive
  end. A wrench (`c:tools/wrench`) on a formed body turns all members end for end with neighbour updates; they then
  vote for the new facing. An unformed block's facing is ignored, and a cable draws no joint to it. The front links Federation like a Switch face; FE enters only the rear exterior face. A formed body is
  one buffer of 16,000 FE per block: FE entering any block fills the whole body, every block's FE capability reads the
  body's total, and each block saves an equal share in its NBT, so a block broken out takes its share. Recipe
  `CEC / ELE / CEC` (Federation Cable, Energy Acceptor, Nexus Core), one per craft.
- **Matching.** A domain's converters must match its largest cable cross-section, read from its cable evidence's
  `capacityFactor` (`CableCrossSection`; a domain without bundles is 1x1), and from linked Beam Former and Quantum Cube pairs. A converter of another size joins the domain
  and supplies nothing.
- **Ledger.** Each tick a domain pools its matching converters' buffers and drains its use in proportion
  (`PowerLedger`); input that equals the use pays it, even when floating-point shares across a body add up a hair
  short. A converter counts its input only while the rule is on. It stops when they cannot pay and keeps drawing. As AE2's `EnergyService`, a new domain runs at once
  if it can pay; a stopped one runs again on its 32nd paid tick (more than 30 ticks after the change).
- **Stop.** An unpowered domain stops as one over capacity: `FederationDomainRegistry.setUnpowered`, a second stop
  cause beside `overCapacity`, read through `stopped(id)` by activation (`UNPOWERED`), diagnostics
  (`domain_unpowered`), provider targets and energy sharing.
- **Display.** Its cables draw red at the 0 %-load width. The topology turns dark red, and its corner gauge shows
  "Power", the buffer's fill and a rounded percentage: green while running, yellow while draining (the buffers lost
  more than 1 FE a block over the last 5 s, so whole-FE intake and bursty sources do not flicker it), a full red bar
  once stopped. Nothing of power is drawn while the rule is off. Jade on a converter block reads the body's "Buffer S / C FE ·
  input I FE/t", green when it matches and red when it does not. The statistics page's Federation power card charts
  the use by block group, stopped seconds, the buffer with the input in its tooltip, and each converter body
  ([statistics dashboard](statistics-dashboard.md)); it is greyed out while the rule is off.

## Server

`OperatingPowerService.tick` runs once per server tick after `FederationBindingRefresh.flushAll` and before the
services that link networks. It plans each domain (use, cross-section, converter sites and whether each body matches)
again only when the registry's `evidenceRevision` or the multiplier changes, and once a second for a domain with a
converter body it could not judge because part of it was unloaded (planning never loads a chunk); each tick then reads the converters'
buffers and input, settles the ledger, levels each body's blocks to equal shares and writes the verdict. `OperatingPowerService.reading` exposes the last tick to
the topology session and Jade; `drainSecond` hands the statistics each domain's input and converter bodies averaged
over the ticks since the last second it recorded. Ledgers are in memory, keyed by domain id; energy lives in the
converter blocks, so merges and splits pool themselves.

The GameTest server, the compat runner and the UI test client turn the rule off at start, so their domains need no
converter; the power tests and the topology showcase turn it on themselves.

## Evidence

- Unit tests: `CableCrossSectionTest`, `OperatingPowerCostsTest`, `PowerLedgerTest`, `DomainUnpoweredTest`,
  `PolicyActivationTest`, `RuleHealthTest`, `BeamConverterShapeTest`, `FederationJadeTextTest`,
  `SurvivalRecipeContractTest`, `GuidePagesContractTest`.
- GameTests (manifest): `power.converter-shapes`, `power.converter-links-through-front`,
  `power.converter-body-shares-one-buffer`, `power.runs-a-domain`,
  `power.needs-a-matching-converter`, `power.converters-add-up`, `power.statistics`.
- UI scenario `ui.mapping`: `ui-showcase-topology` (domain running on a 1x1x2 converter, gauge green) and
  `ui-showcase-topology-unpowered` (converter removed, gauge red, canvas dark red),
  `ui-showcase-statistics-fedpower` and `ui-showcase-statistics-power-off` (rule off: no gauge, card greyed out).
- Guide: the ME Federation Beam Converter page, linked from the index and Network Capacity.
