"""Carving a casting mould in wet clay (docs/056): the look of a half-carved blank, and the words of the screen.
Texture: paint_m2_textures.py."""
from trtr_gen import item_model, lang, write

item_model('mold_blank_carved')
write('assets/trtr/models/item/mold_blank.json', {
    'parent': 'minecraft:item/generated', 'textures': {'layer0': 'trtr:item/mold_blank'},
    'overrides': [{'predicate': {'trtr:carved': 1}, 'model': 'trtr:item/mold_blank_carved'}]})

lang({
    'item.trtr.mold_blank.carved': ('没刻完的%s', '%s (unfinished)'),
    'scene.trtr.mold.style.note': ('照这个轮廓刮', 'Scrape along this outline'),
    'scene.trtr.mold.clay': ('泥坯', 'Clay slab'),
    'scene.trtr.mold.clay.note': ('轮廓里刮掉了 %s，刮过线 %s。按住左键拖着刮，右键拖着补', '%s of the outline is scraped out, %s past the line. Drag with the left button to scrape, with the right to patch'),
    'scene.trtr.mold.empty.note': ('点一下放上湿范坯', 'Click to lay a mold blank down'),
    'scene.trtr.mold.done.note': ('够准了，点一下取下', 'True enough: click to take it off'),
    'scene.trtr.mold.scraper': ('刮刀', 'Scraper'),
    'scene.trtr.mold.scraper.note': ('拖过泥面就刮掉一层', 'Drag it over the clay to scrape some away'),
    'scene.trtr.mold.lump': ('挖出的泥', 'Scraped clay'),
    'scene.trtr.mold.lump.note': ('刮过了线，拿它补回去', 'Patch with it where you went past the line'),
    'scene.trtr.mold.paddle': ('抹板', 'Smoothing board'),
    'scene.trtr.mold.paddle.note': ('把整块泥抹平重来', 'Smooths the whole slab to start over'),
    'scene.trtr.mold.spare': ('备用的范坯', 'Spare blanks'),
    'scene.trtr.mold.spare.note': ('台上空着的时候，点一下放上一块', 'Click to lay one down when the table is empty'),
})
