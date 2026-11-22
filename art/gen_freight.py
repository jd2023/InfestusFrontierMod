"""The Rift freight bodies (Rift Gullet, Rift Wellspring, Rift Sac, Rift Cistern) and the Rift Tether, Rift Construct
and Enderman DNA Sample icons; original work, no external images.

    python3 art/gen_freight.py

The same living body as the power organs (gen_power_vigil.py), so a freight endpoint is one large organ: each core is
a rooted, stepped dome of the colony's flesh hugged by two ribs. On every horizontal side a part points at it (block
states `north`..`west`) it grows the power body's graft (models power_graft_*), and every part grows the same SECTION
back as its neck. The mass, the rib astride the boundary, the spine and both flank vessels run through the cell
boundary at full width; each added Cistern lengthens or widens the body. The Enderman-derived organs show through the
flesh as violet rift membrane with pearl-teal eyes.

Working faces: a Cistern's sphincter port is its outer end. A Gullet's throat and a Wellspring's basin crown their
cores. Working state (block state `working`): a Gullet with a batch on its way, a Wellspring holding water; their rift
seams and windows are lit to full block and sky light (NeoForge per-face light).

Coordinates are vanilla model space, 0..16. Parts are drawn with their neck to the north (-Z, facing=north) and turned
by the blockstate exactly as the Java selection shapes turn (foundation.FacingShapes).
"""
import math

from gen_power_vigil import (ASSETS, IVORY, LOBE_LAYERS, LOBE_STEPS, RIFT, RIFT_EYE, SIDES, TURN, core_base, el,
                             graft_parts, item, model, neck, rib, save_json, shade, tiers)

HORIZONTAL = SIDES[:4]


def rift_sac():
    """The Enderman-derived organ: a lobe of violet rift membrane over a flesh base, held by two ribs, with a pale
    pearl eye on its crown and membrane windows on both flanks."""
    base, *membrane = tiers(2, 3, 14, 15, 2, LOBE_STEPS)
    membrane = [{**e, 'skin': 'rift'} for e in membrane]
    return neck() + [base] + membrane + rib(6, LOBE_LAYERS) + rib(12.5, LOBE_LAYERS) + [
        el('foot', (2, 0, 0), (14, 2, 14), 'root'),
        el('spine', (7.5, 11.5, 0), (8.5, 12.5, 6), 'bone'),
        el('eye', (6, 13.5, 7.5), (10, 14.5, 11.5), 'rift', glow=True, ends={'up': 'rift_eye'}),
        el('window_w', (1.75, 3, 7.5), (2, 7.5, 11.5), 'rift', ends={'west': 'rift_eye'}),
        el('window_e', (14, 3, 7.5), (14.25, 7.5, 11.5), 'rift', ends={'east': 'rift_eye'}),
    ]


def rift_cistern():
    """A broad water bladder: water shows through membrane windows on its flanks and crown, two ribs hug it, a violet
    rift vessel runs along its back and its sphincter port is the outer end."""
    return neck() + tiers(2, 3, 14, 15, 2, LOBE_STEPS) + rib(5.5, LOBE_LAYERS) + rib(12.5, LOBE_LAYERS) + [
        el('foot', (2, 0, 0), (14, 2, 14), 'root'),
        el('spine', (7.5, 11.5, 0), (8.5, 12.5, 6), 'bone'),
        el('vessel', (7.5, 13.5, 6.5), (8.5, 14, 11.5), 'rift_seam'),
        el('window_w', (1.75, 3, 6.5), (2, 7.5, 12), 'water'),
        el('window_e', (14, 3, 6.5), (14.25, 7.5, 12), 'water'),
        el('crown', (6, 12.5, 7), (7.5, 13.75, 11), 'water'),
        el('port', (4.5, 2.5, 15), (11.5, 8.5, 16), 'lip', ends={'south': 'pore'}),
    ]


def rift_gullet(lit):
    """The sender core: a throat of lip flesh between two rift cheeks swallows the water; its rift seams and the
    window under the throat glow while a batch is on its way."""
    seam = 'rift_lit' if lit else 'rift_seam'
    return core_base(seam, lit) + [
        el('throat', (5.5, 13, 5.5), (10.5, 14.5, 10.5), 'lip', ends={'up': 'pore'}),
        el('cheek_w', (4.5, 13, 6), (5.5, 14, 10), 'rift'),
        el('cheek_e', (10.5, 13, 6), (11.5, 14, 10), 'rift'),
        el('window', (5.5, 11.5, 4.25), (10.5, 12.5, 4.5), seam, lit),
    ]


def rift_wellspring(lit):
    """The receiving core: a basin of lip flesh on its crown holds the delivered water, lit while the body holds any;
    rift seams in its creases."""
    seam = 'rift_lit' if lit else 'rift_seam'
    return core_base(seam, lit) + [
        el('rim_n', (5, 13, 5), (11, 14.5, 6), 'lip'),
        el('rim_s', (5, 13, 10), (11, 14.5, 11), 'lip'),
        el('rim_w', (5, 13, 6), (6, 14.5, 10), 'lip'),
        el('rim_e', (10, 13, 6), (11, 14.5, 10), 'lip'),
        el('pool', (6, 13, 6), (10, 14, 10), 'water', lit),
        el('window', (5.5, 11.5, 4.25), (10.5, 12.5, 4.5), seam, lit),
    ]


def core(name, body, seed):
    model(name, body(False), seed)
    model(name + '_working', body(True), seed)
    parts = [{'when': {'working': 'false'}, 'apply': {'model': 'infestusfrontier:block/' + name}},
             {'when': {'working': 'true'}, 'apply': {'model': 'infestusfrontier:block/' + name + '_working'}}]
    save_json(ASSETS / 'blockstates' / (name + '.json'), {'multipart': parts + graft_parts('power_graft', HORIZONTAL)})
    save_json(ASSETS / 'models/item' / (name + '.json'), {'parent': 'infestusfrontier:block/' + name})


def part(name, elements, seed):
    model(name, elements, seed)
    variants = {'facing=' + side: {'model': 'infestusfrontier:block/' + name, **TURN[side]} for side in HORIZONTAL}
    save_json(ASSETS / 'blockstates' / (name + '.json'), {'variants': variants})
    save_json(ASSETS / 'models/item' / (name + '.json'), {'parent': 'infestusfrontier:block/' + name})


# ---- icons ----

def tether(img):
    """A coiled violet tendril with a pearl-teal bead at each end."""
    for i in range(60):
        t = i / 59
        x = 3 + 10 * t
        y = 8 + 4 * math.sin(t * math.pi * 3) * (1 - 0.3 * t)
        for dx, dy in ((0, 0), (0, 1)):
            px, py = int(round(x + dx)), int(round(y + dy))
            if 0 <= px < 16 and 0 <= py < 16:
                img.putpixel((px, py), shade(RIFT, 0.55 + 0.35 * (dy == 0)))
    for cx, cy in ((3, 8), (13, 8)):
        for y in range(cy - 2, cy + 2):
            for x in range(cx - 2, cx + 2):
                d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                if d <= 1.9:
                    img.putpixel((x, y), shade(RIFT_EYE, 0.95 - d / 2.4))


def construct(img):
    """A sealed ivory vial holding a twisted strand of violet and teal."""
    for y in range(2, 15):
        for x in range(5, 11):
            edge = x in (5, 10) or y in (2, 14)
            img.putpixel((x, y), shade(IVORY, 0.75 - 0.06 * (x - 5)) if edge else shade(RIFT, 0.35))
    for y in range(4, 13):
        a = 7.5 + 1.5 * math.sin(y * 0.9)
        b = 7.5 - 1.5 * math.sin(y * 0.9)
        img.putpixel((int(round(a)), y), shade(RIFT_EYE, 0.85))
        img.putpixel((int(round(b)), y), shade(RIFT, 0.95))
    for x in range(6, 10):
        img.putpixel((x, 1), shade(IVORY, 0.9))


def sample(img):
    """A drop of dark violet DNA with a teal fleck, as the pig sample's drop."""
    for y in range(2, 15):
        for x in range(3, 13):
            dx, dy = (x - 7.5) / 4.6, (y - 9.5) / 5.2
            if dy < 0:
                dx /= max(0.2, 1 + dy * 0.9)
            if dx * dx + dy * dy <= 1:
                light = 0.95 - 0.6 * math.hypot(dx + 0.4, dy + 0.4) / 1.6
                img.putpixel((x, y), shade(RIFT, light))
    for x, y in ((6, 8), (7, 9), (9, 11), (6, 11)):
        img.putpixel((x, y), shade(RIFT_EYE, 0.9))


def main():
    core('rift_gullet', rift_gullet, 940)
    core('rift_wellspring', rift_wellspring, 941)
    part('rift_sac', rift_sac(), 942)
    part('rift_cistern', rift_cistern(), 943)
    item('rift_tether', tether)
    item('rift_construct', construct)
    item('enderman_dna_sample', sample)


if __name__ == '__main__':
    main()
