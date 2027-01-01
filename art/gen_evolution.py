"""Build inventory anatomy layers and the Bank's species samples and constructs."""
import colorsys
import json
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = ROOT / "assets/infestusfrontier"
MODELS = ASSETS / "models/item"
TEXTURES = ASSETS / "textures/item"
ITEM = "infestusfrontier:item/"
PROPERTY = "infestusfrontier:specialization"
INK, BONE, IVORY = "#291326", "#cf835f", "#ffedbb"


def shade(hue, value, saturation=.66):
    return tuple(round(c * 255) for c in colorsys.hsv_to_rgb(hue, saturation, value))


def icon(gene, hue, sample):
    image = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(image)
    for inset, color in enumerate([INK, INK, BONE, IVORY, INK, shade(hue, .44)]):
        a = inset
        if sample:
            draw.polygon([(7+a, 9+a), (23-a, 9+a), (23-a, 22), (18, 29-a),
                          (12, 29-a), (7+a, 22)], color)
        else:
            draw.polygon([(14, 1+a), (20, 1+a), (29-a, 10), (27-a, 21),
                          (17, 30-a), (10, 29-a), (2+a, 20), (4+a, 8)], color)
    if sample:
        draw.rectangle((6, 3, 24, 10), INK)
        draw.rectangle((9, 4, 21, 7), BONE)
        draw.rectangle((8, 5, 23, 6), IVORY)
        draw.line([(14, 14), (18, 17), (13, 22)], shade(hue, 1), 3)
        draw.rectangle((11, 12, 14, 14), IVORY)
    else:
        for y, dx in [(6, 3), (10, 1), (14, -2), (18, -3), (22, 1)]:
            draw.line((9+dx, y, 20+dx, y+2), INK, 4)
            draw.line((9+dx, y, 20+dx, y+2), shade(hue, .97), 2)
            draw.rectangle((9+dx, y-1, 11+dx, y+1), IVORY)
    image.save(TEXTURES / (("sample_" if sample else "gene_") + gene + ".png"))


def bud(index):
    """Three distinctive silhouettes, two adaptation nodes, and a fork on either side."""
    image = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(image)
    root, stage = divmod(index, 7)
    dark, light = [("#b93647", "#ffc362"), ("#118473", "#73ffcc"),
                   ("#793cb0", "#fbb6ff")][root]
    for x, y in [(24, 24), (26, 25), (25, 23)]:
        draw.line([(x, y), (30, 15)], INK, 2)
        draw.line([(x, y), (16, 29)], INK, 2)
    draw.line([(17, 29), (25, 24), (30, 16)], BONE, 2)
    for r, color in [(6, INK), (4, dark), (2, light)]:
        if root == 0:
            draw.polygon([(25-r, 24), (25, 24-r), (25+r, 24), (25, 24+r)], color)
        elif root == 1:
            draw.ellipse((25-r, 24-r, 25+r, 24+r), color)
        else:
            draw.polygon([(25-r, 24+r), (25, 22-r), (25+r, 24+r)], color)
    draw.point((24, 23), IVORY)
    if stage:
        x, y = (18, 27) if stage <= 3 else (28, 16)
        draw.ellipse((x-3, y-3, x+3, y+3), INK)
        draw.ellipse((x-2, y-2, x+2, y+2), light)
        if stage in (2, 3, 5, 6):
            dx = -4 if stage in (2, 5) else 2
            draw.line([(x, y), (x+dx, y-6)], INK, 4)
            draw.line([(x, y), (x+dx, y-6)], IVORY, 2)
    image.save(TEXTURES / f"lineage_{index + 1}.png")


def write(name, model):
    (MODELS / (name+".json")).write_text(json.dumps(model, indent=2) + "\n")


def layer(name):
    main = json.loads((MODELS / (name+".json")).read_text())
    overrides = [o for o in main.get("overrides", []) if PROPERTY not in o["predicate"]]
    count = len(main["textures"])
    for i in range(1, 22):
        model = f"lineage/{name}_{i}"
        variant = {k: v for k, v in main.items() if k != "overrides"}
        variant["textures"] = dict(main["textures"], **{f"layer{count}": ITEM+f"lineage_{i}"})
        write(model, variant)
        overrides.append({"predicate": {PROPERTY: i}, "model": ITEM+model})
    # Vanilla use poses take precedence while drawing or blocking.
    overrides.sort(key=lambda entry: any(k in entry["predicate"] for k in ["pulling", "blocking", "charged"]))
    main["overrides"] = overrides
    write(name, main)


if __name__ == "__main__":
    recipes = ROOT / "data/infestusfrontier/recipe/dna"
    for index, path in enumerate(sorted(recipes.glob("*.json"))):
        if path.stem != "enderman":
            for sample in ([False] if path.stem == "pig" else [True, False]):
                icon(path.stem, (.613 * index + .02) % 1, sample)
    for i in range(21):
        bud(i)
    (MODELS / "lineage").mkdir(exist_ok=True)
    for tool in "pick hatchet spade hoe fang bow crossbow shield".split():
        layer("living_"+tool)
    for armor in "hood thorax legwraps treads".split():
        layer("awakened_"+armor)
