"""Previews the GUI sprites: each one at 6x nearest-neighbour, over a sky/grass split so translucency shows.
Run: python art/preview_ui.py out.png"""
import sys
from pathlib import Path
from PIL import Image

SPRITES = Path(__file__).resolve().parent.parent / "src/main/resources/assets/btm/textures/gui/sprites"
S = 6
files = sorted(SPRITES.glob("*.png"))
ims = [(f.stem, Image.open(f).convert("RGBA")) for f in files]
cols, cw, ch = 5, 34 * S, 34 * S
rows = (len(ims) + cols - 1) // cols
out = Image.new("RGBA", (cols * cw, rows * ch), (120, 170, 255, 255))
for y in range(out.height):
    if (y // (ch // 2)) % 2:
        for x in range(out.width):
            out.putpixel((x, y), (70, 120, 50, 255))
for i, (name, im) in enumerate(ims):
    out.alpha_composite(im.resize((im.width * S, im.height * S), Image.NEAREST), ((i % cols) * cw + 4, (i // cols) * ch + 4))
out.save(sys.argv[1])
