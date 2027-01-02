"""Water: the two stages of zeolite. The heaps are those of slaked lime and of the cement raw mix, in the colours of raw
clay with soda in it and of fired greenish grains."""
from pathlib import Path

from PIL import Image

ITEMS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/trtr/textures/item'


def recolour(source, name, ramp):
    image = Image.open(ITEMS / f'{source}.png').convert('RGBA')
    levels = sorted({sum(p[:3]) for p in image.getdata() if p[3]})
    low, span = levels[0], max(1, levels[-1] - levels[0])
    pixels = []
    for r, g, b, a in image.getdata():
        step = (r + g + b - low) / span * (len(ramp) - 1)
        i = min(int(step), len(ramp) - 2)
        pixels.append((*(round(x + (y - x) * (step - i)) for x, y in zip(ramp[i], ramp[i + 1])), a) if a else (0, 0, 0, 0))
    image.putdata(pixels)
    image.save(ITEMS / f'{name}.png')


recolour('cement_raw_mix', 'raw_zeolite', [(0x5d, 0x50, 0x4c), (0x96, 0x86, 0x7c), (0xc9, 0xbd, 0xae), (0xee, 0xe8, 0xdc)])
recolour('slaked_lime', 'zeolite', [(0x3f, 0x4d, 0x45), (0x72, 0x85, 0x76), (0xa9, 0xb9, 0xa4), (0xdd, 0xe6, 0xd2)])
