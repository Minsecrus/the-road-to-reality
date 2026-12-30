#!/usr/bin/env python3
"""One labelled contact sheet of the item sprites per module, for judging them side by side.

Run:  python scripts/item_sheets.py [module ...]
Reads the registry dump of the last game test run; block items with a 3D model are left out (render_models.py draws those).
Sheets land in scripts/_texture_inspect/items_<module>.png (not committed).
"""
import json
import sys

from PIL import Image, ImageDraw

from render_models import DUMP, OUT, model, texture

CELL, SCALE, COLS = 104, 5, 12
TINT = (0.80, 0.62, 0.48)  # stand-in for the colour handler on grey tintable layers


def sprite(name):
    value = model(f'trtr:item/{name}')
    if 'elements' in value or 'layer0' not in value['textures']:
        return None
    out = Image.new('RGBA', (16, 16))
    for layer in ('layer0', 'layer1', 'layer2'):
        if layer in value['textures']:
            try:
                pixels = texture(value['textures'][layer]).copy()
            except FileNotFoundError:
                return Image.new('RGBA', (16, 16), (255, 0, 255, 255))
            if '/tint/' in value['textures'][layer] and layer == 'layer0':
                pixels[..., :3] *= TINT
            out.alpha_composite(Image.fromarray((pixels * 255).astype('uint8'), 'RGBA').resize((16, 16), Image.NEAREST))
    return out


def main():
    modules = {}
    for item, info in json.loads(DUMP.read_text(encoding='utf-8'))['items'].items():
        modules.setdefault(info.get('module'), []).append(item.split(':')[1])
    for module in sys.argv[1:] or sorted(modules):
        shown = [(name, art) for name in modules[module] if (art := sprite(name))]
        if not shown:
            continue
        page = Image.new('RGBA', (COLS * CELL, -(-len(shown) // COLS) * CELL), (139, 139, 139, 255))
        pen = ImageDraw.Draw(page)
        for i, (name, art) in enumerate(shown):
            x, y = i % COLS * CELL, i // COLS * CELL
            page.alpha_composite(art.resize((16 * SCALE, 16 * SCALE), Image.NEAREST), (x + 12, y + 2))
            page.alpha_composite(art, (x, y + 66))
            pen.text((x + 2, y + 86), name[:17], fill=(16, 16, 20, 255))
        page.save(OUT / f'items_{module}.png')
        print(module, len(shown), page.size)


if __name__ == '__main__':
    main()
