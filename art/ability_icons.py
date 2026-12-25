"""Draws the 16x16 ability icons into src/main/resources/assets/btm/textures/ability/ and the 18x18 effect icons into mob_effect/.

Same style as textures/power/*.png: a hue's dark tint as a 1 px outline, 3-4 fill shades lit from the top left.
Each grid letter is a palette entry; 'o' is the outline. Fill pixels with no neighbour get an outline added
automatically, except letters in NO_OUTLINE (speed lines, sparkles). Run: python art/ability_icons.py [--preview out.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/btm/textures/ability"
EFFECT_OUT = OUT.parent / "mob_effect"
NO_OUTLINE = set("s*")

ICONS = {}
EFFECT_ICONS = {}

# Fist, front view: four knuckles, thumb across the fingers. Brawler's reds.
ICONS["strength"] = ({"o": (43, 18, 10), "h": (255, 170, 120), "l": (217, 118, 79), "m": (168, 69, 43), "d": (122, 46, 28)}, """
................
................
...oo.oo.oo.....
..ollollollo....
..olmolmolmoo...
.oommommommlo...
.ollmmmmmmmmlo..
.olmoooooommmo..
.olmllllllommo..
.olmddddddmmmo..
..ommmmmmmmmdo..
...oddddddddo...
....ommmmmmo....
....oddddddo....
....oooooooo....
................
""")

# Shield, lit left half, dark right half, with a light boss.
ICONS["damage_resistance"] = ({"o": (20, 28, 46), "h": (235, 244, 255), "l": (168, 190, 222), "m": (106, 130, 170), "d": (64, 82, 120)}, """
................
................
..oooooooooooo..
..ohhhhhhmmmmo..
..ohllllmmmmdo..
..ohlllhhmmmdo..
..ohllhhhhmmdo..
..ohlllhhmmmdo..
...ohlllmmmdo...
...ohlllmmmdo...
....ohllmmdo....
.....ohlmdo.....
......ommo......
.......oo.......
................
................
""")

# Boot running right, speed lines trailing behind it.
ICONS["speed"] = ({"o": (10, 40, 30), "h": (190, 255, 220), "l": (110, 220, 160), "m": (52, 168, 110), "d": (28, 104, 70), "s": (170, 255, 210)}, """
................
................
................
......oooooo....
......ohhllo....
.sss..ohllmo....
......ohllmo....
ssss..ohllmmoo..
......ohllmmmmo.
.ssss.ohllmmmmlo
......ommmmmmmmo
.sss..oddddddddo
......oooooooooo
................
................
................
""")

# Up arrow with a short trail: the leap.
ICONS["leap"] = ({"o": (54, 38, 6), "h": (255, 246, 170), "l": (255, 214, 64), "m": (226, 160, 20), "d": (160, 100, 10), "s": (255, 236, 140)}, """
.......oo.......
......ohlo......
.....ohllmo.....
....ohlllmmo....
...ohllllmmmo...
..ohlllllmmmdo..
..ooooolmoooo...
......olmo......
......olmo......
...s..olmo..s...
......olmo......
..s...odmo...s..
......oddo......
...s..oooo..s...
................
................
""")

# Open eye with a glowing green iris and two stars: night vision.
ICONS["night_vision"] = ({"o": (14, 18, 48), "w": (226, 232, 255), "g": (150, 160, 210), "i": (64, 220, 150), "j": (28, 150, 100), "p": (8, 30, 24), "*": (255, 250, 200)}, """
................
..*.........*...
................
................
.....oooooo.....
...oowwwwwwoo...
..owwiiiiiiwgo..
.owwiijppjiiggo.
.owwijpwppjiggo.
.owwiijppjiiggo.
..owwiiiiiiggo..
...ooggggggoo...
.....oooooo.....
................
...*........*...
................
""")

# Wing, feathers fanning down-left.
ICONS["flight"] = ({"o": (24, 40, 64), "h": (255, 255, 255), "l": (214, 232, 255), "m": (150, 186, 232), "d": (96, 132, 190)}, """
................
.............hh.
...........hhll.
.........hhlllm.
.......hhllllmm.
.....hhllllmmm..
...hhllllmmmdd..
..hllllmmmmdd...
.llll.mmm.ddd...
.lll.mmm.ddd....
.ll.mmm..dd.....
.l..mm..dd......
....m...d.......
................
................
................
""")


# Heart with a white cross: heal.
ICONS["heal"] = ({"o": (10, 48, 26), "w": (255, 255, 255), "h": (190, 255, 205), "l": (120, 236, 150), "m": (64, 190, 102), "d": (30, 126, 66)}, """
................
................
...ooo....ooo...
..ohhlo..olllo..
.ohhllloollllmo.
.ohllllwwllllmo.
.ohllllwwlllmmo.
.olllwwwwwwmmmo.
.olllwwwwwwmmdo.
..olllmwwmmmdo..
...ollmwwmmdo...
....olmmmmdo....
.....ommmdo.....
......omdo......
.......oo.......
................
""")

# Glass dome over a small figure: shield. Rounder and emptier than damage resistance's crest.
ICONS["shield"] = ({"o": (18, 48, 92), "h": (240, 250, 255), "l": (160, 216, 255), "m": (96, 170, 236), "g": (44, 92, 150), "f": (255, 232, 170), "b": (226, 176, 96)}, """
................
.....oooooo.....
...oohhlllloo...
..ohhggggggllo..
..ohggggggggmo..
.ohgghgffggggmo.
.ohghggffggggmo.
.olggggggggggmo.
.olgggfbbfgggmo.
.olgggfbbfgggmo.
.olggggbbggggmo.
..olgggbbgggmo..
..ollggggggmmo..
...oolmmmmmoo...
.....oooooo.....
................
""")

# Paw print rising from a summoning ring: summon.
ICONS["summon"] = ({"o": (46, 22, 78), "h": (250, 238, 255), "l": (222, 190, 255), "m": (178, 128, 246), "d": (120, 72, 190), "s": (199, 155, 255), "*": (255, 255, 255)}, """
................
.....oo..oo.....
....ohloohlo....
.oo.ollollmo.oo.
ohloolmoolmoohlo
olmo.oo..oo.olmo
olmo..oooo..olmo
.oo..ohhllo..oo.
....ohhlllmo....
...ohhllllmmo...
...ollllmmmdo...
....olmoomdo....
.....oo..oo.....
.ss..........ss.
...sss.**.sss...
......ssss......
""")


def swirl():
    """Two-armed purple vortex, light at the centre: short teleport. Blink's purples."""
    pal = {"o": (42, 11, 69), "h": (240, 208, 255), "l": (230, 184, 255), "m": (181, 101, 255), "d": (138, 63, 209), "e": (78, 26, 128)}
    grid = [["."] * 16 for _ in range(16)]
    cx = cy = 7.5
    for arm in (0, math.pi):
        t = 0.0
        while t < 2.6 * math.pi:
            r = 1.0 + 0.95 * t
            if r > 7.0:
                break
            x, y = cx + r * math.cos(t + arm), cy + r * math.sin(t + arm)
            shade = "h" if r < 2.2 else "l" if r < 3.6 else "m" if r < 5.2 else "d"
            for dx, dy in ((0, 0), (0.5, 0), (0, 0.5)) if r < 5.5 else ((0, 0),):
                px, py = int(x + dx), int(y + dy)
                if 0 <= px < 16 and 0 <= py < 16:
                    grid[py][px] = shade
            t += 0.05
    grid[7][7] = grid[8][8] = "h"
    grid[7][8] = grid[8][7] = "l"
    return pal, "\n".join("".join(r) for r in grid)


def fireball():
    """A ball of fire top right with a tapering trail to the bottom left: energy blast. Flame Flight's oranges."""
    pal = {"o": (107, 26, 8), "c": (255, 245, 190), "y": (255, 225, 90), "b": (255, 122, 26), "a": (216, 56, 26)}
    grid = [["."] * 16 for _ in range(16)]
    bx, by, rad = 10.0, 5.5, 4.2
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5, y + 0.5
            d = math.hypot(px - bx, py - by)
            # Trail: distance to the line from the ball to the bottom-left corner, narrowing with distance from the ball.
            ux, uy = -1 / math.sqrt(2), 1 / math.sqrt(2)
            along = (px - bx) * ux + (py - by) * uy
            across = abs((px - bx) * uy - (py - by) * ux)
            if d <= rad:
                grid[y][x] = "c" if math.hypot(px - bx + 1, py - by + 1) < 1.8 else "y" if d < 2.6 else "b" if d < 3.6 else "a"
            elif 0 < along < 11 and across < rad * (1 - along / 12) - 0.6:
                grid[y][x] = "b" if across < 1.2 and along < 6 else "a"
    return pal, "\n".join("".join(r) for r in grid)


def no_air():
    """An air bubble struck out by a red bar: oxygen deprivation."""
    pal = {"o": (16, 30, 58), "w": (255, 255, 255), "l": (176, 226, 255), "m": (104, 172, 232), "d": (64, 118, 188), "g": (40, 72, 124), "r": (255, 74, 62), "e": (190, 28, 34)}
    grid = [["."] * 18 for _ in range(18)]
    for y in range(18):
        for x in range(18):
            d = math.hypot(x - 8.5, y - 8.5)
            if d < 8.1:
                grid[y][x] = "o" if d > 7.2 else "g" if d < 5.2 else "l" if x + y < 14 else "m" if x + y < 21 else "d"
    for x, y in ((6, 5), (5, 6), (5, 5), (7, 5), (5, 7)):
        grid[y][x] = "w"
    for x in range(1, 17):
        y = 17 - x
        for dy, shade in ((-2, "o"), (2, "o"), (-1, "r"), (0, "r"), (1, "e")):
            if 0 <= y + dy < 18 and (shade != "o" or grid[y + dy][x] != "."):
                grid[y + dy][x] = shade
    return pal, "\n".join("".join(r) for r in grid)


ICONS["short_teleport"] = swirl()
ICONS["energy_blast"] = fireball()
EFFECT_ICONS["oxygen_deprivation"] = no_air()


def draw(palette, art):
    rows = [r for r in art.strip("\n").split("\n")]
    size = len(rows)
    assert size in (16, 18) and all(len(r) == size for r in rows), [len(r) for r in rows]
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), palette[ch] + (255,))
    outline = palette["o"] + (255,)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < size and 0 <= ny < size and rows[ny][nx] not in ".o" and rows[ny][nx] not in NO_OUTLINE:
                    img.putpixel((x, y), outline)
                    break
    return img


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    images = {name: draw(*spec) for name, spec in ICONS.items()}
    for name, img in images.items():
        img.save(OUT / f"{name}.png")
    EFFECT_OUT.mkdir(parents=True, exist_ok=True)
    for name, spec in EFFECT_ICONS.items():
        images[name] = draw(*spec)
        images[name].save(EFFECT_OUT / f"{name}.png")
    if "--preview" in sys.argv:
        sheet = Image.new("RGBA", (len(images) * 19 * 8, 18 * 8), (40, 44, 52, 255))
        for i, img in enumerate(images.values()):
            sheet.alpha_composite(img.resize((img.width * 8, img.height * 8), Image.NEAREST), (i * 19 * 8, 0))
        sheet.save(sys.argv[sys.argv.index("--preview") + 1])


if __name__ == "__main__":
    main()
