# Water freight: the first LINK-2 route

Design for the Overworld-to-Nether water route that ROADMAP brings forward from
LINK-2, independently reviewed before implementation. It conforms to ARCHITECTURE's freight model: a reserved batch with one
accounted owner that waits locally until both ends are loaded. Every number here
is a starting value. The guide owns the shipped costs and rates once built.

## What the player builds

Two living multiblocks, one in each dimension, linked by a tool.

| Body | Core | Parts | Job |
|---|---|---|---|
| Sender | **Rift Gullet** | one **Rift Sac**, one to three **Rift Cisterns** | Takes water in, pays for a batch, sends it |
| Receiver | **Rift Wellspring** | one **Rift Sac**, one to three **Rift Cisterns** | Holds delivered water and gives it out |

- Each part is a real block whose `facing` points at one adjacent core, as the
  Power body's chambers do. Parts store only that facing. Only the Gullet ticks.
- A core with no Rift Sac or no Cistern facing it is not an endpoint: the body is
  incomplete and does nothing. A single placed block is never a working endpoint.
- Parts join on the four horizontal sides. A core takes one Sac and up to three
  Cisterns. A second Sac on the same core counts once.
- Cistern outer faces are the water ports. On a Gullet they only accept water
  (bucket, Vascular Junction, other mods' pipes). On a Wellspring they only give
  water. Water ports work only while the body is complete.
- The Gullet core's own faces that have no part are its biomass port: biomass
  only, by bucket or biomass vein. It is open while the core is loaded and its
  save is readable, so a Gullet can be paid in before its body is finished. The
  Sac and the Wellspring core expose no port.
- The **Rift Tether** is a reusable tool. Used on a Wellspring core in the Nether
  it records that core's position. Used on a Gullet core in the Overworld it sets
  the Gullet's destination. Every other pairing is refused with a named reason;
  this route runs only from the Overworld to the Nether. The tether is not
  consumed.

## Cost (starting values)

The route requires Enderman research and processed colony materials at both ends.
An ender pearl alone makes nothing.

1. **Enderman DNA Sample:** Sampling Needle on an Enderman. Endermen spawn in the
   Overworld at night and in Nether warped forests, soul sand valleys and
   nether wastes. A DNA Bank extracts a sample for 10 research points, 150 BU and
   200 ticks. Ten samples complete the genome: 1,500 BU in total.
2. **Rift Construct** (DNA Bank, Enderman genome complete): 4 ender pearls,
   4 Membrane Sheets, 4 Bone Plates and 1,500 BU. The genome stays complete.
3. **Rift Sac** (crafting): 1 Rift Construct, 1 Organ Bud, 2 Membrane Sheets,
   2 Bone Plates, 2 gold ingots and 1 diamond.
4. **Rift Gullet** (crafting): 1 Organ Bud, 2 Bone Plates, 2 Membrane Sheets,
   2 obsidian and 1 ender pearl. **Rift Wellspring** (crafting): the same and
   1 Nether quartz, so the two grids never craft the same core.
5. **Rift Cistern** (crafting): 2 Membrane Sheets, 1 Bone Plate, 1 bucket,
   1 copper ingot and 1 ender pearl.
6. **Rift Tether** (crafting): 1 ender pearl, 1 Membrane Sheet and 2 string.

A minimal route (two cores, two Sacs, two Cisterns) costs 2 Rift Constructs,
3,000 BU of construct biomass after the genome, 12 ender pearls, 2 diamonds,
4 gold ingots, 4 obsidian, 1 Nether quartz, 2 buckets, 2 copper ingots, 20 Membrane Sheets,
18 Bone Plates and 4 Organ Buds. The tether adds 1 ender pearl, 1 Membrane
Sheet and 2 string. No ingredient comes from the End.

## Transfer accounting

The Gullet's block entity is the only owner of the water it holds and of the
batch in flight. The Wellspring's block entity is the only owner of delivered
water. No saved-data index, global inventory or second balance exists.

Gullet state, saved on the block entity and carried on its item when broken:

- `water`: 0..12,000 mB accepted through its Cistern ports;
- `tank`: a 4,000 BU biomass tank, filled by bucket or biomass vein;
- `batch`: none, or `{amount, ticks}`: water and payment already taken out of
  `water` and `tank`, and the loaded ticks it has travelled;
- `destination`: none, or a dimension and position;
- `pulse`: ticks to the next pulse, 0..20.

Wellspring state: `water`, 0..12,000 mB. It never ticks.

A loaded Gullet with a batch adds one travel tick on every tick its block entity
ticks, up to 200; this costs no budget. Every 20 loaded ticks it pulses. A pulse
is admitted from a shared budget of 8 pulses per dimension per tick under 16 for
the server; a pulse the budget refuses names "waiting for its turn" and tries
next tick. In a pulse:

1. The Gullet must stand in the Overworld, its body complete and on its
   foundation, its parts loaded. Otherwise it pauses and names the cause. Nothing
   moves.
2. Without a batch: it needs a destination, then `amount = 1,000 mB × Cisterns`
   of water and 100 BU for every 1,000 mB. It takes both at once and creates the
   batch. Missing either names the cause and takes nothing; the same refusal is
   not tried again until the Gullet's water, biomass or body changes
   (`RetryGate`).
3. With a batch that has not finished travelling, it does nothing more.
4. With a travelled batch, it asks the destination, reading nothing until each
   check passes, in order: the Nether exists; the destination position is loaded
   (`hasChunkAt`); a Wellspring core stands there; its save is readable; it
   stands on its loaded foundation, its body is complete and its part positions
   are loaded; it has room for the whole amount. Then, in one server-thread step,
   the Wellspring adds the amount and the Gullet clears its batch; both call
   `setChanged`. Any failed check keeps the batch where it is and names the
   cause; the next pulse, 20 ticks later, asks again.

Consequences:

- Water is conserved: Gullet water + batch + Wellspring water changes only by
  what ports take in or give out. No rule converts or creates water.
- A batch is delivered whole or not at all. A full destination never truncates it.
- An unloaded destination is never loaded, read or written. The batch waits in
  the Gullet. There is no offline catch-up: travel counts the Gullet's loaded
  ticks only.
- Breaking a Gullet core carries `water`, `tank`, `batch` and `destination` on
  its item. Placing it again resumes the same batch. Breaking a Wellspring core
  carries its water. Breaking a part loses nothing; the body pauses.
- Delivery is one in-memory move between two block entities. A clean stop saves
  both dimensions after the move, so a real restart keeps exactly one copy.
  Chunks also save one at a time when they unload. If the server crashes after one
  end's chunk was saved and before the other's, up to one batch per route can be
  lost or repeated, until the next autosave closes the window. This is the
  guarantee every cross-chunk block-entity transfer has in vanilla, such as a
  hopper feeding a chest across a chunk border; freight adds no receipt log.
- Retargeting a Gullet keeps its batch; the batch goes to the new destination.

## Chunks and the Vigil service

Freight never creates chunk tickets and never loads a chunk. A Gullet works only
while its own chunk ticks; a Wellspring receives only while its chunk is loaded.
To keep the Nether outpost receiving while the player is in the Overworld, the
player keeps it inside a supplied Vigil Nest territory, the existing paid
service. An unloaded destination simply waits.

## Stop reasons

The Gullet screen shows its water, biomass, the batch and its travel, the
destination and one stop line with an explanation: not in the Overworld,
incomplete body (no Sac, no Cistern, unrooted), no destination, not enough water,
not enough biomass, travelling, waiting for its turn, Nether missing, destination
unloaded, no Wellspring there, destination unreadable, destination body
incomplete or unrooted, destination full and own save unreadable. The Wellspring
screen shows its water, whether its body is complete and its own stop line.

## Nether water

The Wellspring is the Nether's only new water source and it only releases what a
Gullet delivered. No fungal production or new organ creates water. The demo
supplies the existing Nether boiler through a Wellspring and a Vascular Junction.

## Appearance

Both cores and their parts use the Power body grammar: a stepped flesh core
grows the shared section towards each grafted part, so the flesh, ribs, spine
and vessels run through the cell boundary. The Sac is a dark violet membrane
lobe with a pale rift eye; a Cistern is a broad ribbed bladder with water
windows and its port on the outer end. Each added Cistern lengthens or widens the
same body. The Vigil Nest of the outpost becomes a core of the same body: it
grows the same graft towards each Feeder and each Feeder grows the section back,
instead of a low duct.

## Tests

Pure rules (`core`): batch size, payment, conservation over many batches, whole
batches only, limits. GameTests with an Overworld Gullet and a Nether Wellspring
whose chunk the test forces and then releases:

- a batch arrives once, whole, and both ends account for the same water;
- a full Wellspring holds the batch in the Gullet until water is drawn;
- missing biomass and missing water take nothing and name the cause;
- an unloaded Wellspring is not loaded; the batch waits and arrives once after it
  loads;
- a Gullet broken with a batch in flight carries it and resumes when placed again;
  a broken part pauses the body and loses nothing;
- the Wellspring feeds the existing Nether boiler through a Vascular Junction;
- a real restart in the middle of travel, with both ends kept loaded only by
  Vigil Nests, delivers the batch once and keeps the boiler running.

## Not in this route

Other fluids, items, routes that start in the Nether or End, a stock view
(LINK-3) and player gates (LINK-1) are later work.
