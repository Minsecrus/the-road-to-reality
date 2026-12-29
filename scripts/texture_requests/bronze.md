# Texture requests: bronze module (M2c)

Every texture path the models of `scripts/generate_m2c_bronze_data.py` reference. None of them exist yet.
All are 16x16.

| Path | Used by | Description |
|---|---|---|
| `assets/trtr/textures/item/tin_concentrate.png` | item `tin_concentrate` (placer tin) | A small heap of heavy black-brown sand with a few glassy dark grains, like what is left in a gold pan. |
| `assets/trtr/textures/item/tin_ingot.png` | item `tin_ingot` | A cast ingot in the shape of the vanilla copper ingot, bright silver-white with a faint bluish tint. |
| `assets/trtr/textures/item/bronze_ingot.png` | item `bronze_ingot` | A cast ingot in the shape of the vanilla copper ingot, golden-brown, yellower and paler than copper. |
| `assets/trtr/textures/item/tennantite_chunk.png` | item `tennantite_chunk` | A rough ore lump in the style of `malachite_chunk`: steel-grey to iron-black with a dull metallic sheen and a few grey-green tarnish specks. |
| `assets/trtr/textures/item/raw_jar.png` | item `raw_jar` | An unfired, round-bellied jar with a narrow neck, in the damp grey-brown of `tempered_clay` / `raw_crucible`. |
| `assets/trtr/textures/item/jar.png` | item `jar` | The same jar fired: matte orange-red earthenware, slightly sooty near the base. The water level is drawn by the item bar, so one texture serves both empty and full. |
| `assets/trtr/textures/block/tennantite_ore.png` | block `tennantite_ore` (all six faces), and its block item | Stone base like vanilla ore blocks, with steel-grey metallic blebs and veinlets; noticeably greyer and duller than vanilla copper ore, no green. |

Not requested: bronze tools and tool heads are the existing `copper_*` items carrying a tin-bearing
composition. Their arsenical, bronze and white-bronze sprites are painted by
`scripts/paint_upgrade_fire_textures.py` and picked by the client item property `trtr:alloy` (`BronzeClient`).
