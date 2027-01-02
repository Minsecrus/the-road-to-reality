"""Fats and soap (docs/020): the triglycerides that a measure of fat is made of, and the boiled soap that comes of
them with lye. Models, tags and translations of chem.Fats, process.Saponification and com.trtr.life.Soapworks.

Soap has no crafting recipe: it is boiled in a stoneware vat and scraped out of it, so what the player needs to know
is in the tooltip. Textures: scripts/paint_soap_textures.py.
"""
from trtr_gen import item_model, lang, tag

item_model('soap')

# A cake of soap is a washing thing, not food or fodder: give it a tag so other modules can ask for "some soap".
tag('item', 'soap', ['trtr:soap'])

lang({
    'item.trtr.soap': ('肥皂', 'Soap'),
    'tooltip.trtr.soap': (
        '炻缸里煮出来的。洗缸、洗手都用它，去掉的是同一个脏：缸洗干净了，下一缸酒、下一缸奶酪的杂菌就少。'
        '硬水里钙先把皂夺去结成垢，所以石灰岩地方洗一回要两块',
        'Boiled in a stoneware vat. It scrubs a crock and washes hands, and takes off the same dirt either way: '
        'a clean crock starts the next ale and the next cheese with fewer of the wrong germs. '
        'In hard water the lime takes the soap first, so a washing where the water comes off limestone costs two cakes'),
    'message.trtr.washed_hands': ('洗干净了手', 'Hands washed'),
    'message.trtr.soap_caustic': ('碱放多了：这块皂辣手', 'Too much lye went in: this cake burns'),
    'message.trtr.soap_greasy': ('碱放少了：这块皂发腻，打不起泡', 'Too little lye went in: this cake is greasy and will not lather'),
    'message.trtr.soap_hard_water': ('水太硬，洗这一回要 %s 块皂', 'The water is hard: this washing takes %s cakes of soap'),
    'message.trtr.vessel_oversalted_soap': ('盐撒过了头，皂粒埋在盐里：添点清水把盐化开再捞', 'too much salt: the soap curds are buried in salt crystals — add a little water to dissolve the salt first'),
    'sense.trtr.soap.good': ('滑而不腻，舌尖不辣', 'Slick, not greasy, and no bite on the tongue'),
    'sense.trtr.soap.caustic': ('舌尖一舔就辣：游离碱多了', 'It bites the tongue: too much free alkali'),
    'sense.trtr.soap.greasy': ('手上发黏：油没皂化完', 'It leaves the hands sticky: the fat never saponified'),

    # —— what a measure of fat is made of (chem.Fats): one ledger for weight, heat and soap
    'substance.trtr.tristearin': ('三硬脂酸甘油酯', 'Tristearin'),
    'substance.trtr.tripalmitin': ('三棕榈酸甘油酯', 'Tripalmitin'),
    'substance.trtr.triolein': ('三油酸甘油酯', 'Triolein'),
    'substance.trtr.glycerol': ('甘油', 'Glycerol'),
    'substance.trtr.sodium_stearate': ('硬脂酸钠', 'Sodium Stearate'),
    'substance.trtr.sodium_palmitate': ('棕榈酸钠', 'Sodium Palmitate'),
    'substance.trtr.sodium_oleate': ('油酸钠', 'Sodium Oleate'),
    'substance.trtr.potassium_stearate': ('硬脂酸钾', 'Potassium Stearate'),
    'substance.trtr.potassium_palmitate': ('棕榈酸钾', 'Potassium Palmitate'),
    'substance.trtr.potassium_oleate': ('油酸钾', 'Potassium Oleate'),

    # —— the six saponifications (process.Saponification): a fat and three of lye make three of soap and one of glycerol
    'reaction.trtr.saponify_tallow_soda': ('牛脂皂化（烧碱）', 'Tallow saponified with caustic soda'),
    'reaction.trtr.saponify_lard_soda': ('猪脂皂化（烧碱）', 'Lard saponified with caustic soda'),
    'reaction.trtr.saponify_oil_soda': ('植物油皂化（烧碱）', 'Plant oil saponified with caustic soda'),
    'reaction.trtr.saponify_tallow_potash': ('牛脂皂化（苛性钾）', 'Tallow saponified with caustic potash'),
    'reaction.trtr.saponify_lard_potash': ('猪脂皂化（苛性钾）', 'Lard saponified with caustic potash'),
    'reaction.trtr.saponify_oil_potash': ('植物油皂化（苛性钾）', 'Plant oil saponified with caustic potash'),
})

print('Soap data generated.')
