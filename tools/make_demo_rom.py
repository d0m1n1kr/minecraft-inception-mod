"""Writes a tiny Game Boy program of our own: a picture with a ball that hops through it. For tests and screenshots
without anyone else's games:  python3 tools/make_demo_rom.py build/demo.gb
"""
import math
import sys
from pathlib import Path
from PIL import Image, ImageDraw

W, H = 160, 144
LETTERS = {
    "C": ("1111", "1000", "1000", "1000", "1111"), "R": ("1110", "1001", "1110", "1010", "1001"), "T": ("11111", "00100", "00100", "00100", "00100"),
    "O": ("1111", "1001", "1001", "1001", "1111"), "N": ("1001", "1101", "1011", "1001", "1001"), "S": ("1111", "1000", "1111", "0001", "1111"),
    "L": ("1000", "1000", "1000", "1000", "1111"), "E": ("1111", "1000", "1110", "1000", "1111"),
}


def write(draw, text, x, y, size, shade):
    for letter in text:
        rows = LETTERS[letter]
        for r, row in enumerate(rows):
            for c, bit in enumerate(row):
                if bit == "1":
                    draw.rectangle((x + c * size, y + r * size, x + (c + 1) * size - 1, y + (r + 1) * size - 1), fill=shade)
        x += (len(rows[0]) + 1) * size
    return x


def picture():
    """Shades 0 (light, the sky) to 3 (dark)."""
    img = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(img)
    write(d, "CRT", 48, 8, 4, 3)
    write(d, "CONSOLE", 24, 36, 3, 2)
    # Hills, ground and a little house.
    for x in range(W):
        top = 112 - int(10 * (1 - ((x - 118) / 42) ** 2)) if abs(x - 118) < 42 else 112
        d.line((x, top, x, 119), fill=1)
    d.rectangle((0, 120, W, H), fill=2)
    for x in range(0, W, 8):
        d.rectangle((x, 120, x + 3, 121), fill=3)
        d.rectangle((x + 4, 130, x + 5, 131), fill=3)
        d.rectangle((x + 1, 138, x + 2, 139), fill=1)
    d.rectangle((16, 96, 47, 119), fill=1, outline=3)
    d.polygon(((10, 96), (31, 78), (53, 96)), fill=3)
    d.rectangle((27, 104, 35, 119), fill=3)
    d.rectangle((38, 101, 43, 106), fill=0, outline=3)
    # A figure that jumps at a floating box.
    d.rectangle((96, 64, 111, 79), fill=1, outline=3)
    d.rectangle((102, 67, 105, 72), fill=3)
    d.rectangle((102, 75, 105, 76), fill=3)
    for box, shade in (((100, 86, 107, 88), 3), ((101, 89, 106, 93), 1), ((99, 94, 108, 101), 2), ((97, 92, 98, 97), 3), ((109, 92, 110, 97), 3),
                       ((99, 102, 101, 105), 3), ((106, 102, 108, 104), 3)):
        d.rectangle(box, fill=shade)
    # Clouds and a tree.
    for x, y in ((8, 62), (62, 66), (128, 56)):
        d.ellipse((x, y, x + 11, y + 7), fill=1)
        d.ellipse((x + 7, y - 3, x + 20, y + 7), fill=1)
    d.rectangle((139, 92, 142, 112), fill=3)
    d.ellipse((130, 74, 151, 97), fill=2, outline=3)
    return img


def program(img):
    tiles, numbers, screen = {}, [], bytearray(32 * 32)
    for ty in range(H // 8):
        for tx in range(W // 8):
            data = bytearray()
            for y in range(8):
                low = high = 0
                for x in range(8):
                    shade = img.getpixel((tx * 8 + x, ty * 8 + y))
                    low |= (shade & 1) << (7 - x)
                    high |= (shade >> 1) << (7 - x)
                data += bytes((low, high))
            data = bytes(data)
            if data not in tiles:
                tiles[data] = len(numbers)
                numbers.append(data)
            screen[ty * 32 + tx] = tiles[data]
    ball = Image.new("L", (8, 8), 0)
    ImageDraw.Draw(ball).ellipse((0, 0, 7, 7), fill=1, outline=3)
    ball.putpixel((2, 5), 2)
    data = bytearray()
    for y in range(8):
        shades = [ball.getpixel((x, y)) for x in range(8)]
        data += bytes((sum((s & 1) << (7 - x) for x, s in enumerate(shades)), sum((s >> 1) << (7 - x) for x, s in enumerate(shades))))
    ball_tile = len(numbers)
    numbers.append(bytes(data))
    if len(numbers) > 256:
        raise SystemExit(f"The picture has {len(numbers)} different tiles, 256 fit")
    pixels = b"".join(numbers)

    def copy(source, target, length):
        return bytes((0x21, source & 255, source >> 8, 0x11, target & 255, target >> 8, 0x01, length & 255, length >> 8,
                      0x2A, 0x12, 0x13, 0x0B, 0x78, 0xB1, 0x20, 0xF8))

    code = (bytes((0xF3, 0xF0, 0x44, 0xFE, 0x90, 0x20, 0xFA, 0xAF, 0xE0, 0x40, 0xE0, 0x42, 0xE0, 0x43))  # wait for the screen's pause, screen off
            + copy(0x1000, 0x8000, len(pixels)) + copy(0x2000, 0x9800, len(screen))
            + bytes((0xAF, 0xE0, 0x80, 0x21, 0x00, 0xFE, 0x06, 0xA0, 0x22, 0x05, 0x20, 0xFC))               # no moving things yet
            + bytes((0x3E, ball_tile, 0xEA, 0x02, 0xFE))
            + bytes((0x3E, 0xE4, 0xE0, 0x47, 0xE0, 0x48, 0x3E, 0x93, 0xE0, 0x40)))                          # shades, screen on
    loop = bytes((0xF0, 0x44, 0xFE, 0x90, 0x20, 0xFA,                                                       # once a frame:
                  0xF0, 0x80, 0x3C, 0xE0, 0x80, 0xEA, 0x01, 0xFE,                                           # one pixel to the right
                  0xE6, 0x3F, 0x5F, 0x16, 0x30, 0x1A, 0xEA, 0x00, 0xFE,                                     # height from the table
                  0xF0, 0x44, 0xFE, 0x90, 0x28, 0xFA))
    code += loop + bytes((0x18, 256 - len(loop) - 2))
    rom = bytearray(0x8000)
    rom[0x100:0x104] = bytes((0x00, 0xC3, 0x50, 0x01))
    rom[0x134:0x13C] = b"CRT DEMO"
    rom[0x150:0x150 + len(code)] = code
    rom[0x1000:0x1000 + len(pixels)] = pixels
    rom[0x2000:0x2000 + len(screen)] = screen
    for step in range(64):
        # A hop of 40 pixels from the ground, whose line is at 120; the hardware counts from 16 above the screen.
        rom[0x3000 + step] = 120 - 8 + 16 - round(40 * math.sin(math.pi * step / 64))
    check = 0
    for value in rom[0x134:0x14D]:
        check = (check - value - 1) & 255
    rom[0x14D] = check
    return bytes(rom), len(numbers)


target = Path(sys.argv[1] if len(sys.argv) > 1 else "build/demo.gb")
target.parent.mkdir(parents=True, exist_ok=True)
rom, count = program(picture())
target.write_bytes(rom)
print(f"wrote {target}, {count} tiles")
