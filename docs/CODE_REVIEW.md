# Code review, 2026-11-21

Scope: the working tree of `v4` on 2026-11-21, including uncommitted changes. `src/main` (41k lines), `core`, `ui`, `src/testMod` (41k lines), Gradle files and `scripts/verify.sh`.

Method: every claim below was checked against the cited lines. Nothing was built, run or profiled. Performance findings state what the code does per tick or per call; none is a measurement. Engine behaviour (`setChanged`, `getRecipeFor`, `getAllRecipesFor`) is stated for Minecraft 1.21.1 / NeoForge 21.1.

Minor findings were dropped. Paths: `J/` = `src/main/java/org/jd/infestusfrontier/`, `C/` = `core/src/main/java/org/jd/infestusfrontier/core/`, `T/` = `src/testMod/java/org/jd/infestusfrontier/testmod/`.

## Priority order

| # | Finding | Kind |
|---|---|---|
| S1 | Unreadable-save protocol is hand-copied into 27 block entities and has drifted | Structure, data safety |
| S2 | The feature-boundary rule is not tested and is broken | Structure |
| S3 | The mod compiles without `-Werror`; static mutable state exists | Build, rules |
| P1 | Any neighbour update beside a vein discards the cached network | Performance |
| P2 | Batch organs allocate and mark dirty every working tick, and poll when blocked | Performance |
| P3 | Recipe lists are scanned on hopper inserts and Palm retries | Performance |
| P4 | Thermal Heart and Vascular Junction never idle | Performance |
| P5 | `MinePlan.steps()` regenerates the plan on every call, twice per frame per marker | Performance |
| S4 | Work budgets have five shapes; several workers have none | Structure, rules |
| S5 | Power and Vigil report stops as bare integers | Clarity |
| T1 | Test fixtures are copied across 5–13 classes | Tests |
| T2 | One GameTest class cannot be run alone; 94 of 117 batches hold one test | Tests |

The remaining findings follow in their sections.

## Structure

### S1. Unreadable-save protocol is hand-copied and has drifted

`docs/ARCHITECTURE.md` says "`Persistence` implements this". `J/foundation/Persistence.java` only decodes and encodes. Keeping the bytes, writing them back, carrying them on the item and refusing are re-typed per block entity, 35–70 lines each.

- `Optional<CompoundTag> unreadable` is declared in 27 block entities and `NetworkTopology`; `tag.merge(unreadable` appears 28 times.
- The copies disagree:
  - Steward is written over the kept bytes in `J/processing/DigestiveSacBlockEntity.java:399-403` and `J/mining/FractureJawBlockEntity.java:244-246`; only in the readable branch in `J/power/ThermalHeartBlockEntity.java:451-455` and `J/vigil/VigilNestBlockEntity.java:402-406`.
  - `J/cultivation/CultivationTissueBlockEntity.java:95` silently drops carried state that fails its check (`if (carried == null || check(carried).isPresent()) return;`). Other organs keep it as unreadable.
  - `J/freight/GulletBlockEntity.java:274-275, 307-308` reads and applies carried contents with no check argument; most other organs pass one.
- The three `SavedData` owners do not share the rule:
  - `J/logistics/NetworkTopology.java:338` refuses work while unreadable.
  - `J/ecology/TreeInfections.java` and `J/discovery/PendingCredits.java` read `unreadable` only in `load` and `save`; `request`, `advance`, `remember` and `award` keep operating. The rule says "the owner refuses every operation".
  - In both, a kept tag is lost: `load` sets `unreadable` from the kept key (`TreeInfections.java:350`, `PendingCredits.java:71`) and then overwrites it if the live list also fails (`:372`, `:79`).
- The creative-break drop exists in `BatchOrganBlock`, `ShapingPalmBlock`, `VascularJunctionBlock`, `ItemCapsuleBlock` and `ReservoirCellBlock` only (`grep playerWillDestroy`). Other organs with contents have none.

Action:
1. Add one holder to `foundation` that owns the kept tag and the four hooks (`loadAdditional`, `saveAdditional`, `collectImplicitComponents`, `applyImplicitComponents`). Delegate from every block entity.
2. Decide once whether side keys such as the steward sit inside or outside the kept bytes.
3. Add a `SavedData` variant. Never replace an existing kept tag.
4. Owner decision: either `TreeInfections` and `PendingCredits` refuse while unreadable, or ARCHITECTURE states the exception.

### S2. The feature-boundary rule is not tested and is broken

ARCHITECTURE: "Other features reach it only through its `api` package, a capability or an event" and "`ArchitectureTest` checks these rules". `src/test/java/.../ArchitectureTest.java` has four rules: cycles, api direction, client code, block-entity visibility. None limits what one feature imports from another.

- `J/logistics/GraftItem.java` is imported by `J/control/ControlModule.java:18`, `J/cultivation/CultivationModule.java:28` and `J/equipment/FuelPapillaItem.java:10`. It imports `ecology.LivingSubstrateBlock` and `ecology.SubstrateStage` itself.
- Features read each other's `*Module` fields directly: 27 files outside `organ` import `organ.OrganModule` (`UNREADABLE_SAVE` alone is referenced 47 times outside its package). `storage.StorageModule` is imported by 7 files of other features, `genetics.GeneticsModule` by 6, `ecology.EcologyModule` by 5.

Action:
1. Owner decision: are public `*Module` fields API? Write the answer in ARCHITECTURE.
2. Add an ArchUnit rule that encodes it.
3. Move `GraftItem` and its substrate predicate to `ecology.api`. S1 removes most `OrganModule.UNREADABLE_SAVE` imports.

### S3. The mod compiles without `-Werror`; static mutable state exists

ENGINEERING: "The build fails on ... any compiler warning" and "Do not suppress warnings". ARCHITECTURE: "No static mutable state".

- `-Xlint:all -Werror` is set only in `core/build.gradle:25` and `ui/build.gradle:25`. The root `build.gradle` sets no compiler arguments.
- `@SuppressWarnings` in `J/foundation/render/LivingArmor.java:71`, `LivingArmorLayer.java:28`, `J/storage/ReservoirCellRecipe.java:60`.
- Static mutable state:
  - `J/foundation/render/LivingArmor.java:34-37`: two static `HashMap`s and `static boolean shared`.
  - `J/logistics/RoutingCounts.java:21`: `static long[] COUNTS`, written on live routing paths, read only by `T/RoutingWorkTests.java`.
  - `J/equipment/LivingTools.java:36`: a static `ThreadLocal<Boolean>` guard.
- `ArchitectureTest` has no rule for static state.

Action: add the compiler flags to the root build and fix what surfaces. Move `RoutingCounts` onto a level attachment. Give `LivingArmor` an instance owned by client setup. Add an ArchUnit rule for non-final or mutable static fields.

### S4. Work budgets have five shapes; several workers have none

ARCHITECTURE: "a budget per dimension under a ceiling for the whole server", `TickQuota` is the primitive, "Every limit is a named constant".

| Worker | Budget | Location |
|---|---|---|
| Power, Freight | dimension + server `TickQuota`, named | `J/power/PowerModule.java:88-93`, `J/freight/FreightModule.java:91-96` |
| Jaw cuts, Grower steps | dimension only | `J/mining/MiningModule.java:188-191, 347-350` |
| Defense scans, Palm starts | server only, literal `32` | `J/defense/DefenseModule.java:57`, `J/processing/ProcessingModule.java:358` |
| Logistics | hand-rolled counter, not `TickQuota`; literals `64`, `256`, `2048`, `8192` | `J/logistics/NetworkWork.java:7-37` |
| Tunnel Root steps, Leaching Pod layers, batch organs, plot organs, Sensor Polyp, Fuel Papilla | none | no `TickQuota` or `getData` in those classes |

`J/logistics/NetworkTopology.java` uses the literal `256` for six unrelated caches and queues (lines 86, 101, 168, 190, 284, 362) and repeats `2048` from `NetworkWork` (353-354).

Action: one `foundation` helper that takes a dimension quota and a server quota together. Replace `NetworkWork`'s counters with `TickQuota`. Name every literal. Decide which unbudgeted workers need one.

### S5. Power and Vigil report stops as bare integers

Mining reports named `Refusal` constants. Power and Vigil use numbers whose meaning lives only in `en_us.json`.

- `J/power/ThermalHeartBlockEntity.java:129`: `return unreadable.isPresent() ? 10 : driver() ? !usable() ? 1 : store.steam() < CUT_STEAM ? 7 : 0 : stop;`. `stop = <literal>` is assigned at 9 further sites. Later stages of one pulse overwrite the reason set by earlier ones.
- `J/vigil/VigilNestBlockEntity.java` passes codes as arguments and rebuilds `NestContents` positionally with eight arguments at 8 sites.
- The refusal key prefix `"infestusfrontier.refusal."` is rebuilt by hand in 7 places beside its owner `J/foundation/Refusals.java:12`: `J/mining/StructureGrowerMenu.java:134`, `WorkOrganMenu.java:152`, `TunnelRootMenu.java:217`, `TunnelRootScreen.java:132,160`, `J/genetics/DnaBankMenu.java:190`, `DnaBankScreen.java:68`.

Action: define `Refusal` constants for power and vigil in `core`, resolve one pulse to one reason by explicit priority, add named transitions to `NestContents`, and add `Refusals.key(Refusal)`.

### S6. The organ interaction rule is re-typed in every block class

ARCHITECTURE: "All organs share one interaction rule". There is no shared owner.

- `Organs.openScreen(level, pos, player).result()` in `useWithoutItem`: 22 block classes.
- `BiomassFluids.useOn` in `useItemOn`: 19 block classes.
- `getStateForPlacement` gated on `Organs.hasFoundation(context.getLevel(), ...)`: 19 sites.
- `J/organ/api/SupportedOrganBlock.java` is already a common superclass for some organs but holds only the support tick.

Action: an `OrganBlock` base in `organ.api` with the default use, placement and `setPlacedBy`; `SupportedOrganBlock` extends it.

### S7. Central lists that every new feature must edit

- `J/discovery/DiscoveryModule.java:59-199`: one lambda with 100 `output.accept(...)` calls listing every feature's items; 20 use inline fully qualified names. Nothing fails when an item is forgotten. The 8-piece armour list is written twice (`DiscoveryModule.java:184-192`, `J/equipment/EquipmentModule.java:251-259`).
- `J/processing/ProcessingModule.java`: each of nine batch organs needs a kind, four holders, a renderer line, a screen line and an entry in the capability list at `:465-474`. Omitting the last compiles and yields an organ with no capabilities.
- `J/processing/BatchOrganKind.java:19,42,74`: three positional constructors (12–14 arguments) where the same `int` position means `outputs` in one and `waterMb` in another.

Action: each module exposes an ordered item list and the tab concatenates them, with a test that every registered item is listed or explicitly retired. One `register(kind, ...)` helper for batch organs drives renderers, screens and capabilities from one list. Replace the telescoping constructors with named factories.

### S8. Copied classes

- Four Modonomicon pages are one class: `J/integration/modonomicon/OrganBatchPage.java`, `OrganGrowthPage.java`, `DnaSamplePage.java`, `GeneticConstructPage.java` (65 lines each). `diff` shows only the class name, id, recipe type and one result line differ.
- `J/ecology/WitheredFlowerBlock.java` repeats `DeadShrubBlock` (`mayPlaceOn` at `:69-70` equals `DeadShrubBlock.java:53-54` and `DeadTallPlantBlock.java:58-59`) but sits outside the sealed family, so `J/ecology/Vegetation.java:61-64` special-cases it.
- Cultivation refuses with a boolean, so the player sees no reason: `J/cultivation/SeedPouchBlockEntity.java:131` (`boolean insert`) → `SeedPouchBlock.java:89` returns `FAIL`. ENGINEERING forbids boolean refusals; `BatchOrganBlockEntity` returns `Optional<Refusal>` for the same case.

Action: one generic recipe page registered four times. Make `WitheredFlowerBlock` a permitted `DeadShrubBlock`. Return `Optional<Refusal>` from the cultivation inserts and show it.

## Performance

### P1. Any neighbour update beside a vein discards the cached network

- `J/logistics/VeinBlock.java:90-93` (`neighborChanged`) calls `LogisticsModule.routesChanged` unconditionally. So do `SeptumCrossingBlock` and `VascularStitchBlock`.
- `J/logistics/NetworkTopology.java:382-397`: `changed(pos)` invalidates the position and its six neighbours, building 51 `Node` objects per position (357 per call).
- `C/logistics/NetworkIndex.java:122-135`: `invalidate` removes every member of the affected component from the cache.

A neighbour update that changes no topology therefore forces the component (up to `MAX_CELLS`) to be rediscovered. `J/control/SensorPolypBlockEntity.java:36` writes with `UPDATE_ALL` each time its reading changes. The comment at `LogisticsModule.java:288` says only dependent components are invalidated.

Action: in `neighborChanged`, do nothing unless the changed neighbour can add or remove an endpoint; a route block's own `onPlace`/`onRemove` already calls `changed`.

### P2. Batch organs allocate and mark dirty every working tick, and poll when blocked

- `J/processing/BatchOrganBlockEntity.java:258-276`: each tick with a batch calls `OrganWork.tick` and then `setChanged()` unconditionally.
- `J/processing/api/OrganBatch.java:106-108`: `advance()` builds a new `OrganBatch`; its constructor (`:24-26`) copies the result stack and streams the by-products into a new list.
- A finished batch with a full output repeats that every tick plus `full(...)` (`:289-295`), a simulated insert per result. The existing `retry` flag is not consulted on this path.

Action: keep the promised results fixed on the block entity and advance only the counter. Try delivery of a finished batch only after an output change. Mark dirty on state changes, not every tick.

### P3. Recipe lists are scanned on hopper inserts and Palm retries

- `J/processing/BatchOrganBlockEntity.java:117-123`: `isItemValid` calls `kind.book().takes(...)`. `J/processing/BatchBook.java:74-76, 94-98` streams `getAllRecipesFor(ORGAN_BATCH)` (a list copy) on every call. `BatchBook.java:136-138` calls `getRecipeFor(RecipeType.SMELTING, ...)` with no hint, a scan of all smelting recipes. `isItemValid` runs on every simulated insert, so a blocked hopper pays this each attempt.
- `J/processing/ShapingPalmBlockEntity.java:394-421`: `begin` runs every `RETRY_TICKS = 20` and calls `PalmPlan.resolve` before checking tray room and before taking the `PALM_STARTS` quota. `J/processing/PalmPlan.java:49-50` calls `getRecipeFor(RecipeType.CRAFTING, input, level)` with no hint. A Palm with a full tray scans all crafting recipes once a second.

Action: pass the recorded recipe id as the hint (`getRecipeFor(type, input, level, id)`), check tray room first, and do not arm the timer for `TRAY_FULL`, which already has a change signal (`dirty`). Cache the per-organ recipe list keyed on the `RecipeManager` identity that `noticeReload` already tracks.

### P4. Thermal Heart and Vascular Junction never idle

- `J/power/ThermalHeartBlockEntity.java:176-191`: every non-driver core calls `setChanged()` every tick, and every 20 ticks takes a dimension and a server admission and pulses, whether or not anything can happen.
- `J/logistics/VascularJunctionBlockEntity.java:138-146`: reads the foundation block every tick before its countdown, then takes a `NetworkWork` admission before checking for an open port. Ports default to closed, so an unconfigured junction spends one shared admission every 20 ticks.

ARCHITECTURE: "Idle costs nothing".

Action: Heart — stop saving the 20-tick phase, mark dirty only when a pulse worked, back off when a pulse changes nothing. Junction — count down first and return before the admission when no port is `INTAKE` or `OUTLET`.

### P5. `MinePlan.steps()` regenerates the plan on every call

- `C/mining/MinePlan.java:67-71`: `steps()` rebuilds every step. `end()` (`:142-145`) and `C/mining/Survey.java:35-38` (`next()` = `plan.steps().get(built)`) call it to read one element.
- Client: `J/foundation/render/GhostBoxRenderer.java:58` and `:92` both call `ghosts.apply(entity)`; for a survey marker that is `J/mining/SurveyPreview.java:39`, a full rebuild in `render` and again in `getRenderBoundingBox`.
- Server: `J/mining/Minehead.java:119, 207, 224, 227`, `J/mining/StructureGrowerBlockEntity.java:265`.
- `J/mining/SurveyScreen.java:101-104` calls `plan().needs()` four times per label.

Action: cache the step list on `SurveyedTissueBlockEntity`, invalidated where `survey` is assigned, and read it from the renderer, `Minehead` and the grower.

### P6. Over-limit growers and jaws re-plan every tick; a face can lose its turn

- `J/mining/StructureGrowerBlockEntity.java:264-272`: `MineConstruction.plan(...)` runs first, then `if (!...GROWER_STEPS.take(...)) return;` with no retry delay. `J/mining/FractureJawBlockEntity.java:132-139` does the same after `judge`. Every machine over the quota repeats its full judgment next tick. Defense staggers this case (`retry = 5 + floorMod(pos.hashCode(), 20)`).
- `J/mining/TunnelRootBlockEntity.java:427-428`: `orderFace` advances `turn` when it answers. The caller `FractureJawBlockEntity.judge` (`:184`) can still refuse afterwards (unloaded, too hard, fragile, `:187-201`), and `tryCut` can return on an exhausted quota (`:139`). The face has then spent its turn without cutting.

Action: stagger the retry on a refused admission. Make `orderFace` a pure query and commit the turn after the cut.

### P7. Per-machine polling with unbounded scans

ARCHITECTURE: "Every search ... has a hard limit" and "driven by a change, not by polling".

- `J/cultivation/PlotOrganBlockEntity.java:123-131`: every plot organ retries on its own 20/40-tick timer.
- `J/cultivation/HarvestCorollaBlockEntity.java:84-85`: rolls `Block.getDrops` for each ripe crop and discards the roll when the output is full, every 40 ticks.
- `J/cultivation/PlantingProboscisBlockEntity.java:59-63, 80`: walks every slot of up to six neighbour handlers (`slot < source.getSlots()`), with no cap.
- `J/control/SensorPolypBlockEntity.java:31-60`: polls every 10 ticks; loops over all tanks and calls `calcRedstoneFromInventory` over all slots of a foreign handler, with no cap.

Action: skip the harvest scan when no output slot has room. Add named slot caps to the Proboscis and the Polyp. If polling a foreign handler is an accepted exception, state it in ARCHITECTURE.

### P8. Defense acts on a truncated scan

`J/defense/DefenseOrganBlockEntity.java:177-190`: the entity walk counts every `LivingEntity` and aborts at `Sentry.SCAN_LIMIT = 128`, then picks a target from the candidates found so far. Hostiles past the cutoff are ignored and the sentry rests. ARCHITECTURE: "Never act on a truncated search as if it were complete". No test references `SCAN_LIMIT` or `SIGHT_LIMIT`.

Action: count only `Enemy` candidates against the limit, or report a stop when the limit is hit. Add the limit test.

### P9. A Reservoir body is resolved from the world on every call

`J/storage/Reservoir.java:71-93`: `tank`, `insert` and `extract` each call `Bodies.members`, which does `hasChunkAt` and `getBlockEntity` per cell (`J/storage/Bodies.java:83-98`), up to 64 cells. A fluid `fill` calls `tank()` and then `insert`, so one transfer resolves the body several times.

Action: cache the member list on the body and drop it where the body changes, as `CapsuleTree` does.

## Tests

### T1. Fixtures are copied across test classes

871 GameTests in 77 classes. Shared rigs exist (`TestChunks`, `FreightRig`, `GalleryRig`) but most fixtures are private copies:

- `BatchOrganContents contents(...)`: 14 files, in two implementations (saved NBT versus components).
- Batch organ `load(h, item, count)` loop: 11 files, identical body.
- `static String key(Refusal)`: 7 files.
- `record Site(...)`: 7 files.
- `class MenuPlayer extends FakePlayer`: 5 files.
- The unloaded-neighbour test with its own `TicketType<ChunkPos> HOLD`: 4 files.
- `EcologyTests` is used as a helper library: 711 references from other test classes.

Action: move these into non-holder helpers beside `TestChunks`: a batch-organ helper, one `MenuPlayer`, one `Site`, one unloaded-neighbour fixture that releases its ticket in cleanup, and the `holding`/`use` helpers out of `EcologyTests`.

### T2. One GameTest class cannot be run alone; most batches hold one test

- All holders use the namespace `infestusfrontier_tests`. `build.gradle:110` hard-codes `neoforge.enabledGameTestNamespaces`. Captures have `-PcaptureOnly` (`build.gradle:42-43`); GameTests have no equivalent.
- `build/verification/full-gate.log` (2026-11-21): 117 batches, 94 of them with one test, 17 named `*_unload`.
- Chunk isolation uses hand-picked world offsets per class, with no allocator.

Action: add a `-P` property feeding the namespace filter and split holders by feature namespace (the restart tests already do this at `build.gradle:120`). Add a region allocator to `TestChunks` and merge the single-test unload batches, as `capsule_unload` already does.

### T3. Fixed-tick waits where a completion condition exists

ENGINEERING: "Wait for the completion condition, not for a padded number of ticks."

Fixed waits: `runAfterDelay` 260, `runAtTickTime` 101, `thenIdle` 118, `thenExecuteAfter` 36. Conditional: `thenWaitUntil` 322. Some fixed waits assert that nothing happened and are correct. Others wait for a positive result, for example `T/MouthTests.java:76`: `h.runAfterDelay(100, ...)` asserting "every bone arrived".

Action: convert positive-outcome waits to `thenWaitUntil(condition)`. Keep fixed idles for "nothing moves" checks and derive them from the production constant.

### T4. The capture gate compares against goldens that do not exist

`build.gradle:532-533` enables golden comparison only if `src/testMod/resources/captures/golden` is a directory. It does not exist. ENGINEERING and REVIEW both regulate "replacing a golden image".

Action: commit goldens for a stable subset, or remove the branch and the rule text.

### T5. Limits mirrored as test literals

Tests live in another package, so package-private limits are re-declared: `T/TreeInfectionTests.java:75` (`REPLACEMENTS_PER_TICK = 16`), `T/MouthTests.java:63` (`FIRST_SEND = 8`), `T/CrossingTests.java:49` (`TRANSFER = 250`). `TreeInfections.READS_PER_TICK` has no test.

Action: expose the constants and reference them; add the missing limit test.

## Checked and found sound

- `core` and `ui` have an empty classpath, enforced by `verifyBoundary`; arithmetic is checked and limits are named.
- Every world read traced in logistics, storage, freight, mining, power, vigil, defense, ecology and processing is preceded by a loaded check.
- Chunks are loaded only by `VigilTickets.validate`, within its limits.
- No Mixins, reflection or custom packets. All menus extend `OrganMenu`; no block entity is public.
- `NetworkIndex`, `TreeDiscovery`, Mouth pulses, `CapsuleTree` and the Gullet are bounded and idle at constant cost.
- Batch start is whole-or-nothing; results are fixed and saved at start.
- `scripts/verify.sh` uses `set -euo pipefail`; no test is disabled or optional.
