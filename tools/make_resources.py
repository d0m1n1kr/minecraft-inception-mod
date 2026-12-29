"""Writes everything the game needs for each television besides code: block textures, models,
block states, item models, loot tables, recipes and the pickaxe tag.

Run after adding a console to ConsoleType:  python3 tools/make_resources.py
Names of the blocks are in the language files, which are written by hand.
"""
import json
import random
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
ASSETS = ROOT / "assets/crtconsole"
DATA = ROOT / "data/crtconsole"

# id (as in ConsoleType) -> the item in the middle of the crafting grid
CONSOLES = {
    "snes": "minecraft:redstone",
    "nes": "minecraft:red_dye",
    "gb": "minecraft:lime_dye",
    "gba": "minecraft:purple_dye",
    "n64": "minecraft:gold_ingot",
    "nds": "minecraft:quartz",
    "megacd": "minecraft:music_disc_13",
    "a7800": "minecraft:orange_dye",
}

random.seed(7)


def noisy(color, spread):
    d = random.randint(-spread, spread)
    return tuple(max(0, min(255, c + d)) for c in color) + (255,)


def fill(img, box, color, spread=0):
    x0, y0, x1, y1 = box
    for y in range(y0, y1):
        for x in range(x0, x1):
            img.putpixel((x, y), noisy(color, spread))


# ---- the television ----

def front():
    # 32x32 for a face of 16x16 model units: one texel is half a unit.
    # The television's front uses u 1..15, v 0..12, that is texels x 2..30, y 0..24.
    img = Image.new("RGBA", (32, 32))
    fill(img, (0, 0, 32, 32), (38, 36, 34), 3)             # dark plastic
    fill(img, (2, 0, 30, 1), (70, 66, 60), 3)              # edge highlight on top
    fill(img, (3, 1, 25, 18), (22, 21, 20), 2)             # recess around the glass
    fill(img, (4, 2, 24, 17), (16, 22, 20), 1)             # glass: texels x 4..24, y 2..17
    for x, y in ((5, 3), (6, 3), (5, 4), (7, 3)):          # reflection
        img.putpixel((x, y), (46, 58, 54, 255))
    fill(img, (25, 1, 29, 23), (150, 146, 138), 4)         # brushed control panel
    for top in (3, 9):                                     # two knobs
        fill(img, (26, top, 28, top + 3), (40, 38, 36), 2)
        img.putpixel((26, top), (210, 208, 200, 255))
    for y in range(15, 22, 2):                             # speaker slots
        fill(img, (26, y, 28, y + 1), (60, 58, 54), 2)
    fill(img, (3, 19, 24, 23), (48, 45, 42), 3)            # strip below the glass
    img.putpixel((5, 21), (220, 40, 30, 255))              # power light
    for x in range(9, 22, 2):                              # small buttons
        img.putpixel((x, 21), (120, 116, 108, 255))
    return img


def side():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            grain = 10 if (x * 3 + y // 5) % 7 == 0 else 0
            img.putpixel((x, y), noisy((112 - grain, 72 - grain, 42 - grain), 5))
    for y in (2, 4, 6):                                    # vent slots near the back
        fill(img, (8, y, 13, y + 1), (52, 32, 18), 2)
    return img


def back():
    img = Image.new("RGBA", (16, 16))
    fill(img, (0, 0, 16, 16), (58, 56, 54), 4)
    for y in range(2, 9, 2):
        fill(img, (3, y, 13, y + 1), (26, 25, 24), 2)
    fill(img, (7, 10, 9, 12), (20, 20, 20), 0)             # cable socket
    return img


def base():
    img = Image.new("RGBA", (16, 16))
    fill(img, (0, 0, 16, 16), (30, 29, 28), 3)
    return img


# ---- the consoles ----
# One 16x16 texture each. The top of the console's box shows x 3..13, y 0..6, seen by a player in
# front of the television: left to right, back to front. Its sides show x 3..13, y 8..10.5 and
# x 0..6, y 11..13.5; the rest is never seen.

def console(body, side_color, paint):
    img = Image.new("RGBA", (16, 16))
    fill(img, (0, 0, 16, 8), body, 4)
    fill(img, (0, 8, 16, 16), side_color, 4)
    paint(img)
    return img


def snes(img):
    fill(img, (5, 1, 11, 3), (70, 68, 72), 3)              # cartridge slot
    fill(img, (4, 4, 6, 5), (120, 90, 170), 4)             # power switch
    fill(img, (10, 4, 12, 5), (120, 90, 170), 4)           # reset switch
    fill(img, (5, 9, 7, 10), (40, 40, 40))                 # joypad ports
    fill(img, (9, 9, 11, 10), (40, 40, 40))


def nes(img):
    fill(img, (3, 0, 13, 3), (196, 194, 188), 3)           # light lid
    fill(img, (3, 3, 13, 4), (40, 40, 42), 2)              # dark line
    fill(img, (3, 4, 13, 6), (110, 108, 106), 3)           # darker front part
    fill(img, (3, 8, 13, 9), (40, 40, 42), 2)
    fill(img, (4, 9, 6, 10), (190, 40, 40), 3)             # power and reset
    fill(img, (9, 9, 12, 10), (30, 30, 30))                # joypad ports


def gb(img):
    fill(img, (4, 1, 9, 5), (88, 96, 84), 2)               # frame of the screen
    fill(img, (5, 2, 8, 4), (140, 160, 60), 3)             # green screen
    fill(img, (10, 2, 11, 3), (150, 30, 70))               # two buttons
    fill(img, (11, 3, 12, 4), (150, 30, 70))
    fill(img, (10, 4, 11, 5), (60, 60, 64))                # control pad
    fill(img, (4, 9, 12, 10), (150, 148, 140), 3)


def gba(img):
    fill(img, (6, 1, 10, 5), (28, 26, 40), 2)              # screen in the middle
    fill(img, (7, 2, 9, 4), (90, 150, 200), 6)
    fill(img, (4, 3, 5, 4), (40, 40, 60))                  # control pad
    fill(img, (11, 2, 12, 3), (200, 200, 210))             # buttons
    fill(img, (11, 4, 12, 5), (200, 200, 210))
    fill(img, (3, 8, 5, 9), (150, 150, 165), 3)            # shoulder buttons
    fill(img, (11, 8, 13, 9), (150, 150, 165), 3)


def n64(img):
    fill(img, (5, 0, 11, 2), (24, 24, 26), 2)              # cartridge slot
    fill(img, (4, 3, 12, 4), (70, 70, 74), 3)              # ridge
    fill(img, (4, 4, 6, 5), (40, 40, 42), 2)               # power
    fill(img, (10, 4, 12, 5), (40, 40, 42), 2)             # reset
    img.putpixel((7, 4), (200, 40, 40, 255))               # light
    for x, color in ((4, (60, 60, 60)), (6, (60, 60, 60)), (9, (60, 60, 60)), (11, (60, 60, 60))):
        fill(img, (x, 9, x + 1, 10), color)                # four controller ports


def nds(img):
    fill(img, (3, 0, 13, 3), (206, 208, 214), 3)           # upper half
    fill(img, (5, 0, 11, 2), (20, 22, 30), 2)              # upper screen
    fill(img, (3, 3, 13, 4), (120, 122, 130), 2)           # hinge
    fill(img, (6, 4, 10, 6), (30, 34, 46), 2)              # lower screen
    fill(img, (4, 4, 5, 5), (80, 82, 90))                  # control pad
    fill(img, (11, 4, 12, 5), (80, 82, 90))                # buttons
    fill(img, (3, 9, 13, 10), (150, 152, 160), 3)


def megacd(img):
    fill(img, (4, 0, 12, 5), (34, 34, 38), 3)              # lid of the disc tray
    for x, y in ((6, 1), (7, 1), (8, 1), (9, 1), (5, 2), (10, 2), (5, 3), (10, 3), (6, 4), (7, 4), (8, 4), (9, 4)):
        img.putpixel((x, y), (86, 86, 94, 255))            # ring
    fill(img, (3, 5, 13, 6), (40, 80, 170), 4)             # blue stripe
    fill(img, (3, 8, 13, 9), (40, 80, 170), 4)
    img.putpixel((4, 9), (220, 40, 30, 255))               # light
    fill(img, (8, 9, 12, 10), (60, 60, 66))                # joypad ports


def a7800(img):
    fill(img, (3, 2, 13, 4), (170, 170, 176), 5)           # brushed metal stripe
    fill(img, (5, 0, 11, 1), (60, 60, 60), 2)              # cartridge slot
    for i, color in enumerate(((200, 50, 40), (220, 140, 40), (220, 200, 60), (60, 150, 70), (50, 90, 180))):
        fill(img, (3 + 2 * i, 4, 5 + 2 * i, 5), color, 3)  # coloured line
    for x in (4, 6, 9, 11):
        img.putpixel((x, 5), (190, 190, 190, 255))         # switches
    fill(img, (4, 9, 6, 10), (70, 70, 70))                 # joystick ports
    fill(img, (10, 9, 12, 10), (70, 70, 70))


CONSOLE_TEXTURES = {
    "snes": console((176, 174, 170), (150, 148, 144), snes),
    "nes": console((196, 194, 188), (120, 118, 116), nes),
    "gb": console((190, 190, 180), (170, 170, 160), gb),
    "gba": console((84, 70, 160), (70, 58, 136), gba),
    "n64": console((52, 52, 56), (40, 40, 44), n64),
    "nds": console((206, 208, 214), (176, 178, 186), nds),
    "megacd": console((26, 26, 30), (22, 22, 26), megacd),
    "a7800": console((30, 30, 32), (24, 24, 26), a7800),
}


def canvas_front():
    """The Game Boy that throws its picture into the sky: 32x32, the front uses texels x 6..26, y 0..32."""
    img = Image.new("RGBA", (32, 32))
    fill(img, (0, 0, 32, 32), (190, 190, 180), 4)
    fill(img, (6, 0, 26, 1), (150, 150, 142), 3)
    fill(img, (8, 3, 24, 16), (88, 90, 100), 2)            # frame of the screen
    fill(img, (11, 5, 21, 14), (140, 160, 60), 3)          # green screen
    for box in ((14, 6, 17, 7), (15, 7, 16, 8), (12, 12, 15, 13), (17, 11, 20, 13)):
        fill(img, box, (48, 72, 40))                       # falling blocks
    img.putpixel((9, 8), (220, 40, 30, 255))               # light
    fill(img, (9, 20, 11, 26), (40, 40, 44), 2)            # control pad
    fill(img, (7, 22, 13, 24), (40, 40, 44), 2)
    fill(img, (21, 19, 24, 22), (150, 30, 70), 3)          # two buttons
    fill(img, (17, 22, 20, 25), (150, 30, 70), 3)
    fill(img, (11, 28, 14, 29), (110, 110, 112))           # select and start
    fill(img, (16, 28, 19, 29), (110, 110, 112))
    return img


def pixel(color):
    """A concrete block with bevelled edges, so that single blocks can be told apart in a wall."""
    img = Image.new("RGBA", (16, 16))
    light = tuple(c + 45 for c in color)
    dark = tuple(c // 2 for c in color)
    fill(img, (0, 0, 16, 16), color, 2)
    fill(img, (0, 14, 16, 16), dark, 2)
    fill(img, (14, 0, 16, 16), dark, 2)
    fill(img, (0, 0, 15, 2), light, 2)
    fill(img, (0, 0, 2, 15), light, 2)
    return img


def write_pc():
    """An old beige PC: monitor, tower and keyboard in one 32x32 texture, two texels for a model unit."""
    beige, shadow = (206, 196, 168), (168, 158, 132)
    img = Image.new("RGBA", (32, 32))
    fill(img, (0, 0, 32, 32), beige, 3)
    fill(img, (1, 1, 21, 16), (24, 28, 30), 1)             # glass of the monitor, front at 0,0..22,19
    fill(img, (2, 2, 5, 3), (58, 66, 68), 1)               # reflection
    fill(img, (0, 18, 22, 19), shadow, 2)
    img.putpixel((19, 17), (70, 220, 80, 255))             # light
    fill(img, (23, 1, 27, 3), (150, 142, 120), 2)          # tower, front at 22,0..28,24: disc drives
    fill(img, (23, 2, 27, 3), (40, 38, 36), 1)
    fill(img, (23, 5, 27, 7), (176, 166, 140), 2)
    fill(img, (24, 6, 26, 7), (40, 38, 36), 1)
    fill(img, (24, 10, 26, 12), (120, 112, 96), 2)         # power switch
    img.putpixel((24, 14), (70, 220, 80, 255))
    for y in range(17, 23, 2):
        fill(img, (23, y, 27, y + 1), (110, 104, 90), 1)   # air slots
    fill(img, (0, 20, 20, 27), shadow, 2)                  # keyboard, top at 0,20..20,27
    for y in (21, 23, 25):
        for x in range(1, 19, 2):
            img.putpixel((x, y), (236, 230, 210, 255))
    img.save(ASSETS / "textures/block/pc.png")
    plain = {"uv": [14, 13, 16, 16], "texture": "#pc"}

    def box(start, end, **faces):
        return {"from": start, "to": end, "faces": {
            side: faces.get(side, plain) for side in ("north", "south", "east", "west", "up", "down")}}

    write_json(ASSETS / "models/block/pc.json", {
        "parent": "block/block",
        "display": {"gui": {"rotation": [25, 200, 0], "translation": [0, 1, 0], "scale": [0.7, 0.7, 0.7]}},
        "textures": {"particle": "crtconsole:block/pc", "pc": "crtconsole:block/pc"},
        "elements": [
            box([4.5, 2, 5], [15.5, 11.5, 15], north={"uv": [0, 0, 11, 9.5], "texture": "#pc"}),
            box([7, 0, 7], [13, 2, 13]),
            box([0.5, 0, 4], [3.5, 12, 15], north={"uv": [11, 0, 14, 12], "texture": "#pc"}),
            box([5, 0, 0.5], [15, 1, 4], up={"uv": [0, 10, 10, 13.5], "texture": "#pc", "rotation": 180}),
        ],
    })
    write_block("pc", "minecraft:crafting_table")


def write_world_chest():
    """A dark chest with a globe on its lid: 16x16 textures for front, sides and top."""
    body, edge, gold = (44, 38, 66), (26, 22, 42), (214, 176, 72)

    def panel():
        img = Image.new("RGBA", (16, 16))
        fill(img, (0, 0, 16, 16), edge, 2)
        fill(img, (2, 2, 14, 15), body, 4)
        return img

    side = panel()
    fill(side, (1, 6, 15, 7), edge, 1)                     # gap below the lid
    front = side.copy()
    fill(front, (7, 5, 9, 9), gold, 4)                     # lock
    top = panel()
    for y, x0, x1 in ((4, 6, 10), (5, 5, 11), (6, 4, 12), (7, 4, 12), (8, 4, 12), (9, 4, 12), (10, 5, 11), (11, 6, 10)):
        fill(top, (x0, y, x1, y + 1), (52, 110, 190), 5)   # globe
    for box in ((5, 5, 8, 7), (6, 7, 8, 9), (9, 6, 11, 8), (9, 9, 11, 10)):
        fill(top, box, (84, 170, 84), 5)                   # land
    for name, img in (("front", front), ("side", side), ("top", top)):
        img.save(ASSETS / f"textures/block/world_chest_{name}.png")
    faces = {s: {"uv": [1, 1, 15, 15], "texture": "#side"} for s in ("south", "east", "west")}
    faces["north"] = {"uv": [1, 1, 15, 15], "texture": "#front"}
    faces["up"] = {"uv": [1, 1, 15, 15], "texture": "#top", "rotation": 180}
    faces["down"] = {"uv": [1, 1, 15, 15], "texture": "#side", "cullface": "down"}
    write_json(ASSETS / "models/block/world_chest.json", {
        "parent": "block/block",
        "textures": {"particle": "crtconsole:block/world_chest_side", "front": "crtconsole:block/world_chest_front",
                     "side": "crtconsole:block/world_chest_side", "top": "crtconsole:block/world_chest_top"},
        "elements": [{"from": [1, 0, 1], "to": [15, 14, 15], "faces": faces}],
    })
    write_block("world_chest", "minecraft:ender_pearl")
    write_json(DATA / "recipe/world_chest.json", {
        "type": "minecraft:crafting_shaped",
        "key": {"O": "minecraft:obsidian", "E": "minecraft:ender_pearl", "C": "minecraft:chest"},
        "pattern": ["OEO", "ECE", "OEO"],
        "result": {"id": "crtconsole:world_chest"},
    })


def write_rift():
    """Purple with a dark core leads in, gold with a bright core leads out."""
    looks = {"inward": ((214, 140, 255), (120, 40, 190), (16, 6, 34), (120, 230, 255)),
             "outward": ((255, 236, 150), (236, 150, 40), (255, 250, 225), (255, 190, 70))}
    for look, colors in looks.items():
        write_rift_look(look, *colors)
    write_json(ASSETS / "blockstates/rift.json", {"variants": {
        f"half={half},outward={str(look == 'outward').lower()}": {"model": f"crtconsole:block/rift_{look}_{half}"}
        for half in ("upper", "lower") for look in looks}})
    write_json(ASSETS / "models/item/rift.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "crtconsole:block/rift_inward_lower"}})
    write_json(ASSETS / "items/rift.json", {"model": {"type": "minecraft:model", "model": "crtconsole:item/rift"}})


def write_rift_look(look, rim, edge, core, spark):
    """A glowing tear, two blocks high: crossed planes with an animated, mostly clear texture for each half."""
    import math
    frames, size = 8, 16
    halves = {"upper": Image.new("RGBA", (size, size * frames)), "lower": Image.new("RGBA", (size, size * frames))}
    for f in range(frames):
        phase = 2 * math.pi * f / frames
        for y in range(2 * size):
            t = y / (2 * size - 1)
            middle = 7.5 + 1.6 * math.sin(y * 0.55) + 0.8 * math.sin(y * 1.3 + phase)
            width = 4.6 * math.sin(math.pi * t) ** 0.7 + 0.5 * math.sin(phase + y * 0.9)
            for x in range(size):
                d = abs(x - middle)
                if d > width:
                    continue
                e = d / max(width, 0.01)
                if e > 0.72:
                    color = rim
                elif e > 0.45:
                    color = edge
                else:
                    star = (x * 7 + y * 13 + f * 3) % 23 == 0
                    color = spark if star else core
                half, row = ("upper", y) if y < size else ("lower", y - size)
                halves[half].putpixel((x, row + f * size), color + (255,))
    for half, img in halves.items():
        name = f"rift_{look}_{half}"
        img.save(ASSETS / f"textures/block/{name}.png")
        write_json(ASSETS / f"textures/block/{name}.png.mcmeta", {"animation": {"frametime": 3, "interpolate": False}})
        write_json(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cross", "textures": {"cross": f"crtconsole:block/{name}"}})


def write_rift_shard():
    img = Image.new("RGBA", (16, 16))
    rows = {1: (9, 11), 2: (8, 12), 3: (7, 12), 4: (7, 12), 5: (6, 12), 6: (5, 11), 7: (5, 11), 8: (5, 10), 9: (4, 10),
            10: (4, 9), 11: (4, 8), 12: (3, 8), 13: (3, 6), 14: (3, 4)}
    for y, (x0, x1) in rows.items():
        for x in range(x0, x1):
            color = (214, 140, 255) if x == x0 else (70, 20, 120) if x == x1 - 1 else (120, 40, 190) if (x + y) % 5 else (120, 230, 255)
            img.putpixel((x, y), color + (255,))
    (ASSETS / "textures/item").mkdir(parents=True, exist_ok=True)
    img.save(ASSETS / "textures/item/rift_shard.png")
    write_json(ASSETS / "models/item/rift_shard.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "crtconsole:item/rift_shard"}})
    write_json(ASSETS / "items/rift_shard.json", {"model": {"type": "minecraft:model", "model": "crtconsole:item/rift_shard"}})
    write_json(DATA / "recipe/rift_shard.json", {
        "type": "minecraft:crafting_shapeless",
        "ingredients": ["minecraft:ender_pearl", "minecraft:amethyst_shard", "minecraft:redstone"],
        "result": {"id": "crtconsole:rift_shard"},
    })


def write_canvas():
    canvas_front().save(ASSETS / "textures/block/block_canvas_front.png")
    face = {"uv": [0, 0, 4, 16], "texture": "#side"}
    write_json(ASSETS / "models/block/block_canvas.json", {
        "parent": "block/block",
        "display": {"gui": {"rotation": [25, 200, 0], "scale": [0.75, 0.75, 0.75]}},
        "textures": {"particle": "minecraft:block/light_gray_concrete", "side": "minecraft:block/light_gray_concrete",
                     "front": "crtconsole:block/block_canvas_front"},
        "elements": [{"from": [3, 0, 6], "to": [13, 16, 10], "faces": {
            "north": {"uv": [3, 0, 13, 16], "texture": "#front"},
            "south": {"uv": [3, 0, 13, 16], "texture": "#side"},
            "east": face, "west": face,
            "up": {"uv": [3, 6, 13, 10], "texture": "#side"},
            "down": {"uv": [3, 6, 13, 10], "texture": "#side", "cullface": "down"},
        }}],
    })
    write_block("block_canvas", "minecraft:light_gray_concrete")
    # The pixels of the picture, from light to dark. No item, no loot: only the client places them.
    variants = {}
    # Front and back in the shade's colour, the other sides lighter: so the depth of a dark letter
    # does not blur its shape. The game's own shading, which darkens undersides, is off for that.
    for shade, color, side_color in ((1, (150, 150, 140), (190, 190, 180)), (2, (78, 82, 88), (128, 132, 140)), (3, (14, 15, 20), (96, 100, 112))):
        pixel(color).save(ASSETS / f"textures/block/canvas_pixel_{shade}.png")
        pixel(side_color).save(ASSETS / f"textures/block/canvas_pixel_{shade}_side.png")
        model = f"crtconsole:block/canvas_pixel_{shade}"
        write_json(ASSETS / f"models/block/canvas_pixel_{shade}.json", {
            "parent": "block/block",
            "textures": {"particle": model, "front": model, "side": model + "_side"},
            "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "shade": False, "faces": {
                side: {"texture": "#front" if side in ("north", "south") else "#side", "cullface": side}
                for side in ("north", "south", "east", "west", "up", "down")
            }}],
        })
        variants[f"axis=z,shade={shade}"] = {"model": model}
        variants[f"axis=x,shade={shade}"] = {"model": model, "y": 90}
    write_json(ASSETS / "blockstates/canvas_pixel.json", {"variants": variants})


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


def television_model():
    """The shape shared by all televisions; each console adds the texture of its box."""
    return {
        "parent": "block/block",
        # In the inventory the television is turned further to the front than other blocks, to show its screen.
        "display": {"gui": {"rotation": [25, 200, 0], "translation": [0, -1, 0], "scale": [0.68, 0.68, 0.68]}},
        "textures": {
            "particle": "crtconsole:block/crt_tv_side",
            "front": "crtconsole:block/crt_tv_front",
            "side": "crtconsole:block/crt_tv_side",
            "back": "crtconsole:block/crt_tv_back",
            "base": "crtconsole:block/crt_tv_base",
        },
        "elements": [
            {
                "name": "television", "from": [1, 4, 3], "to": [15, 16, 16],
                "faces": {
                    "north": {"uv": [1, 0, 15, 12], "texture": "#front"},
                    "south": {"uv": [1, 0, 15, 12], "texture": "#back"},
                    "east": {"uv": [0, 0, 13, 12], "texture": "#side"},
                    "west": {"uv": [13, 0, 0, 12], "texture": "#side"},
                    "up": {"uv": [1, 3, 15, 16], "texture": "#side"},
                    "down": {"uv": [1, 0, 15, 13], "texture": "#base"},
                },
            },
            {
                "name": "foot", "from": [2, 0, 7], "to": [14, 4, 15],
                "faces": {
                    "north": {"uv": [2, 12, 14, 16], "texture": "#base"},
                    "south": {"uv": [2, 12, 14, 16], "texture": "#base"},
                    "east": {"uv": [1, 12, 9, 16], "texture": "#base"},
                    "west": {"uv": [7, 12, 15, 16], "texture": "#base"},
                    "down": {"uv": [2, 1, 14, 9], "texture": "#base", "cullface": "down"},
                },
            },
            {
                "name": "console", "from": [3, 0, 0], "to": [13, 2.5, 6],
                "faces": {
                    "north": {"uv": [3, 8, 13, 10.5], "texture": "#console"},
                    "south": {"uv": [3, 11, 13, 13.5], "texture": "#console"},
                    "east": {"uv": [0, 11, 6, 13.5], "texture": "#console"},
                    "west": {"uv": [0, 11, 6, 13.5], "texture": "#console"},
                    "up": {"uv": [3, 0, 13, 6], "texture": "#console", "rotation": 180},
                    "down": {"uv": [3, 11, 13, 16], "texture": "#console", "cullface": "down"},
                },
            },
        ],
    }


def write_block(block, ingredient):
    """Block state, item model, loot table and recipe of a block that looks to four sides."""
    model = f"crtconsole:block/{block}"
    write_json(ASSETS / f"blockstates/{block}.json", {"variants": {
        "facing=north": {"model": model},
        "facing=east": {"model": model, "y": 90},
        "facing=south": {"model": model, "y": 180},
        "facing=west": {"model": model, "y": 270},
    }})
    write_json(ASSETS / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": model}})
    write_json(DATA / f"loot_table/blocks/{block}.json", {
        "type": "minecraft:block",
        "pools": [{
            "condition": {"type": "minecraft:survives_explosion"},
            "entries": [{"type": "minecraft:item", "name": f"crtconsole:{block}"}],
            "rolls": 1,
        }],
        "random_sequence": f"crtconsole:blocks/{block}",
    })
    write_json(DATA / f"recipe/{block}.json", {
        "type": "minecraft:crafting_shaped",
        "key": {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane", "X": ingredient, "P": "#minecraft:planks"},
        "pattern": ["III", "GXI", "PPP"],
        "result": {"id": f"crtconsole:{block}"},
    })


def main():
    textures = ASSETS / "textures/block"
    textures.mkdir(parents=True, exist_ok=True)
    for name, image in (("crt_tv_front", front()), ("crt_tv_side", side()), ("crt_tv_back", back()), ("crt_tv_base", base())):
        image.save(textures / f"{name}.png")
    write_json(ASSETS / "models/block/crt_tv.json", television_model())

    for console_id, ingredient in CONSOLES.items():
        block = f"crt_tv_{console_id}"
        CONSOLE_TEXTURES[console_id].save(textures / f"console_{console_id}.png")
        write_json(ASSETS / f"models/block/{block}.json", {
            "parent": "crtconsole:block/crt_tv",
            "textures": {"console": f"crtconsole:block/console_{console_id}"},
        })
        write_block(block, ingredient)
    write_canvas()
    write_pc()
    write_world_chest()
    write_rift()
    write_rift_shard()

    write_json(ROOT / "data/minecraft/tags/block/mineable/pickaxe.json", {
        "replace": False,
        "values": [f"crtconsole:crt_tv_{console_id}" for console_id in CONSOLES] + ["crtconsole:block_canvas", "crtconsole:pc", "crtconsole:world_chest"],
    })
    print("wrote resources for", ", ".join(CONSOLES))


main()
