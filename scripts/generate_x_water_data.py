"""Water (docs/058): what the wheels, pumps and vessels say about the water they stand in. No blocks or items of its own."""
from trtr_gen import lang

lang({
    'gamerule.trtrFiniteWater': ('死水有限', 'Still water is finite'),
    'gamerule.trtrFiniteWater.description': (
        '开启后，只有河、海和通着它们的渠会自己续水；池塘、水槽和矿坑里的水取一格少一格。关闭后两格水源照原版生出第三格。',
        'When on, only rivers, the sea and ditches open to them refill; ponds, troughs and flooded pits hold what they hold. '
        'When off, two sources make a third as in vanilla.'),
    'message.trtr.pump_outlet_full': ('出水口满了，提上来的水没处去：挖条沟让它流走', 'The outlet is full and the water has nowhere to go: dig a ditch to lead it off'),
    'message.trtr.pump_frozen': ('井里的水冻住了', 'The water below is frozen'),
    'message.trtr.wheel_dry': ('没有水推它', 'No water drives it'),
    'message.trtr.wheel_frozen': ('冻住了', 'Frozen fast'),
    'message.trtr.wheel_drowned': ('轮底的水没处去：往低处挖一条尾水渠', 'The water under it has nowhere to go: dig a tail race'),
    'message.trtr.turbine_no_penstock': ('正上方没有水柱', 'No column of water above it'),
    'message.trtr.turbine_no_tail': ('用过的水没处去：底下或旁边要放得出水', 'Nowhere for the spent water: open a way out below or beside it'),
    'message.trtr.turbine_no_head': ('两头的水一样高，没有落差', 'The water stands as high on both sides: no head'),
    # The casing hides the water: what is left is the sound of it and what the tail race looks like.
    'sense.trtr.turbine.shut': ('闸门关着，尾水静静的', 'The gates are shut, the tail race is still'),
    'sense.trtr.turbine.part': ('闸门半开，水声平稳', 'Gates half open, a steady rush'),
    'sense.trtr.turbine.open': ('闸门大开，尾水翻着白沫', 'Gates wide open, the tail race runs white'),
    'sense.trtr.turbine.starved': ('闸门大开还是呼呼吸气，来水不够', 'Gates wide open and sucking air: the water does not keep up'),
    'message.trtr.water_not_fresh': ('这水是咸的或者脏的，不往里灌', 'Salt or foul: not in a drinking skin'),
})
