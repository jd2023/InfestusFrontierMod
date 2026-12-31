"""Original 32-pixel bone weapons and chitin shields, including their use poses."""
import json
from pathlib import Path

from PIL import Image, ImageDraw

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/infestusfrontier"
INK, DARK, BONE, IVORY = "#311930", "#854650", "#d79973", "#ffedbc"


def paint(kind, alive, pose):
    image = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(image)
    shade, skin, light, heart = (("#5c173b", "#b92d52", "#fa6852", "#ffdc70") if alive
                                 else ("#52364b", "#946565", "#cc9375", "#f8d495"))

    def line(points, *layers):
        for width, color in layers:
            draw.line(points, color, width, joint="curve")

    def node(x, y, radius=3):
        for r, color in [(radius, INK), (radius - 1, skin), (radius - 2, light)]:
            draw.polygon([(x, y-r), (x+r, y), (x, y+r), (x-r, y)], color)
        draw.point((x, y-1), heart)

    def limb(points):
        line(points, (6, INK), (4, DARK), (3, BONE))
        line([(x, y-1) for x, y in points], (1, IVORY))

    if kind == "shield":
        # Rim, overlapping shell plates, ribbed keel and a faceted heart.
        for inset, color in [(0, INK), (1, DARK), (2, BONE), (3, INK), (4, shade)]:
            i = inset
            draw.polygon([(15, 1+i), (27-i, 5+i), (27-i, 14), (24-i, 22-i),
                          (15, 30-i), (7+i, 22-i), (4+i, 14), (4+i, 5+i)], color)
        for side in [-1, 1]:
            def mirror(points):
                return [(15 + side*x, y) for x, y in points]
            line(mirror([(1, 3), (10, 6), (10, 12)]), (1, IVORY))
            for y, span in [(7, 8), (12, 8), (17, 6)]:
                draw.polygon(mirror([(1, y+3), (span, y), (span-1, y+4), (1, y+8)]), skin)
                line(mirror([(1, y+3), (span, y)]), (2, INK), (1, light))
                line(mirror([(2, y+4), (span-1, y+1)]), (1, BONE))
            draw.polygon(mirror([(1, 8), (5, 3), (4, 9), (1, 12)]), IVORY)
        line([(15, 4), (15, 25)], (5, INK), (3, BONE), (1, IVORY))
        node(15, 15, 6)
        line([(15, 12), (15, 17)], (3, shade), (1, heart))
        draw.point((14, 13), IVORY)
    elif kind == "bow":
        pull = int(pose or 0)
        tip = 8 + pull * 2
        nock = 18 + pull * 3
        line([(tip, 29), (nock, nock), (29, tip)], (2, INK), (1, heart))
        # Each end flexes around the bound handle.
        for swap in (False, True):
            def arm(points):
                return [(y, x) if swap else (x, y) for x, y in points]
            limb(arm([(11, 11), (14, 7), (21, 5), (27, tip-1)]))
            line(arm([(12, 10), (15, 6), (21, 4)]), (2, skin), (1, light))
            draw.polygon(arm([(17, 5), (20, 1), (20, 5)]), IVORY)
            line(arm([(25, tip-2), (29, tip+1), (29, tip)]), (3, INK), (1, IVORY))
            node(*arm([(16, 6)])[0], 2)
        line([(7, 15), (15, 7)], (6, INK), (4, shade), (2, skin))
        for i in (9, 11, 13):
            line([(i-1, 21-i), (i+1, 23-i)], (1, light))
        if pull:
            line([(nock, nock), (4, 4)], (3, INK), (1, IVORY))
            draw.polygon([(2, 2), (8, 4), (4, 8)], heart)
        node(11, 11)
    else:
        loaded = pose in ("arrow", "firework")
        nock = 4 if loaded else 11 - int(pose or 0)*2
        line([(3, 6), (nock, 31-nock), (25, 28)], (2, INK), (1, heart))
        limb([(4, 27), (11, 20), (20, 11), (24, 7)])
        line([(4, 24), (7, 27)], (5, INK), (3, skin))
        line([(7, 24), (22, 9)], (3, shade), (1, light))
        for swap in (False, True):
            def arm(points):
                return [(31-y, 31-x) if swap else (x, y) for x, y in points]
            limb(arm([(3, 6), (9, 5), (16, 8), (20, 11)]))
            line(arm([(4, 7), (10, 6), (16, 9)]), (2, skin), (1, light))
            draw.polygon(arm([(11, 4), (16, 2), (15, 6)]), IVORY)
            node(*arm([(13, 7)])[0])
        node(19, 12, 4)
        if loaded:
            line([(8, 23), (26, 5)], (4, INK), (2, IVORY))
            draw.polygon([(30, 1), (21, 4), (27, 10)], INK)
            draw.polygon([(28, 3), (23, 5), (26, 8)], "#fa3428" if pose == "firework" else heart)
            if pose == "firework":
                line([(20, 6), (25, 11)], (3, INK), (1, "#ff554a"))
        # The vanilla crossbow hand transform points the upper-left end downrange.
        return image.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    return image


def model(name, data):
    path = ASSETS / "models/item" / (name + ".json")
    path.write_text(json.dumps(data, indent=2) + "\n")


def shield_pose(blocking):
    display = {}
    for side in ("righthand", "lefthand"):
        display["firstperson_" + side] = {
            "rotation": [0, 16 if blocking else 34, 0],
            "translation": [-4 if blocking else 1, 2 if blocking else 0, 0],
            "scale": [1.0, 1.0, 1.0]}
        display["thirdperson_" + side] = {
            "rotation": [0, 90, 0], "translation": [0, 3, 1], "scale": [1, 1, 1]}
    return display


for kind in ("bow", "crossbow", "shield"):
    for stage in ("dormant", "living"):
        name = stage + "_" + kind
        poses = {"": {}}
        if kind == "shield":
            poses["blocking"] = {"blocking": 1}
        else:
            for i, amount in enumerate([0, 0.65, 0.9], 1):
                poses[str(i)] = {"pulling": 1, "pull": amount}
            if kind == "crossbow":
                poses["arrow"] = {"charged": 1}
                poses["firework"] = {"charged": 1, "firework": 1}
        overrides = []
        for pose, predicate in poses.items():
            key = name + ("_" + pose if pose else "")
            resource = "infestusfrontier:item/" + key
            if pose != "blocking":
                paint(kind, stage == "living", pose).save(ASSETS / "textures/item" / (key + ".png"))
            parent = kind if kind != "shield" else "generated"
            data = {"parent": "minecraft:item/" + parent,
                    "textures": {"layer0": "infestusfrontier:item/" + name if pose == "blocking" else resource}}
            if kind == "shield":
                data["display"] = shield_pose(bool(pose))
            if pose:
                model(key, data)
                overrides.append({"predicate": predicate, "model": resource})
            else:
                base = data
        model(name, dict(base, overrides=overrides))
