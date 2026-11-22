"""Power organs, the Vigil Nest and Feeder, the Vigil and their portable items; original work, no external images.

    python3 art/gen_power_vigil.py

One living body. A core (Thermal Heart, Thermal Receiver, Steam Driver) is a rooted, stepped dome of the colony's
pink flesh, crowned by its own organ and hugged by two ribs. Each chamber grafted onto it is a stepped lobe of the same
flesh. Its neck always runs to the face that points at the core. On every side a chamber is grafted (block states
`north`..`down`), the core grows the same SECTION towards it: a root foot under three flesh tiers. So the mass runs on
through the cell boundary at full width. A rib hugging those tiers sits astride the boundary, and a bone spine and
two flank vessels run on from the core into the chamber, where its own ribs or bands hug its lobe. Shading comes from
model space (body_shade): it lightens with height and creases in rings at fixed heights, so the tiers and both sides
of a graft read as one surface. Each added chamber lengthens and reshapes the body. The Nest grows the same graft
towards each Feeder on its horizontal sides and the Feeder grows the section back, so nest and Feeders are one mound.

Working faces: the Collector's ember gills hang over the lava it drinks; the Boiler's sphincter intake is on its outer
end; the Generator's ivory terminal is on its outer end; the Outlet's spiracle nozzle and chimney vent its steam; the
Driver's ivory piston and exhaust sit on top. Working state (block state `working`): the core's seams and windows are
painted hot and lit to full block and sky light (NeoForge per-face light); the idle model shows them banked.

Coordinates are vanilla model space, 0..16. Chamber models are drawn with their neck to the north (-Z, facing=north)
and turned by the blockstate exactly as the Java selection shapes turn (foundation.FacingShapes). Every element's
texels are its own box-UV island, one texel to a model pixel.

The Vigil's geometry and motion are Java (integration/vigil/KeeperRenderer.java); KEEPER below lists the same cubes
with the same texture offsets so this script can paint its 64 px skin and its glowmask.
"""
import json
import math
import random
from pathlib import Path
from PIL import Image

from organ_model import ASSETS, Painter, ball, bone_along, faces, folds, pack, skin

FLESH = [(74, 28, 44), (104, 42, 60), (136, 64, 82), (164, 92, 104), (190, 122, 126), (210, 154, 150)]
LIP = [(64, 20, 34), (92, 34, 48), (124, 54, 66), (156, 80, 88), (184, 110, 112)]
ROOT = [(30, 18, 22), (48, 30, 32), (70, 46, 44), (96, 66, 58), (122, 90, 76)]
IVORY = [(112, 96, 84), (156, 140, 114), (194, 180, 148), (222, 212, 184), (240, 234, 212)]
VESSEL = [(60, 12, 22), (88, 20, 34), (120, 32, 46), (150, 52, 62)]
LINING = [(30, 10, 18), (48, 16, 28), (70, 26, 38), (94, 40, 52)]
EMBER = [(54, 16, 14), (82, 26, 18), (112, 40, 22), (140, 56, 28)]
HEAT = [(150, 40, 10), (204, 82, 18), (240, 130, 34), (252, 182, 72), (255, 226, 150)]
WATER = [(70, 78, 104), (96, 108, 136), (128, 140, 164), (164, 176, 194), (200, 210, 222)]
CELL_DIM = [(20, 46, 50), (30, 66, 68), (44, 88, 86), (62, 112, 104)]
CELL_LIT = [(40, 120, 116), (64, 170, 152), (110, 214, 184), (170, 240, 210), (220, 255, 236)]
NERVE = [(140, 118, 72), (180, 158, 104), (214, 196, 140), (236, 224, 178)]
STEAM_DIM = [(70, 74, 86), (96, 100, 112), (124, 128, 138)]
STEAM_LIT = [(150, 170, 190), (190, 206, 222), (222, 232, 242), (246, 250, 255)]
EGG = [(118, 70, 96), (150, 94, 120), (184, 122, 144), (212, 156, 170), (234, 196, 204)]
# the rift membrane of the Enderman-derived freight organs (gen_freight.py): violet flesh with a pearl-teal eye
RIFT = [(28, 12, 38), (46, 20, 62), (70, 34, 92), (100, 54, 124), (134, 82, 156)]
RIFT_EYE = [(16, 52, 48), (28, 98, 86), (56, 156, 132), (124, 214, 184), (206, 250, 228)]

SIDES = ['north', 'east', 'south', 'west', 'up', 'down']
OPPOSITE = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east', 'up': 'down', 'down': 'up'}
# blockstate rotation that takes the north-drawn model to each facing; FacingShapes turns shapes the same way
TURN = {'north': {}, 'east': {'y': 90}, 'south': {'y': 180}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}


# ---- elements and their skins ----

def el(name, frm, to, skin_kind, glow=False, ends=None):
    """One box: skin_kind paints all faces; ends maps a face to another kind (an opening, a terminal)."""
    return {'name': name, 'from': list(frm), 'to': list(to), 'skin': skin_kind, 'glow': glow, 'ends': ends or {}}


LIGHT = {'up': 0.12, 'down': -0.2, 'north': 0, 'south': -0.03, 'east': -0.05, 'west': 0.02}


def at(e, face, i, j):
    """Model-space (across, height) of texel (i, j) on a face: its horizontal coordinate along the face and its y."""
    (x1, y1, z1), (x2, y2, z2) = e['from'], e['to']
    if face in ('up', 'down'):
        return x1 + z1 + i + j, y2 if face == 'up' else y1
    across = {'north': x2 - i, 'south': x1 + i, 'east': z2 - i, 'west': z1 + i}[face]
    return across, y2 - j - 0.5


def body_shade(e, face, base):
    """Shading from model space, not from the box: lighter with height, creased in rings at fixed heights and folded
    along the flanks, so stacked tiers and the cells either side of a graft read as one surface."""
    def value(i, j, w, h):
        across, y = at(e, face, i, j)
        v = base + 0.42 * min(1.0, y / 14) + 0.06 * math.sin(1.1 * across + 0.45 * y)
        if face in ('north', 'south', 'east', 'west') and abs(y % 4.5 - 0.5) < 0.5:
            v -= 0.12
        return v + {'up': 0.1, 'down': -0.25}.get(face, 0)
    return value


def paint_face(p, rect, kind, face, rng, e):
    x0, y0, w, h = rect
    lit = LIGHT[face]

    def ramp(colours, fn, grain=0.05, mottle=0.22):
        p.ramp(rect, colours, lambda x, y, ww, hh: fn(x, y, ww, hh) + lit, grain=grain, mottle=mottle)

    if kind == 'flesh':
        p.ramp(rect, FLESH, body_shade(e, face, 0.2), grain=0.05, mottle=0.18)
        if face in ('north', 'south', 'east', 'west'):
            for _ in range(max(1, w * h // 45)):
                p.vein(rect, VESSEL[2], max(2, h // 2), 170)
    elif kind == 'lip':
        p.ramp(rect, LIP, body_shade(e, face, 0.12), grain=0.05, mottle=0.2)
    elif kind == 'root':
        p.ramp(rect, ROOT, body_shade(e, face, 0.25), grain=0.08, mottle=0.3)
    elif kind == 'bone':
        vertical = h >= w
        ramp(IVORY, lambda x, y, ww, hh: bone_along(vertical)(x, y, ww, hh) - 0.08, grain=0.04, mottle=0.12)
    elif kind == 'vessel':
        ramp(VESSEL, lambda x, y, ww, hh: 0.4 + 0.5 * ((y if ww >= hh else x) == 0), grain=0.05, mottle=0.15)
    elif kind in ('ember', 'heat'):
        ramp(HEAT if kind == 'heat' else EMBER, lambda x, y, ww, hh: 0.5 + 0.4 * ball(x, y, ww, hh), grain=0.1,
             mottle=0.3)
    elif kind == 'water':
        ramp(WATER, lambda x, y, ww, hh: 0.5 * ball(x, y, ww, hh) + 0.5 * skin(x, y, ww, hh), grain=0.04,
             mottle=0.18)
        for _ in range(max(1, w * h // 50)):
            p.vein(rect, FLESH[1], max(2, h // 2), 200)
    elif kind in ('cell', 'cell_lit'):
        ramp(CELL_LIT if kind == 'cell_lit' else CELL_DIM, lambda x, y, ww, hh: 0.4 + 0.5 * ball(x, y, ww, hh),
             grain=0.06, mottle=0.2)
    elif kind == 'nerve':
        ramp(NERVE, lambda x, y, ww, hh: skin(x, y, ww, hh) + 0.1, grain=0.04, mottle=0.12)
    elif kind in ('steam', 'steam_lit'):
        ramp(STEAM_LIT if kind == 'steam_lit' else STEAM_DIM, lambda x, y, ww, hh: 0.45 + 0.4 * ball(x, y, ww, hh),
             grain=0.05, mottle=0.2)
    elif kind == 'rift':
        p.ramp(rect, RIFT, body_shade(e, face, 0.15), grain=0.05, mottle=0.22)
        for _ in range(max(1, w * h // 30)):
            p.put(rect, rng.randrange(w), rng.randrange(h), RIFT_EYE[1])
    elif kind in ('rift_seam', 'rift_lit'):
        ramp(RIFT_EYE if kind == 'rift_lit' else RIFT[1:], lambda x, y, ww, hh: 0.45 + 0.4 * ball(x, y, ww, hh),
             grain=0.06, mottle=0.2)
    elif kind == 'rift_eye':
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                d = math.hypot((x - cx) / max(1, cx), (y - cy) / max(1, cy))
                colour = (10, 20, 22) if d < 0.25 else RIFT_EYE[4] if d < 0.45 else RIFT_EYE[3] if d < 0.65 \
                    else RIFT_EYE[2] if d < 0.85 else RIFT[2]
                p.put(rect, x, y, colour)
    elif kind == 'egg':
        ramp(EGG, lambda x, y, ww, hh: 0.4 + 0.55 * ball(x, y, ww, hh), grain=0.03, mottle=0.18)
        for _ in range(max(2, w * h // 10)):
            p.put(rect, rng.randrange(w), rng.randrange(h), EGG[0])
    elif kind == 'pore':
        # an opening: a lip ring round a dark throat
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                d = max(abs(x - cx) / max(1, cx), abs(y - cy) / max(1, cy))
                colour = LINING[0] if d < 0.45 else LINING[2] if d < 0.7 else LIP[2] if d < 0.9 else LIP[1]
                p.put(rect, x, y, colour)
    elif kind == 'terminal':
        cx, cy = (w - 1) / 2, (h - 1) / 2
        for y in range(h):
            for x in range(w):
                d = math.hypot((x - cx) / max(1, cx), (y - cy) / max(1, cy))
                colour = CELL_LIT[3] if d < 0.35 else CELL_LIT[1] if d < 0.6 else IVORY[3] if d < 0.85 else IVORY[1]
                p.put(rect, x, y, colour)
    else:
        raise ValueError(kind)


def model(name, elements, seed, display=True):
    """Writes models/block/<name>.json and textures/block/<name>.png from the elements."""
    bones = [(name, None, [0, 0, 0], [(str(i), e['from'], [b - a for a, b in zip(e['from'], e['to'])], None)
                                       for i, e in enumerate(elements)])]
    sheet = 64
    while True:
        try:
            uv = pack([(n, pa, pv, [(i, o, [math.ceil(s) for s in sz], t) for i, o, sz, t in cubes])
                       for n, pa, pv, cubes in bones], sheet)
            break
        except AssertionError:
            sheet *= 2
    p = Painter(sheet, seed)
    rng = random.Random(seed)
    k = 16 / sheet
    out = []
    for i, e in enumerate(elements):
        size = [b - a for a, b in zip(e['from'], e['to'])]
        whole = [math.ceil(s) for s in size]
        element = {'from': e['from'], 'to': e['to'], 'faces': {}}
        exact = faces(size, (0, 0))
        for face, (u, v, fw, fh) in faces(whole, uv[str(i)]).items():
            paint_face(p, (u, v, fw, fh), e['ends'].get(face, e['skin']), face, rng, e)
            # a fractional face samples its own size from the corner of its whole-texel rectangle
            w, h = exact[face][2], exact[face][3]
            entry = {'uv': [round(c * k, 4) for c in (u, v, u + w, v + h)],
                     'texture': '#skin'}
            if e['glow']:
                entry['neoforge_data'] = {'block_light': 15, 'sky_light': 15}
            element['faces'][face] = entry
        out.append(element)
    (ASSETS / 'textures/block').mkdir(parents=True, exist_ok=True)
    p.img.save(ASSETS / 'textures/block' / (name + '.png'), optimize=True)
    texture = 'infestusfrontier:block/' + name
    value = {'textures': {'skin': texture, 'particle': texture}, 'elements': out}
    if display:
        value = {'parent': 'minecraft:block/block', **value}
    save_json(ASSETS / 'models/block' / (name + '.json'), value)


def save_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')


# ---- turning boxes as the blockstate turns models ----

def turn_box(frm, to, facing):
    """The box drawn facing north, turned as vanilla turns a model for `facing` (TURN)."""
    (x1, y1, z1), (x2, y2, z2) = frm, to
    if facing in ('east', 'south', 'west'):
        for _ in range({'east': 1, 'south': 2, 'west': 3}[facing]):
            x1, z1, x2, z2 = 16 - z2, x1, 16 - z1, x2
    elif facing == 'down':
        y1, z1, y2, z2 = z1, 16 - y2, z2, 16 - y1
    elif facing == 'up':
        y1, z1, y2, z2 = 16 - z2, y1, 16 - z1, y2
    return [x1, y1, z1], [x2, y2, z2]


def turned(elements, facing):
    out = []
    for e in elements:
        frm, to = turn_box(e['from'], e['to'], facing)
        out.append({**e, 'from': frm, 'to': to})
    return out


# ---- the power body ----

# The body's cross-section where a chamber meets its core: a root foot under three flesh tiers that narrow towards the
# back, as (x1, x2, y1, y2, skin). The core's graft and every chamber's neck draw exactly these tiers on their side of
# the boundary, so the mass runs on through it; ribs hug the same steps.
SECTION = [(2, 14, 0, 2, 'root'), (2.5, 13.5, 2, 7, 'flesh'), (3.5, 12.5, 7, 10, 'flesh'), (5, 11, 10, 11.5, 'flesh')]


def section(z1, z2):
    return [el('section' + str(i), (x1, y1, z1), (x2, y2, z2), kind) for i, (x1, x2, y1, y2, kind) in enumerate(SECTION)]


def tiers(x1, z1, x2, z2, y, steps, kind='flesh'):
    """A stepped dome: from height y, tiers of (height, inset), each drawn inside the footprint by its inset."""
    out = []
    for i, (height, inset) in enumerate(steps):
        out.append(el('tier' + str(i), (x1 + inset, y, z1 + inset), (x2 - inset, y + height, z2 - inset), kind))
        y += height
    return out


def rib(z, layers, kind='bone', depth=1.0):
    """A band at z that hugs stepped layers (x1, x2, y1, y2) across the body: a sliver up each flank of every layer,
    a cap over every step and a span over the top, so it follows the body's contour instead of framing a box."""
    out = []
    for i, (x1, x2, y1, y2) in enumerate(layers):
        top = i == len(layers) - 1
        nx1, nx2 = (x2 + 0.5, x1 - 0.5) if top else (layers[i + 1][0], layers[i + 1][1])
        out += [el('rib_w' + str(i), (x1 - 0.5, y1, z), (x1, y2 + 0.5, z + depth), kind),
                el('rib_e' + str(i), (x2, y1, z), (x2 + 0.5, y2 + 0.5, z + depth), kind)]
        if top:
            out.append(el('rib_top', (x1 - 0.5, y2, z), (x2 + 0.5, y2 + 0.5, z + depth), kind))
        else:
            out += [el('rib_cw' + str(i), (x1 - 0.5, y2, z), (nx1 - 0.5, y2 + 0.5, z + depth), kind),
                    el('rib_ce' + str(i), (nx2 + 0.5, y2, z), (x2 + 0.5, y2 + 0.5, z + depth), kind)]
    return out


SECTION_LAYERS = [(x1, x2, y1, y2) for x1, x2, y1, y2, kind in SECTION if kind == 'flesh']


def layers_of(x1, x2, y, steps):
    out = []
    for height, inset in steps:
        out.append((x1 + inset, x2 - inset, y, y + height))
        y += height
    return out


def core_graft():
    """Grown on the core's south side when a chamber there points at it; turned for the other sides. The mass
    swells to the boundary, a rib hugs it astride the boundary, and the spine and a flank vessel run on into the
    chamber."""
    return section(12, 16) + rib(15.5, SECTION_LAYERS) + [
        el('spine', (7.5, 11.5, 11), (8.5, 12.5, 20), 'bone'),
        el('vessel_e', (13.5, 4, 11), (14, 5, 21), 'vessel'),
        el('vessel_w', (2, 5, 11), (2.5, 6, 21), 'vessel'),
    ]


CORE_STEPS = [(6, 0), (3, 1), (2, 2)]
CORE_LAYERS = layers_of(2.5, 13.5, 2, CORE_STEPS)


def core_base(seams, lit):
    """Foot, rooting toes and the stepped flesh mass every core shares, two ribs hugging it from flank to flank and
    working seams in its creases; seams paints the core's own working colour."""
    return [
        el('foot', (1, 0, 1), (15, 2, 15), 'root'),
        el('toe_w', (0, 0, 5), (1, 1, 8), 'root'),
        el('toe_e', (15, 0, 8), (16, 1, 11), 'root'),
        el('toe_n', (8, 0, 0), (11, 1, 1), 'root'),
        el('toe_s', (5, 0, 15), (8, 1, 16), 'root'),
    ] + tiers(2.5, 2.5, 13.5, 13.5, 2, CORE_STEPS) + rib(4.5, CORE_LAYERS) + rib(10.5, CORE_LAYERS) + [
        el('seam_n', (6.5, 3, 2.25), (9.5, 7.5, 2.5), seams, lit),
        el('seam_s', (6.5, 3, 13.5), (9.5, 7.5, 13.75), seams, lit),
        el('seam_w', (2.25, 3, 6.5), (2.5, 7.5, 9.5), seams, lit),
        el('seam_e', (13.5, 3, 6.5), (13.75, 7.5, 9.5), seams, lit),
    ]


def thermal_heart(lit):
    """Two atria and an aorta crown the mass; ember seams and a window glow when it works."""
    hot = 'heat' if lit else 'ember'
    return core_base(hot, lit) + [
        el('atrium_w', (4.5, 13, 5), (8.5, 15, 9.5), 'flesh'),
        el('atrium_e', (8, 13, 7), (11.5, 14.5, 11), 'flesh'),
        el('aorta', (5.5, 15, 6), (7.5, 16, 8), 'vessel', ends={'up': 'pore'}),
        el('vena', (9, 14.5, 8.5), (10.5, 15.5, 10), 'vessel', ends={'up': 'pore'}),
        el('window', (5.5, 11.5, 4.25), (8.5, 12.5, 4.5), hot, lit),
    ]


def thermal_receiver(lit):
    """A socket that takes hot capsules: an ivory collar with four prongs round a throat that glows when it works."""
    hot = 'heat' if lit else 'ember'
    return core_base(hot, lit) + [
        el('collar', (5, 13, 5), (11, 14, 11), 'bone'),
        el('throat', (6, 14, 6), (10, 14.25, 10), hot, lit),
        el('prong_nw', (5, 14, 5), (6, 15, 6), 'bone'),
        el('prong_ne', (10, 14, 5), (11, 15, 6), 'bone'),
        el('prong_sw', (5, 14, 10), (6, 15, 11), 'bone'),
        el('prong_se', (10, 14, 10), (11, 15, 11), 'bone'),
    ]


def steam_driver(lit):
    """A muscle cylinder and ivory piston crown the mass, with an exhaust on its east flank; pale pressure seams
    when it holds a cut's steam."""
    gas = 'steam_lit' if lit else 'steam'
    return core_base(gas, lit) + [
        el('cylinder', (5.5, 13, 5.5), (10.5, 15, 10.5), 'lip'),
        el('piston', (7, 15, 7), (9, 16, 9), 'bone'),
        el('exhaust', (12.5, 8.5, 6.5), (13.5, 10.5, 9.5), 'bone', ends={'east': 'pore'}),
        el('gauge', (6, 11.5, 4.25), (10, 12.5, 4.5), gas, lit),
    ]


def neck():
    """The section a chamber grows to the north, where it meets its core; its end is a dark graft pore."""
    return [{**e, 'ends': {'north': 'pore'}} if e['skin'] == 'flesh' else e for e in section(0, 4.5)]


LOBE_STEPS = [(6, 0), (3, 1), (1.5, 2), (1, 3.5)]
LOBE_LAYERS = layers_of(2, 14, 2, LOBE_STEPS)


def lobe():
    """The chamber's own stepped flesh mass, a little broader than the neck, with the spine running onto it."""
    return tiers(2, 3, 14, 15, 2, LOBE_STEPS) + [
        el('foot', (2, 0, 0), (14, 2, 14), 'root'),
        el('spine', (7.5, 11.5, 0), (8.5, 12.5, 6), 'bone'),
        el('ridge', (7.5, 13.5, 6.5), (8.5, 14, 11.5), 'bone'),
    ]


def heat_collector():
    """A flat heat lobe raised on ember gill frills that hang over the lava it drinks; char ridges across its back
    and ember vents along its flanks."""
    steps = [(4.5, 0), (2.5, 1), (1.5, 2.5)]
    body = tiers(2, 3, 14, 15, 3.5, steps)
    gills = [el('gill' + str(i), (x, 0, 4), (x + 1, 3.5, 14), 'ember') for i, x in enumerate((3.5, 5.5, 7.5, 9.5, 11.5))]
    ridges = [el('ridge' + str(i), (4.5, 12, z), (11.5, 12.5, z + 1), 'root') for i, z in enumerate((6, 8.5, 11))]
    return neck() + body + gills + ridges + [
        el('spine', (7.5, 11.5, 0), (8.5, 12.5, 6), 'bone'),
        el('vent_w', (1.75, 4.5, 6), (2, 7, 12), 'ember'),
        el('vent_e', (14, 4.5, 6), (14.25, 7, 12), 'ember'),
    ]


def boiler_chamber():
    """A swollen flesh bladder with water showing through membrane windows on its flanks, held by two ribs; its
    intake sphincter is the outer end and a valve on its dome."""
    return neck() + lobe() + rib(5.5, LOBE_LAYERS) + rib(12.5, LOBE_LAYERS) + [
        el('window_w', (1.75, 3, 7), (2, 7.5, 12), 'water'),
        el('window_e', (14, 3, 7), (14.25, 7.5, 12), 'water'),
        el('intake', (5, 3, 15), (11, 8, 16), 'lip', ends={'south': 'pore'}),
        el('valve', (6.5, 13.5, 7.5), (9.5, 14.5, 10.5), 'lip', ends={'up': 'pore'}),
    ]


def generating_chamber():
    """An electric organ: teal electrocyte bands wrap the flesh lobe, a nerve runs along its back to an ivory
    terminal on the outer end."""
    bands = rib(6, LOBE_LAYERS, 'cell') + rib(9, LOBE_LAYERS, 'cell') + rib(12, LOBE_LAYERS, 'cell')
    body = [e for e in lobe() if e['name'] not in ('spine', 'ridge')]
    return neck() + body + bands + [
        el('nerve', (7.5, 11.5, 0), (8.5, 12.5, 6), 'nerve'),
        el('nerve_back', (7.5, 13.5, 6), (8.5, 14, 13), 'nerve'),
        el('terminal', (5.5, 3.5, 15), (10.5, 8.5, 16), 'bone', ends={'south': 'terminal'}),
    ]


def pressure_outlet():
    """A muscle pump lobe with a valve dome, a stepped ivory spiracle nozzle out of its outer end and a chimney."""
    steps = [(5, 0), (2.5, 1), (1.5, 2.5)]
    return neck() + tiers(3, 3, 13, 13, 2, steps) + rib(8, layers_of(3, 13, 2, steps)) + [
        el('foot', (2, 0, 0), (14, 2, 13), 'root'),
        el('spine', (7.5, 11.5, 0), (8.5, 12.5, 6), 'bone'),
        el('dome', (5.5, 11, 5.5), (10.5, 12, 10.5), 'lip'),
        el('nozzle', (5, 3, 13), (11, 8, 14.5), 'bone'),
        el('rim', (5.5, 3.5, 14.5), (10.5, 7.5, 16), 'bone', ends={'south': 'pore'}),
        el('chimney', (6.5, 12, 6.5), (9.5, 14, 9.5), 'bone', ends={'up': 'pore'}),
    ]


def grafts(name, graft, sides, seed):
    """One model per side, shared by every block that grows this graft."""
    for side in sides:
        model(name + '_' + side, turned(graft, OPPOSITE[side]), seed, display=False)


def graft_parts(name, sides):
    return [{'when': {side: 'true'}, 'apply': {'model': 'infestusfrontier:block/' + name + '_' + side}}
            for side in sides]


def core(name, body, seed):
    model(name, body(False), seed)
    model(name + '_working', body(True), seed)
    parts = [{'when': {'working': 'false'}, 'apply': {'model': 'infestusfrontier:block/' + name}},
             {'when': {'working': 'true'}, 'apply': {'model': 'infestusfrontier:block/' + name + '_working'}}]
    save_json(ASSETS / 'blockstates' / (name + '.json'), {'multipart': parts + graft_parts('power_graft', SIDES)})
    save_json(ASSETS / 'models/item' / (name + '.json'), {'parent': 'infestusfrontier:block/' + name})


def chamber(name, elements, seed):
    model(name, elements, seed)
    variants = {'facing=' + side: {'model': 'infestusfrontier:block/' + name, **TURN[side]} for side in SIDES}
    save_json(ASSETS / 'blockstates' / (name + '.json'), {'variants': variants})
    save_json(ASSETS / 'models/item' / (name + '.json'), {'parent': 'infestusfrontier:block/' + name})


# ---- the nest and its feeders ----

# The nest is a core of the same body: on every side a Feeder joins (block states `north`..`west`) it grows the power
# body's graft (core_graft, models power_graft_*), and the Feeder grows the same SECTION back, so the mass, the rib
# astride the boundary, the spine and both flank vessels run through the cell boundary at full width. Nest, grafts and
# Feeders share one contour: the section's 11.5 px crest. Only the nest's claws and its egg rise above it.

NEST_LAYERS = [(2.5, 13.5, 2, 8), (3.5, 12.5, 8, 12.5), (4.5, 11.5, 12.5, 13.5)]


def vigil_nest():
    """The hub of the mound: a rooted flesh dome rising above the sections it grows, with a crater rim; ribs hug it
    from flank to flank and four bone claws rise from the rim round the crater where the egg rests."""
    claws = []
    for i, (x, z) in enumerate(((4.5, 4.5), (10, 4.5), (4.5, 10), (10, 10))):
        ix = 0.5 if x < 8 else -0.5
        iz = 0.5 if z < 8 else -0.5
        claws.append(el('claw' + str(i), (x, 13.5, z), (x + 1.5, 14.75, z + 1.5), 'bone'))
        claws.append(el('tip' + str(i), (x + ix, 14.75, z + iz), (x + ix + 1.5, 16, z + iz + 1.5), 'bone'))
    rim = []
    for name, (x1, y1, x2, y2), (ix1, ix2) in (('rim', (3.5, 8, 12.5, 12.5), (5.5, 10.5)),
                                               ('lip', (4.5, 12.5, 11.5, 13.5), (5.5, 10.5))):
        rim += [
            el(name + '_n', (x1, y1, x1), (x2, y2, ix1), 'flesh', ends={'up': 'lip'}),
            el(name + '_s', (x1, y1, ix2), (x2, y2, x2), 'flesh', ends={'up': 'lip'}),
            el(name + '_w', (x1, y1, ix1), (ix1, y2, ix2), 'flesh', ends={'up': 'lip'}),
            el(name + '_e', (ix2, y1, ix1), (x2, y2, ix2), 'flesh', ends={'up': 'lip'}),
        ]
    return [
        el('foot', (1, 0, 1), (15, 2, 15), 'root'),
        el('toe_w', (0, 0, 5), (1, 1, 8), 'root'),
        el('toe_e', (15, 0, 8), (16, 1, 11), 'root'),
        el('toe_n', (8, 0, 0), (11, 1, 1), 'root'),
        el('toe_s', (5, 0, 15), (8, 1, 16), 'root'),
        el('mound', (2.5, 2, 2.5), (13.5, 8, 13.5), 'flesh', ends={'up': 'pore'}),
    ] + rim + rib(4, NEST_LAYERS) + rib(11, NEST_LAYERS) + claws


FEEDER_STEPS = [(5, 0), (3, 1), (1.5, 2.5)]
FEEDER_LAYERS = layers_of(2, 14, 2, FEEDER_STEPS)


def vigil_feeder():
    """A feeding gland of the same flesh, as tall as the section it joins, with a teat on its crown."""
    return [el('foot', (2, 0, 2), (14, 2, 14), 'root')] + tiers(2, 2, 14, 14, 2, FEEDER_STEPS) + [
        el('teat', (7, 11.5, 7), (9, 13, 9), 'lip', ends={'up': 'pore'}),
    ]


def feeder_neck():
    """Grown on a Feeder's south side when its nest stands there: the section back to the boundary, where the nest's
    graft meets it, and a rib hugging the gland across the body's axis."""
    return section(11.5, 16) + rib(9, FEEDER_LAYERS) + [
        el('vessel_w', (1.5, 5, 4), (2, 6, 11.5), 'vessel'),
        el('vessel_e', (14, 4, 4), (14.5, 5, 11.5), 'vessel'),
    ]


def joined_block(name, body, seed, graft, extra=()):
    model(name, body, seed)
    parts = [{'apply': {'model': 'infestusfrontier:block/' + name}}] + list(extra)
    save_json(ASSETS / 'blockstates' / (name + '.json'), {'multipart': parts + graft_parts(graft, SIDES[:4])})
    save_json(ASSETS / 'models/item' / (name + '.json'), {'parent': 'infestusfrontier:block/' + name})


# ---- portable items ----

OUTLINE = (34, 14, 22)


def item(name, draw):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    draw(img)
    # a dark rim round everything drawn, so the icon reads on any slot
    rim = img.copy()
    for y in range(16):
        for x in range(16):
            if img.getpixel((x, y))[3] == 0 and any(
                    0 <= x + dx < 16 and 0 <= y + dy < 16 and img.getpixel((x + dx, y + dy))[3] > 0
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                rim.putpixel((x, y), OUTLINE + (255,))
    dest = ASSETS / 'textures/item' / (name + '.png')
    dest.parent.mkdir(parents=True, exist_ok=True)
    rim.save(dest)
    save_json(ASSETS / 'models/item' / (name + '.json'),
              {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'infestusfrontier:item/' + name}})


def shade(colours, t):
    return colours[max(0, min(len(colours) - 1, int(t * len(colours))))] + (255,)


def capsule(fill, glow):
    """A pill of flesh lying on the diagonal with ivory end caps; its window shows the heat it carries."""
    def draw(img):
        ax, ay, bx, by, radius = 3.5, 11.5, 11.5, 3.5, 3.2
        dx, dy = bx - ax, by - ay
        length = dx * dx + dy * dy
        for y in range(16):
            for x in range(16):
                t = max(0.0, min(1.0, ((x - ax) * dx + (y - ay) * dy) / length))
                px, py = ax + t * dx - x, ay + t * dy - y
                d = math.hypot(px, py)
                if d > radius:
                    continue
                side = (px * dy - py * dx) / math.sqrt(length)  # across the pill: lit on its upper-left flank
                light = 0.62 + 0.3 * side / radius - 0.25 * (d / radius) ** 2
                if t < 0.16 or t > 0.84:
                    colour = shade(IVORY, light + 0.1)
                elif 0.3 < t < 0.7 and d < radius - 1.1:
                    colour = shade(fill, light + (0.3 if glow else 0.05))
                else:
                    colour = shade(FLESH, light)
                img.putpixel((x, y), colour)
    return draw


def cell(fill, glow):
    """A ribbed ivory cell: three teal plates between bone bands, a terminal nub on top."""
    def draw(img):
        for y in range(2, 15):
            for x in range(4, 12):
                edge = x in (4, 11)
                if y in (2, 14):
                    if 5 <= x <= 10:
                        img.putpixel((x, y), shade(IVORY, 0.7 - 0.05 * (x - 5)))
                    continue
                band = (y - 3) % 4 == 3
                light = 0.9 - 0.1 * (x - 4)
                img.putpixel((x, y), shade(IVORY if band or edge else fill, light + (0.15 if glow and not band else 0)))
        for x in (7, 8):
            img.putpixel((x, 1), shade(IVORY, 0.9))
        if glow:
            for x, y in ((2, 5), (13, 9), (3, 11), (12, 4)):
                img.putpixel((x, y), CELL_LIT[4] + (255,))
    return draw


def egg(img):
    for y in range(1, 15):
        for x in range(2, 14):
            dx, dy = (x - 7.5) / 5.6, (y - 8.5) / 6.6 + (0.12 if y < 8 else 0)
            if dx * dx + dy * dy <= 1:
                light = 0.95 - 0.6 * math.hypot(dx + 0.35, dy + 0.4) / 1.6
                img.putpixel((x, y), shade(EGG, light))
    for x, y in ((6, 4), (9, 6), (5, 9), (10, 10), (7, 12), (8, 8)):
        img.putpixel((x, y), EGG[0] + (255,))
    for x, y in ((5, 6), (5, 7), (6, 8), (6, 9), (7, 10)):
        img.putpixel((x, y), VESSEL[2] + (255,))


# ---- the Vigil ----

# (name, texture offset, size) for every cube of KeeperRenderer.layer(); cubes that share an offset share texels.
KEEPER = [
    ('bell', (0, 0), (12, 8, 12), 'flesh'),
    ('eye', (48, 0), (5, 4, 1), 'eye'),
    ('crown', (0, 20), (10, 2, 10), 'bone'),
    ('crest', (40, 20), (2, 2, 8), 'bone'),
    ('skirt', (0, 32), (14, 2, 14), 'lip'),
    ('segment', (0, 48), (2, 4, 2), 'lip'),
    ('tip', (8, 48), (1, 4, 1), 'vessel'),
    ('fin', (12, 48), (1, 5, 6), 'fin'),
    ('horn', (26, 48), (1, 3, 1), 'bone'),
]
IRIS = [(150, 60, 10), (214, 120, 24), (246, 190, 60), (255, 236, 150)]


def keeper():
    p = Painter(64, 1709)
    glow = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    rng = random.Random(1709)
    for name, uv, size, kind in KEEPER:
        for face, rect in faces(size, uv).items():
            x0, y0, w, h = rect
            lit = LIGHT[face]
            if kind == 'eye':
                p.ramp(rect, LIP, lambda x, y, ww, hh: 0.3, grain=0.03, mottle=0.1)
                if face == 'north':
                    for y in range(h):
                        for x in range(w):
                            d = math.hypot(x - (w - 1) / 2, (y - (h - 1) / 2) * 1.3)
                            colour = (16, 6, 10) if abs(x - (w - 1) / 2) < 0.6 and 0 < y < h - 1 else \
                                shade(IRIS, 0.95 - d / 3)[:3]
                            p.put(rect, x, y, colour)
                            glow.putpixel((x0 + x, y0 + y), colour + (255,))
            elif kind == 'fin':
                p.ramp(rect, LIP, lambda x, y, ww, hh: 0.75 - 0.4 * (x / max(1, ww - 1)) + lit, grain=0.04, mottle=0.2)
                for y in range(0, h, 2):
                    for x in range(w):
                        p.put(rect, x, y, IVORY[1])
            elif kind == 'flesh':
                p.ramp(rect, FLESH, lambda x, y, ww, hh: 0.5 * ball(x, y, ww, hh) + 0.5 * skin(x, y, ww, hh)
                       + folds(x, y) + lit, grain=0.05, mottle=0.24)
                for _ in range(max(1, w * h // 25)):
                    p.vein(rect, VESSEL[2], max(2, h // 2), 200)
                if face in ('north', 'south', 'east', 'west'):
                    # pale photophores in a band round the bell
                    for x in range(1, w - 1, 3):
                        p.put(rect, x, h - 3, CELL_LIT[2], glow=None)
                        glow.putpixel((x0 + x, y0 + h - 3), CELL_LIT[2] + (200,))
            elif kind == 'bone':
                p.ramp(rect, IVORY, lambda x, y, ww, hh: bone_along(hh >= ww)(x, y, ww, hh) - 0.05 + lit, grain=0.04,
                       mottle=0.12)
            elif kind == 'lip':
                p.ramp(rect, LIP, lambda x, y, ww, hh: skin(x, y, ww, hh) + folds(x, y) + lit, grain=0.05, mottle=0.2)
            elif kind == 'vessel':
                p.ramp(rect, VESSEL, lambda x, y, ww, hh: 0.7 - 0.5 * y / max(1, hh - 1) + lit, grain=0.05, mottle=0.1)
    dest = ASSETS / 'textures/entity'
    dest.mkdir(parents=True, exist_ok=True)
    p.img.save(dest / 'vigil_keeper.png', optimize=True)
    glow.save(dest / 'vigil_keeper_glow.png', optimize=True)
    del rng


def main():
    grafts('power_graft', core_graft(), SIDES, 880)
    grafts('feeder_neck', feeder_neck(), SIDES[:4], 881)
    core('thermal_heart', thermal_heart, 884)
    core('thermal_receiver', thermal_receiver, 885)
    core('steam_driver', steam_driver, 886)
    chamber('heat_collector', heat_collector(), 887)
    chamber('boiler_chamber', boiler_chamber(), 888)
    chamber('generating_chamber', generating_chamber(), 889)
    chamber('pressure_outlet', pressure_outlet(), 890)
    model('vigil_nest_egg', [el('egg', (5.5, 8, 5.5), (10.5, 13.5, 10.5), 'egg'),
                             el('cap', (6.5, 13.5, 6.5), (9.5, 14.5, 9.5), 'egg')], 891, display=False)
    joined_block('vigil_nest', vigil_nest(), 892, 'power_graft',
                 extra=[{'when': {'egg': 'true'}, 'apply': {'model': 'infestusfrontier:block/vigil_nest_egg'}}])
    joined_block('vigil_feeder', vigil_feeder(), 893, 'feeder_neck')
    item('heat_capsule', capsule(EMBER, False))
    item('hot_heat_capsule', capsule(HEAT, True))
    item('charge_cell', cell(CELL_DIM, False))
    item('charged_cell', cell(CELL_LIT, True))
    item('vigil_egg', egg)
    keeper()


if __name__ == '__main__':
    main()
