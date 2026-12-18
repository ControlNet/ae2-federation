# Production Compatibility Runs

These runs put AE2 Federation's built jar into a production NeoForge 1.21.1 server next to other mods. They then check
that Federation's features still work there. They complement the [pinned matrix](matrix.md): that matrix qualifies
single capability paths with the development test mod, and these runs cover whole addon sets and modpacks. No optional
mod is bundled with AE2 Federation, and no third-party jar is committed or uploaded as a CI artifact.

## How a run works

`tools/compat_run.py` reads a profile from `tests/compat/profiles/<name>.json`. Each profile names:

- a NeoForge version;
- optionally a modpack server zip;
- mods by their key in `tests/compat/mods.json`, each a pinned URL and SHA-512;
- the test groups to run.

The runner then:

1. assembles a fresh server directory;
2. adds AE2 Federation and the compatibility test mod (`ae2federation_compat`, built by `compatTestJar`);
3. starts the server and reads the test mod's JSON report.

NeoForge does not run GameTests in production. To work around this, the test mod registers its tests with vanilla's
GameTest API and ticks them from its own server tick handler. Then it writes the report and stops the server. The test
mod has no mixins, because the addons mix into the same AE2 classes that the development test mod does.

Tests run side by side, 32 at a time by default (`-p`). Each gets a cell of whole chunks with room around its template,
because most scenes build well past it. A test marked `@RunsAlone`, such as the solar observatory, which sets the time
of day, runs by itself. A test that fails only beside others can be run again with `-p 1`, which runs one test at a
time.

Every profile runs the `core` group:

| Test | Checks |
|---|---|
| `federationCraftable` | Every Federation device is the output of at least one recipe, after the pack's recipe scripts. |
| `storageShare` | A Storage rule shares an AE2 cell between two networks joined by Routers and Federation Cable. |
| `storageBusChest`, `storageBusTank` | The same rule shares a chest and an AE2 Sky Stone Tank of water through AE2's Storage Bus. This is the control for each mod container's variant. |
| `fluidCellShared` | The same rule shares water in an AE2 fluid cell. |
| `extractOnlyRule` | A rule without Insert lets the consumer take from the cell but refuses its store-back. |
| `remoteCrafting`, `remoteCraftingMaterials` | Pattern projection: the consumer's CPU crafts with the other network's Molecular Assembler pattern, with local or remote materials. |
| `processingThreeEndpoints` | One Federation Pattern Provider runs processing jobs through three Endpoints with Blocking mode. |
| `endpointSharedEnergy` | A claimed Endpoint powers its subnet from the Provider's network. |
| `remoteCraftingPlacedBlocks`, `remoteProcessingPlacedBlocks` | The crafting scene with AE2's own placed blocks. This is the control for each addon's variant. |
| `remoteProcessingCancel` | The consumer cancels a projected job after the push: the late output reaches the consumer's storage, the provider network keeps none, and nothing stays owed. This is the control for each addon CPU's variant. |
| `remoteProcessingDisconnected` | The Bridge is removed after the push: the pattern leaves the consumer, the output stays on the provider network, and the consumer's job keeps waiting with its debt still owed. This is the control for each addon CPU's variant. |
| `endpointLocalFurnace`, `endpointLocalPatternProviderPart` | Another network's AE2 Pattern Provider, as a block or as a cable part, touches an Endpoint's Federation face and runs the furnace job in Local mode. This is the control for each addon provider's variant. |
| `patternAccessTerminal` | After a job through an Endpoint, AE2's Pattern Access Terminal lists the Federation Pattern Provider once, with its pattern, and none of its lanes. |
| `endpointFurnace` | The Federation Pattern Provider sends cobblestone through an Endpoint into a furnace; a hopper pushes the stone back into the Endpoint. This is the control for each mod machine's variant. |
| `guideSceneCables` | Every guide scene the loaded mods can show is placed in the level; each cable's connections and per-side channel counts match AE2's own. |

Every storage test stores on the provider network, checks the consumer sees exactly that, takes some from the
consumer, and stores it back from the consumer. The consumer network has no storage of its own, so what it stores can
only go through the rule. When a rule mounts nothing, the failure names the reason the rule reports.

An addon group repeats the placed-block scene with the addon's own blocks, shares one of the addon's cells, or shares
one of the mod's containers through a Storage Bus.

In the Endpoint machine scene, the Endpoint's subnet stores the delivered input through a Storage Bus on the
machine's input side, so the input goes straight into the machine. The product comes back the way a player would
build it: through a hopper or a Create Chute under the machine, or by the machine's own auto-eject into the
Endpoint.

Cross-network crafting is tested along both of Federation's paths with the addons' own crafting machinery:

- **Pattern projection.** The consumer's CPU uses a pattern held by an addon provider on the other network: providers
  built on AE2's provider logic (Extended, Overloaded, MEGA), providers with their own logic (Advanced, Pigmee,
  Pattern Disk, Adaptive), multiblocks (ExtendedAE's Assembler Matrix, Neo ECO's crafting system), and
  OmniSequence's array, which crafts inside itself in batches. The pattern runs a real
  machine where the mod has one. With ExtendedAE-Plus' Smart Doubling on the provider, the test also checks that the
  consumer's plan really uses the scaled patterns.
- **Federation Pattern Provider and Endpoint.** Real machines from Mekanism, Create and ExtendedAE work behind an
  Endpoint and return items, fluids and chemicals into it. With ExtendedAE-Plus' Smart Doubling on the Federation Pattern Provider, its lanes' patterns carry the
  same Smart Doubling mark as the pattern in a plain AE2 Pattern Provider.
- **Addon crafting planners.** Neo ECO's planner with cycle planning on, Applied Enhancements' Aelis planner, AE
  All Pattern's routing planner, Data Energistics' Trinity planner, the Tianshu Supercomputer's Thunderbolt planner
  and the Transfinite Compute Nexus' Aelis planning each make the consumer's plan from a pattern only the provider
  network has, and the test checks the addon made it, not AE2. The cycle planners get a seed loop, one wheat seed to
  two, ordering four seeds while one is stored, which AE2's own planner cannot plan. UselessMod's Smart Doubling
  doubles a projected Advanced Alloy Furnace pattern in the consumer's plan as it does locally.
- **Addon CPUs on both paths.** A lone Quantum Computer Core, a Transfinite Compute Nexus or a Pigmee Mental Math Unit
  is the network's only CPU. Each runs jobs with its own CPU logic instead of AE2's, and each also cancels a projected
  job after the push and keeps waiting when the Bridge is removed after the push.
- **Local mode.** The Extended, Advanced, Overloaded, Pigmee, Pattern Disk, Adaptive and MEGA providers run an
  Endpoint in Local mode, as AE2's own does, and so do the cable-part forms of AE2's, ExtendedAE's and Advanced AE's
  providers.
- **Blocking modes.** ExpandedAE's Smart and Default blocking work on a Federation Pattern Provider's lanes as on a
  native provider. ExpandedAE ships only in ATM10, so `atm10` runs this test.

Some mods need setup that a player does by hand, and the tests do the same through the mod's own classes:

- A Mekanism machine or tank starts with every side disabled, and a bare Creative Energy Cube block is empty. The
  tests set the sides, as the Configurator does, and fill the cube, as the filled creative cube is when placed.
- ExtendedAE's tag and mod storage buses get their filter, as their screens set it.
- A MEGA Bulk Cell is partitioned to iron, as in the Cell Workbench.
- ExtendedAE's Circuit Slicer gets auto-export down into the Endpoint, and ExtendedAE-Plus' Smart Doubling is turned
  on, as their screens set them.

## Addon profiles

All addon profiles use NeoForge 21.1.250, AE2 19.2.18, GuideME 21.1.22 and LDLib2 2.2.45. There are three exceptions:

- `baseline` uses the build pins, AE2 19.2.17 and LDLib2 2.2.34.
- `neoforge-min` uses the same pins on NeoForge 21.1.216, the oldest NeoForge the mod declares.
- `neoecoae-21.2.0` keeps Neo ECO AE Extension 21.2.0, and LDLib2 2.2.44: Neo ECO 21.2.0's mixin into LDLib2's
  `AsyncThreadData` no longer applies on 2.2.45.

Every other addon is pinned to its newest release as of 2026-11-07. Titanium and Ender IO publish betas only, so they
get their newest beta; AE2 Lightning Tech and JEI stay on their newest stable release rather than their newer betas.
`neoecoae` and `neoecoae-advanced-ae` moved to Neo ECO 21.3.1 on 2026-12-17; the other profiles keep 21.2, whose crafting
CPU classes have other names, so both stay covered.
Data Energistics stays on 3.3.5 (owner's decision, 2026-11-07): its 3.4.0 Adaptive Pattern Provider no longer reads a
saved provider without a connector mode (3.3.5 defaulted it to input), so its upgrade item throws on every AE2 Pattern
Provider it upgrades in place. Our plugin works with both 3.3.5 and 3.4.0. Data Energistics 3.3.5's own mixin into
ExtendedAE-Plus needs an interface 1.6.4.1 removed, and UselessMod 2.4.6.5 needs Data Energistics 3.4.0, so the profiles
with Data Energistics keep ExtendedAE-Plus 1.6.3 and UselessMod 2.4.6.2.

These profiles run on every push except to master.

As the guide's examples build them, one network brings the power: in every addon crafting scene the provider network
has no energy cell and runs on the consumer's through the ME power rule, and in every addon storage scene the consumer
runs on the provider's. Only the scenes that remove the Bridge after the push keep a cell on the provider network.

| Profile | Mod versions | Mod tests | Result (2026-11-07) |
|---|---|---|---|
| `baseline`, `base-latest`, `neoforge-min` | — | core | 20/20 |
| `extendedae` | ExtendedAE 2.2.43 | crafting and processing through the Extended Pattern Provider; crafting with the Extended Molecular Assembler and with an Assembler Matrix, which also gives up and regains its recipes when a wall is broken and put back; Endpoint into a Circuit Slicer; an Endpoint in Local mode under the Extended Pattern Provider, as a block and as a part; the Bridge removed after the push; tag and mod storage buses; Infinity Cobblestone Cell | 33/33 |
| `extendedae-plus` | ExtendedAE-Plus 1.6.4.1 | the ExtendedAE group; crafting with a 4× Crafting Accelerator, and again after it moves to the provider network's CPU; processing with Smart Doubling, through projection and through an Endpoint; the Smart Doubling mark on a plain AE2 Pattern Provider, and on the consumer's patterns when Smart Doubling is switched on after the networks link; sharing a BigInteger cell; a Super Assembler Matrix on a Router serving two networks' orders at once | 41/41 |
| `extendedae-plus-aeallpattern` | ExtendedAE-Plus 1.6.4.1, AE All Pattern 0.2.8 | the ExtendedAE-Plus group, which here checks that no Smart Doubling mark is set; the AE All Pattern group | 29/29 |
| `data-energistics` | Data Energistics 3.3.5 | crafting and processing through the Adaptive Pattern Provider; crafting again after an AE2 Pattern Provider is upgraded into one in place and a provider is fitted; an Endpoint in Local mode under it; an Astronomical Observatory making Stellar Flux at night on a solar outpost's ME power, read through a Storage rule, and stopping when its power rule is off; a Federation P2P tunnel turned back into an ME P2P tunnel through its `ae2:p2p` tag; a Trinity Data Core, built from the guide's main, CPU and crafting structures, as the consumer's only CPU, its Trinity planner planning a remote pattern as often as the provider network's own plan does and its CPU running the job | 29/29 |
| `ae2-lightning-tech` | AE2 Lightning Tech 2.1.3, Thunderbolt Core 2.0.3 | crafting and processing through the Overloaded Pattern Provider, and crafting again after an AE2 Pattern Provider is upgraded into one in place; crafting through the Pigmee Pattern Provider; an Endpoint in Local mode under each; a Pigmee Mental Math Unit as the only CPU, including a cancelled job and the Bridge removed after the push; a Tianshu Supercomputer ordering from a Matter Warping Matrix on a network without storage, with a casing block broken and put back, its order planned by Thunderbolt's `thunderbolt:v2` planner | 35/35 |
| `ae2-pattern-disk` | AE2 Pattern Disk 0.9.11, AE2WTLib 19.5.1 | crafting and processing through the Pattern Disk Provider; an Endpoint in Local mode under it | 23/23 |
| `ae2-wcwt` | AE2 WCWT 1.3.11, AE2WTLib 19.5.1 | core only | 20/20 |
| `aeallpattern` | AE All Pattern 0.2.8 | its routing planner planning the seed loop with a remote pattern; planning only, since AE2's CPU stalls on its loop plans even when everything is local | 21/21 |
| `appliedenhancements` | Applied Enhancements 1.1.6 | its Aelis planner, switched on in its config, planning the seed loop with a remote pattern and an AE2 CPU running it | 21/21 |
| `neoecoae` | Neo ECO AE Extension 21.3.1 | crafting with a crafting system, with an AE2 CPU and with a computation system as the consumer's only CPU; the guide's district, with the storage and computation systems on the consumer and the crafting system on a provider with no storage, whose recipes leave and return when a casing is broken and put back; sharing a storage system's ECO cell, which also leaves and returns when a casing is broken and put back; Neo ECO's planner with cycle planning on, planning the seed loop with a remote pattern, and a computation system running it; Neo ECO's smart doubling, a computation system pushing a projected AE2 Pattern Provider's sixteen runs in fewer, scaled pushes as it does on the provider's own network, every output returned, and accepting a Federation Pattern Provider's Lane on its own network; a computation system crafting 256 times with a projected crafting system in batches, about as fast as with both networks joined into one Grid, also for an exact order; a projected Large Integrated Working Station taking its 64 crafts in one batch; the ECO - N computation group (`neoecoae-computing`) | 59/59 (2026-12-18) |
| `neoecoae-21.2.0` | Neo ECO AE Extension 21.2.0, whose `getRequestedAmount` leaves its own CPUs out (fixed in 21.2.1); LDLib2 2.2.44 | the Neo ECO group, its CPUs getting remote results only through Federation's fallback | 42/42 |
| `neoecoae-advanced-ae` | Neo ECO AE Extension 21.3.1, AdvancedAE 1.6.12, GeckoLib 4.9.3 | the AdvancedAE and Neo ECO groups together; Neo ECO's smart doubling through a projected Advanced Pattern Provider, sixteen runs in fewer, scaled pushes as on the provider's own network, every output returned | 37/37 |
| `neoecoprototype` | Neo ECO Prototype 1.4.6, Neo ECO AE Extension 21.2.15 | the Neo ECO group and its ECO - N computation group (`neoecoae-computing`); ECO - N1 on the addon's C1 structure (`neoecoprototype-computing`): its screen opening, forming with one to four communication interfaces, refusing the addon's own interfaces, linking a cable and running a program, and its compute, bandwidth and installations from L1 and energized parts; the same scenes with the addon's L1 storage, F1 crafting and C1 computation systems and L1 cells, the C1 system as the consumer's only CPU; crafting and processing through the L1 Pattern Provider, a processor order going into the L1 Processor Assembler (which since 1.3.9 takes processor recipes only); an Endpoint in Local mode under the L1 Pattern Provider, as a block and as a part; an Energized Superconductive Interface as the only power source, powering two other networks over ME power until one network's power rule is switched off; the guide's singularity mint, an L1 Singularity Cell in an L1 storage system on a network powered only by that interface, read by two districts through Storage rules, its singularities leaving both when the cell is taken out and returning when it is put back | 76/76 (2026-12-18) |
| `omnisequence` | OmniSequence: Transfinite 2.0.13, ExtendedAE, Applied Enhancements 1.1.6 | the ExtendedAE group; the Applied Enhancements group; a Transfinite Compute Nexus as the only CPU, its order planned by Aelis, including a cancelled job and the Bridge removed after the push; crafting inside a Molecular Sequence Rewrite Array; a Matter Fabrication Well's Pattern Assembly serving a remote order, whose recipe leaves and returns when a casing is broken and put back | 40/40 |
| `advanced-ae` | AdvancedAE 1.6.12, GeckoLib 4.9.3 | crafting and processing through the Advanced Pattern Provider; an Endpoint in Local mode under it, as a block and as a part; a lone Quantum Computer Core as the only CPU, including a cancelled job and the Bridge removed after the push; a formed 7x7x7 Quantum Computer on a Router running two orders at once from two other networks, one needing both in turn; the Nexus Press and the Quantum Press both made from the Engineering and Logic Presses, told apart by the middle input | 34/34 |
| `megacells` | MEGA Cells 4.11.0 | processing through the MEGA Pattern Provider; an Endpoint in Local mode under it; crafting with a MEGA 1M Crafting Storage CPU; sharing MEGA item, bulk and fluid cells | 27/27 |
| `mekanism` | Mekanism 10.7.19, Applied Mekanistics 1.6.3 | a Crusher, also as the guide builds it, its subnet powered through the Endpoint and its top switched off during a job; an Enrichment Chamber and an Energized Smelter behind two Endpoints of one Provider, turning iron ore into ingots in turn, with the Smelter's hopper taken away during a job; a Chemical Oxidizer returning a chemical, also as the guide builds it with its auto-eject off during a job and a Nutritional Liquifier returning a fluid, each both through an Endpoint and behind the other network's AE2 Pattern Provider; a Basic Bin, a Basic Fluid Tank and a Basic Chemical Tank through a Storage Bus; sharing a chemical cell; the bin and the chemical cell under a rule without Insert; an Induction Matrix behind an Energy Acceptor powering two other networks over ME power, with no energy cell, until one network's power rule is switched off | 42/42 |
| `create` | Create 6.0.10 | processing through a Millstone; Endpoint into Crushing Wheels, also as the guide builds it with the wheels stopped during a job; an Item Vault and a Fluid Tank through a Storage Bus | 25/25 |
| `storage-mods` | Sophisticated Storage 1.6.16, Functional Storage 1.5.7 | a Sophisticated Storage chest and a Functional Storage drawer through a Storage Bus | 22/22 |
| `appflux` | Applied Flux 2.1.5 | sharing FE in an FE cell; the Federation Pattern Provider's upgrade slots, as many as AE2's Pattern Provider has, taking and keeping the Induction Card and refusing a card AE2's provider refuses | 22/22 |
| `appflux-mekanism` | Applied Flux 2.1.5, Mekanism 10.7.19 | the Applied Flux group; a Flux Accessor running a Mekanism Crusher on FE shared from another network's FE cell, which stops drawing once the Storage rule is off; the Induction Card in a Federation Pattern Provider powering a Crusher touching it, and no FE sent before the card goes in; the guide's Induction Card example, a Crusher on the Provider's Endpoint with no power of its own, its job waiting until the card goes in; the card's FE reaching an energy cube beside an Endpoint across Federation Cables and a Router, and stopping once that Endpoint leaves the domain | 26/26 |
| `appflux-createaddition` | Applied Flux 2.1.5, Create 6.0.10, Create Crafts & Additions 1.7.2 | the Applied Flux group; the guide's Induction Card example with an Electric Motor beside the Provider's Endpoint turning a Millstone, its job waiting until the card goes in | 23/23 |
| `appflux-enderio` | Applied Flux 2.1.5, Ender IO 8.2.12-beta | the Applied Flux group; the guide's Induction Card example with a SAG Mill on the Provider's Endpoint, fitted with a Basic Capacitor and pushing from its bottom, its job waiting until the card goes in | 23/23 |
| `appflux-industrialforegoing` | Applied Flux 2.1.5, Industrial Foregoing 3.6.39, Titanium 4.0.52 | the Applied Flux group; the guide's Induction Card example with a Resourceful Furnace on the Provider's Endpoint, its output pushing from the bottom, its job waiting until the card goes in | 23/23 |
| `addons-all` | the mods of the profiles from `extendedae` to `omnisequence` except AE All Pattern, plus AE2 Extras, MEGA Cells, Neo ECO Prototype and AE2 Crystal Science | their groups and the ECO - N computation groups, plus AE2 Extras' 1M crafting storage and 1M cell | 153/153 (2026-12-18); ExtendedAE-Plus 1.6.3 and Data Energistics 3.3.5 here |
| `useless-mod` | UselessMod 2.4.6.5 | crafting through an Advanced Alloy Furnace, which holds the pattern and crafts it itself with no Molecular Assembler, while UselessMod's mixins wrap the consumer CPU's pushes; the guide's build, the furnace alone on a network with no storage, whose recipe leaves and returns when its pattern is taken out and put back (2026-10-08); Smart Doubling on the furnace, doubling its pattern in the consumer's plan as in the provider network's. Since 2.4.6 the furnace spends FE on crafting patterns and by default draws none from its network, so the tests fill its FE buffer each tick as a generator would, and the Smart Doubling test upgrades it to tier 3, whose buffer holds the eight crafts of one push | 24/24 |
| `useless-mod-addons` | the `addons-all` mods except MEGA Cells, Neo ECO Prototype and AE2 Crystal Science, plus AdvancedAE 1.6.12 and UselessMod 2.4.6.2, the newest that runs with Data Energistics 3.3.5 | their groups | 117/117 |
| `ae2cs` | AE2 Crystal Science 1.2.1, AE2WTLib 19.5.1 | crafting through a projected Meteorite Pattern Provider, which crafts by itself, also with no storage on the provider network and with four Overclock Cards for 64 crafts; a Resonating Pattern sending each input to its own chest through the projection, as on one Grid; a Mirror Pattern Provider offering the pattern of the AE2 Pattern Provider it is bound to; an AE2 Pattern Provider pushing into a Crystal Pulverizer that runs on the shared AE power and exports its output back; an ME Ender Emitter joining both networks into one Grid without cables, the consumer then ordering through it; an Endpoint in Local mode under the Meteorite (block and part), Basic and Resonating (block and part) Pattern Providers | 33/33 |
| `recipe-viewers` | JEI 19.64.0.455, Jade 15.10.6, AE2 JEI Integration 1.2.1 | core only, with AE2 Federation's Jade plugin loaded on the server beside AE2's own (2026-10-13) | 20/20 |

## Modpack profiles

Each modpack profile runs on the pack's own server files and NeoForge version. ATM10 and Create Ultimate Selection 2
do not ship LDLib2, so their profiles add LDLib2 2.2.45; New Age Science and Technology ships LDLib2 2.2.43 and gets
nothing added. A pack's recipe scripts and configs stay as they are. Packs are downloaded from the CurseForge CDN and
checked against their pinned SHA-512.

| Profile | Pack | NeoForge, AE2 | Groups | Result |
|---|---|---|---|---|
| `atm10` | All the Mods 10 8.5, 468 mods | 21.1.265, 19.2.18 | core, extendedae, advanced-ae, megacells, appmek, create, mekanism, sophisticated-storage, functional-storage, appflux, appflux-mekanism, appflux-createaddition, appflux-enderio, appflux-industrialforegoing, expandedae | 93/93 (2026-11-07) |
| `cus2` | Create Ultimate Selection 2 13.1.0, 333 mods | 21.1.256, 19.2.18 | core, extendedae, appmek, create, mekanism, sophisticated-storage | 61/61 (2026-11-07) |
| `nast` | New Age Science and Technology 2.2.1, 226 mods, with AE2 Lightning Tech 2.1.2-beta4, Neo ECO 21.2.9 and Data Energistics 3.3.5 | 21.1.251, 19.2.18 | core, extendedae, extendedae-plus, advanced-ae, megacells, ae2-lightning-tech, data-energistics, neoecoae, appliedenhancements, appmek, mekanism, sophisticated-storage, functional-storage, appflux, appflux-mekanism, appflux-enderio, appflux-industrialforegoing | 121/121 (2026-10-24) |

ATM10 needs about two minutes to load and 8 GB of heap. A test run takes about six minutes.

### Newest releases

Each modpack profile also names its CurseForge project (`"curseforge": {"project": 925200}`). With `--latest`, the
runner runs the profile on the pack's newest release instead of its pin, using CurseForge's public website API, which
needs no key:

1. The newest file with release type "release" for Minecraft 1.21.1 and NeoForge. Betas and alphas are skipped.
2. That file's server pack. The API marks a server pack only on its parent file (`hasServerPack`,
   `additionalServerPackFilesCount`), not on the additional file itself. So the runner takes the server pack only when
   it is the parent's one additional file, and stops with an error otherwise. It never guesses from file names.
3. The server pack is downloaded from `mediafilez.forgecdn.net`, hashed, and unpacked into the cache once per
   CurseForge file. Its zip is deleted after extraction.
4. The NeoForge version comes from the pack, because a new release can move it. The runner checks, in order:
   ServerPackCreator's `variables.txt` or `manifest.json`, a CurseForge `manifest.json`, `NEOFORGE_VERSION=` in a start
   script, `libraries/net/neoforged/neoforge/<version>`, and an installer jar's `install_profile.json`. ATM10 states
   it in `startserver.sh` and `startserver.bat`. CUS2 states it in `variables.txt`. NAST ships the installer renamed
   to `neoforge-1.21.1.jar`.

When the newest release is the pinned file, the profile is not run again; its summary row says `pinned-is-latest`.
The summary JSON's `latest` block records the pinned file, the tested file and its CurseForge file id, the NeoForge
version, and whether the pin is out of date. The CI job summary shows these in a table of their own. This run only
reports: it never changes a pin. Updating a pin stays a manual change, made with `compat_run.py pin url`.

On 2026-10-08 every profile, addon and modpack, ran again with the JAR built from `a2a20de` (SHA-256
`96a6d26e1381c65e7309e4d47e7852adee91e567562652ff836f730b23932ad7`, the same JAR as the
[cross-dimension production run](../testing/production-jar.md#cross-dimension-production-run)): 28 of 28 profiles and
876 of 876 tests passed, with the per-profile counts in the tables above.

## Findings

The first modpack runs found two bugs in AE2 Federation 0.0.4, both fixed on dev:

- **It did not load in either pack.** The mod required exactly NeoForge 21.1.250 and FML 4.0.44, so any other NeoForge
  build refused it. It now requires NeoForge 21.1.216 or newer, the oldest that LDLib2 2.2.34 supports, and FML 4.
- **Applied Flux crashed the server.** Applied Flux adds an energy distributor service to every AE2 Pattern Provider.
  The Federation Pattern Provider's lanes rejected any service they did not know, so loading a Federation Pattern
  Provider beside Applied Flux crashed the server. Lanes now leave addon services out; the Provider's owner logic
  hands them to the Provider's node once, as AE2's own Pattern Provider has them, and the Provider has the upgrade
  slots Applied Flux gives AE2's, so its Induction Card powers machines touching the Provider and, through its
  Federation face, machines touching the Endpoints it holds.

The Endpoint machine scene found one more, also fixed on dev:

- **An Endpoint could not take back chemicals.** Applied Mekanistics adds Mekanism's chemical handler to every block
  that exposes AE2's generic internal inventory, as AE2's own Pattern Provider does for its return inventory. The
  Endpoint exposed only item and fluid returns, so a Mekanism machine could not eject a chemical into it. It now
  exposes its return inventory that way on its five logistics faces.

The interaction tests found four more, all fixed on dev:

- **Addon hooks on AE2's pattern refresh skipped the Federation Pattern Provider.** Its lanes read their patterns
  themselves instead of through AE2's `updatePatterns`. So AE2 Lightning Tech's rule for overload patterns, AE All
  Pattern's aggregate expansion and ExtendedAE-Plus' Smart Doubling never applied to them. Lanes now refresh through
  AE2's own `updatePatterns`, and when an addon runs that refresh again by itself, the network sees the result at once.
  `smartDoublingEndpoint` checks this with ExtendedAE-Plus. A dev GameTest checks a dropped pattern and an addon's own
  refresh with a test-only stand-in for the addon hook.
- **Local mode accepted only block-form providers built on AE2's provider block entity.** AE2's cable-part provider
  and the providers of Advanced AE, Pigmee, Pattern Disk and Data Energistics could not run an Endpoint in Local mode.
  An Endpoint now takes as its Local provider whatever offers AE2's crafting-provider service on its grid node, block
  or part, and returns through the inventory the provider offers to the blocks around it.
- **Local returns through AE2 Lightning Tech's Overloaded provider were duplicated.** Its logic's return inventory is
  a paged view whose insert copies the stack, so a machine's two outputs arrived as three. The Endpoint now returns
  through the provider's own outward return inventory, as a machine beside it does.
- **ExpandedAE's Smart blocking was reversed on lanes.** ExpandedAE builds every provider's targets with its own
  blocking modes, but lanes built theirs with AE2's, so Smart blocking refused the same pattern and let others in.
  Lanes now build their targets through ExpandedAE's when it is loaded. `smartBlockingLane` checks Smart and Default.

The addon planner tests found three more, all fixed on dev:

- **Patterns an addon marked after linking did not reach the consumer.** A projection compared the provider's
  patterns by equality, and ExtendedAE-Plus' Smart Doubling marks newly decoded pattern objects that are equal to the
  old ones, so switching it on after the networks linked left the consumer planning with the unmarked patterns. A
  projection now takes the provider's patterns whenever they are different objects. `smartDoublingTurnedOnLater`
  checks this.
- **UselessMod's Smart Doubling skipped projected patterns.** It doubles only patterns of providers that implement
  its empty marker interface `SmartDoublingCraftingProvider`, and a projection did not. A projection now carries the
  real provider's add-on marker interfaces, those with no methods, so an add-on treats it as the real provider; pushes
  still go through the projection to the real provider. Only UselessMod, Thunderbolt and Applied Enhancements read that
  marker, and all three push through AE2's provider interface. `alloyFurnaceSmartDoubling` checks this.
- **Neo ECO's smart doubling skipped projected patterns.** A Neo ECO CPU pushes many runs of a processing pattern as
  one scaled pattern only to providers whose logic it recognises: AE2's or AdvancedAE's provider logic, or what a
  public `getLogic()` returns. A projection had neither, so its runs went one push each. A projection of a plain AE2
  Pattern Provider, a Federation Pattern Provider's Lane or an Advanced Pattern Provider now shows that logic through
  `getLogic()`; Neo ECO only reads it and still pushes through the projection, so the return ledger owes the scaled
  outputs. Other logic stays hidden, because Neo ECO pushes into AE2LT's overloaded provider and OmniSequence's batch
  providers directly. `computationSystemSmartDoubling` and `advPatternProviderSmartDoubling` check the projections
  (16 runs in 5 pushes each) and `laneSmartDoubling` a Lane.
- **A projected Neo ECO crafting system crafted one recipe at a time.** Its pattern bus takes many crafts as one batch
  only on Neo ECO's crafting fast path, which Neo ECO's CPU offers to providers that are its
  `ECOFastPathDispatchProvider`. A projection was not, so each craft went alone and held the worker's only thread for
  10 ticks: 256 crafts took about 2600 ticks instead of 92. Neo ECO's Large Integrated Working Station likewise takes
  batches only through its `ECOParallelCraftingProvider` interface, and a projected one took one craft per push. A
  projection of such a provider now has the same interface: the real provider prepares or takes the batch and the
  hand-over goes through the projection, which owes the batch's outputs. The real provider never gets the CPU's job
  id, because with one Neo ECO returns the outputs only to that job's CPU on its own network; without one they are
  stored there and the return router brings them back. Neo ECO's exact batches need the job id, so a projection does
  not offer them, and an exact order falls back to ordinary batches. `craftingSystemThroughput` checks the batches
  (256 crafts in 9 pushes, 96 ticks) against `craftingSystemThroughputJoined` (92 ticks), `craftingSystemExactOrder`
  the same with an exact order, and `largeWorkstationBatching` the workstation (64 crafts in 1 push, 108 ticks;
  joined 107). The exact order goes straight to the computation system, as Neo ECO's crafting menu sends it: through
  AE2's `submitJob`, AE2 Lightning Tech's Thunderbolt Core refuses every plan that is not AE2's own unless one of its
  CPUs takes it.

Other findings, all upstream behaviour:

- **AE2 Crystal Science 1.2.1** does not start without AE2WTLib, which its mod metadata does not list: its AE2 plugin
  loads `de.mari_023.ae2wtlib.api.gui.Icon` while it constructs. The `ae2cs` profile includes AE2WTLib.
- **AE2 Crystal Science's Resonating Pattern Provider part** throws when it is placed without a player, as AE2's
  `PartHelper.setPart` places parts: its cable bus mixin looks for a Resonating Memory Card in the placing player's
  inventory. The tests place provider parts as a player.
- **AE2 Crystal Science's Resonating Pattern** that names targets for some inputs and leaves the rest to the provider's
  sides never pushes, with or without AE2 Federation: after taking the routed inputs out, it tries each remaining
  input on the side's machine, including the ones now at zero, and a zero insert reads as "does not fit". A pattern
  whose every input has a target pushes, and `resonatingRouting` uses one.
- **Neo ECO Prototype 1.3.2** did not start without MEGA Cells, which it lists as optional, with or without AE2
  Federation: `SimplifySingularityCellItem` reads `ae2:singularity` while items register, and its `ae2` dependency has
  no load order, so its items can register before AE2's (`Trying to access unbound value: ResourceKey[minecraft:item /
  ae2:singularity]`). MEGA Cells, which it loads after, puts AE2 first, so the profile includes it. Reported as
  [reliqwq/NeoECOPrototype#6](https://github.com/reliqwq/NeoECOPrototype/issues/6), with a fix in
  [reliqwq/NeoECOPrototype#7](https://github.com/reliqwq/NeoECOPrototype/pull/7). Fixed in 1.3.3: its `ae2` and
  `neoecoae` dependencies load after them and the singularity is read on first use. The profile runs 1.3.3 without MEGA
  Cells, which boots bare (3/3) and passes.
- **AE2 Extras** (version `0`) crashes on its own with AE2: `Adding duplicate value MenuType` in AE2's menu
  registration. It also crashes without AE2 Federation, with AE2WTLib or ExtendedAE added, and on AE2 19.2.17. It boots
  inside `addons-all`, so it is tested only there. This is an upstream load-order problem.
- **Data Energistics' Adaptive Pattern Provider** takes patterns only after an AE2 Pattern Provider is fitted into its
  provider slot. Its slot count comes from the fitted providers. Its digital storage cell refused inserts even on its
  own network, so the cell is not tested.
- **MEGA Cells' Pattern Provider** accepts processing patterns only.
- **Advanced AE's providers** have their own provider logic. The test reaches them through AE2's Pattern Access
  Terminal interface.
- **AE2 Pattern Disk's provider** keeps patterns on Pattern Disks, so the test writes the pattern to a disk first.
  `meteorite_pattern_provider` has a blockstate but no registered block.
- **ExtendedAE's Assembler Matrix** takes crafting patterns only. The tests wait for it to form before fitting one.
- **Neo ECO's multiblocks** connect to cable only through their interface block. The tests wait for a storage system
  to form before fitting its cell.
- **OmniSequence's infinite crafting storage** is part of the Omni-Computation Core multiblock and forms no CPU on its
  own. Its CPU mixins apply to AE2's own CPUs, which `core` covers.
- **AE All Pattern turns off ExtendedAE-Plus' Smart Doubling.** AE All Pattern replaces AE2's `updatePatterns` outright.
  ExtendedAE-Plus marks patterns at the end of that method, so with both loaded no provider's patterns get the mark
  and no plan scales. This happens without AE2 Federation's providers too: the `extendedae-plus-aeallpattern` profile
  loads only those two mods and AE2's own Pattern Provider gets no mark. Since the two mods do not work together,
  `addons-all` leaves AE All Pattern out. It runs alone in `aeallpattern` and beside ExtendedAE-Plus in
  `extendedae-plus-aeallpattern`.
- **AE2 Lightning Tech 2.1.2** moved the Tianshu Supercomputer's Port in its guide scene from the bottom middle to the
  top middle; its guide allows either. The test builds the Supercomputer from that scene with the cable under the
  bottom middle, so it now puts the Port there itself. The first `nast` run failed on this as "refused a pattern":
  the crafting scene installed the provider's patterns before it checked the consumer's CPU, so every retry installed
  them again until the Matrix's Pattern Storage was full. The scene now checks every CPU first.
- **AE All Pattern's loop plans** wait forever on AE2's own CPU, with the inputs taken, even when the provider is on
  the same network, so `routePlannerCycle` checks the plan only. Its own tests plan without running either.
- **Data Energistics' Trinity CPU** dispatches nothing until the Trinity's crafting structure is formed, even when it
  holds no pattern: until then its Information Exchange Depot reports provider custody incomplete.
- **AE2Recursion** is **BLOCKED_LICENSE**: All Rights Reserved and obfuscated, like Recursive AE2 Pattern Provider.
- **GregTech** is deferred. GTCEu 7.0.2, the last 1.21.1 release, fails on a dedicated server (see the
  [matrix](matrix.md)), and no mature 1.21.1 GregTech pack exists yet.

## Running locally

Starting a server accepts the [Minecraft EULA](https://aka.ms/MinecraftEULA), so a run requires `--accept-eula`.
Downloads are cached in `$AE2F_COMPAT_CACHE`, which defaults to `~/.cache/ae2federation-compat`.

```bash
python3 tools/compat_run.py --list
python3 tools/compat_run.py --accept-eula --group addons -j 16   # every addon profile, about two minutes
python3 tools/compat_run.py --accept-eula --group modpacks -j 3     # every pack, about six minutes after download
python3 tools/compat_run.py --accept-eula extendedae --tests extendedae
python3 tools/compat_run.py --accept-eula -p 1 extendedae          # one test at a time
python3 tools/compat_run.py --accept-eula --bare addons-all     # the same mods without AE2 Federation
python3 tools/compat_run.py latest --group modpacks                  # each pin against the newest release
python3 tools/compat_run.py --accept-eula --latest atm10          # ATM10's newest release instead of its pin
```

A server that keeps running more than 30 seconds after writing its report is stopped; some pack mods leave threads
behind. Each run directory, including `server-console.log` and `compat-report.json`, is under
`neoforge-1.21.1/build/compat/runs/<profile>`. In CI, the `Compatibility` workflow runs one job per profile and
summarises the reports in the job summary. Modpack profiles run there on release and hotfix branches, weekly, and when
the workflow is dispatched with `modpacks`. A separate `Newest modpacks` workflow runs each modpack on its newest
release, weekly and on demand, so a pack update fails there and not in `Compatibility`. It caches nothing, frees runner
disk space only when it has a new pack to download, and leaves the pins as they are:

```bash
gh workflow run latest-modpacks.yml --ref dev
```

## Historical addon versions

The single-version profiles above are not minimum-version declarations.
[`minimum-versions.md`](minimum-versions.md#optional-addon-version-investigation-2026-10-25)
separates Federation adapter boundaries, upstream dependency/ABI problems and
historical fixture limitations. The pinned historical matrix is
[`tests/compat/version-boundaries.json`](../../tests/compat/version-boundaries.json).

```bash
python3 tools/compat_versions.py --list
python3 tools/compat_versions.py --accept-eula -j 3 -p 4 \
  advanced-1.5.0-full neoeco-21.2.0-full extended-2.2.42 plus-1.6.3 \
  --output neoforge-1.21.1/build/addon-version-check
python3 tools/compat_versions.py --accept-eula --no-build --bare \
  advanced-0.6.0 extended-2.0.1 plus-1.4.0 mega-4.0.2 \
  --output neoforge-1.21.1/build/addon-version-check-bare
```

The positive selection runs packaged production Federation and compatibility-test
JARs in ordinary dedicated servers. The bare selection removes both JARs to
attribute startup failures. `--no-build` requires the two previously built JARs.
Each case records resolved dependencies, artifact hashes, outcomes, and its
server directory. Downloads use the existing compatibility cache; worlds are
fresh experiment worlds, not user saves.

The complete historical matrix deliberately contains failing versions and loader
controls. Its expected overall exit status is **1**, not a green acceptance run.
For the positive selection above, expect **34/34**, **42/42**, **33/33** and
**41/41**, respectively, and exit **0**. For the four bare historical versions,
expect upstream startup crashes and exit **1**. A server process exiting zero
without `compat-report.json` is not a passing compatibility test.

The archived [machine-readable evidence](../../tests/compat/version-boundaries-evidence.json)
records the actual production and fixture hashes separately. Historical fixtures
span three snapshots; do not assume the latest rebuilt fixture has byte-for-byte
identity with every archived run. Each run retains its exact resolved mod tuple
and report/log hashes.

To reproduce the adjacent AdvancedAE boundary and the old ECO CPU generation:

```bash
python3 tools/compat_versions.py --accept-eula -j 2 -p 8 \
  advanced-1.1.13-full neoeco-beta4-without-new-planner-fixture \
  --output neoforge-1.21.1/build/addon-boundary-recheck
python3 tools/compat_versions.py --accept-eula --no-build --bare \
  advanced-1.1.12-matched-gecko \
  --output neoforge-1.21.1/build/addon-boundary-recheck-bare
```

The archived positive results are **34/34** and **41/41** (exit **0**).
The adjacent bare AdvancedAE control crashes on duplicate
`advanced_ae:quantum_computer` menu registration (exit **1**). ECO's omitted
planner-ownership check uses a newer test-only method; its omission is not a
claim that old ECO has a production startup failure.
