# Production JAR verification

This checks the built mod JAR in a real NeoForge installation, outside `runClient` and `runGameTestServer`, with no
testmod. All files stay under the Git-ignored `build/`.

## Previous task-41 inputs

| File | Version | SHA-256 (2026-09-26 run) |
|---|---|---|
| `ae2federation-0.1.0-dev.jar` | built from the working tree, `:neoforge-1.21.1:build` | `98861f0f518cfcdafad6c929192c584337fef2680e5111a357ae941867d6d25c` |
| `appliedenergistics2-19.2.17.jar` | AE2 19.2.17 (Gradle cache) | `460d779a0609b81409907d9956de8f6f70a1b0912257e3e5c3c7e75ac9630e95` |
| `guideme-21.1.1.jar` | required by AE2 | `62229015025b7c0a741590b626b6719631f6b8a945c483ece12e7035d4fd903d` |
| `ldlib2-neoforge-1.21.1-2.2.34-all.jar` | LDLib2 2.2.34 (Gradle cache) | `5314e624e3b4258812a881b3a52886158af53886e5fb96d34919bdf0d5a374d6` |
| `neoforge-21.1.250-installer.jar` | NeoForge 21.1.250 | `0e47a91ba2139a8db4bf7627af081f7b5789b508bb039ee8dea1272b79693d60` |

The mod JAR's checksum changes with every build; record the one you test.

## World fixture

`common/src/testmod/resources/data/ae2federation_test/production/ProductionTopologyExportGameTests.java.txt` builds a
configured topology in a GameTest and exports `production_topology.nbt`, the Policy SavedData
`ae2federation_global_policies.dat` and a properties file with the relative positions. Its header explains how to run
it. Place the template at the GameTest origin's absolute position (Endpoint position minus its relative offset from the
properties file): Lane bindings store absolute Endpoint positions.

## Server

```bash
S=build/ae2f-work/prod-server
java -jar $S/neoforge-21.1.250-installer.jar --install-server $S
mkdir -p $S/mods $S/world/data $S/world/generated/ae2f_verify/structures
cp neoforge-1.21.1/build/libs/ae2federation-0.1.0-dev.jar <ae2, guideme, ldlib2 jars> $S/mods/
cp <export>/production_topology.nbt $S/world/generated/ae2f_verify/structures/
cp <export>/ae2federation_global_policies.dat $S/world/data/
echo eula=true > $S/eula.txt
printf '\n-Dmixin.debug.export=true\n' >> $S/user_jvm_args.txt
(cd $S && ./run.sh nogui)
```

Console commands: `forceload add …`, `place template ae2f_verify:production_topology <origin>`, then
`setblock <redstone> minecraft:redstone_block`, and `data get block <chest> Items` to read results. Check
`.mixin.out/class/appeng/...` for the transformed `PatternProviderLogic`, `StorageService`,
`StorageService$ProviderState` and `DelegatingMEInventory`, then `save-all flush`, `stop`, restart, and repeat.

Expected: 16 gold ingots from Grid C (Storage Policy) and 8 iron ingots produced by the Federation Pattern Provider
through Endpoint A and a real furnace; after the restart, more raw iron fed into the source ME Chest produces more
ingots; no mod ERROR lines; `stop` exits with code 0 and leaves no Java process.

## Client

An offline production client can be installed and started with `portablemc` from an isolated pixi environment, under
`Xvfb` with software GL, joining the server with `-s 127.0.0.1`. Write `onboardAccessibility:false` in `options.txt`
first or quick-play stops at the accessibility screen. Real X input can be sent with `python-xlib`'s XTEST. Right-click
the Provider for AE2's Pattern Provider screen and a Router for the Federation Domain screen.

## Result of 2026-09-26

- Server: started, placed the fixture, produced 8/8 ingots and shared 16/16 gold; after save, stop and restart it kept the
  items and produced 4 more ingots from new input. All four mixin targets were exported with Federation members. Every
  WARN/ERROR line was vanilla (offline mode, flat generator settings). Three `stop` runs exited with code 0.
- Client: joined the server, rendered the world, opened the Provider screen with the saved Pattern and the Domain screen
  (4 members, Storage Policy revision 2, Provider active, mapping panel with **Release retained**); pressing release on
  an unmapped Endpoint returned `rejected-not-retained` from the server. The client log had no ERROR lines.
- Not covered: a multi-hour session, a real player's crafting order from a terminal (the run used an Export Bus with a
  Crafting Card), and other mods.


## Task 42: terminal request, real furnace, unload and restart (2026-09-26)

This supersedes only the previous terminal/unload coverage gap. It does not claim a soak, Late/Ultra performance,
multiplayer authorization, or third-party compatibility acceptance.

Source base: `2a3f40db8cdf910568cc4ae658dac8554be1b755`, with the identity initialization and retained-binding patch in
this working tree. The tested production JAR SHA-256 is
`f4b5b7d88faf96b7bf99f2918f039880b60cfb482ba6440c14e397e533d2b562`.
The exact checksum is also stored in `.omo/evidence/task-42-production/jar-sha256.txt`; dependencies remain AE2
19.2.17, NeoForge 21.1.250, GuideME 21.1.1 and LDLib2 2.2.34, with the hashes in the previous inputs table.
Java is 21.0.12.1. The independent server is `build/ae2f-work/task42-production`; the production client is
`build/ae2f-work/prod-client`. Both load the production JAR and the three dependencies, without testmod.
The existing exported topology/Policy data supplies the fixture, not the crafting requests.

All timestamps below are Australia/Melbourne. XTEST drives a real client window on display `:77`, through the
existing local pixi environment, kept outside the repository. Mapping, order confirmation,
unmapping and release use the visible menus and their normal server packets. Console commands only position the
player, prepare/observe the fixture, control chunk loading, and save/stop. No internal crafting request or Export Bus
Crafting Card submits these two requests.

| Time | Actual action and observation |
|---|---|
| 16:36 | First terminal order: select craftable iron, quantity 8, Next, Start. The real furnace begins processing. Remove the last mapping through the Router menu while raw iron is still inside. CPU eventually finishes; terminal shows 8 iron. Explicit menu release returns `released-0`. |
| Before 16:44 | Move the remote fixture farther away using a filtered copy of the exported native structure; preserve the source chest and its 8 iron. Add 8 raw iron through the terminal. Create the new slot-0 → Endpoint-A mapping through the Router menu. |
| 16:45:47 | Second terminal order for 8 iron starts. Furnace `CookTime:72`, raw iron present; native CPU job has `remainingItemCount:8`, `startedWork:8`, final output 8 and player ID 0. See `34-second-plan.png`. |
| 16:45:53 | Remove the final mapping through the actual menu (`accepted-0-7`). The furnace still has raw iron and `CookTime:195`. Slot 0 has no lanes; binding revision 5 remains dispatched/release-pending. See `35-second-unmap-inflight.png`. |
| 16:46:07 | Remove remote force-load tickets and move the player away. Vanilla `execute unless loaded` reports `TASK42_ENDPOINT_UNLOADED`; independent `if loaded` checks report Provider and CPU loaded. CPU still waits for 8 items. |
| 16:46:25–16:47:14 | Return the player to the remote chunk, without remapping or requesting again. `TASK42_ENDPOINT_RELOADED`; binding revision 5 and Claim epoch 1 remain. Furnace reports 5 smelts and 3 raw iron; original CPU waits for 3 items. |
| 16:48:20 | Furnace reports exactly 8 smelts for this cycle, with no input/output iron left. CPU `job` is absent. |
| 16:48:45 | Two menu presses explicitly release the retained binding: `released-0`. Lane revision becomes 6, Endpoint is unclaimed at epoch 2, mappings empty, native send/return buffers empty and lock NONE. See `37-final-released.png`. |
| 16:49:08 | Source ME chest cell contains exactly 16 iron, CPU inventory empty and no job. Terminal screenshot `38-final-count.png` independently shows 16 iron (8 from each order). |
| 16:49:16 | `save-all flush`, `stop`; server exits 0. |
| 16:50–16:55 | Restart same server/world/JAR; source cell still has 16 iron, CPU job absent, Lane revision 6 unbound. Client reconnects using IPv4 and opens terminal: `45-restarted-count.png`, 16 iron. Save/stop again exits 0 at 16:55:23; client closes normally with exit 0. |

Final qualifying topology: source ME chest `(11,-59,3)`, CPU `(12,-59,3)`, Provider `(13,-59,3)` in chunk `(0,0)`;
Router `(80,-59,3)`, Endpoint A `(80,-59,4)` and real furnace `(80,-57,4)` in chunk `(5,0)`, linked by Federation
cable. The source chunk alone stays force-loaded during the unload test. Reproduce the load observations with:

```text
execute unless loaded 80 -59 4 run say TASK42_ENDPOINT_UNLOADED
execute if loaded 13 -59 3 run say TASK42_PROVIDER_LOADED
execute if loaded 12 -59 3 run say TASK42_CPU_LOADED
execute if loaded 80 -59 4 run say TASK42_ENDPOINT_RELOADED
data get block 11 -59 3
data get block 12 -59 3 job
data get block 13 -59 3
data get block 80 -59 4 endpointClaim
data get block 80 -57 4
save-all flush
stop
```

Evidence is kept under `.omo/evidence/task-42-production/`: `server-run.log`, `server-restart.log`, client logs,
seven screenshots, source HEAD/status/diff and production-source hashes, JAR hashes, process exits, XTEST input driver
and the standard-library-only template filter. These ignored files remain available in this workspace. At production verification time the source
patch was uncommitted; the production-source hash list also covers newly added files that `git diff` alone omits.
The user subsequently authorized committing and pushing the repair patch, excluding concurrent visual work.

Important failed setup attempts are retained, not counted as passes: the first attempted server start omitted the
product JAR and was terminated before fixture validation; an adjacent Endpoint chunk remained loaded because of the
source ticket, so that attempt does not prove unloading; a vanilla clone command failed and its partial remote fixture
was replaced before the qualifying cycle. Relocated exported Lane positions initially pointed to the old coordinates:
the loaded-but-absent old binding was explicitly cleared through the menu, then remapped. A UI input/teleport race
broke a source cable during setup; only that cable was restored from the fixture, preserving the chest contents.
LAN discovery attempted unsupported IPv6 on reconnect; Direct Connect to `127.0.0.1` succeeded. None of these failures
is substituted for the completed terminal/furnace/unload sequence above.

## Cross-dimension production run

Run on 2026-10-08 (timestamps UTC). It covers a Federation Pattern Provider in the overworld driving an Endpoint in the
nether over Federation P2P tunnels joined by a Quantum Network Bridge, with an overworld Endpoint at the same
coordinates. It does not claim a soak, multiplayer authorization or third-party compatibility.

| Input | Value |
|---|---|
| Source | `a2a20deb248d4af4fd9c004de4e453d54836ad17`, clean tree |
| Mod JAR | `ae2federation-0.0.5.jar` built from that commit by `:neoforge-1.21.1:build` (the `dev` version string, not the published 0.0.5), SHA-256 `96a6d26e1381c65e7309e4d47e7852adee91e567562652ff836f730b23932ad7` |
| Dependencies | AE2 19.2.17, GuideME 21.1.1, LDLib2 2.2.34 with the hashes in the inputs table; NeoForge 21.1.250; Java 21.0.12.1 |

Server and client load the same four JARs and no testmod. The client is the portablemc client described above, under
`Xvfb`, driven by XTEST. Every menu action (mapping, highlight, orders) is real client input; console commands only
position the player, add and remove `forceload` tickets, read block data and save or stop.

### Fixture

The manual GameTest `crossdimensionproductionexport` (`CrossDimensionProductionExportGameTests`) builds the scene and
writes `crossdim_overworld.nbt`, `crossdim_nether.nbt` and `crossdim.properties` next to the evidence file:

```bash
./gradlew :neoforge-1.21.1:runGameTestServer -PfederationGameTestId=crossdimensionproductionexport \
  -PfederationNativeEvidenceFile=$PWD/.omo/evidence/round82-production/export/evidence.properties
```

- Overworld: a creative cell, an ME chest with 16 cobblestone, a 1k CPU, a Federation Pattern Provider with a
  cobblestone → stone processing pattern, an ME Terminal, a Router and an Endpoint at `203, 70, 205` (the twin), and the
  P2P carrier with its Quantum Network Bridge half.
- Nether: an Endpoint at `203, 70, 205`, its subnet with an Export Bus into a real furnace (64 coal) and a hopper back
  into the Endpoint, a Router, and the carrier's other half.

Copy both templates to `world/generated/ae2f_verify/structures/`, then from the server console:

```text
forceload add 192 192 223 223
fill 196 68 196 212 76 212 minecraft:air
fill 196 68 196 212 68 212 minecraft:glass
place template ae2f_verify:crossdim_overworld 200 69 201
fill 196 69 196 212 76 212 minecraft:air replace minecraft:barrier
execute in minecraft:the_nether run forceload add 192 192 223 223
execute in minecraft:the_nether run fill 196 69 196 212 78 212 minecraft:air
execute in minecraft:the_nether run fill 196 69 196 212 69 212 minecraft:obsidian
execute in minecraft:the_nether run place template ae2f_verify:crossdim_nether 202 70 200
execute in minecraft:the_nether run fill 196 70 196 212 78 212 minecraft:air replace minecraft:barrier
```

The GameTest structure fills empty space with barrier blocks, hence the `replace minecraft:barrier` fills. The
templates keep the Endpoints' identities, so place them once per world. Player poses used: Provider
`tp verifier 202.5 69 200.2 0 3`, terminal `tp verifier 198.5 69 203.5 -90 3`, Router
`tp verifier 198.5 69 203.5 -90 -18`; the nether chunk is unloaded with
`execute in minecraft:the_nether run forceload remove 192 192 223 223`.

### Result

1. The Provider screen lists both Endpoints; the nether one reads `203, 70, 205 · Nether`. Pattern #0 is mapped to it
   with **Map #0 here**, and the return row names the Nether.
2. Highlight on the overworld twin outlines only the overworld block; for the nether Endpoint Highlight is disabled
   while the player is in the overworld.
3. A terminal order for 8 stone. After 2 smelts the nether ticket is removed and
   `execute in minecraft:the_nether unless loaded 203 70 205` confirms the unload. The CPU keeps waiting for 6, and the
   Provider screen still shows the Lane's `203, 70, 205 · Nether` return row. About 74 seconds later the ticket is added
   again and the job finishes with exactly 8 stone: furnace `RecipesUsed` stone 8, subnet chest empty.
4. The Router's Domain graph shows the overworld and nether networks through two Routers, with the nether Endpoint
   labelled `203, 70, 205 · Nether`.
5. `save-all flush`, `stop`: exit 0. After a restart on the same world the source holds 8 cobblestone and 8 stone, the
   Lane binding keeps dimension `minecraft:the_nether`, the claim keeps epoch 1 and the twin stays unclaimed.
6. A second terminal order after the restart: 16 stone and 0 cobblestone in the source, 16 furnace smelts in total.
   The final `stop` exits 0.
7. Logs: one ERROR line, from vanilla (flat generator settings), in the first server log; none after the restart or in
   the client log. The client was closed with SIGTERM on the disconnect screen after each server stop.

Missteps, kept and not counted: in the final run a scripted left click on stocked stone took 8 stone into the player's
inventory instead of opening the order screen; they were put back through the terminal and the order was placed with
a middle click. The Endpoint cards' order can differ between worlds, so read the screen before clicking a card.

Four earlier attempts each found a defect, fixed before the next run:

| Attempt | Found | Fix |
|---|---|---|
| 1 | Endpoint cards showed coordinates without the dimension; the fixture had no Routers, so an Endpoint's Domain workspace showed no domain (by design) | `0456867`, fixture `5e63946` |
| 2 | Full flow passed, but return rows and Domain-graph labels lacked the dimension | `b75467d` |
| 3 | The return row clipped the dimension name; a scripted click first mapped the twin and was undone through the menu | `cc6df41` |
| 4 | Full flow with a 9 minute unload; the unloaded Lane's return row showed an id fragment | `a2a20de` |

Known limits: the Provider screen hides the card of a mapped Endpoint whose chunk is unloaded (its `→1` count and
return row remain); the fixture is loaded with vanilla `forceload`, an operator command, and the mod loads no chunks.

Evidence (Git-ignored): `.omo/evidence/round82-production/` holds the README, timeline, 16 screenshots, server and
client logs, JAR, dependency and client hashes, source HEAD and status, the exported fixture and each attempt's notes.

## Cross-dimension production run: 0.0.7 release JAR (2026-10-15)

Run on 2026-10-15 (timestamps UTC), on the JAR built for release 0.0.7, with the same fixture and steps as the
2026-10-08 run above. It does not claim a soak, multiplayer authorization or third-party compatibility.

| Input | Value |
|---|---|
| Source | `release/v0.0.7` at `71c37d9b` (the Endpoint card fix `41f4c2bb` merged from `dev`), clean tree |
| Mod JAR | `ae2federation-0.0.7.jar` built from that commit, SHA-256 `2714b10aa50cc125ac1cb1db4c25cb5b86139382f89e52be2189592c9566335c` |
| Dependencies | AE2 19.2.17 `460d779a0609b81409907d9956de8f6f70a1b0912257e3e5c3c7e75ac9630e95`, GuideME 21.1.1 `62229015025b7c0a741590b626b6719631f6b8a945c483ece12e7035d4fd903d`, LDLib2 2.2.34 `5314e624e3b4258812a881b3a52886158af53886e5fb96d34919bdf0d5a374d6`; NeoForge 21.1.250; Java 21.0.12.1 |
| Fixture | `crossdimensionproductionexport`, placed once in a new world with the console commands above |

Server and client load the same four JARs (identical hashes) and no testmod. The client is the portablemc client
under `Xvfb`, driven by XTEST. Every menu action (mapping, orders) is real client input. Console commands only
position the player, add and remove `forceload` tickets, read block data and save or stop.

### Result

1. The Provider screen lists both Endpoints, each titled `Endpoint @ 203, 70, 205`. The nether one's second line
   reads `Network E484 · Nether`, and the overworld twin's reads `Network DDAD`. Selected, the nether Endpoint's
   details read `Endpoint @ 203, 70, 205 · Nether`. Pattern #0 is mapped to it with **Map #0 here**, and the return
   row reads `Endpoint · 203, 70, 205 · Nether`.
2. A terminal order for 8 stone (middle click on the craftable stone, amount 8, Start).
   - At the second smelt (`RecipesUsed` stone 2) the nether ticket is removed.
     `execute in minecraft:the_nether unless loaded 203 70 205` confirms the unload.
   - While the Endpoint is unloaded, the Provider screen hides its card but keeps the `→1` count and the `· Nether`
     return row.
   - About 95 seconds after the removal the ticket is added again, and within a minute the job finishes with exactly
     8 stone. The furnace reads `RecipesUsed` stone 8 and holds only coal. The subnet chest's cell is empty. The
     terminal holds 8 stone and 8 cobblestone.
3. `save-all flush`, `stop`: exit 0. After a restart on the same world:
   - the furnace still reads stone 8;
   - the Provider still shows #0 mapped to the nether Endpoint, its card reading `Network E484 · Nether`, with the
     `· Nether` return row;
   - the terminal holds 8 stone and 8 cobblestone.
4. A second terminal order after the restart: 16 stone and 0 cobblestone in the terminal, `RecipesUsed` stone 16.
5. The domain screen (from the overworld Switch) shows the overworld and nether networks in one domain, not stopped.
   The nether Endpoint is labelled `Endpoint · 203, 70, 205 · Nether`. Cable capacity and the multiblock rules leave
   this fixture working: each Switch is a single block, and the domain did not stop for capacity.
6. The final `stop` exits 0.
7. Logs: one ERROR line, from vanilla (flat generator settings, `No key layers`), in the first server log. There are
   none after the restart, none in either client session, and no exceptions.

One earlier attempt on the same day found a defect, fixed before this run:

| Attempt | JAR | Found | Fix |
|---|---|---|---|
| 1 | `e310ebdf`, SHA-256 `c6968cf73ca86fcd7824f8b5ff6567fbb24ee32a135dcf519de212a1343672e5` | The Provider screen's card for the nether Endpoint was clipped to `Endpoint @ 203, 70, 205 ·`, so the card did not name the dimension. The longer `Endpoint @ <place>` title (`18c42ddf`) did not fit the one-line title row. The details panel, return row and domain screen named it, and every other step passed. | `41f4c2bb`: the dimension moved to the card's network line (`Network E484 · Nether`) |

Missteps, kept and not counted:
- One stray right click with the camera turned opened the Provider instead of the terminal. A pointer move while no
  screen was open had turned the view, so later clicks used the item without moving the pointer.
- The client was closed with SIGTERM on the disconnect screen after each server stop, as before.

Evidence (Git-ignored): `build/release-0.0.7/` holds both attempts' screenshots (`shots/`, `shots-2/`), server and
client logs, the exported fixture and `card-before-after.png`.

## Cross-dimension production run: 0.0.9 release JAR (2026-10-26)

The release candidate at `e9311d2f4f2fb17f41f8f6f55b0a3ac6a6ec622f` passed the production run on 2026-10-26
(UTC). The binary is `ae2federation-0.0.9.jar`, SHA-256
`7afe5746f2b72279776f79b7cd4b9b1540eec0ccb934d69d7b55354f1870d4dc`.
Server and client load this identical JAR plus AE2 19.2.17, GuideME 21.1.1 and LDLib2 2.2.34, with the dependency
hashes in the 0.0.7 table above. Runtime: NeoForge 21.1.250, Java 21.0.12.1. Neither loads a testmod.

The exported 0.0.7 fixture was placed once in a fresh world at the documented coordinates. An offline client on
loopback, rendered under Xvfb and driven through XTEST, performed mapping and submitted both terminal orders.
Console commands placed and inspected the fixture, positioned the player, controlled chunk tickets and saved/stopped
the server. No console or internal API submitted a crafting request.

1. The Provider lists both Endpoints at `203, 70, 205`, distinguishing the nether endpoint by its dimension.
   Selecting pattern #0 and **Map #0 here** creates one mapping to the nether endpoint.
2. A terminal order requests 8 stone. At 05:50:19 the furnace holds cobblestone and is cooking; the nether force-load
   ticket is removed. At 05:50:33, vanilla `execute in minecraft:the_nether unless loaded 203 70 205` confirms that
   the endpoint is actually unloaded. The Provider retains its mapping count and the `Nether` return-row label.
3. The ticket is restored at 05:50:48. At 05:52:27, the furnace reports exactly 8 stone smelts, holds only coal,
   the endpoint subnet's cell is empty, the requesting chest contains 8 stone and 8 cobblestone, and the CPU has no
   job and an empty inventory. The terminal independently shows those counts.
4. `save-all flush` and `stop` exit 0. Restarting the same world and JAR preserves the inventory and endpoint mapping.
   A second terminal order requests 8 more stone without remapping.
5. At 05:55:11 the furnace reports exactly 16 stone smelts. The requesting chest and terminal contain 16 stone and
   no cobblestone; the subnet cell and CPU inventory are empty and the CPU has no job.
6. The domain screen shows the two networks across dimensions and the nether endpoint. Its Statistics page renders
   history and omits the Federation operating-power card, as required by this release's disabled operating-power rule.
7. The final save/stop also exits 0. Both qualifying server logs have no ERROR or exception lines. The client closes
   through its window-close event; the separate guide client also closes normally after compiling 32 Federation pages
   without PageCompiler warnings.

Setup failures are retained separately: the first server launch preceded copying the mod JAR and was stopped before
fixture placement (`server-setup-no-mod.log`); the client's initial quick-play attempt reached the port before the
qualifying server was ready and logged connection refused. Manual Direct Connect then succeeded. Neither setup
attempt is counted as a passing run or a mod defect.

Additional release checks passed: 791 JUnit tests, the complete 284-test manifest batch, archive tests and inspection,
visual resource validation, and no `beam_converter` or `quantum_cube` resource entry in the JAR. Release-branch CI:
[Quick correctness](https://github.com/ControlNet/ae2-federation/actions/runs/40276089846),
[Compatibility (34 profiles)](https://github.com/ControlNet/ae2-federation/actions/runs/40276089725), and
[Playthrough](https://github.com/ControlNet/ae2-federation/actions/runs/40276089793), all successful on `e9311d2f`.

Evidence (Git-ignored): `build/release-0.0.9/` in the primary workspace contains `inputs.json`, the tested JAR,
server/client logs, build and GameTest logs, guide log, copied fixture, input driver and screenshots. This run covers
the described production flow; it is not a soak or a full modpack playthrough.

## Cross-dimension production run: 0.0.10 release JAR (2026-12-18)

The release candidate `release/v0.0.10` at `585ff5c6` passed the production run on 2026-12-18 (UTC). The binary is
`ae2federation-0.0.10.jar`, SHA-256 `dafa76db3de088fb1526320caa0e35e23aa5633a5feeffeae3fb3a2087c79c4e`. Server and
client load this JAR plus AE2 19.2.17, GuideME 21.1.1 and LDLib2 2.2.34, with the dependency hashes in the 0.0.7
table above. Runtime: NeoForge 21.1.250, Java 21.0.12.1. Neither loads a testmod.

The server started from the 0.0.9 run's install, including its `config/ae2federation-server.toml`, which has no
`[power]` section. The 0.0.7 fixture was placed once in a fresh world at the documented coordinates. An offline client
on loopback, rendered under Xvfb and driven through XTEST, did the mapping and both terminal orders. Console commands
placed and inspected the fixture, moved the player, controlled chunk tickets, changed the config between runs and
saved or stopped the server.

1. Upgrade: on first start the server added `[power]` to the old config with `requireOperatingPower = true`. With no
   Beam Converter, the domain screen showed the domain stopped: dark red graph, 0 links, a red Power gauge at 0 %.
2. The fixture has no FE source (AE2 makes none), so the server was stopped, `requireOperatingPower` set to `false`,
   and the rest of the run used that config. The domain then ran.
3. The Provider lists both Endpoints at `203, 70, 205`, the nether one marked `Nether`. **Map #0 here** maps pattern
   #0 to it.
4. A terminal order for 8 stone. At the second smelt (08:07:41) the nether ticket was removed; `execute in
   minecraft:the_nether unless loaded 203 70 205` confirmed the unload at 08:07:55. The CPU waited for 6 stone, and the
   Provider kept its `→1` count and the `Nether` return row. The ticket was added back at 08:08:27; the job ended by
   08:09:25 with exactly 8 smelts. The furnace holds only coal, the subnet cell is empty, the source cell holds 8
   cobblestone and 8 stone, and the CPU is idle.
5. `save-all flush` and `stop`. After a restart on the same world the mapping and the stock were unchanged. A second
   order for 8 stone, with no remapping, ended at 08:12:36 with 16 smelts in total: 16 stone and no cobblestone in the
   source, an empty subnet cell and an idle CPU.
6. The domain screen shows both networks across dimensions and the nether Endpoint. The statistics page shows history
   across the restart and greys out the Federation power card while the rule is off.
7. The final `stop` exited 0. The three server logs and the client logs have no ERROR or exception lines. A separate
   guide client compiled all 34 Federation pages without PageCompiler warnings.

Other release checks passed: the strict build with 829 JUnit tests, the 337-test manifest batch, the release archive
tests and inspection, and visual resource validation. Unlike 0.0.9, this JAR includes the Beam Converter and Quantum
Cube.

Evidence (Git-ignored): `build/release-0.0.10/` in the primary workspace holds the tested JAR, server, client and guide
logs, the fixture copy, the input driver and the screenshots. This run covers the production flow above; it is not a
soak or a full modpack playthrough.
