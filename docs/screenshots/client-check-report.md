# Client check report

- result: **PASSED**
- client script status: ok
- launcher exit code: 0
- hidden desktop: `trtr_hidden_5872_113281307`; launcher desktop `Default`; watchdog checks: 436; violation: none; timed out: False; seconds: 114.4
- cursor clip rectangle before `0,0 1536x960`, after `0,0 1536x960`, virtual screen `0,0 1536x960`; processes left: 0
- window 1280x720, language zh_cn, 1911 ticks, 5627 frames; cursor-mode resets inside the client: 0
- content: 320 blocks in 1774 distinct appearances, 667 items
- screenshots on disk: 162

## Found by the running client

No missing block or item model, no raw translation key in an item name or tooltip, no tooltip or placement error.

### note: state_changed_on_placement (4)

- `trtr:irrigation_channel`: reach=1 became Block{trtr:irrigation_channel}[reach=0]
- `trtr:lined_irrigation_channel`: reach=1 became Block{trtr:lined_irrigation_channel}[reach=0]
- `trtr:manure_pen`: fill=1 became Block{trtr:manure_pen}[fill=0]
- `trtr:manure_pen`: fill=2 became Block{trtr:manure_pen}[fill=0]

### note: states_truncated (23)

- `trtr:brick_oven`: 28 distinct appearances, showing 16
- `trtr:busbar`: 64 distinct appearances, showing 16
- `trtr:cast_iron_pipe`: 63 distinct appearances, showing 16
- `trtr:ceramic_pipe`: 63 distinct appearances, showing 16
- `trtr:copper_boiler`: 24 distinct appearances, showing 16
- `trtr:cupellation_hearth`: 24 distinct appearances, showing 16
- `trtr:drill_hole`: 18 distinct appearances, showing 16
- `trtr:filter_rack`: 18 distinct appearances, showing 16
- `trtr:float_switch`: 18 distinct appearances, showing 16
- `trtr:gas_pipe`: 63 distinct appearances, showing 16
- `trtr:hand_loom`: 20 distinct appearances, showing 16
- `trtr:hydrometer_switch`: 18 distinct appearances, showing 16
- `trtr:iron_boiler`: 24 distinct appearances, showing 16
- `trtr:lead_pipe`: 63 distinct appearances, showing 16
- `trtr:meat_rack`: 20 distinct appearances, showing 16
- `trtr:oil_press`: 20 distinct appearances, showing 16
- `trtr:overhead_wire`: 64 distinct appearances, showing 16
- `trtr:pressure_switch`: 18 distinct appearances, showing 16
- `trtr:redstone_valve`: 125 distinct appearances, showing 16
- `trtr:steel_boiler`: 24 distinct appearances, showing 16
- `trtr:stock_rod`: 18 distinct appearances, showing 16
- `trtr:valve`: 125 distinct appearances, showing 16
- `trtr:wooden_trough`: 32 distinct appearances, showing 16

## Log: warnings, errors, exceptions

14 WARN/ERROR/FATAL entries in `logs/latest.log`.

### model (0)

none

### blockstate (0)

none

### texture / atlas (0)

none

### shader (1)

- WARN `net.minecraft.client.renderer.ShaderInstance/`: Shader rendertype_entity_translucent_emissive could not find sampler named Sampler2 in the specified shader program.

### exception (1)

- ERROR `com.mojang.authlib.yggdrasil.YggdrasilServicesKeyInfo/`: Failed to request yggdrasil public key

  ```
  com.mojang.authlib.exceptions.MinecraftClientException: Failed to read from https://api.minecraftservices.com/publickeys due to Read timed out
  	at MC-BOOTSTRAP/authlib@6.0.54/com.mojang.authlib.minecraft.client.MinecraftClient.readInputStream(MinecraftClient.java:108) ~[authlib-6.0.54.jar%23118!/:?]
  	at MC-BOOTSTRAP/authlib@6.0.54/com.mojang.authlib.minecraft.client.MinecraftClient.get(MinecraftClient.java:57) ~[authlib-6.0.54.jar%23118!/:?]
  	at MC-BOOTSTRAP/authlib@6.0.54/com.mojang.authlib.yggdrasil.YggdrasilServicesKeyInfo.fetch(YggdrasilServicesKeyInfo.java:114) ~[authlib-6.0.54.jar%23118!/:?]
  	at MC-BOOTSTRAP/authlib@6.0.54/com.mojang.authlib.yggdrasil.YggdrasilServicesKeyInfo$1.run(YggdrasilServicesKeyInfo.java:89) ~[authlib-6.0.54.jar%23118!/:?]
  	at java.base/java.util.concurrent.Executors$RunnableAdapter.call(Executors.java:572) ~[?:?]
  	at java.base/java.util.concurrent.FutureTask.run(FutureTask.java:317) ~[?:?]
  	at java.base/java.util.concurrent.ScheduledThreadPoolExecutor$ScheduledFutureTask.run(ScheduledThreadPoolExecutor.java:304) ~[?:?]
  	at java.base/java.util.concurrent.ThreadPoolExecutor.runWorker(ThreadPoolExecutor.java:1144) ~[?:?]
  	at java.base/java.util.concurrent.ThreadPoolExecutor$Worker.run(ThreadPoolExecutor.java:642) ~[?:?]
  	at java.base/java.lang.Thread.run(Thread.java:1583) [?:?]
  Caused by: java.net.SocketTimeoutException: Read timed out
  	at java.base/sun.nio.ch.NioSocketImpl.timedRead(NioSocketImpl.java:278) ~[?:?]
  	at java.base/sun.nio.ch.NioSocketImpl.implRead(NioSocketImpl.java:304) ~[?:?]
  	at java.base/sun.nio.ch.NioSocketImpl.read(NioSocketImpl.java:346) ~[?:?]
  	at java.base/sun.nio.ch.NioSocketImpl$1.read(NioSocketImpl.java:796) ~[?:?]
  	at java.base/java.net.Socket$SocketInputStream.read(Socket.java:1099) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketInputRecord.read(SSLSocketInputRecord.java:489) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketInputRecord.readHeader(SSLSocketInputRecord.java:483) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketInputRecord.decode(SSLSocketInputRecord.java:160) ~[?:?]
  	at java.base/sun.security.ssl.SSLTransport.decode(SSLTransport.java:111) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketImpl.decode(SSLSocketImpl.java:1505) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketImpl.readHandshakeRecord(SSLSocketImpl.java:1420) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketImpl.startHandshake(SSLSocketImpl.java:455) ~[?:?]
  	at java.base/sun.security.ssl.SSLSocketImpl.startHandshake(SSLSocketImpl.java:426) ~[?:?]
  ... 8 more lines
  ```

### other (12)

- WARN `net.neoforged.fml.loading.FMLConfig/CORE` x2: Configuration file D:\Projects\trtr\.claude\worktrees\agent-a411e45ec1dac4b41\run\client-check\config\fml.toml is not correct. Correcting
- WARN `net.minecraft.commands.Commands/`: Ambiguity between arguments [teleport, location] and [teleport, destination] with inputs: [0.1 -0.5 .9, 0 0 0]
- WARN `net.minecraft.commands.Commands/`: Ambiguity between arguments [teleport, location] and [teleport, targets] with inputs: [0.1 -0.5 .9, 0 0 0]
- WARN `net.minecraft.commands.Commands/`: Ambiguity between arguments [teleport, destination] and [teleport, targets] with inputs: [Player, 0123, @e, dd12be42-52a9-4a91-a8a1-11c01849e498]
- WARN `net.minecraft.commands.Commands/`: Ambiguity between arguments [teleport, targets] and [teleport, destination] with inputs: [Player, 0123, dd12be42-52a9-4a91-a8a1-11c01849e498]
- WARN `net.minecraft.commands.Commands/`: Ambiguity between arguments [teleport, targets, location] and [teleport, targets, destination] with inputs: [0.1 -0.5 .9, 0 0 0]
- WARN `net.minecraft.server.packs.VanillaPackResourcesBuilder/`: Assets URL 'union:/<worktree>/build/moddev/artifacts/neoforge-21.1.248.jar%23189!/assets/.mcassetsroot' uses unexpected schema
- WARN `net.minecraft.server.packs.VanillaPackResourcesBuilder/`: Assets URL 'union:/<worktree>/build/moddev/artifacts/neoforge-21.1.248.jar%23189!/data/.mcassetsroot' uses unexpected schema
- WARN `net.minecraft.client.sounds.SoundEngine/` x2: Missing sound for event: <id>
  - `minecraft:entity.goat.screaming.horn_break`, `minecraft:item.goat_horn.play`
- WARN `net.minecraft.client.multiplayer.ClientPacketListener/`: Ignoring chat session from Dev due to missing Services public key

## Screenshots

### bloomery_1.png

Left to right, back row first: `trtr:bloomery_door[facing=north,open=true]`, `trtr:bloomery_door[facing=north,open=false]`, `trtr:bloomery_door[facing=south,open=true]`, `trtr:bloomery_door[facing=south,open=false]`, `trtr:bloomery_door[facing=west,open=true]`, `trtr:bloomery_door[facing=west,open=false]`, `trtr:bloomery_door[facing=east,open=true]`, `trtr:bloomery_door[facing=east,open=false]`, `trtr:bloomery_tap_hole[facing=north,lit=true]`, `trtr:bloomery_tap_hole[facing=north,lit=false]`, `trtr:bloomery_tap_hole[facing=south,lit=true]`, `trtr:bloomery_tap_hole[facing=south,lit=false]`, `trtr:bloomery_tap_hole[facing=west,lit=true]`, `trtr:bloomery_tap_hole[facing=west,lit=false]`, `trtr:bloomery_tap_hole[facing=east,lit=true]`, `trtr:bloomery_tap_hole[facing=east,lit=false]`, `trtr:bloomery_tuyere[facing=north]`, `trtr:bloomery_tuyere[facing=south]`

### bloomery_2.png

Left to right, back row first: `trtr:bloomery_tuyere[facing=west]`, `trtr:bloomery_tuyere[facing=east]`

### bloomery_items_1.png

Row by row: `trtr:bloomery_tap_hole`, `trtr:bloomery_tuyere`, `trtr:bloomery_door`, `trtr:roasted_iron_ore`, `trtr:pig_iron`, `trtr:lime_flux`

### bronze_1.png

Left to right, back row first: `trtr:tennantite_ore`

### bronze_items_1.png

Row by row: `trtr:tin_concentrate`, `trtr:tin_ingot`, `trtr:bronze_ingot`, `trtr:tennantite_chunk`, `trtr:raw_jar`, `trtr:jar`, `trtr:wood_tar`, `trtr:bell_wax_model`, `trtr:dull_bell`, `trtr:tennantite_ore`

### chemworks_1.png

Left to right, back row first: `trtr:bell_jar`, `trtr:bleach_chamber[facing=north]`, `trtr:bleach_chamber[facing=south]`, `trtr:bleach_chamber[facing=west]`, `trtr:bleach_chamber[facing=east]`, `trtr:carbonating_tower[facing=north]`, `trtr:carbonating_tower[facing=south]`, `trtr:carbonating_tower[facing=west]`, `trtr:carbonating_tower[facing=east]`, `trtr:cast_concrete`, `trtr:cement_kiln[facing=north,running=true]`, `trtr:cement_kiln[facing=north,running=false]`, `trtr:cement_kiln[facing=south,running=true]`, `trtr:cement_kiln[facing=south,running=false]`, `trtr:cement_kiln[facing=west,running=true]`, `trtr:cement_kiln[facing=west,running=false]`, `trtr:cement_kiln[facing=east,running=true]`, `trtr:cement_kiln[facing=east,running=false]`

### chemworks_2.png

Left to right, back row first: `trtr:contact_converter[facing=north,fitted=true]`, `trtr:contact_converter[facing=north,fitted=false]`, `trtr:contact_converter[facing=south,fitted=true]`, `trtr:contact_converter[facing=south,fitted=false]`, `trtr:contact_converter[facing=west,fitted=true]`, `trtr:contact_converter[facing=west,fitted=false]`, `trtr:contact_converter[facing=east,fitted=true]`, `trtr:contact_converter[facing=east,fitted=false]`, `trtr:formwork`, `trtr:fresh_concrete`, `trtr:fresh_reinforced_concrete`, `trtr:gay_lussac_tower[facing=north]`, `trtr:gay_lussac_tower[facing=south]`, `trtr:gay_lussac_tower[facing=west]`, `trtr:gay_lussac_tower[facing=east]`, `trtr:glover_tower[facing=north]`, `trtr:glover_tower[facing=south]`, `trtr:glover_tower[facing=west]`

### chemworks_3.png

Left to right, back row first: `trtr:glover_tower[facing=east]`, `trtr:lead_chamber[facing=north]`, `trtr:lead_chamber[facing=south]`, `trtr:lead_chamber[facing=west]`, `trtr:lead_chamber[facing=east]`, `trtr:nitre_bed[fill=0]`, `trtr:nitre_bed[fill=1]`, `trtr:nitre_bed[fill=2]`, `trtr:reinforced_concrete`, `trtr:sulfur_burner[facing=north,lit=true]`, `trtr:sulfur_burner[facing=north,lit=false]`, `trtr:sulfur_burner[facing=south,lit=true]`, `trtr:sulfur_burner[facing=south,lit=false]`, `trtr:sulfur_burner[facing=west,lit=true]`, `trtr:sulfur_burner[facing=west,lit=false]`, `trtr:sulfur_burner[facing=east,lit=true]`, `trtr:sulfur_burner[facing=east,lit=false]`

### chemworks_items_1.png

Row by row: `trtr:cement_raw_mix`, `trtr:cement_raw_meal`, `trtr:cement_clinker`, `trtr:ground_clinker`, `trtr:cement`, `trtr:reinforcing_bar`, `trtr:nitre_dirt`, `trtr:saltpeter`, `trtr:salt_cake`, `trtr:black_ash_charge`, `trtr:black_ash`, `trtr:soda_ash`, `trtr:caustic_soda`, `trtr:bleaching_powder`, `trtr:platinum_net`, `trtr:vanadium_catalyst`, `trtr:crude_ammonia_liquor`, `trtr:cement_kiln`, `trtr:formwork`, `trtr:fresh_concrete`, `trtr:fresh_reinforced_concrete`, `trtr:cast_concrete`, `trtr:reinforced_concrete`, `trtr:nitre_bed`, `trtr:bell_jar`, `trtr:sulfur_burner`, `trtr:lead_chamber`, `trtr:glover_tower`, `trtr:gay_lussac_tower`, `trtr:contact_converter`, `trtr:carbonating_tower`, `trtr:bleach_chamber`

### civ_items_1.png

Row by row: `trtr:stone_bead`, `trtr:potsherd`, `trtr:ochre`

### core_1.png

Left to right, back row first: `trtr:bellows[facing=north]`, `trtr:bellows[facing=south]`, `trtr:bellows[facing=west]`, `trtr:bellows[facing=east]`, `trtr:charcoal_heap[count=1]`, `trtr:charcoal_heap[count=2]`, `trtr:charcoal_heap[count=3]`, `trtr:crucible_furnace[facing=north,lit=true,open=true]`, `trtr:crucible_furnace[facing=north,lit=true,open=false]`, `trtr:crucible_furnace[facing=north,lit=false,open=true]`, `trtr:crucible_furnace[facing=north,lit=false,open=false]`, `trtr:crucible_furnace[facing=south,lit=true,open=true]`, `trtr:crucible_furnace[facing=south,lit=true,open=false]`, `trtr:crucible_furnace[facing=south,lit=false,open=true]`, `trtr:crucible_furnace[facing=south,lit=false,open=false]`, `trtr:crucible_furnace[facing=west,lit=true,open=true]`, `trtr:crucible_furnace[facing=west,lit=true,open=false]`, `trtr:crucible_furnace[facing=west,lit=false,open=true]`

### core_2.png

Left to right, back row first: `trtr:crucible_furnace[facing=west,lit=false,open=false]`, `trtr:crucible_furnace[facing=east,lit=true,open=true]`, `trtr:crucible_furnace[facing=east,lit=true,open=false]`, `trtr:crucible_furnace[facing=east,lit=false,open=true]`, `trtr:crucible_furnace[facing=east,lit=false,open=false]`, `trtr:drying_rack[facing=north,stage=0]`, `trtr:drying_rack[facing=north,stage=1]`, `trtr:drying_rack[facing=north,stage=2]`, `trtr:drying_rack[facing=north,stage=3]`, `trtr:drying_rack[facing=south,stage=0]`, `trtr:drying_rack[facing=south,stage=1]`, `trtr:drying_rack[facing=south,stage=2]`, `trtr:drying_rack[facing=south,stage=3]`, `trtr:drying_rack[facing=west,stage=0]`, `trtr:drying_rack[facing=west,stage=1]`, `trtr:drying_rack[facing=west,stage=2]`, `trtr:drying_rack[facing=west,stage=3]`, `trtr:drying_rack[facing=east,stage=0]`

### core_3.png

Left to right, back row first: `trtr:drying_rack[facing=east,stage=1]`, `trtr:drying_rack[facing=east,stage=2]`, `trtr:drying_rack[facing=east,stage=3]`, `trtr:firewood_stack[axis=x,lit=true]`, `trtr:firewood_stack[axis=x,lit=false]`, `trtr:firewood_stack[axis=z,lit=true]`, `trtr:firewood_stack[axis=z,lit=false]`, `trtr:kiln[facing=north,lit=true]`, `trtr:kiln[facing=north,lit=false]`, `trtr:kiln[facing=south,lit=true]`, `trtr:kiln[facing=south,lit=false]`, `trtr:kiln[facing=west,lit=true]`, `trtr:kiln[facing=west,lit=false]`, `trtr:kiln[facing=east,lit=true]`, `trtr:kiln[facing=east,lit=false]`, `trtr:loose_stone`, `trtr:malachite_float`, `trtr:malachite_ore[grade=poor]`

### core_4.png

Left to right, back row first: `trtr:malachite_ore[grade=medium]`, `trtr:malachite_ore[grade=rich]`, `trtr:soft_rock`

### core_items_1.png

Row by row: `trtr:flint_shard`, `trtr:plant_fiber`, `trtr:flint_blade`, `trtr:rope`, `trtr:hide`, `trtr:scraped_hide`, `trtr:grass_bundle`, `trtr:fire_drill`, `trtr:flint_axe`, `trtr:flint_knife`, `trtr:flint_shovel`, `trtr:flint_hoe`, `trtr:crude_stone_pickaxe`, `trtr:firewood`, `trtr:tempered_clay`, `trtr:raw_crucible`, `trtr:crucible`, `trtr:mold_blank`, `trtr:malachite_chunk`, `trtr:crushed_ore`, `trtr:ore_concentrate`, `trtr:slag`, `trtr:crude_copper`, `trtr:stone_hammer`, `trtr:sieve`, `trtr:copper_pickaxe`, `trtr:copper_axe`, `trtr:copper_shovel`, `trtr:copper_hoe`, `trtr:copper_knife`, `trtr:loose_stone`, `trtr:soft_rock`, `trtr:drying_rack`, `trtr:firewood_stack`, `trtr:charcoal_heap`, `trtr:kiln`, `trtr:crucible_furnace`, `trtr:bellows`, `trtr:malachite_ore`, `trtr:malachite_float`, `trtr:raw_ingot_mold`, `trtr:ingot_mold`, `trtr:raw_pickaxe_mold`, `trtr:pickaxe_mold`, `trtr:copper_pickaxe_head`, `trtr:raw_axe_mold`, `trtr:axe_mold`, `trtr:copper_axe_head`, `trtr:raw_shovel_mold`, `trtr:shovel_mold`, `trtr:copper_shovel_head`, `trtr:raw_hoe_mold`, `trtr:hoe_mold`, `trtr:copper_hoe_head`, `trtr:raw_knife_mold`, `trtr:knife_mold`, `trtr:copper_knife_head`, `trtr:raw_bell_mold`, `trtr:bell_mold`

### dressing_1.png

Left to right, back row first: `trtr:ball_mill[facing=north,running=true]`, `trtr:ball_mill[facing=north,running=false]`, `trtr:ball_mill[facing=south,running=true]`, `trtr:ball_mill[facing=south,running=false]`, `trtr:ball_mill[facing=west,running=true]`, `trtr:ball_mill[facing=west,running=false]`, `trtr:ball_mill[facing=east,running=true]`, `trtr:ball_mill[facing=east,running=false]`, `trtr:buddle[facing=north,running=true]`, `trtr:buddle[facing=north,running=false]`, `trtr:buddle[facing=south,running=true]`, `trtr:buddle[facing=south,running=false]`, `trtr:buddle[facing=west,running=true]`, `trtr:buddle[facing=west,running=false]`, `trtr:buddle[facing=east,running=true]`, `trtr:buddle[facing=east,running=false]`, `trtr:edge_runner_mill[facing=north,running=true]`, `trtr:edge_runner_mill[facing=north,running=false]`

### dressing_2.png

Left to right, back row first: `trtr:edge_runner_mill[facing=south,running=true]`, `trtr:edge_runner_mill[facing=south,running=false]`, `trtr:edge_runner_mill[facing=west,running=true]`, `trtr:edge_runner_mill[facing=west,running=false]`, `trtr:edge_runner_mill[facing=east,running=true]`, `trtr:edge_runner_mill[facing=east,running=false]`, `trtr:flotation_cell[facing=north,running=true]`, `trtr:flotation_cell[facing=north,running=false]`, `trtr:flotation_cell[facing=south,running=true]`, `trtr:flotation_cell[facing=south,running=false]`, `trtr:flotation_cell[facing=west,running=true]`, `trtr:flotation_cell[facing=west,running=false]`, `trtr:flotation_cell[facing=east,running=true]`, `trtr:flotation_cell[facing=east,running=false]`, `trtr:jaw_crusher[facing=north,running=true]`, `trtr:jaw_crusher[facing=north,running=false]`, `trtr:jaw_crusher[facing=south,running=true]`, `trtr:jaw_crusher[facing=south,running=false]`

### dressing_3.png

Left to right, back row first: `trtr:jaw_crusher[facing=west,running=true]`, `trtr:jaw_crusher[facing=west,running=false]`, `trtr:jaw_crusher[facing=east,running=true]`, `trtr:jaw_crusher[facing=east,running=false]`, `trtr:magnetic_separator[facing=north,running=true]`, `trtr:magnetic_separator[facing=north,running=false]`, `trtr:magnetic_separator[facing=south,running=true]`, `trtr:magnetic_separator[facing=south,running=false]`, `trtr:magnetic_separator[facing=west,running=true]`, `trtr:magnetic_separator[facing=west,running=false]`, `trtr:magnetic_separator[facing=east,running=true]`, `trtr:magnetic_separator[facing=east,running=false]`, `trtr:ore_jig[facing=north,running=true]`, `trtr:ore_jig[facing=north,running=false]`, `trtr:ore_jig[facing=south,running=true]`, `trtr:ore_jig[facing=south,running=false]`, `trtr:ore_jig[facing=west,running=true]`, `trtr:ore_jig[facing=west,running=false]`

### dressing_4.png

Left to right, back row first: `trtr:ore_jig[facing=east,running=true]`, `trtr:ore_jig[facing=east,running=false]`, `trtr:ore_mortar`, `trtr:ore_sluice[facing=north]`, `trtr:ore_sluice[facing=south]`, `trtr:ore_sluice[facing=west]`, `trtr:ore_sluice[facing=east]`, `trtr:ore_sorting_table[waste=0]`, `trtr:ore_sorting_table[waste=1]`, `trtr:ore_sorting_table[waste=2]`, `trtr:roast_heap[lit=true]`, `trtr:roast_heap[lit=false]`, `trtr:shaking_table[facing=north,running=true]`, `trtr:shaking_table[facing=north,running=false]`, `trtr:shaking_table[facing=south,running=true]`, `trtr:shaking_table[facing=south,running=false]`, `trtr:shaking_table[facing=west,running=true]`, `trtr:shaking_table[facing=west,running=false]`

### dressing_5.png

Left to right, back row first: `trtr:shaking_table[facing=east,running=true]`, `trtr:shaking_table[facing=east,running=false]`

### dressing_items_1.png

Row by row: `trtr:tailings`, `trtr:flotation_reagent`, `trtr:gold_pan`, `trtr:hand_lodestone`, `trtr:ore_sorting_table`, `trtr:ore_mortar`, `trtr:ore_sluice`, `trtr:roast_heap`, `trtr:edge_runner_mill`, `trtr:jaw_crusher`, `trtr:ball_mill`, `trtr:buddle`, `trtr:ore_jig`, `trtr:shaking_table`, `trtr:flotation_cell`, `trtr:magnetic_separator`

### electric_1.png

Left to right, back row first: `trtr:ammeter[facing=north]`, `trtr:ammeter[facing=south]`, `trtr:ammeter[facing=west]`, `trtr:ammeter[facing=east]`, `trtr:arc_furnace[facing=north,running=true]`, `trtr:arc_furnace[facing=north,running=false]`, `trtr:arc_furnace[facing=south,running=true]`, `trtr:arc_furnace[facing=south,running=false]`, `trtr:arc_furnace[facing=west,running=true]`, `trtr:arc_furnace[facing=west,running=false]`, `trtr:arc_furnace[facing=east,running=true]`, `trtr:arc_furnace[facing=east,running=false]`, `trtr:arc_lamp[facing=north,level=0]`, `trtr:arc_lamp[facing=north,level=1]`, `trtr:arc_lamp[facing=south,level=0]`, `trtr:arc_lamp[facing=south,level=1]`, `trtr:arc_lamp[facing=west,level=0]`, `trtr:arc_lamp[facing=west,level=1]`

### electric_10.png

Left to right, back row first: `trtr:resistance_furnace[facing=east,running=true]`, `trtr:resistance_furnace[facing=east,running=false]`, `trtr:telegraph[facing=north]`, `trtr:telegraph[facing=south]`, `trtr:telegraph[facing=west]`, `trtr:telegraph[facing=east]`, `trtr:voltaic_pile[facing=north]`, `trtr:voltaic_pile[facing=south]`, `trtr:voltaic_pile[facing=west]`, `trtr:voltaic_pile[facing=east]`, `trtr:voltmeter[facing=north]`, `trtr:voltmeter[facing=south]`, `trtr:voltmeter[facing=west]`, `trtr:voltmeter[facing=east]`, `trtr:water_electrolyser[facing=north]`, `trtr:water_electrolyser[facing=south]`, `trtr:water_electrolyser[facing=west]`, `trtr:water_electrolyser[facing=east]`

### electric_11.png

Left to right, back row first: `trtr:water_turbine[facing=north,running=true]`, `trtr:water_turbine[facing=north,running=false]`, `trtr:water_turbine[facing=south,running=true]`, `trtr:water_turbine[facing=south,running=false]`, `trtr:water_turbine[facing=west,running=true]`, `trtr:water_turbine[facing=west,running=false]`, `trtr:water_turbine[facing=east,running=true]`, `trtr:water_turbine[facing=east,running=false]`, `trtr:zinc_electrowinning_cell[facing=north]`, `trtr:zinc_electrowinning_cell[facing=south]`, `trtr:zinc_electrowinning_cell[facing=west]`, `trtr:zinc_electrowinning_cell[facing=east]`

### electric_2.png

Left to right, back row first: `trtr:arc_lamp[facing=east,level=0]`, `trtr:arc_lamp[facing=east,level=1]`, `trtr:busbar[north=true,south=true,up=true,west=true]`, `trtr:busbar[north=true,south=true,up=true,west=false]`, `trtr:busbar[north=true,south=true,up=false,west=true]`, `trtr:busbar[north=true,south=true,up=false,west=false]`, `trtr:busbar[north=true,south=false,up=true,west=true]`, `trtr:busbar[north=true,south=false,up=true,west=false]`, `trtr:busbar[north=true,south=false,up=false,west=true]`, `trtr:busbar[north=true,south=false,up=false,west=false]`, `trtr:busbar[north=false,south=true,up=true,west=true]`, `trtr:busbar[north=false,south=true,up=true,west=false]`, `trtr:busbar[north=false,south=true,up=false,west=true]`, `trtr:busbar[north=false,south=true,up=false,west=false]`, `trtr:busbar[north=false,south=false,up=true,west=true]`, `trtr:busbar[north=false,south=false,up=true,west=false]`, `trtr:busbar[north=false,south=false,up=false,west=true]`, `trtr:busbar[north=false,south=false,up=false,west=false]`

### electric_3.png

Left to right, back row first: `trtr:contactor[facing=north,open=true]`, `trtr:contactor[facing=north,open=false]`, `trtr:contactor[facing=south,open=true]`, `trtr:contactor[facing=south,open=false]`, `trtr:contactor[facing=west,open=true]`, `trtr:contactor[facing=west,open=false]`, `trtr:contactor[facing=east,open=true]`, `trtr:contactor[facing=east,open=false]`, `trtr:copper_refining_cell[facing=north]`, `trtr:copper_refining_cell[facing=south]`, `trtr:copper_refining_cell[facing=west]`, `trtr:copper_refining_cell[facing=east]`, `trtr:current_relay[facing=north]`, `trtr:current_relay[facing=south]`, `trtr:current_relay[facing=west]`, `trtr:current_relay[facing=east]`, `trtr:daniell_cell[facing=north]`, `trtr:daniell_cell[facing=south]`

### electric_4.png

Left to right, back row first: `trtr:daniell_cell[facing=west]`, `trtr:daniell_cell[facing=east]`, `trtr:diaphragm_cell[facing=north]`, `trtr:diaphragm_cell[facing=south]`, `trtr:diaphragm_cell[facing=west]`, `trtr:diaphragm_cell[facing=east]`, `trtr:downs_cell[facing=north,running=true]`, `trtr:downs_cell[facing=north,running=false]`, `trtr:downs_cell[facing=south,running=true]`, `trtr:downs_cell[facing=south,running=false]`, `trtr:downs_cell[facing=west,running=true]`, `trtr:downs_cell[facing=west,running=false]`, `trtr:downs_cell[facing=east,running=true]`, `trtr:downs_cell[facing=east,running=false]`, `trtr:dynamo[facing=north,running=true]`, `trtr:dynamo[facing=north,running=false]`, `trtr:dynamo[facing=south,running=true]`, `trtr:dynamo[facing=south,running=false]`

### electric_5.png

Left to right, back row first: `trtr:dynamo[facing=west,running=true]`, `trtr:dynamo[facing=west,running=false]`, `trtr:dynamo[facing=east,running=true]`, `trtr:dynamo[facing=east,running=false]`, `trtr:electric_motor[facing=north,running=true]`, `trtr:electric_motor[facing=north,running=false]`, `trtr:electric_motor[facing=south,running=true]`, `trtr:electric_motor[facing=south,running=false]`, `trtr:electric_motor[facing=west,running=true]`, `trtr:electric_motor[facing=west,running=false]`, `trtr:electric_motor[facing=east,running=true]`, `trtr:electric_motor[facing=east,running=false]`, `trtr:fuse_box[facing=north,open=true]`, `trtr:fuse_box[facing=north,open=false]`, `trtr:fuse_box[facing=south,open=true]`, `trtr:fuse_box[facing=south,open=false]`, `trtr:fuse_box[facing=west,open=true]`, `trtr:fuse_box[facing=west,open=false]`

### electric_6.png

Left to right, back row first: `trtr:fuse_box[facing=east,open=true]`, `trtr:fuse_box[facing=east,open=false]`, `trtr:hall_heroult_cell[facing=north,running=true]`, `trtr:hall_heroult_cell[facing=north,running=false]`, `trtr:hall_heroult_cell[facing=south,running=true]`, `trtr:hall_heroult_cell[facing=south,running=false]`, `trtr:hall_heroult_cell[facing=west,running=true]`, `trtr:hall_heroult_cell[facing=west,running=false]`, `trtr:hall_heroult_cell[facing=east,running=true]`, `trtr:hall_heroult_cell[facing=east,running=false]`, `trtr:incandescent_lamp[facing=north,level=0]`, `trtr:incandescent_lamp[facing=north,level=1]`, `trtr:incandescent_lamp[facing=north,level=8]`, `trtr:incandescent_lamp[facing=south,level=0]`, `trtr:incandescent_lamp[facing=south,level=1]`, `trtr:incandescent_lamp[facing=south,level=8]`, `trtr:incandescent_lamp[facing=west,level=0]`, `trtr:incandescent_lamp[facing=west,level=1]`

### electric_7.png

Left to right, back row first: `trtr:incandescent_lamp[facing=west,level=8]`, `trtr:incandescent_lamp[facing=east,level=0]`, `trtr:incandescent_lamp[facing=east,level=1]`, `trtr:incandescent_lamp[facing=east,level=8]`, `trtr:knife_switch[facing=north,open=true]`, `trtr:knife_switch[facing=north,open=false]`, `trtr:knife_switch[facing=south,open=true]`, `trtr:knife_switch[facing=south,open=false]`, `trtr:knife_switch[facing=west,open=true]`, `trtr:knife_switch[facing=west,open=false]`, `trtr:knife_switch[facing=east,open=true]`, `trtr:knife_switch[facing=east,open=false]`, `trtr:lead_acid_battery[facing=north]`, `trtr:lead_acid_battery[facing=south]`, `trtr:lead_acid_battery[facing=west]`, `trtr:lead_acid_battery[facing=east]`, `trtr:magnesium_cell[facing=north,running=true]`, `trtr:magnesium_cell[facing=north,running=false]`

### electric_8.png

Left to right, back row first: `trtr:magnesium_cell[facing=south,running=true]`, `trtr:magnesium_cell[facing=south,running=false]`, `trtr:magnesium_cell[facing=west,running=true]`, `trtr:magnesium_cell[facing=west,running=false]`, `trtr:magnesium_cell[facing=east,running=true]`, `trtr:magnesium_cell[facing=east,running=false]`, `trtr:mercury_cell[facing=north]`, `trtr:mercury_cell[facing=south]`, `trtr:mercury_cell[facing=west]`, `trtr:mercury_cell[facing=east]`, `trtr:overhead_wire[north=true,south=true,up=true,west=true]`, `trtr:overhead_wire[north=true,south=true,up=true,west=false]`, `trtr:overhead_wire[north=true,south=true,up=false,west=true]`, `trtr:overhead_wire[north=true,south=true,up=false,west=false]`, `trtr:overhead_wire[north=true,south=false,up=true,west=true]`, `trtr:overhead_wire[north=true,south=false,up=true,west=false]`, `trtr:overhead_wire[north=true,south=false,up=false,west=true]`, `trtr:overhead_wire[north=true,south=false,up=false,west=false]`

### electric_9.png

Left to right, back row first: `trtr:overhead_wire[north=false,south=true,up=true,west=true]`, `trtr:overhead_wire[north=false,south=true,up=true,west=false]`, `trtr:overhead_wire[north=false,south=true,up=false,west=true]`, `trtr:overhead_wire[north=false,south=true,up=false,west=false]`, `trtr:overhead_wire[north=false,south=false,up=true,west=true]`, `trtr:overhead_wire[north=false,south=false,up=true,west=false]`, `trtr:overhead_wire[north=false,south=false,up=false,west=true]`, `trtr:overhead_wire[north=false,south=false,up=false,west=false]`, `trtr:plating_bath[facing=north]`, `trtr:plating_bath[facing=south]`, `trtr:plating_bath[facing=west]`, `trtr:plating_bath[facing=east]`, `trtr:resistance_furnace[facing=north,running=true]`, `trtr:resistance_furnace[facing=north,running=false]`, `trtr:resistance_furnace[facing=south,running=true]`, `trtr:resistance_furnace[facing=south,running=false]`, `trtr:resistance_furnace[facing=west,running=true]`, `trtr:resistance_furnace[facing=west,running=false]`

### electric_items_1.png

Row by row: `trtr:metal_button`, `trtr:anode_slime`, `trtr:porcelain_insulator`, `trtr:draw_plate`, `trtr:fuse_link`, `trtr:green_electrode`, `trtr:graphite_electrode`, `trtr:overhead_wire`, `trtr:busbar`, `trtr:knife_switch`, `trtr:fuse_box`, `trtr:ammeter`, `trtr:voltmeter`, `trtr:current_relay`, `trtr:contactor`, `trtr:voltaic_pile`, `trtr:daniell_cell`, `trtr:lead_acid_battery`, `trtr:dynamo`, `trtr:electric_motor`, `trtr:water_turbine`, `trtr:copper_refining_cell`, `trtr:zinc_electrowinning_cell`, `trtr:water_electrolyser`, `trtr:diaphragm_cell`, `trtr:mercury_cell`, `trtr:downs_cell`, `trtr:magnesium_cell`, `trtr:hall_heroult_cell`, `trtr:plating_bath`, `trtr:resistance_furnace`, `trtr:arc_furnace`, `trtr:telegraph`, `trtr:incandescent_lamp`, `trtr:arc_lamp`

### environment_1.png

Left to right, back row first: `trtr:neutralization_pond[fill=0]`, `trtr:neutralization_pond[fill=1]`, `trtr:neutralization_pond[fill=2]`, `trtr:slag_bricks`, `trtr:slag_paving`, `trtr:sulfide_waste`, `trtr:tailings_pond[fill=0]`, `trtr:tailings_pond[fill=1]`, `trtr:tailings_pond[fill=2]`

### environment_items_1.png

Row by row: `trtr:neutralization_pond`, `trtr:tailings_pond`, `trtr:sulfide_waste`, `trtr:slag_bricks`, `trtr:slag_paving`, `trtr:ground_slag`, `trtr:iron_red_pigment`

### fluid_1.png

Left to right, back row first: `trtr:absorption_tower`, `trtr:cast_iron_pipe[north=true,south=true,up=true,west=true]`, `trtr:cast_iron_pipe[north=true,south=true,up=true,west=false]`, `trtr:cast_iron_pipe[north=true,south=true,up=false,west=true]`, `trtr:cast_iron_pipe[north=true,south=true,up=false,west=false]`, `trtr:cast_iron_pipe[north=true,south=false,up=true,west=true]`, `trtr:cast_iron_pipe[north=true,south=false,up=true,west=false]`, `trtr:cast_iron_pipe[north=true,south=false,up=false,west=true]`, `trtr:cast_iron_pipe[north=true,south=false,up=false,west=false]`, `trtr:cast_iron_pipe[north=false,south=true,up=true,west=true]`, `trtr:cast_iron_pipe[north=false,south=true,up=true,west=false]`, `trtr:cast_iron_pipe[north=false,south=true,up=false,west=true]`, `trtr:cast_iron_pipe[north=false,south=true,up=false,west=false]`, `trtr:cast_iron_pipe[north=false,south=false,up=true,west=true]`, `trtr:cast_iron_pipe[north=false,south=false,up=true,west=false]`, `trtr:cast_iron_pipe[north=false,south=false,up=false,west=true]`, `trtr:cast_iron_pipe[north=false,south=false,up=false,west=false]`, `trtr:ceramic_pipe[north=true,south=true,up=true,west=true]`

### fluid_10.png

Left to right, back row first: `trtr:large_barrel[fill=2,liquid=acid]`, `trtr:large_barrel[fill=2,liquid=lye]`, `trtr:leaching_tank[fill=0,liquid=water]`, `trtr:leaching_tank[fill=1,liquid=water]`, `trtr:leaching_tank[fill=1,liquid=brine]`, `trtr:leaching_tank[fill=1,liquid=acid]`, `trtr:leaching_tank[fill=1,liquid=lye]`, `trtr:leaching_tank[fill=2,liquid=water]`, `trtr:leaching_tank[fill=2,liquid=brine]`, `trtr:leaching_tank[fill=2,liquid=acid]`, `trtr:leaching_tank[fill=2,liquid=lye]`, `trtr:lead_evaporating_pan[fill=0,liquid=water]`, `trtr:lead_evaporating_pan[fill=1,liquid=water]`, `trtr:lead_evaporating_pan[fill=1,liquid=brine]`, `trtr:lead_evaporating_pan[fill=1,liquid=acid]`, `trtr:lead_evaporating_pan[fill=1,liquid=lye]`, `trtr:lead_evaporating_pan[fill=2,liquid=water]`, `trtr:lead_evaporating_pan[fill=2,liquid=brine]`

### fluid_11.png

Left to right, back row first: `trtr:lead_evaporating_pan[fill=2,liquid=acid]`, `trtr:lead_evaporating_pan[fill=2,liquid=lye]`, `trtr:lead_pipe[north=true,south=true,up=true,west=true]`, `trtr:lead_pipe[north=true,south=true,up=true,west=false]`, `trtr:lead_pipe[north=true,south=true,up=false,west=true]`, `trtr:lead_pipe[north=true,south=true,up=false,west=false]`, `trtr:lead_pipe[north=true,south=false,up=true,west=true]`, `trtr:lead_pipe[north=true,south=false,up=true,west=false]`, `trtr:lead_pipe[north=true,south=false,up=false,west=true]`, `trtr:lead_pipe[north=true,south=false,up=false,west=false]`, `trtr:lead_pipe[north=false,south=true,up=true,west=true]`, `trtr:lead_pipe[north=false,south=true,up=true,west=false]`, `trtr:lead_pipe[north=false,south=true,up=false,west=true]`, `trtr:lead_pipe[north=false,south=true,up=false,west=false]`, `trtr:lead_pipe[north=false,south=false,up=true,west=true]`, `trtr:lead_pipe[north=false,south=false,up=true,west=false]`, `trtr:lead_pipe[north=false,south=false,up=false,west=true]`, `trtr:lead_pipe[north=false,south=false,up=false,west=false]`

### fluid_12.png

Left to right, back row first: `trtr:lead_tank[fill=0,liquid=water]`, `trtr:lead_tank[fill=1,liquid=water]`, `trtr:lead_tank[fill=1,liquid=brine]`, `trtr:lead_tank[fill=1,liquid=acid]`, `trtr:lead_tank[fill=1,liquid=lye]`, `trtr:lead_tank[fill=2,liquid=water]`, `trtr:lead_tank[fill=2,liquid=brine]`, `trtr:lead_tank[fill=2,liquid=acid]`, `trtr:lead_tank[fill=2,liquid=lye]`, `trtr:pressure_switch[facing=north,power=0]`, `trtr:pressure_switch[facing=north,power=1]`, `trtr:pressure_switch[facing=north,power=8]`, `trtr:pressure_switch[facing=east,power=0]`, `trtr:pressure_switch[facing=east,power=1]`, `trtr:pressure_switch[facing=east,power=8]`, `trtr:pressure_switch[facing=south,power=0]`, `trtr:pressure_switch[facing=south,power=1]`, `trtr:pressure_switch[facing=south,power=8]`

### fluid_13.png

Left to right, back row first: `trtr:pressure_switch[facing=west,power=0]`, `trtr:pressure_switch[facing=west,power=1]`, `trtr:pressure_switch[facing=west,power=8]`, `trtr:pressure_switch[facing=up,power=0]`, `trtr:pressure_switch[facing=up,power=1]`, `trtr:pressure_switch[facing=up,power=8]`, `trtr:pressure_switch[facing=down,power=0]`, `trtr:pump[facing=north,running=true]`, `trtr:pump[facing=north,running=false]`, `trtr:pump[facing=east,running=true]`, `trtr:pump[facing=east,running=false]`, `trtr:pump[facing=south,running=true]`, `trtr:pump[facing=south,running=false]`, `trtr:pump[facing=west,running=true]`, `trtr:pump[facing=west,running=false]`, `trtr:pump[facing=up,running=true]`, `trtr:pump[facing=up,running=false]`, `trtr:pump[facing=down,running=true]`

### fluid_14.png

Left to right, back row first: `trtr:pump[facing=down,running=false]`, `trtr:redstone_valve[north=true,open=true,south=true,up=true,west=true]`, `trtr:redstone_valve[north=true,open=true,south=true,up=true,west=false]`, `trtr:redstone_valve[north=true,open=true,south=true,up=false,west=true]`, `trtr:redstone_valve[north=true,open=true,south=true,up=false,west=false]`, `trtr:redstone_valve[north=true,open=true,south=false,up=true,west=true]`, `trtr:redstone_valve[north=true,open=true,south=false,up=true,west=false]`, `trtr:redstone_valve[north=true,open=true,south=false,up=false,west=true]`, `trtr:redstone_valve[north=true,open=true,south=false,up=false,west=false]`, `trtr:redstone_valve[north=true,open=false,south=true,up=true,west=false]`, `trtr:redstone_valve[north=true,open=false,south=true,up=false,west=true]`, `trtr:redstone_valve[north=true,open=false,south=true,up=false,west=false]`, `trtr:redstone_valve[north=true,open=false,south=false,up=true,west=true]`, `trtr:redstone_valve[north=true,open=false,south=false,up=true,west=false]`, `trtr:redstone_valve[north=true,open=false,south=false,up=false,west=true]`, `trtr:redstone_valve[north=true,open=false,south=false,up=false,west=false]`, `trtr:redstone_valve[north=false,open=true,south=true,up=true,west=true]`, `trtr:retort[facing=north]`

### fluid_15.png

Left to right, back row first: `trtr:retort[facing=south]`, `trtr:retort[facing=west]`, `trtr:retort[facing=east]`, `trtr:settling_tank[fill=0,liquid=water]`, `trtr:settling_tank[fill=1,liquid=water]`, `trtr:settling_tank[fill=1,liquid=brine]`, `trtr:settling_tank[fill=1,liquid=acid]`, `trtr:settling_tank[fill=1,liquid=lye]`, `trtr:settling_tank[fill=2,liquid=water]`, `trtr:settling_tank[fill=2,liquid=brine]`, `trtr:settling_tank[fill=2,liquid=acid]`, `trtr:settling_tank[fill=2,liquid=lye]`, `trtr:stock_rod[facing=north,power=0]`, `trtr:stock_rod[facing=north,power=1]`, `trtr:stock_rod[facing=north,power=8]`, `trtr:stock_rod[facing=east,power=0]`, `trtr:stock_rod[facing=east,power=1]`, `trtr:stock_rod[facing=east,power=8]`

### fluid_16.png

Left to right, back row first: `trtr:stock_rod[facing=south,power=0]`, `trtr:stock_rod[facing=south,power=1]`, `trtr:stock_rod[facing=south,power=8]`, `trtr:stock_rod[facing=west,power=0]`, `trtr:stock_rod[facing=west,power=1]`, `trtr:stock_rod[facing=west,power=8]`, `trtr:stock_rod[facing=up,power=0]`, `trtr:stock_rod[facing=up,power=1]`, `trtr:stock_rod[facing=up,power=8]`, `trtr:stock_rod[facing=down,power=0]`, `trtr:stoneware_vat[fill=0,liquid=water]`, `trtr:stoneware_vat[fill=1,liquid=water]`, `trtr:stoneware_vat[fill=1,liquid=brine]`, `trtr:stoneware_vat[fill=1,liquid=acid]`, `trtr:stoneware_vat[fill=1,liquid=lye]`, `trtr:stoneware_vat[fill=2,liquid=water]`, `trtr:stoneware_vat[fill=2,liquid=brine]`, `trtr:stoneware_vat[fill=2,liquid=acid]`

### fluid_17.png

Left to right, back row first: `trtr:stoneware_vat[fill=2,liquid=lye]`, `trtr:thermo_plug[facing=north,power=0]`, `trtr:thermo_plug[facing=north,power=1]`, `trtr:thermo_plug[facing=east,power=0]`, `trtr:thermo_plug[facing=east,power=1]`, `trtr:thermo_plug[facing=south,power=0]`, `trtr:thermo_plug[facing=south,power=1]`, `trtr:thermo_plug[facing=west,power=0]`, `trtr:thermo_plug[facing=west,power=1]`, `trtr:thermo_plug[facing=up,power=0]`, `trtr:thermo_plug[facing=up,power=1]`, `trtr:thermo_plug[facing=down,power=0]`, `trtr:thermo_plug[facing=down,power=1]`, `trtr:valve[north=true,open=true,south=true,up=true,west=true]`, `trtr:valve[north=true,open=true,south=true,up=true,west=false]`, `trtr:valve[north=true,open=true,south=true,up=false,west=true]`, `trtr:valve[north=true,open=true,south=true,up=false,west=false]`, `trtr:valve[north=true,open=true,south=false,up=true,west=true]`

### fluid_18.png

Left to right, back row first: `trtr:valve[north=true,open=true,south=false,up=true,west=false]`, `trtr:valve[north=true,open=true,south=false,up=false,west=true]`, `trtr:valve[north=true,open=true,south=false,up=false,west=false]`, `trtr:valve[north=true,open=false,south=true,up=true,west=false]`, `trtr:valve[north=true,open=false,south=true,up=false,west=true]`, `trtr:valve[north=true,open=false,south=true,up=false,west=false]`, `trtr:valve[north=true,open=false,south=false,up=true,west=true]`, `trtr:valve[north=true,open=false,south=false,up=true,west=false]`, `trtr:valve[north=true,open=false,south=false,up=false,west=true]`, `trtr:valve[north=true,open=false,south=false,up=false,west=false]`, `trtr:valve[north=false,open=true,south=true,up=true,west=true]`, `trtr:wooden_bucket[fill=0,liquid=water]`, `trtr:wooden_bucket[fill=1,liquid=water]`, `trtr:wooden_bucket[fill=1,liquid=brine]`, `trtr:wooden_bucket[fill=1,liquid=acid]`, `trtr:wooden_bucket[fill=1,liquid=lye]`, `trtr:wooden_bucket[fill=2,liquid=water]`, `trtr:wooden_bucket[fill=2,liquid=brine]`

### fluid_19.png

Left to right, back row first: `trtr:wooden_bucket[fill=2,liquid=acid]`, `trtr:wooden_bucket[fill=2,liquid=lye]`, `trtr:wooden_trough[east=true,north=true,south=true,west=true]`, `trtr:wooden_trough[east=true,north=true,south=true,west=false]`, `trtr:wooden_trough[east=true,north=true,south=false,west=true]`, `trtr:wooden_trough[east=true,north=true,south=false,west=false]`, `trtr:wooden_trough[east=true,north=false,south=true,west=true]`, `trtr:wooden_trough[east=true,north=false,south=true,west=false]`, `trtr:wooden_trough[east=true,north=false,south=false,west=true]`, `trtr:wooden_trough[east=true,north=false,south=false,west=false]`, `trtr:wooden_trough[east=false,north=true,south=true,west=true]`, `trtr:wooden_trough[east=false,north=true,south=true,west=false]`, `trtr:wooden_trough[east=false,north=true,south=false,west=true]`, `trtr:wooden_trough[east=false,north=true,south=false,west=false]`, `trtr:wooden_trough[east=false,north=false,south=true,west=true]`, `trtr:wooden_trough[east=false,north=false,south=true,west=false]`, `trtr:wooden_trough[east=false,north=false,south=false,west=true]`, `trtr:wooden_trough[east=false,north=false,south=false,west=false]`

### fluid_2.png

Left to right, back row first: `trtr:ceramic_pipe[north=true,south=true,up=true,west=false]`, `trtr:ceramic_pipe[north=true,south=true,up=false,west=true]`, `trtr:ceramic_pipe[north=true,south=true,up=false,west=false]`, `trtr:ceramic_pipe[north=true,south=false,up=true,west=true]`, `trtr:ceramic_pipe[north=true,south=false,up=true,west=false]`, `trtr:ceramic_pipe[north=true,south=false,up=false,west=true]`, `trtr:ceramic_pipe[north=true,south=false,up=false,west=false]`, `trtr:ceramic_pipe[north=false,south=true,up=true,west=true]`, `trtr:ceramic_pipe[north=false,south=true,up=true,west=false]`, `trtr:ceramic_pipe[north=false,south=true,up=false,west=true]`, `trtr:ceramic_pipe[north=false,south=true,up=false,west=false]`, `trtr:ceramic_pipe[north=false,south=false,up=true,west=true]`, `trtr:ceramic_pipe[north=false,south=false,up=true,west=false]`, `trtr:ceramic_pipe[north=false,south=false,up=false,west=true]`, `trtr:ceramic_pipe[north=false,south=false,up=false,west=false]`, `trtr:chimney`, `trtr:condenser`, `trtr:crystallising_pond[fill=0,liquid=water]`

### fluid_3.png

Left to right, back row first: `trtr:crystallising_pond[fill=1,liquid=water]`, `trtr:crystallising_pond[fill=1,liquid=brine]`, `trtr:crystallising_pond[fill=1,liquid=acid]`, `trtr:crystallising_pond[fill=1,liquid=lye]`, `trtr:crystallising_pond[fill=2,liquid=water]`, `trtr:crystallising_pond[fill=2,liquid=brine]`, `trtr:crystallising_pond[fill=2,liquid=acid]`, `trtr:crystallising_pond[fill=2,liquid=lye]`, `trtr:earthen_jar[fill=0,liquid=water]`, `trtr:earthen_jar[fill=1,liquid=water]`, `trtr:earthen_jar[fill=1,liquid=brine]`, `trtr:earthen_jar[fill=1,liquid=acid]`, `trtr:earthen_jar[fill=1,liquid=lye]`, `trtr:earthen_jar[fill=2,liquid=water]`, `trtr:earthen_jar[fill=2,liquid=brine]`, `trtr:earthen_jar[fill=2,liquid=acid]`, `trtr:earthen_jar[fill=2,liquid=lye]`, `trtr:evaporating_pan[fill=0,liquid=water]`

### fluid_4.png

Left to right, back row first: `trtr:evaporating_pan[fill=1,liquid=water]`, `trtr:evaporating_pan[fill=1,liquid=brine]`, `trtr:evaporating_pan[fill=1,liquid=acid]`, `trtr:evaporating_pan[fill=1,liquid=lye]`, `trtr:evaporating_pan[fill=2,liquid=water]`, `trtr:evaporating_pan[fill=2,liquid=brine]`, `trtr:evaporating_pan[fill=2,liquid=acid]`, `trtr:evaporating_pan[fill=2,liquid=lye]`, `trtr:feeder[facing=north,triggered=true]`, `trtr:feeder[facing=north,triggered=false]`, `trtr:feeder[facing=south,triggered=true]`, `trtr:feeder[facing=south,triggered=false]`, `trtr:feeder[facing=west,triggered=true]`, `trtr:feeder[facing=west,triggered=false]`, `trtr:feeder[facing=east,triggered=true]`, `trtr:feeder[facing=east,triggered=false]`, `trtr:filter_rack[fill=0,fitted=true,liquid=water]`, `trtr:filter_rack[fill=0,fitted=false,liquid=water]`

### fluid_5.png

Left to right, back row first: `trtr:filter_rack[fill=1,fitted=true,liquid=water]`, `trtr:filter_rack[fill=1,fitted=true,liquid=brine]`, `trtr:filter_rack[fill=1,fitted=true,liquid=acid]`, `trtr:filter_rack[fill=1,fitted=true,liquid=lye]`, `trtr:filter_rack[fill=1,fitted=false,liquid=water]`, `trtr:filter_rack[fill=1,fitted=false,liquid=brine]`, `trtr:filter_rack[fill=1,fitted=false,liquid=acid]`, `trtr:filter_rack[fill=1,fitted=false,liquid=lye]`, `trtr:filter_rack[fill=2,fitted=true,liquid=water]`, `trtr:filter_rack[fill=2,fitted=true,liquid=brine]`, `trtr:filter_rack[fill=2,fitted=true,liquid=acid]`, `trtr:filter_rack[fill=2,fitted=true,liquid=lye]`, `trtr:filter_rack[fill=2,fitted=false,liquid=water]`, `trtr:filter_rack[fill=2,fitted=false,liquid=brine]`, `trtr:float_switch[facing=north,power=0]`, `trtr:float_switch[facing=north,power=1]`, `trtr:float_switch[facing=north,power=8]`, `trtr:float_switch[facing=east,power=0]`

### fluid_6.png

Left to right, back row first: `trtr:float_switch[facing=east,power=1]`, `trtr:float_switch[facing=east,power=8]`, `trtr:float_switch[facing=south,power=0]`, `trtr:float_switch[facing=south,power=1]`, `trtr:float_switch[facing=south,power=8]`, `trtr:float_switch[facing=west,power=0]`, `trtr:float_switch[facing=west,power=1]`, `trtr:float_switch[facing=west,power=8]`, `trtr:float_switch[facing=up,power=0]`, `trtr:float_switch[facing=up,power=1]`, `trtr:float_switch[facing=up,power=8]`, `trtr:float_switch[facing=down,power=0]`, `trtr:flue[facing=north]`, `trtr:flue[facing=south]`, `trtr:flue[facing=west]`, `trtr:flue[facing=east]`, `trtr:gas_holder[fill=0]`, `trtr:gas_holder[fill=1]`

### fluid_7.png

Left to right, back row first: `trtr:gas_holder[fill=2]`, `trtr:gas_pipe[north=true,south=true,up=true,west=true]`, `trtr:gas_pipe[north=true,south=true,up=true,west=false]`, `trtr:gas_pipe[north=true,south=true,up=false,west=true]`, `trtr:gas_pipe[north=true,south=true,up=false,west=false]`, `trtr:gas_pipe[north=true,south=false,up=true,west=true]`, `trtr:gas_pipe[north=true,south=false,up=true,west=false]`, `trtr:gas_pipe[north=true,south=false,up=false,west=true]`, `trtr:gas_pipe[north=true,south=false,up=false,west=false]`, `trtr:gas_pipe[north=false,south=true,up=true,west=true]`, `trtr:gas_pipe[north=false,south=true,up=true,west=false]`, `trtr:gas_pipe[north=false,south=true,up=false,west=true]`, `trtr:gas_pipe[north=false,south=true,up=false,west=false]`, `trtr:gas_pipe[north=false,south=false,up=true,west=true]`, `trtr:gas_pipe[north=false,south=false,up=true,west=false]`, `trtr:gas_pipe[north=false,south=false,up=false,west=true]`, `trtr:gas_pipe[north=false,south=false,up=false,west=false]`, `trtr:glazed_jar[fill=0,liquid=water]`

### fluid_8.png

Left to right, back row first: `trtr:glazed_jar[fill=1,liquid=water]`, `trtr:glazed_jar[fill=1,liquid=brine]`, `trtr:glazed_jar[fill=1,liquid=acid]`, `trtr:glazed_jar[fill=1,liquid=lye]`, `trtr:glazed_jar[fill=2,liquid=water]`, `trtr:glazed_jar[fill=2,liquid=brine]`, `trtr:glazed_jar[fill=2,liquid=acid]`, `trtr:glazed_jar[fill=2,liquid=lye]`, `trtr:hydrometer_switch[facing=north,power=0]`, `trtr:hydrometer_switch[facing=north,power=1]`, `trtr:hydrometer_switch[facing=north,power=8]`, `trtr:hydrometer_switch[facing=east,power=0]`, `trtr:hydrometer_switch[facing=east,power=1]`, `trtr:hydrometer_switch[facing=east,power=8]`, `trtr:hydrometer_switch[facing=south,power=0]`, `trtr:hydrometer_switch[facing=south,power=1]`, `trtr:hydrometer_switch[facing=south,power=8]`, `trtr:hydrometer_switch[facing=west,power=0]`

### fluid_9.png

Left to right, back row first: `trtr:hydrometer_switch[facing=west,power=1]`, `trtr:hydrometer_switch[facing=west,power=8]`, `trtr:hydrometer_switch[facing=up,power=0]`, `trtr:hydrometer_switch[facing=up,power=1]`, `trtr:hydrometer_switch[facing=up,power=8]`, `trtr:hydrometer_switch[facing=down,power=0]`, `trtr:iron_tank[fill=0,liquid=water]`, `trtr:iron_tank[fill=2,liquid=water]`, `trtr:iron_tank[fill=2,liquid=brine]`, `trtr:iron_tank[fill=2,liquid=acid]`, `trtr:iron_tank[fill=2,liquid=lye]`, `trtr:large_barrel[fill=0,liquid=water]`, `trtr:large_barrel[fill=1,liquid=water]`, `trtr:large_barrel[fill=1,liquid=brine]`, `trtr:large_barrel[fill=1,liquid=acid]`, `trtr:large_barrel[fill=1,liquid=lye]`, `trtr:large_barrel[fill=2,liquid=water]`, `trtr:large_barrel[fill=2,liquid=brine]`

### fluid_items_1.png

Row by row: `trtr:glazed_jar`, `trtr:wooden_bucket`, `trtr:large_barrel`, `trtr:stoneware_vat`, `trtr:lead_tank`, `trtr:iron_tank`, `trtr:leaching_tank`, `trtr:evaporating_pan`, `trtr:crystallising_pond`, `trtr:filter_rack`, `trtr:settling_tank`, `trtr:retort`, `trtr:absorption_tower`, `trtr:lead_evaporating_pan`, `trtr:condenser`, `trtr:wooden_trough`, `trtr:ceramic_pipe`, `trtr:lead_pipe`, `trtr:cast_iron_pipe`, `trtr:valve`, `trtr:redstone_valve`, `trtr:pump`, `trtr:chimney`, `trtr:flue`, `trtr:gas_pipe`, `trtr:gas_holder`, `trtr:float_switch`, `trtr:hydrometer_switch`, `trtr:pressure_switch`, `trtr:thermo_plug`, `trtr:stock_rod`, `trtr:feeder`, `trtr:wood_ash`, `trtr:filter_cloth`, `trtr:crystals`, `trtr:unfired_glazed_jar`

### forge_1.png

Left to right, back row first: `trtr:forge_hearth[facing=north,lit=true]`, `trtr:forge_hearth[facing=north,lit=false]`, `trtr:forge_hearth[facing=south,lit=true]`, `trtr:forge_hearth[facing=south,lit=false]`, `trtr:forge_hearth[facing=west,lit=true]`, `trtr:forge_hearth[facing=west,lit=false]`, `trtr:forge_hearth[facing=east,lit=true]`, `trtr:forge_hearth[facing=east,lit=false]`, `trtr:iron_anvil[facing=north,occupied=true]`, `trtr:iron_anvil[facing=north,occupied=false]`, `trtr:iron_anvil[facing=south,occupied=true]`, `trtr:iron_anvil[facing=south,occupied=false]`, `trtr:iron_anvil[facing=west,occupied=true]`, `trtr:iron_anvil[facing=west,occupied=false]`, `trtr:iron_anvil[facing=east,occupied=true]`, `trtr:iron_anvil[facing=east,occupied=false]`, `trtr:quench_oil`, `trtr:stone_anvil[facing=north,occupied=true]`

### forge_2.png

Left to right, back row first: `trtr:stone_anvil[facing=north,occupied=false]`, `trtr:stone_anvil[facing=south,occupied=true]`, `trtr:stone_anvil[facing=south,occupied=false]`, `trtr:stone_anvil[facing=west,occupied=true]`, `trtr:stone_anvil[facing=west,occupied=false]`, `trtr:stone_anvil[facing=east,occupied=true]`, `trtr:stone_anvil[facing=east,occupied=false]`

### forge_items_1.png

Row by row: `trtr:iron_bloom`, `trtr:wrought_iron_bar`, `trtr:iron_plate`, `trtr:iron_pipe`, `trtr:iron_nails`, `trtr:iron_chain`, `trtr:iron_scrap`, `trtr:wooden_tongs`, `trtr:iron_tongs`, `trtr:punch`, `trtr:carburising_box`, `trtr:forge_hearth`, `trtr:stone_anvil`, `trtr:iron_anvil`, `trtr:quench_oil`, `trtr:iron_pickaxe_head`, `trtr:iron_pickaxe`, `trtr:iron_axe_head`, `trtr:iron_axe`, `trtr:iron_shovel_head`, `trtr:iron_shovel`, `trtr:iron_hoe_head`, `trtr:iron_hoe`, `trtr:iron_knife_head`, `trtr:iron_knife`, `trtr:iron_saw_head`, `trtr:iron_saw`, `trtr:iron_file_head`, `trtr:iron_file`, `trtr:iron_chisel_head`, `trtr:iron_chisel`, `trtr:iron_hammer_head`, `trtr:forging_hammer`

### geology_1.png

Left to right, back row first: `trtr:anthracite_seam`, `trtr:banded_iron[grade=poor]`, `trtr:banded_iron[grade=medium]`, `trtr:banded_iron[grade=rich]`, `trtr:barite_ore`, `trtr:bauxite`, `trtr:bituminous_coal_seam`, `trtr:bog_iron`, `trtr:calamine_violet`, `trtr:cassiterite_float`, `trtr:cassiterite_quartz_ore[grade=poor]`, `trtr:cassiterite_quartz_ore[grade=medium]`, `trtr:cassiterite_quartz_ore[grade=rich]`, `trtr:chalcopyrite_ore[grade=poor]`, `trtr:chalcopyrite_ore[grade=medium]`, `trtr:chalcopyrite_ore[grade=rich]`, `trtr:chromite_ore[grade=poor]`, `trtr:chromite_ore[grade=medium]`

### geology_2.png

Left to right, back row first: `trtr:chromite_ore[grade=rich]`, `trtr:cinnabar_ore[grade=poor]`, `trtr:cinnabar_ore[grade=medium]`, `trtr:cinnabar_ore[grade=rich]`, `trtr:conglomerate`, `trtr:copper_flower`, `trtr:dolomite`, `trtr:fireclay`, `trtr:fluorite_ore`, `trtr:gabbro`, `trtr:galena_float`, `trtr:galena_ore[grade=poor]`, `trtr:galena_ore[grade=medium]`, `trtr:galena_ore[grade=rich]`, `trtr:gossan`, `trtr:graphite_ore`, `trtr:gypsum_rock`, `trtr:hematite_float`

### geology_3.png

Left to right, back row first: `trtr:ironwort`, `trtr:kaolin`, `trtr:laterite`, `trtr:leadwort`, `trtr:lignite_seam`, `trtr:magnetite_float`, `trtr:magnetite_ore[grade=poor]`, `trtr:magnetite_ore[grade=medium]`, `trtr:magnetite_ore[grade=rich]`, `trtr:marble`, `trtr:peat`, `trtr:phosphorite`, `trtr:pyrite_ore`, `trtr:pyrolusite_ore[grade=poor]`, `trtr:pyrolusite_ore[grade=medium]`, `trtr:pyrolusite_ore[grade=rich]`, `trtr:quartzite`, `trtr:rock_salt`

### geology_4.png

Left to right, back row first: `trtr:saltwort`, `trtr:schist`, `trtr:shale`, `trtr:siderite_ore[grade=poor]`, `trtr:siderite_ore[grade=medium]`, `trtr:siderite_ore[grade=rich]`, `trtr:silver_ore[grade=poor]`, `trtr:silver_ore[grade=medium]`, `trtr:silver_ore[grade=rich]`, `trtr:slate`, `trtr:smithsonite_ore[grade=poor]`, `trtr:smithsonite_ore[grade=medium]`, `trtr:smithsonite_ore[grade=rich]`, `trtr:sphalerite_ore[grade=poor]`, `trtr:sphalerite_ore[grade=medium]`, `trtr:sphalerite_ore[grade=rich]`, `trtr:sulfur_ore`, `trtr:sylvite_ore`

### geology_5.png

Left to right, back row first: `trtr:thrift`

### geology_items_1.png

Row by row: `trtr:ore_chunk`, `trtr:lignite`, `trtr:anthracite`, `trtr:peat`, `trtr:lignite_seam`, `trtr:bituminous_coal_seam`, `trtr:anthracite_seam`, `trtr:fireclay`, `trtr:shale`, `trtr:conglomerate`, `trtr:dolomite`, `trtr:rock_salt`, `trtr:gypsum_rock`, `trtr:gabbro`, `trtr:slate`, `trtr:schist`, `trtr:marble`, `trtr:quartzite`, `trtr:laterite`, `trtr:kaolin`, `trtr:chalcopyrite_ore`, `trtr:cassiterite_quartz_ore`, `trtr:bog_iron`, `trtr:gossan`, `trtr:magnetite_ore`, `trtr:banded_iron`, `trtr:siderite_ore`, `trtr:galena_ore`, `trtr:sphalerite_ore`, `trtr:smithsonite_ore`, `trtr:silver_ore`, `trtr:pyrolusite_ore`, `trtr:chromite_ore`, `trtr:cinnabar_ore`, `trtr:pyrite_ore`, `trtr:sulfur_ore`, `trtr:fluorite_ore`, `trtr:barite_ore`, `trtr:sylvite_ore`, `trtr:bauxite`, `trtr:phosphorite`, `trtr:graphite_ore`, `trtr:cassiterite_float`, `trtr:galena_float`, `trtr:hematite_float`, `trtr:magnetite_float`, `trtr:copper_flower`, `trtr:calamine_violet`, `trtr:leadwort`, `trtr:thrift`, `trtr:ironwort`, `trtr:saltwort`

### ironworks_1.png

Left to right, back row first: `trtr:acid_converter[facing=north,lit=true]`, `trtr:acid_converter[facing=north,lit=false]`, `trtr:acid_converter[facing=south,lit=true]`, `trtr:acid_converter[facing=south,lit=false]`, `trtr:acid_converter[facing=west,lit=true]`, `trtr:acid_converter[facing=west,lit=false]`, `trtr:acid_converter[facing=east,lit=true]`, `trtr:acid_converter[facing=east,lit=false]`, `trtr:atmospheric_engine[facing=north,running=true]`, `trtr:atmospheric_engine[facing=north,running=false]`, `trtr:atmospheric_engine[facing=south,running=true]`, `trtr:atmospheric_engine[facing=south,running=false]`, `trtr:atmospheric_engine[facing=west,running=true]`, `trtr:atmospheric_engine[facing=west,running=false]`, `trtr:atmospheric_engine[facing=east,running=true]`, `trtr:atmospheric_engine[facing=east,running=false]`, `trtr:basic_converter[facing=north,lit=true]`, `trtr:basic_converter[facing=north,lit=false]`

### ironworks_10.png

Left to right, back row first: `trtr:iron_boiler[facing=south,fill=0,lit=true]`, `trtr:iron_boiler[facing=south,fill=0,lit=false]`, `trtr:iron_boiler[facing=south,fill=1,lit=true]`, `trtr:iron_boiler[facing=south,fill=1,lit=false]`, `trtr:iron_boiler[facing=south,fill=2,lit=true]`, `trtr:iron_boiler[facing=south,fill=2,lit=false]`, `trtr:iron_boiler[facing=west,fill=0,lit=true]`, `trtr:iron_boiler[facing=west,fill=0,lit=false]`, `trtr:iron_boiler[facing=west,fill=1,lit=true]`, `trtr:iron_boiler[facing=west,fill=1,lit=false]`, `trtr:iron_tap_hole[facing=north,lit=true]`, `trtr:iron_tap_hole[facing=north,lit=false]`, `trtr:iron_tap_hole[facing=south,lit=true]`, `trtr:iron_tap_hole[facing=south,lit=false]`, `trtr:iron_tap_hole[facing=west,lit=true]`, `trtr:iron_tap_hole[facing=west,lit=false]`, `trtr:iron_tap_hole[facing=east,lit=true]`, `trtr:iron_tap_hole[facing=east,lit=false]`

### ironworks_11.png

Left to right, back row first: `trtr:open_hearth[facing=north,lit=true]`, `trtr:open_hearth[facing=north,lit=false]`, `trtr:open_hearth[facing=south,lit=true]`, `trtr:open_hearth[facing=south,lit=false]`, `trtr:open_hearth[facing=west,lit=true]`, `trtr:open_hearth[facing=west,lit=false]`, `trtr:open_hearth[facing=east,lit=true]`, `trtr:open_hearth[facing=east,lit=false]`, `trtr:piston_blower[facing=north,running=true]`, `trtr:piston_blower[facing=north,running=false]`, `trtr:piston_blower[facing=south,running=true]`, `trtr:piston_blower[facing=south,running=false]`, `trtr:piston_blower[facing=west,running=true]`, `trtr:piston_blower[facing=west,running=false]`, `trtr:piston_blower[facing=east,running=true]`, `trtr:piston_blower[facing=east,running=false]`, `trtr:planer[facing=north,running=true]`, `trtr:planer[facing=north,running=false]`

### ironworks_12.png

Left to right, back row first: `trtr:planer[facing=south,running=true]`, `trtr:planer[facing=south,running=false]`, `trtr:planer[facing=west,running=true]`, `trtr:planer[facing=west,running=false]`, `trtr:planer[facing=east,running=true]`, `trtr:planer[facing=east,running=false]`, `trtr:puddling_furnace[facing=north,lit=true]`, `trtr:puddling_furnace[facing=north,lit=false]`, `trtr:puddling_furnace[facing=south,lit=true]`, `trtr:puddling_furnace[facing=south,lit=false]`, `trtr:puddling_furnace[facing=west,lit=true]`, `trtr:puddling_furnace[facing=west,lit=false]`, `trtr:puddling_furnace[facing=east,lit=true]`, `trtr:puddling_furnace[facing=east,lit=false]`, `trtr:rolling_mill[facing=north,running=true]`, `trtr:rolling_mill[facing=north,running=false]`, `trtr:rolling_mill[facing=south,running=true]`, `trtr:rolling_mill[facing=south,running=false]`

### ironworks_13.png

Left to right, back row first: `trtr:rolling_mill[facing=west,running=true]`, `trtr:rolling_mill[facing=west,running=false]`, `trtr:rolling_mill[facing=east,running=true]`, `trtr:rolling_mill[facing=east,running=false]`, `trtr:sand_bed[facing=north,fitted=true,lit=true]`, `trtr:sand_bed[facing=north,fitted=true,lit=false]`, `trtr:sand_bed[facing=north,fitted=false,lit=true]`, `trtr:sand_bed[facing=north,fitted=false,lit=false]`, `trtr:sand_bed[facing=south,fitted=true,lit=true]`, `trtr:sand_bed[facing=south,fitted=true,lit=false]`, `trtr:sand_bed[facing=south,fitted=false,lit=true]`, `trtr:sand_bed[facing=south,fitted=false,lit=false]`, `trtr:sand_bed[facing=west,fitted=true,lit=true]`, `trtr:sand_bed[facing=west,fitted=true,lit=false]`, `trtr:sand_bed[facing=west,fitted=false,lit=true]`, `trtr:sand_bed[facing=west,fitted=false,lit=false]`, `trtr:sand_bed[facing=east,fitted=true,lit=true]`, `trtr:sand_bed[facing=east,fitted=true,lit=false]`

### ironworks_14.png

Left to right, back row first: `trtr:sand_bed[facing=east,fitted=false,lit=true]`, `trtr:sand_bed[facing=east,fitted=false,lit=false]`, `trtr:screw_lathe[facing=north,running=true]`, `trtr:screw_lathe[facing=north,running=false]`, `trtr:screw_lathe[facing=south,running=true]`, `trtr:screw_lathe[facing=south,running=false]`, `trtr:screw_lathe[facing=west,running=true]`, `trtr:screw_lathe[facing=west,running=false]`, `trtr:screw_lathe[facing=east,running=true]`, `trtr:screw_lathe[facing=east,running=false]`, `trtr:silica_bricks`, `trtr:slag_notch[facing=north,lit=true]`, `trtr:slag_notch[facing=north,lit=false]`, `trtr:slag_notch[facing=south,lit=true]`, `trtr:slag_notch[facing=south,lit=false]`, `trtr:slag_notch[facing=west,lit=true]`, `trtr:slag_notch[facing=west,lit=false]`, `trtr:slag_notch[facing=east,lit=true]`

### ironworks_15.png

Left to right, back row first: `trtr:slag_notch[facing=east,lit=false]`, `trtr:steam_turbine[facing=north,running=true]`, `trtr:steam_turbine[facing=north,running=false]`, `trtr:steam_turbine[facing=south,running=true]`, `trtr:steam_turbine[facing=south,running=false]`, `trtr:steam_turbine[facing=west,running=true]`, `trtr:steam_turbine[facing=west,running=false]`, `trtr:steam_turbine[facing=east,running=true]`, `trtr:steam_turbine[facing=east,running=false]`, `trtr:steel_boiler[facing=north,fill=0,lit=true]`, `trtr:steel_boiler[facing=north,fill=0,lit=false]`, `trtr:steel_boiler[facing=north,fill=1,lit=true]`, `trtr:steel_boiler[facing=north,fill=1,lit=false]`, `trtr:steel_boiler[facing=north,fill=2,lit=true]`, `trtr:steel_boiler[facing=north,fill=2,lit=false]`, `trtr:steel_boiler[facing=south,fill=0,lit=true]`, `trtr:steel_boiler[facing=south,fill=0,lit=false]`, `trtr:steel_boiler[facing=south,fill=1,lit=true]`

### ironworks_16.png

Left to right, back row first: `trtr:steel_boiler[facing=south,fill=1,lit=false]`, `trtr:steel_boiler[facing=south,fill=2,lit=true]`, `trtr:steel_boiler[facing=south,fill=2,lit=false]`, `trtr:steel_boiler[facing=west,fill=0,lit=true]`, `trtr:steel_boiler[facing=west,fill=0,lit=false]`, `trtr:steel_boiler[facing=west,fill=1,lit=true]`, `trtr:steel_boiler[facing=west,fill=1,lit=false]`, `trtr:treadle_lathe[facing=north,running=true]`, `trtr:treadle_lathe[facing=north,running=false]`, `trtr:treadle_lathe[facing=south,running=true]`, `trtr:treadle_lathe[facing=south,running=false]`, `trtr:treadle_lathe[facing=west,running=true]`, `trtr:treadle_lathe[facing=west,running=false]`, `trtr:treadle_lathe[facing=east,running=true]`, `trtr:treadle_lathe[facing=east,running=false]`, `trtr:watt_engine[facing=north,running=true]`, `trtr:watt_engine[facing=north,running=false]`, `trtr:watt_engine[facing=south,running=true]`

### ironworks_17.png

Left to right, back row first: `trtr:watt_engine[facing=south,running=false]`, `trtr:watt_engine[facing=west,running=true]`, `trtr:watt_engine[facing=west,running=false]`, `trtr:watt_engine[facing=east,running=true]`, `trtr:watt_engine[facing=east,running=false]`

### ironworks_2.png

Left to right, back row first: `trtr:basic_converter[facing=south,lit=true]`, `trtr:basic_converter[facing=south,lit=false]`, `trtr:basic_converter[facing=west,lit=true]`, `trtr:basic_converter[facing=west,lit=false]`, `trtr:basic_converter[facing=east,lit=true]`, `trtr:basic_converter[facing=east,lit=false]`, `trtr:beehive_oven[charge=0,facing=north,lit=true]`, `trtr:beehive_oven[charge=0,facing=north,lit=false]`, `trtr:beehive_oven[charge=0,facing=south,lit=true]`, `trtr:beehive_oven[charge=0,facing=south,lit=false]`, `trtr:beehive_oven[charge=0,facing=west,lit=true]`, `trtr:beehive_oven[charge=0,facing=west,lit=false]`, `trtr:beehive_oven[charge=0,facing=east,lit=true]`, `trtr:beehive_oven[charge=0,facing=east,lit=false]`, `trtr:beehive_oven[charge=1,facing=north,lit=false]`, `trtr:beehive_oven[charge=1,facing=south,lit=false]`, `trtr:beehive_oven[charge=1,facing=west,lit=false]`, `trtr:beehive_oven[charge=1,facing=east,lit=false]`

### ironworks_3.png

Left to right, back row first: `trtr:beehive_oven[charge=2,facing=north,lit=false]`, `trtr:beehive_oven[charge=2,facing=south,lit=false]`, `trtr:beehive_oven[charge=2,facing=west,lit=false]`, `trtr:beehive_oven[charge=2,facing=east,lit=false]`, `trtr:blast_furnace_hearth[facing=north,lit=true]`, `trtr:blast_furnace_hearth[facing=north,lit=false]`, `trtr:blast_furnace_hearth[facing=south,lit=true]`, `trtr:blast_furnace_hearth[facing=south,lit=false]`, `trtr:blast_furnace_hearth[facing=west,lit=true]`, `trtr:blast_furnace_hearth[facing=west,lit=false]`, `trtr:blast_furnace_hearth[facing=east,lit=true]`, `trtr:blast_furnace_hearth[facing=east,lit=false]`, `trtr:blast_tuyere[facing=north,lit=true]`, `trtr:blast_tuyere[facing=north,lit=false]`, `trtr:blast_tuyere[facing=south,lit=true]`, `trtr:blast_tuyere[facing=south,lit=false]`, `trtr:blast_tuyere[facing=west,lit=true]`, `trtr:blast_tuyere[facing=west,lit=false]`

### ironworks_4.png

Left to right, back row first: `trtr:blast_tuyere[facing=east,lit=true]`, `trtr:blast_tuyere[facing=east,lit=false]`, `trtr:boring_mill[facing=north,running=true]`, `trtr:boring_mill[facing=north,running=false]`, `trtr:boring_mill[facing=south,running=true]`, `trtr:boring_mill[facing=south,running=false]`, `trtr:boring_mill[facing=west,running=true]`, `trtr:boring_mill[facing=west,running=false]`, `trtr:boring_mill[facing=east,running=true]`, `trtr:boring_mill[facing=east,running=false]`, `trtr:byproduct_oven[charge=0,facing=north,lit=true]`, `trtr:byproduct_oven[charge=0,facing=north,lit=false]`, `trtr:byproduct_oven[charge=0,facing=south,lit=true]`, `trtr:byproduct_oven[charge=0,facing=south,lit=false]`, `trtr:byproduct_oven[charge=0,facing=west,lit=true]`, `trtr:byproduct_oven[charge=0,facing=west,lit=false]`, `trtr:byproduct_oven[charge=0,facing=east,lit=true]`, `trtr:byproduct_oven[charge=0,facing=east,lit=false]`

### ironworks_5.png

Left to right, back row first: `trtr:byproduct_oven[charge=1,facing=north,lit=false]`, `trtr:byproduct_oven[charge=1,facing=south,lit=false]`, `trtr:byproduct_oven[charge=1,facing=west,lit=false]`, `trtr:byproduct_oven[charge=1,facing=east,lit=false]`, `trtr:byproduct_oven[charge=2,facing=north,lit=false]`, `trtr:byproduct_oven[charge=2,facing=south,lit=false]`, `trtr:byproduct_oven[charge=2,facing=west,lit=false]`, `trtr:byproduct_oven[charge=2,facing=east,lit=false]`, `trtr:charging_bell[facing=north,lit=true]`, `trtr:charging_bell[facing=north,lit=false]`, `trtr:charging_bell[facing=south,lit=true]`, `trtr:charging_bell[facing=south,lit=false]`, `trtr:charging_bell[facing=west,lit=true]`, `trtr:charging_bell[facing=west,lit=false]`, `trtr:charging_bell[facing=east,lit=true]`, `trtr:charging_bell[facing=east,lit=false]`, `trtr:coal_heap[lit=true]`, `trtr:coal_heap[lit=false]`

### ironworks_6.png

Left to right, back row first: `trtr:coked_heap`, `trtr:compound_engine[facing=north,running=true]`, `trtr:compound_engine[facing=north,running=false]`, `trtr:compound_engine[facing=south,running=true]`, `trtr:compound_engine[facing=south,running=false]`, `trtr:compound_engine[facing=west,running=true]`, `trtr:compound_engine[facing=west,running=false]`, `trtr:compound_engine[facing=east,running=true]`, `trtr:compound_engine[facing=east,running=false]`, `trtr:conveyor_belt[facing=north,running=true]`, `trtr:conveyor_belt[facing=north,running=false]`, `trtr:conveyor_belt[facing=south,running=true]`, `trtr:conveyor_belt[facing=south,running=false]`, `trtr:conveyor_belt[facing=west,running=true]`, `trtr:conveyor_belt[facing=west,running=false]`, `trtr:conveyor_belt[facing=east,running=true]`, `trtr:conveyor_belt[facing=east,running=false]`, `trtr:copper_boiler[facing=north,fill=0,lit=true]`

### ironworks_7.png

Left to right, back row first: `trtr:copper_boiler[facing=north,fill=0,lit=false]`, `trtr:copper_boiler[facing=north,fill=1,lit=true]`, `trtr:copper_boiler[facing=north,fill=1,lit=false]`, `trtr:copper_boiler[facing=north,fill=2,lit=true]`, `trtr:copper_boiler[facing=north,fill=2,lit=false]`, `trtr:copper_boiler[facing=south,fill=0,lit=true]`, `trtr:copper_boiler[facing=south,fill=0,lit=false]`, `trtr:copper_boiler[facing=south,fill=1,lit=true]`, `trtr:copper_boiler[facing=south,fill=1,lit=false]`, `trtr:copper_boiler[facing=south,fill=2,lit=true]`, `trtr:copper_boiler[facing=south,fill=2,lit=false]`, `trtr:copper_boiler[facing=west,fill=0,lit=true]`, `trtr:copper_boiler[facing=west,fill=0,lit=false]`, `trtr:copper_boiler[facing=west,fill=1,lit=true]`, `trtr:copper_boiler[facing=west,fill=1,lit=false]`, `trtr:crucible_steel_furnace[facing=north,lit=true]`, `trtr:crucible_steel_furnace[facing=north,lit=false]`, `trtr:crucible_steel_furnace[facing=south,lit=true]`

### ironworks_8.png

Left to right, back row first: `trtr:crucible_steel_furnace[facing=south,lit=false]`, `trtr:crucible_steel_furnace[facing=west,lit=true]`, `trtr:crucible_steel_furnace[facing=west,lit=false]`, `trtr:crucible_steel_furnace[facing=east,lit=true]`, `trtr:crucible_steel_furnace[facing=east,lit=false]`, `trtr:dolomite_bricks`, `trtr:grinder[facing=north,running=true]`, `trtr:grinder[facing=north,running=false]`, `trtr:grinder[facing=south,running=true]`, `trtr:grinder[facing=south,running=false]`, `trtr:grinder[facing=west,running=true]`, `trtr:grinder[facing=west,running=false]`, `trtr:grinder[facing=east,running=true]`, `trtr:grinder[facing=east,running=false]`, `trtr:high_pressure_engine[facing=north,running=true]`, `trtr:high_pressure_engine[facing=north,running=false]`, `trtr:high_pressure_engine[facing=south,running=true]`, `trtr:high_pressure_engine[facing=south,running=false]`

### ironworks_9.png

Left to right, back row first: `trtr:high_pressure_engine[facing=west,running=true]`, `trtr:high_pressure_engine[facing=west,running=false]`, `trtr:high_pressure_engine[facing=east,running=true]`, `trtr:high_pressure_engine[facing=east,running=false]`, `trtr:hot_blast_stove[facing=north,lit=true]`, `trtr:hot_blast_stove[facing=north,lit=false]`, `trtr:hot_blast_stove[facing=south,lit=true]`, `trtr:hot_blast_stove[facing=south,lit=false]`, `trtr:hot_blast_stove[facing=west,lit=true]`, `trtr:hot_blast_stove[facing=west,lit=false]`, `trtr:hot_blast_stove[facing=east,lit=true]`, `trtr:hot_blast_stove[facing=east,lit=false]`, `trtr:iron_boiler[facing=north,fill=0,lit=true]`, `trtr:iron_boiler[facing=north,fill=0,lit=false]`, `trtr:iron_boiler[facing=north,fill=1,lit=true]`, `trtr:iron_boiler[facing=north,fill=1,lit=false]`, `trtr:iron_boiler[facing=north,fill=2,lit=true]`, `trtr:iron_boiler[facing=north,fill=2,lit=false]`

### ironworks_items_1.png

Row by row: `trtr:coke`, `trtr:coal_tar_pitch`, `trtr:coal_heap`, `trtr:coked_heap`, `trtr:beehive_oven`, `trtr:byproduct_oven`, `trtr:raw_silica_brick`, `trtr:silica_brick`, `trtr:raw_dolomite_brick`, `trtr:dolomite_brick`, `trtr:silica_bricks`, `trtr:dolomite_bricks`, `trtr:spiegeleisen`, `trtr:blast_furnace_slag`, `trtr:blast_furnace_hearth`, `trtr:blast_tuyere`, `trtr:iron_tap_hole`, `trtr:slag_notch`, `trtr:charging_bell`, `trtr:hot_blast_stove`, `trtr:piston_blower`, `trtr:molding_sand`, `trtr:molding_flask`, `trtr:wooden_pattern`, `trtr:sand_mold`, `trtr:cast_iron_pot`, `trtr:fire_grate`, `trtr:gear_blank`, `trtr:mill_roll`, `trtr:rough_cylinder`, `trtr:machine_frame`, `trtr:sand_bed`, `trtr:rabble`, `trtr:sampling_spoon`, `trtr:puddling_furnace`, `trtr:crucible_steel_furnace`, `trtr:acid_converter`, `trtr:basic_converter`, `trtr:open_hearth`, `trtr:angle_iron`, `trtr:i_beam`, `trtr:steel_rail`, `trtr:rolling_mill`, `trtr:conveyor_belt`, `trtr:safety_valve`, `trtr:pressure_gauge`, `trtr:water_gauge`, `trtr:centrifugal_governor`, `trtr:boiler_feed_pump`, `trtr:washed_coal`, `trtr:coal_refuse`, `trtr:copper_boiler`, `trtr:iron_boiler`, `trtr:steel_boiler`, `trtr:atmospheric_engine`, `trtr:watt_engine`, `trtr:high_pressure_engine`, `trtr:compound_engine`, `trtr:steam_turbine`, `trtr:turned_bushing`, `trtr:crude_lead_screw`, `trtr:lead_screw`, `trtr:precision_lead_screw`, `trtr:steel_shaft`, `trtr:bored_cylinder`, `trtr:cut_gear`, `trtr:machined_frame`, `trtr:bearing`, `trtr:valve_gear`, `trtr:treadle_lathe`, `trtr:boring_mill`, `trtr:screw_lathe`, `trtr:planer`, `trtr:grinder`

### knowledge_1.png

Left to right, back row first: `trtr:assay_bench[facing=north]`, `trtr:assay_bench[facing=south]`, `trtr:assay_bench[facing=west]`, `trtr:assay_bench[facing=east]`

### knowledge_items_1.png

Row by row: `trtr:sample_bars`, `trtr:touchstone`, `trtr:blowpipe_kit`, `trtr:flame_test_wire`, `trtr:fire_colour_card`, `trtr:balance`, `trtr:hydrometer`, `trtr:litmus_paper`, `trtr:mercury_thermometer`, `trtr:pyrometer`, `trtr:pyrometric_cone`, `trtr:assay_reagent`, `trtr:assay_slip`, `trtr:notebook`, `trtr:assay_bench`

### latechem_1.png

Left to right, back row first: `trtr:air_liquefier[facing=north,running=true]`, `trtr:air_liquefier[facing=north,running=false]`, `trtr:air_liquefier[facing=south,running=true]`, `trtr:air_liquefier[facing=south,running=false]`, `trtr:air_liquefier[facing=west,running=true]`, `trtr:air_liquefier[facing=west,running=false]`, `trtr:air_liquefier[facing=east,running=true]`, `trtr:air_liquefier[facing=east,running=false]`, `trtr:deacon_reactor[facing=north,fitted=true,hot=true]`, `trtr:deacon_reactor[facing=north,fitted=true,hot=false]`, `trtr:deacon_reactor[facing=north,fitted=false,hot=true]`, `trtr:deacon_reactor[facing=north,fitted=false,hot=false]`, `trtr:deacon_reactor[facing=south,fitted=true,hot=true]`, `trtr:deacon_reactor[facing=south,fitted=true,hot=false]`, `trtr:deacon_reactor[facing=south,fitted=false,hot=true]`, `trtr:deacon_reactor[facing=south,fitted=false,hot=false]`, `trtr:deacon_reactor[facing=west,fitted=true,hot=true]`, `trtr:deacon_reactor[facing=west,fitted=true,hot=false]`

### latechem_2.png

Left to right, back row first: `trtr:deacon_reactor[facing=west,fitted=false,hot=true]`, `trtr:deacon_reactor[facing=west,fitted=false,hot=false]`, `trtr:deacon_reactor[facing=east,fitted=true,hot=true]`, `trtr:deacon_reactor[facing=east,fitted=true,hot=false]`, `trtr:deacon_reactor[facing=east,fitted=false,hot=true]`, `trtr:deacon_reactor[facing=east,fitted=false,hot=false]`

### latechem_items_1.png

Row by row: `trtr:deacon_reactor`, `trtr:air_liquefier`

### leadsilver_1.png

Left to right, back row first: `trtr:cupellation_hearth[facing=north,fitted=true,flash=true,lit=true]`, `trtr:cupellation_hearth[facing=north,fitted=true,flash=true,lit=false]`, `trtr:cupellation_hearth[facing=north,fitted=true,flash=false,lit=true]`, `trtr:cupellation_hearth[facing=north,fitted=true,flash=false,lit=false]`, `trtr:cupellation_hearth[facing=north,fitted=false,flash=true,lit=true]`, `trtr:cupellation_hearth[facing=north,fitted=false,flash=true,lit=false]`, `trtr:cupellation_hearth[facing=south,fitted=true,flash=true,lit=true]`, `trtr:cupellation_hearth[facing=south,fitted=true,flash=true,lit=false]`, `trtr:cupellation_hearth[facing=south,fitted=true,flash=false,lit=true]`, `trtr:cupellation_hearth[facing=south,fitted=true,flash=false,lit=false]`, `trtr:cupellation_hearth[facing=south,fitted=false,flash=true,lit=true]`, `trtr:cupellation_hearth[facing=south,fitted=false,flash=true,lit=false]`, `trtr:cupellation_hearth[facing=west,fitted=true,flash=true,lit=true]`, `trtr:cupellation_hearth[facing=west,fitted=true,flash=true,lit=false]`, `trtr:cupellation_hearth[facing=west,fitted=true,flash=false,lit=true]`, `trtr:cupellation_hearth[facing=west,fitted=true,flash=false,lit=false]`, `trtr:lead_pan[fill=0,molten=true]`, `trtr:lead_pan[fill=1,molten=true]`

### leadsilver_2.png

Left to right, back row first: `trtr:lead_pan[fill=1,molten=false]`, `trtr:lead_pan[fill=2,molten=true]`, `trtr:lead_pan[fill=2,molten=false]`, `trtr:weathering_bed[fill=0]`, `trtr:weathering_bed[fill=1]`, `trtr:weathering_bed[fill=2]`, `trtr:zinc_retort[facing=north,lit=true]`, `trtr:zinc_retort[facing=north,lit=false]`, `trtr:zinc_retort[facing=south,lit=true]`, `trtr:zinc_retort[facing=south,lit=false]`, `trtr:zinc_retort[facing=west,lit=true]`, `trtr:zinc_retort[facing=west,lit=false]`, `trtr:zinc_retort[facing=east,lit=true]`, `trtr:zinc_retort[facing=east,lit=false]`

### leadsilver_items_1.png

Row by row: `trtr:lead_ingot`, `trtr:crude_lead`, `trtr:lead_sheet`, `trtr:solder`, `trtr:liquation_cake`, `trtr:silver_button`, `trtr:silver_ingot`, `trtr:zinc_ingot`, `trtr:brass_ingot`, `trtr:bone_ash`, `trtr:litharge`, `trtr:amalgam`, `trtr:brass_fitting`, `trtr:cupel`, `trtr:spent_cupel`, `trtr:mercury_flask`, `trtr:sulfur`, `trtr:green_vitriol`, `trtr:cementation_crucible`, `trtr:lead_pan`, `trtr:cupellation_hearth`, `trtr:zinc_retort`, `trtr:weathering_bed`

### life_1.png

Left to right, back row first: `trtr:bark_box`, `trtr:barley[age=0]`, `trtr:barley[age=2]`, `trtr:barley[age=4]`, `trtr:barley[age=7]`, `trtr:bean[age=0]`, `trtr:bean[age=2]`, `trtr:bean[age=4]`, `trtr:bean[age=7]`, `trtr:bedroll[facing=north]`, `trtr:bedroll[facing=south]`, `trtr:bedroll[facing=west]`, `trtr:bedroll[facing=east]`, `trtr:boiling_pit[water=0]`, `trtr:boiling_pit[water=1]`, `trtr:boiling_pit[water=2]`, `trtr:boiling_pit[water=3]`, `trtr:boiling_pit[water=4]`

### life_10.png

Left to right, back row first: `trtr:tanning_pit[hides=false,liquor=bark]`, `trtr:tanning_pit[hides=false,liquor=alum]`, `trtr:tapped_spruce_log[facing=north,ready=true]`, `trtr:tapped_spruce_log[facing=north,ready=false]`, `trtr:tapped_spruce_log[facing=south,ready=true]`, `trtr:tapped_spruce_log[facing=south,ready=false]`, `trtr:tapped_spruce_log[facing=west,ready=true]`, `trtr:tapped_spruce_log[facing=west,ready=false]`, `trtr:tapped_spruce_log[facing=east,ready=true]`, `trtr:tapped_spruce_log[facing=east,ready=false]`, `trtr:threshing_floor`, `trtr:wicker_basket`

### life_2.png

Left to right, back row first: `trtr:brick_oven[facing=north,lit=true,loaves=0]`, `trtr:brick_oven[facing=north,lit=true,loaves=1]`, `trtr:brick_oven[facing=north,lit=true,loaves=5]`, `trtr:brick_oven[facing=north,lit=false,loaves=1]`, `trtr:brick_oven[facing=north,lit=false,loaves=5]`, `trtr:brick_oven[facing=south,lit=true,loaves=0]`, `trtr:brick_oven[facing=south,lit=true,loaves=1]`, `trtr:brick_oven[facing=south,lit=true,loaves=5]`, `trtr:brick_oven[facing=south,lit=false,loaves=1]`, `trtr:brick_oven[facing=south,lit=false,loaves=5]`, `trtr:brick_oven[facing=west,lit=true,loaves=0]`, `trtr:brick_oven[facing=west,lit=true,loaves=1]`, `trtr:brick_oven[facing=west,lit=true,loaves=5]`, `trtr:brick_oven[facing=west,lit=false,loaves=1]`, `trtr:brick_oven[facing=west,lit=false,loaves=5]`, `trtr:brick_oven[facing=east,lit=true,loaves=0]`, `trtr:clay_pot[contents=0,steamer=true]`, `trtr:clay_pot[contents=0,steamer=false]`

### life_3.png

Left to right, back row first: `trtr:clay_pot[contents=1,steamer=true]`, `trtr:clay_pot[contents=1,steamer=false]`, `trtr:clay_pot[contents=2,steamer=true]`, `trtr:clay_pot[contents=2,steamer=false]`, `trtr:cotton[age=0]`, `trtr:cotton[age=2]`, `trtr:cotton[age=4]`, `trtr:cotton[age=7]`, `trtr:fish_weir[fish=0]`, `trtr:fish_weir[fish=1]`, `trtr:fish_weir[fish=2]`, `trtr:fish_weir[fish=3]`, `trtr:fish_weir[fish=4]`, `trtr:flax[age=0]`, `trtr:flax[age=2]`, `trtr:flax[age=4]`, `trtr:flax[age=7]`, `trtr:gourd_vine[age=0]`

### life_4.png

Left to right, back row first: `trtr:gourd_vine[age=2]`, `trtr:gourd_vine[age=4]`, `trtr:gourd_vine[age=7]`, `trtr:grass_bed[facing=north]`, `trtr:grass_bed[facing=south]`, `trtr:grass_bed[facing=west]`, `trtr:grass_bed[facing=east]`, `trtr:hand_loom[facing=north,fill=0]`, `trtr:hand_loom[facing=north,fill=1]`, `trtr:hand_loom[facing=north,fill=2]`, `trtr:hand_loom[facing=north,fill=3]`, `trtr:hand_loom[facing=north,fill=4]`, `trtr:hand_loom[facing=south,fill=0]`, `trtr:hand_loom[facing=south,fill=1]`, `trtr:hand_loom[facing=south,fill=2]`, `trtr:hand_loom[facing=south,fill=3]`, `trtr:hand_loom[facing=south,fill=4]`, `trtr:hand_loom[facing=west,fill=0]`

### life_5.png

Left to right, back row first: `trtr:hand_loom[facing=west,fill=1]`, `trtr:hand_loom[facing=west,fill=2]`, `trtr:hand_loom[facing=west,fill=3]`, `trtr:hand_loom[facing=west,fill=4]`, `trtr:hand_loom[facing=east,fill=0]`, `trtr:hemp[age=0]`, `trtr:hemp[age=2]`, `trtr:hemp[age=4]`, `trtr:hemp[age=7]`, `trtr:ice_box`, `trtr:irrigation_channel[reach=0]`, `trtr:irrigation_channel[reach=1]`, `trtr:lean_to[facing=north]`, `trtr:lean_to[facing=south]`, `trtr:lean_to[facing=west]`, `trtr:lean_to[facing=east]`, `trtr:lined_irrigation_channel[reach=0]`, `trtr:lined_irrigation_channel[reach=1]`

### life_6.png

Left to right, back row first: `trtr:manure_pen[fill=0]`, `trtr:manure_pen[fill=1]`, `trtr:manure_pen[fill=2]`, `trtr:meat_rack[facing=north,smoked=true,stage=0]`, `trtr:meat_rack[facing=north,smoked=true,stage=1]`, `trtr:meat_rack[facing=north,smoked=true,stage=2]`, `trtr:meat_rack[facing=north,smoked=true,stage=3]`, `trtr:meat_rack[facing=north,smoked=false,stage=3]`, `trtr:meat_rack[facing=south,smoked=true,stage=0]`, `trtr:meat_rack[facing=south,smoked=true,stage=1]`, `trtr:meat_rack[facing=south,smoked=true,stage=2]`, `trtr:meat_rack[facing=south,smoked=true,stage=3]`, `trtr:meat_rack[facing=south,smoked=false,stage=3]`, `trtr:meat_rack[facing=west,smoked=true,stage=0]`, `trtr:meat_rack[facing=west,smoked=true,stage=1]`, `trtr:meat_rack[facing=west,smoked=true,stage=2]`, `trtr:meat_rack[facing=west,smoked=true,stage=3]`, `trtr:meat_rack[facing=west,smoked=false,stage=3]`

### life_7.png

Left to right, back row first: `trtr:meat_rack[facing=east,smoked=true,stage=0]`, `trtr:millet[age=0]`, `trtr:millet[age=2]`, `trtr:millet[age=4]`, `trtr:millet[age=7]`, `trtr:oil_lamp[lit=true]`, `trtr:oil_lamp[lit=false]`, `trtr:oil_press[facing=north,fill=0]`, `trtr:oil_press[facing=north,fill=1]`, `trtr:oil_press[facing=north,fill=2]`, `trtr:oil_press[facing=north,fill=3]`, `trtr:oil_press[facing=north,fill=4]`, `trtr:oil_press[facing=south,fill=0]`, `trtr:oil_press[facing=south,fill=1]`, `trtr:oil_press[facing=south,fill=2]`, `trtr:oil_press[facing=south,fill=3]`, `trtr:oil_press[facing=south,fill=4]`, `trtr:oil_press[facing=west,fill=0]`

### life_8.png

Left to right, back row first: `trtr:oil_press[facing=west,fill=1]`, `trtr:oil_press[facing=west,fill=2]`, `trtr:oil_press[facing=west,fill=3]`, `trtr:oil_press[facing=west,fill=4]`, `trtr:oil_press[facing=east,fill=0]`, `trtr:quern`, `trtr:rapeseed[age=0]`, `trtr:rapeseed[age=2]`, `trtr:rapeseed[age=4]`, `trtr:rapeseed[age=7]`, `trtr:rice[age=0]`, `trtr:rice[age=2]`, `trtr:rice[age=4]`, `trtr:rice[age=7]`, `trtr:salt_lick`, `trtr:sesame[age=0]`, `trtr:sesame[age=2]`, `trtr:sesame[age=4]`

### life_9.png

Left to right, back row first: `trtr:sesame[age=7]`, `trtr:spinning_wheel[facing=north]`, `trtr:spinning_wheel[facing=south]`, `trtr:spinning_wheel[facing=west]`, `trtr:spinning_wheel[facing=east]`, `trtr:sugar_beet[age=0]`, `trtr:sugar_beet[age=2]`, `trtr:sugar_beet[age=4]`, `trtr:sugar_beet[age=7]`, `trtr:tallow_candle`, `trtr:tanning_pit[hides=true,liquor=none]`, `trtr:tanning_pit[hides=true,liquor=water]`, `trtr:tanning_pit[hides=true,liquor=lime]`, `trtr:tanning_pit[hides=true,liquor=bark]`, `trtr:tanning_pit[hides=true,liquor=alum]`, `trtr:tanning_pit[hides=false,liquor=none]`, `trtr:tanning_pit[hides=false,liquor=water]`, `trtr:tanning_pit[hides=false,liquor=lime]`

### life_items_1.png

Row by row: `trtr:sinew`, `trtr:horn`, `trtr:bark`, `trtr:resin`, `trtr:withe`, `trtr:charcoal_powder`, `trtr:pitch_glue`, `trtr:spear_point`, `trtr:arrowhead`, `trtr:spear_thrower`, `trtr:hot_stone`, `trtr:hand_axe`, `trtr:flint_scraper`, `trtr:flint_spear`, `trtr:rough_stone_axe`, `trtr:ground_stone_axe`, `trtr:bone_needle`, `trtr:digging_stick`, `trtr:water_skin`, `trtr:gourd`, `trtr:ember_jar`, `trtr:salt`, `trtr:dried_meat`, `trtr:smoked_meat`, `trtr:salted_meat`, `trtr:flour`, `trtr:stew`, `trtr:porridge`, `trtr:steamed_bun`, `trtr:raw_clay_pot`, `trtr:brine_pot`, `trtr:raw_steamer`, `trtr:steamer`, `trtr:barley`, `trtr:bean`, `trtr:flax_seeds`, `trtr:hemp_seeds`, `trtr:gourd_seeds`, `trtr:flax_fiber`, `trtr:hemp_fiber`, `trtr:manure`, `trtr:river_mud`, `trtr:agricultural_lime`, `trtr:gypsum_powder`, `trtr:superphosphate`, `trtr:ammonium_sulfate`, `trtr:potash_fertilizer`, `trtr:nitre_fertilizer`, `trtr:thomas_phosphate`, `trtr:wooden_plough`, `trtr:flint_sickle`, `trtr:leather_apron`, `trtr:leather_gloves`, `trtr:thick_boots`, `trtr:straw_hat`, `trtr:cloth_mask`, `trtr:limed_hide`, `trtr:delimed_hide`, `trtr:tanned_leather`, `trtr:tawed_leather`, `trtr:alum`, `trtr:spindle`, `trtr:thread`, `trtr:cloth`, `trtr:raw_fat`, `trtr:tallow`, `trtr:plant_oil`, `trtr:raw_oil_lamp`, `trtr:quern`, `trtr:bark_box`, `trtr:wicker_basket`, `trtr:boiling_pit`, `trtr:lean_to`, `trtr:grass_bed`, `trtr:meat_rack`, `trtr:clay_pot`, `trtr:brick_oven`, `trtr:manure_pen`, `trtr:tanning_pit`, `trtr:hand_loom`, `trtr:oil_press`, `trtr:oil_lamp`, `trtr:tallow_candle`, `trtr:rice`

### life_items_2.png

Row by row: `trtr:cotton_seeds`, `trtr:cotton_fiber`, `trtr:millet`, `trtr:rapeseed`, `trtr:sesame`, `trtr:sugar_beet`, `trtr:threshed_grain`, `trtr:flail`, `trtr:bone_fish_hook`, `trtr:felt`, `trtr:canvas`, `trtr:asbestos_fibre`, `trtr:asbestos_cloth`, `trtr:butter`, `trtr:cheese`, `trtr:flatbread`, `trtr:fried_meat`, `trtr:potted_meat`, `trtr:obsidian_flake`, `trtr:copper_plough`, `trtr:iron_plough`, `trtr:iron_sickle`, `trtr:filter_mask`, `trtr:waxed_apron`, `trtr:goggles`, `trtr:threshing_floor`, `trtr:fish_weir`, `trtr:irrigation_channel`, `trtr:lined_irrigation_channel`, `trtr:spinning_wheel`, `trtr:ice_box`, `trtr:bedroll`, `trtr:salt_lick`

### lime_1.png

Left to right, back row first: `trtr:annealing_oven[facing=north,lit=true]`, `trtr:annealing_oven[facing=north,lit=false]`, `trtr:annealing_oven[facing=south,lit=true]`, `trtr:annealing_oven[facing=south,lit=false]`, `trtr:annealing_oven[facing=west,lit=true]`, `trtr:annealing_oven[facing=west,lit=false]`, `trtr:annealing_oven[facing=east,lit=true]`, `trtr:annealing_oven[facing=east,lit=false]`, `trtr:glass_furnace[facing=north,lit=true]`, `trtr:glass_furnace[facing=north,lit=false]`, `trtr:glass_furnace[facing=south,lit=true]`, `trtr:glass_furnace[facing=south,lit=false]`, `trtr:glass_furnace[facing=west,lit=true]`, `trtr:glass_furnace[facing=west,lit=false]`, `trtr:glass_furnace[facing=east,lit=true]`, `trtr:glass_furnace[facing=east,lit=false]`, `trtr:kiln_hearth[facing=north,lit=true]`, `trtr:kiln_hearth[facing=north,lit=false]`

### lime_2.png

Left to right, back row first: `trtr:kiln_hearth[facing=south,lit=true]`, `trtr:kiln_hearth[facing=south,lit=false]`, `trtr:kiln_hearth[facing=west,lit=true]`, `trtr:kiln_hearth[facing=west,lit=false]`, `trtr:kiln_hearth[facing=east,lit=true]`, `trtr:kiln_hearth[facing=east,lit=false]`, `trtr:limestone`, `trtr:marly_limestone`, `trtr:mortared_bricks[cured=true]`, `trtr:mortared_bricks[cured=false]`, `trtr:mortared_refractory_bricks[cured=true]`, `trtr:mortared_refractory_bricks[cured=false]`, `trtr:refractory_bricks`, `trtr:slaking_pit[fill=0]`, `trtr:slaking_pit[fill=1]`, `trtr:slaking_pit[fill=2]`, `trtr:tabby`, `trtr:whitewashed_bricks`

### lime_3.png

Left to right, back row first: `trtr:whitewashed_planks`, `trtr:whitewashed_stone`

### lime_items_1.png

Row by row: `trtr:quicklime`, `trtr:hydraulic_lime`, `trtr:slaked_lime`, `trtr:fresh_lime_putty`, `trtr:lime_putty`, `trtr:lime_mortar`, `trtr:hydraulic_mortar`, `trtr:limewash`, `trtr:raw_lime_mortar`, `trtr:barilla`, `trtr:borax`, `trtr:glassmakers_soap`, `trtr:magnifier`, `trtr:fireclay_ball`, `trtr:chamotte`, `trtr:grog`, `trtr:raw_refractory_brick`, `trtr:refractory_brick`, `trtr:potash`, `trtr:glass_batch`, `trtr:blowpipe`, `trtr:glass_flask`, `trtr:glass_retort`, `trtr:glass_tube`, `trtr:glass_lens`, `trtr:lamp_chimney`, `trtr:glass_cylinder`, `trtr:ash_glaze`, `trtr:lead_glaze`, `trtr:raw_crock`, `trtr:crock`, `trtr:whitewashed_bricks`, `trtr:whitewashed_stone`, `trtr:whitewashed_planks`, `trtr:limestone`, `trtr:marly_limestone`, `trtr:tabby`, `trtr:refractory_bricks`, `trtr:mortared_bricks`, `trtr:mortared_refractory_bricks`, `trtr:kiln_hearth`, `trtr:glass_furnace`, `trtr:annealing_oven`, `trtr:slaking_pit`

### mineworks_1.png

Left to right, back row first: `trtr:brattice`, `trtr:caged_bird[alive=true]`, `trtr:caged_bird[alive=false]`, `trtr:mine_fan[facing=north,running=true]`, `trtr:mine_fan[facing=north,running=false]`, `trtr:mine_fan[facing=south,running=true]`, `trtr:mine_fan[facing=south,running=false]`, `trtr:mine_fan[facing=west,running=true]`, `trtr:mine_fan[facing=west,running=false]`, `trtr:mine_fan[facing=east,running=true]`, `trtr:mine_fan[facing=east,running=false]`, `trtr:ore_chute[facing=north]`, `trtr:ore_chute[facing=south]`, `trtr:ore_chute[facing=west]`, `trtr:ore_chute[facing=east]`, `trtr:safety_lamp[flame=0,lit=true]`, `trtr:safety_lamp[flame=0,lit=false]`, `trtr:safety_lamp[flame=1,lit=true]`

### mineworks_2.png

Left to right, back row first: `trtr:safety_lamp[flame=2,lit=true]`, `trtr:safety_lamp[flame=3,lit=true]`, `trtr:spent_torch`, `trtr:spent_wall_torch[facing=north]`, `trtr:spent_wall_torch[facing=south]`, `trtr:spent_wall_torch[facing=west]`, `trtr:spent_wall_torch[facing=east]`, `trtr:sump_gauge`, `trtr:ventilation_furnace[facing=north,lit=true]`, `trtr:ventilation_furnace[facing=north,lit=false]`, `trtr:ventilation_furnace[facing=south,lit=true]`, `trtr:ventilation_furnace[facing=south,lit=false]`, `trtr:ventilation_furnace[facing=west,lit=true]`, `trtr:ventilation_furnace[facing=west,lit=false]`, `trtr:ventilation_furnace[facing=east,lit=true]`, `trtr:ventilation_furnace[facing=east,lit=false]`, `trtr:waste_rock`, `trtr:wheelbarrow[facing=north]`

### mineworks_3.png

Left to right, back row first: `trtr:wheelbarrow[facing=south]`, `trtr:wheelbarrow[facing=west]`, `trtr:wheelbarrow[facing=east]`, `trtr:windlass[facing=north]`, `trtr:windlass[facing=south]`, `trtr:windlass[facing=west]`, `trtr:windlass[facing=east]`, `trtr:wooden_rail[shape=north_south]`, `trtr:wooden_rail[shape=east_west]`, `trtr:wooden_rail[shape=ascending_east]`, `trtr:wooden_rail[shape=ascending_west]`, `trtr:wooden_rail[shape=ascending_north]`, `trtr:wooden_rail[shape=ascending_south]`, `trtr:wooden_rail[shape=south_east]`, `trtr:wooden_rail[shape=south_west]`, `trtr:wooden_rail[shape=north_west]`, `trtr:wooden_rail[shape=north_east]`

### mineworks_items_1.png

Row by row: `trtr:ventilation_furnace`, `trtr:mine_fan`, `trtr:brattice`, `trtr:caged_bird`, `trtr:safety_lamp`, `trtr:spent_torch`, `trtr:candle_cap`, `trtr:copper_gauze`, `trtr:sump_gauge`, `trtr:wooden_rail`, `trtr:windlass`, `trtr:ore_chute`, `trtr:wheelbarrow`, `trtr:waste_rock`

### power_1.png

Left to right, back row first: `trtr:animal_whim[facing=north,running=true]`, `trtr:animal_whim[facing=north,running=false]`, `trtr:animal_whim[facing=south,running=true]`, `trtr:animal_whim[facing=south,running=false]`, `trtr:animal_whim[facing=west,running=true]`, `trtr:animal_whim[facing=west,running=false]`, `trtr:animal_whim[facing=east,running=true]`, `trtr:animal_whim[facing=east,running=false]`, `trtr:barrel`, `trtr:camshaft[axis=x,running=true]`, `trtr:camshaft[axis=x,running=false]`, `trtr:camshaft[axis=y,running=true]`, `trtr:camshaft[axis=y,running=false]`, `trtr:camshaft[axis=z,running=true]`, `trtr:camshaft[axis=z,running=false]`, `trtr:chain_pump[facing=north,running=true]`, `trtr:chain_pump[facing=north,running=false]`, `trtr:chain_pump[facing=south,running=true]`

### power_2.png

Left to right, back row first: `trtr:chain_pump[facing=south,running=false]`, `trtr:chain_pump[facing=west,running=true]`, `trtr:chain_pump[facing=west,running=false]`, `trtr:chain_pump[facing=east,running=true]`, `trtr:chain_pump[facing=east,running=false]`, `trtr:clutch[axis=x,powered=true,running=true]`, `trtr:clutch[axis=x,powered=true,running=false]`, `trtr:clutch[axis=x,powered=false,running=true]`, `trtr:clutch[axis=x,powered=false,running=false]`, `trtr:clutch[axis=y,powered=true,running=true]`, `trtr:clutch[axis=y,powered=true,running=false]`, `trtr:clutch[axis=y,powered=false,running=true]`, `trtr:clutch[axis=y,powered=false,running=false]`, `trtr:clutch[axis=z,powered=true,running=true]`, `trtr:clutch[axis=z,powered=true,running=false]`, `trtr:clutch[axis=z,powered=false,running=true]`, `trtr:clutch[axis=z,powered=false,running=false]`, `trtr:flywheel[axis=x,running=true]`

### power_3.png

Left to right, back row first: `trtr:flywheel[axis=x,running=false]`, `trtr:flywheel[axis=y,running=true]`, `trtr:flywheel[axis=y,running=false]`, `trtr:flywheel[axis=z,running=true]`, `trtr:flywheel[axis=z,running=false]`, `trtr:gearbox[running=true]`, `trtr:gearbox[running=false]`, `trtr:hand_crank[facing=north,running=true]`, `trtr:hand_crank[facing=north,running=false]`, `trtr:hand_crank[facing=south,running=true]`, `trtr:hand_crank[facing=south,running=false]`, `trtr:hand_crank[facing=west,running=true]`, `trtr:hand_crank[facing=west,running=false]`, `trtr:hand_crank[facing=east,running=true]`, `trtr:hand_crank[facing=east,running=false]`, `trtr:iron_shaft[axis=x,running=true]`, `trtr:iron_shaft[axis=x,running=false]`, `trtr:iron_shaft[axis=y,running=true]`

### power_4.png

Left to right, back row first: `trtr:iron_shaft[axis=y,running=false]`, `trtr:iron_shaft[axis=z,running=true]`, `trtr:iron_shaft[axis=z,running=false]`, `trtr:millstone[facing=north,running=true]`, `trtr:millstone[facing=north,running=false]`, `trtr:millstone[facing=south,running=true]`, `trtr:millstone[facing=south,running=false]`, `trtr:millstone[facing=west,running=true]`, `trtr:millstone[facing=west,running=false]`, `trtr:millstone[facing=east,running=true]`, `trtr:millstone[facing=east,running=false]`, `trtr:overshot_wheel[axis=x,down=true,running=true,up=true]`, `trtr:overshot_wheel[axis=x,down=true,running=true,up=false]`, `trtr:overshot_wheel[axis=x,down=true,running=false,up=true]`, `trtr:overshot_wheel[axis=x,down=true,running=false,up=false]`, `trtr:overshot_wheel[axis=x,down=false,running=true,up=true]`, `trtr:overshot_wheel[axis=x,down=false,running=true,up=false]`, `trtr:overshot_wheel[axis=x,down=false,running=false,up=true]`

### power_5.png

Left to right, back row first: `trtr:overshot_wheel[axis=x,down=false,running=false,up=false]`, `trtr:overshot_wheel[axis=z,down=true,running=true,up=true]`, `trtr:overshot_wheel[axis=z,down=true,running=true,up=false]`, `trtr:overshot_wheel[axis=z,down=true,running=false,up=true]`, `trtr:overshot_wheel[axis=z,down=true,running=false,up=false]`, `trtr:overshot_wheel[axis=z,down=false,running=true,up=true]`, `trtr:overshot_wheel[axis=z,down=false,running=true,up=false]`, `trtr:overshot_wheel[axis=z,down=false,running=false,up=true]`, `trtr:overshot_wheel[axis=z,down=false,running=false,up=false]`, `trtr:powered_bellows[facing=north,running=true]`, `trtr:powered_bellows[facing=north,running=false]`, `trtr:powered_bellows[facing=south,running=true]`, `trtr:powered_bellows[facing=south,running=false]`, `trtr:powered_bellows[facing=west,running=true]`, `trtr:powered_bellows[facing=west,running=false]`, `trtr:powered_bellows[facing=east,running=true]`, `trtr:powered_bellows[facing=east,running=false]`, `trtr:pulley[axis=x,engaged=true,running=true]`

### power_6.png

Left to right, back row first: `trtr:pulley[axis=x,engaged=true,running=false]`, `trtr:pulley[axis=x,engaged=false,running=true]`, `trtr:pulley[axis=x,engaged=false,running=false]`, `trtr:pulley[axis=y,engaged=true,running=true]`, `trtr:pulley[axis=y,engaged=true,running=false]`, `trtr:pulley[axis=y,engaged=false,running=true]`, `trtr:pulley[axis=y,engaged=false,running=false]`, `trtr:pulley[axis=z,engaged=true,running=true]`, `trtr:pulley[axis=z,engaged=true,running=false]`, `trtr:pulley[axis=z,engaged=false,running=true]`, `trtr:pulley[axis=z,engaged=false,running=false]`, `trtr:saw[facing=north,running=true]`, `trtr:saw[facing=north,running=false]`, `trtr:saw[facing=south,running=true]`, `trtr:saw[facing=south,running=false]`, `trtr:saw[facing=west,running=true]`, `trtr:saw[facing=west,running=false]`, `trtr:saw[facing=east,running=true]`

### power_7.png

Left to right, back row first: `trtr:saw[facing=east,running=false]`, `trtr:stamp_mill[facing=north,running=true]`, `trtr:stamp_mill[facing=north,running=false]`, `trtr:stamp_mill[facing=south,running=true]`, `trtr:stamp_mill[facing=south,running=false]`, `trtr:stamp_mill[facing=west,running=true]`, `trtr:stamp_mill[facing=west,running=false]`, `trtr:stamp_mill[facing=east,running=true]`, `trtr:stamp_mill[facing=east,running=false]`, `trtr:trip_hammer[facing=north,running=true]`, `trtr:trip_hammer[facing=north,running=false]`, `trtr:trip_hammer[facing=south,running=true]`, `trtr:trip_hammer[facing=south,running=false]`, `trtr:trip_hammer[facing=west,running=true]`, `trtr:trip_hammer[facing=west,running=false]`, `trtr:trip_hammer[facing=east,running=true]`, `trtr:trip_hammer[facing=east,running=false]`, `trtr:undershot_wheel[axis=x,running=true]`

### power_8.png

Left to right, back row first: `trtr:undershot_wheel[axis=x,running=false]`, `trtr:undershot_wheel[axis=z,running=true]`, `trtr:undershot_wheel[axis=z,running=false]`, `trtr:winch[facing=north,running=true]`, `trtr:winch[facing=north,running=false]`, `trtr:winch[facing=south,running=true]`, `trtr:winch[facing=south,running=false]`, `trtr:winch[facing=west,running=true]`, `trtr:winch[facing=west,running=false]`, `trtr:winch[facing=east,running=true]`, `trtr:winch[facing=east,running=false]`, `trtr:windmill[axis=x,running=true]`, `trtr:windmill[axis=x,running=false]`, `trtr:windmill[axis=z,running=true]`, `trtr:windmill[axis=z,running=false]`, `trtr:wooden_shaft[axis=x,running=true]`, `trtr:wooden_shaft[axis=x,running=false]`, `trtr:wooden_shaft[axis=y,running=true]`

### power_9.png

Left to right, back row first: `trtr:wooden_shaft[axis=y,running=false]`, `trtr:wooden_shaft[axis=z,running=true]`, `trtr:wooden_shaft[axis=z,running=false]`, `trtr:woodworking_bench[facing=north]`, `trtr:woodworking_bench[facing=south]`, `trtr:woodworking_bench[facing=west]`, `trtr:woodworking_bench[facing=east]`

### power_items_1.png

Row by row: `trtr:wooden_gear`, `trtr:wheel_spoke`, `trtr:wheel_paddle`, `trtr:barrel_stave`, `trtr:barrel_hoop`, `trtr:drive_belt`, `trtr:wooden_shaft`, `trtr:iron_shaft`, `trtr:gearbox`, `trtr:camshaft`, `trtr:clutch`, `trtr:pulley`, `trtr:flywheel`, `trtr:hand_crank`, `trtr:animal_whim`, `trtr:undershot_wheel`, `trtr:overshot_wheel`, `trtr:windmill`, `trtr:powered_bellows`, `trtr:trip_hammer`, `trtr:stamp_mill`, `trtr:millstone`, `trtr:saw`, `trtr:chain_pump`, `trtr:winch`, `trtr:woodworking_bench`, `trtr:barrel`

### rockbreak_1.png

Left to right, back row first: `trtr:drill_hole[facing=north,lit=true,tamped=true]`, `trtr:drill_hole[facing=north,lit=false,tamped=true]`, `trtr:drill_hole[facing=north,lit=false,tamped=false]`, `trtr:drill_hole[facing=east,lit=true,tamped=true]`, `trtr:drill_hole[facing=east,lit=false,tamped=true]`, `trtr:drill_hole[facing=east,lit=false,tamped=false]`, `trtr:drill_hole[facing=south,lit=true,tamped=true]`, `trtr:drill_hole[facing=south,lit=false,tamped=true]`, `trtr:drill_hole[facing=south,lit=false,tamped=false]`, `trtr:drill_hole[facing=west,lit=true,tamped=true]`, `trtr:drill_hole[facing=west,lit=false,tamped=true]`, `trtr:drill_hole[facing=west,lit=false,tamped=false]`, `trtr:drill_hole[facing=up,lit=true,tamped=true]`, `trtr:drill_hole[facing=up,lit=false,tamped=true]`, `trtr:drill_hole[facing=up,lit=false,tamped=false]`, `trtr:drill_hole[facing=down,lit=true,tamped=true]`, `trtr:masonry_arch`, `trtr:rubble[layers=1]`

### rockbreak_2.png

Left to right, back row first: `trtr:rubble[layers=2]`, `trtr:rubble[layers=3]`, `trtr:rubble[layers=4]`, `trtr:rubble[layers=5]`, `trtr:rubble[layers=6]`, `trtr:rubble[layers=7]`, `trtr:rubble[layers=8]`, `trtr:timber_prop`, `trtr:timber_set[axis=x,propped=true]`, `trtr:timber_set[axis=x,propped=false]`, `trtr:timber_set[axis=z,propped=true]`, `trtr:timber_set[axis=z,propped=false]`

### rockbreak_items_1.png

Row by row: `trtr:rubble`, `trtr:timber_prop`, `trtr:timber_set`, `trtr:masonry_arch`, `trtr:wooden_wedge`, `trtr:black_powder`, `trtr:fuse`, `trtr:creative_rock_drill`, `trtr:stone_blank`, `trtr:squared_stone`, `trtr:cut_stone_slab`, `trtr:millstone_wheel`

### screen_advancements_1.png

AdvancementsScreen, tab trtr:trtr/stone/root

### screen_advancements_2.png

AdvancementsScreen, tab trtr:trtr/copper/root

### screen_advancements_3.png

AdvancementsScreen, tab trtr:trtr/acid/root

### screen_advancements_4.png

AdvancementsScreen, tab trtr:trtr/charcoal/root

### screen_advancements_5.png

AdvancementsScreen, tab trtr:trtr/iron/root

### screen_advancements_6.png

AdvancementsScreen, tab trtr:trtr/steam/root

### screen_advancements_7.png

AdvancementsScreen, tab trtr:trtr/bronze/root

### screen_advancements_8.png

AdvancementsScreen, tab trtr:trtr/electric/root

### screen_creative_tab.png

CreativeModeInventoryScreen, tab trtr:main

### screen_knapping_1.png

KnappingScreen, untouched flint

### screen_knapping_2.png

KnappingScreen after chipping cells 0, 4 and 20

### screen_notebook_1.png

NotebookScreen, nothing recorded

### screen_notebook_2.png

NotebookScreen, chapter substances

### screen_notebook_3.png

NotebookScreen, chapter reactions

### screen_notebook_4.png

NotebookScreen, chapter charges

### screen_notebook_5.png

NotebookScreen, chapter sites

### screen_notebook_6.png

NotebookScreen, chapter readings

### screen_tooltips_1.png

trtr:copper_knife; trtr:copper_pickaxe; trtr:iron_knife; trtr:hand_axe

### screen_tooltips_2.png

trtr:flint_spear; trtr:iron_pickaxe; trtr:roasted_iron_ore; trtr:bronze_ingot

### screen_tooltips_3.png

trtr:jar; trtr:tailings; trtr:anode_slime; trtr:overhead_wire

### screen_tooltips_4.png

trtr:bog_iron; trtr:gossan; trtr:slaked_lime; trtr:limewash

### screen_tooltips_5.png

trtr:wood_ash; trtr:pyrometric_cone; trtr:crude_lead; trtr:solder

### screen_tooltips_6.png

trtr:bloomery_tap_hole; trtr:cement_raw_mix; trtr:cement_raw_meal; trtr:ochre

### screen_tooltips_7.png

trtr:flotation_reagent; trtr:neutralization_pond; trtr:tailings_pond; trtr:filter_cloth

### screen_tooltips_8.png

trtr:coke; trtr:coal_tar_pitch; trtr:sample_bars; trtr:deacon_reactor

### screen_trade_1.png

TradeScreen, an itinerant trader's shelf with prices, the account, the tooltip of one good

### screen_trade_2.png

TradeScreen with copper ingots offered for sale

### settler_1.png

Left to right, back row first: `trtr:ashlar`, `trtr:field_flag[facing=north]`, `trtr:field_flag[facing=south]`, `trtr:field_flag[facing=west]`, `trtr:field_flag[facing=east]`, `trtr:forest_flag[facing=north]`, `trtr:forest_flag[facing=south]`, `trtr:forest_flag[facing=west]`, `trtr:forest_flag[facing=east]`, `trtr:gather_flag[facing=north]`, `trtr:gather_flag[facing=south]`, `trtr:gather_flag[facing=west]`, `trtr:gather_flag[facing=east]`, `trtr:gravel_road`, `trtr:heap_flag[facing=north]`, `trtr:heap_flag[facing=south]`, `trtr:heap_flag[facing=west]`, `trtr:heap_flag[facing=east]`

### settler_2.png

Left to right, back row first: `trtr:infirmary_sign`, `trtr:market_stall[facing=north]`, `trtr:market_stall[facing=south]`, `trtr:market_stall[facing=west]`, `trtr:market_stall[facing=east]`, `trtr:mine_flag[facing=north]`, `trtr:mine_flag[facing=south]`, `trtr:mine_flag[facing=west]`, `trtr:mine_flag[facing=east]`, `trtr:mooring_post`, `trtr:packed_earth_road`, `trtr:quarry_flag[facing=north]`, `trtr:quarry_flag[facing=south]`, `trtr:quarry_flag[facing=west]`, `trtr:quarry_flag[facing=east]`, `trtr:route_flag[facing=north]`, `trtr:route_flag[facing=south]`, `trtr:route_flag[facing=west]`

### settler_3.png

Left to right, back row first: `trtr:route_flag[facing=east]`, `trtr:school_sign`, `trtr:stone_slab_road`, `trtr:storage_flag[facing=north]`, `trtr:storage_flag[facing=south]`, `trtr:storage_flag[facing=west]`, `trtr:storage_flag[facing=east]`, `trtr:well`

### settler_entity_1.png

trtr:settler x3, seen from the front

### settler_entity_2.png

trtr:settler x3, seen from the back

### settler_items_1.png

Row by row: `trtr:storage_flag`, `trtr:gather_flag`, `trtr:field_flag`, `trtr:forest_flag`, `trtr:heap_flag`, `trtr:market_stall`, `trtr:mine_flag`, `trtr:quarry_flag`, `trtr:route_flag`, `trtr:mooring_post`, `trtr:ashlar`, `trtr:packed_earth_road`, `trtr:gravel_road`, `trtr:stone_slab_road`, `trtr:well`, `trtr:infirmary_sign`, `trtr:school_sign`, `trtr:work_tag`, `trtr:charge_sheet`, `trtr:work_order`, `trtr:blueprint`, `trtr:copper_ring`, `trtr:coin`, `trtr:raw_coin_mold`, `trtr:coin_mold`

### synthesis_1.png

Left to right, back row first: `trtr:ammonia_burner[facing=north,running=true]`, `trtr:ammonia_burner[facing=north,running=false]`, `trtr:ammonia_burner[facing=south,running=true]`, `trtr:ammonia_burner[facing=south,running=false]`, `trtr:ammonia_burner[facing=west,running=true]`, `trtr:ammonia_burner[facing=west,running=false]`, `trtr:ammonia_burner[facing=east,running=true]`, `trtr:ammonia_burner[facing=east,running=false]`, `trtr:ammonia_condenser`, `trtr:ammonia_converter[facing=north,fitted=true]`, `trtr:ammonia_converter[facing=north,fitted=false]`, `trtr:ammonia_converter[facing=south,fitted=true]`, `trtr:ammonia_converter[facing=south,fitted=false]`, `trtr:ammonia_converter[facing=west,fitted=true]`, `trtr:ammonia_converter[facing=west,fitted=false]`, `trtr:ammonia_converter[facing=east,fitted=true]`, `trtr:ammonia_converter[facing=east,fitted=false]`, `trtr:bayer_digester[facing=north]`

### synthesis_2.png

Left to right, back row first: `trtr:bayer_digester[facing=south]`, `trtr:bayer_digester[facing=west]`, `trtr:bayer_digester[facing=east]`, `trtr:gas_compressor[facing=north,running=true]`, `trtr:gas_compressor[facing=north,running=false]`, `trtr:gas_compressor[facing=south,running=true]`, `trtr:gas_compressor[facing=south,running=false]`, `trtr:gas_compressor[facing=west,running=true]`, `trtr:gas_compressor[facing=west,running=false]`, `trtr:gas_compressor[facing=east,running=true]`, `trtr:gas_compressor[facing=east,running=false]`, `trtr:gas_producer[facing=north,running=true]`, `trtr:gas_producer[facing=north,running=false]`, `trtr:gas_producer[facing=south,running=true]`, `trtr:gas_producer[facing=south,running=false]`, `trtr:gas_producer[facing=west,running=true]`, `trtr:gas_producer[facing=west,running=false]`, `trtr:gas_producer[facing=east,running=true]`

### synthesis_3.png

Left to right, back row first: `trtr:gas_producer[facing=east,running=false]`, `trtr:gas_scrubber[facing=north]`, `trtr:gas_scrubber[facing=south]`, `trtr:gas_scrubber[facing=west]`, `trtr:gas_scrubber[facing=east]`, `trtr:lead_retort[facing=north]`, `trtr:lead_retort[facing=south]`, `trtr:lead_retort[facing=west]`, `trtr:lead_retort[facing=east]`, `trtr:lead_scrubber[facing=north]`, `trtr:lead_scrubber[facing=south]`, `trtr:lead_scrubber[facing=west]`, `trtr:lead_scrubber[facing=east]`, `trtr:rotary_kiln[facing=north,running=true]`, `trtr:rotary_kiln[facing=north,running=false]`, `trtr:rotary_kiln[facing=south,running=true]`, `trtr:rotary_kiln[facing=south,running=false]`, `trtr:rotary_kiln[facing=west,running=true]`

### synthesis_4.png

Left to right, back row first: `trtr:rotary_kiln[facing=west,running=false]`, `trtr:rotary_kiln[facing=east,running=true]`, `trtr:rotary_kiln[facing=east,running=false]`, `trtr:shift_converter[facing=north,fitted=true]`, `trtr:shift_converter[facing=north,fitted=false]`, `trtr:shift_converter[facing=south,fitted=true]`, `trtr:shift_converter[facing=south,fitted=false]`, `trtr:shift_converter[facing=west,fitted=true]`, `trtr:shift_converter[facing=west,fitted=false]`, `trtr:shift_converter[facing=east,fitted=true]`, `trtr:shift_converter[facing=east,fitted=false]`, `trtr:steel_ladle[facing=north,running=true]`, `trtr:steel_ladle[facing=north,running=false]`, `trtr:steel_ladle[facing=south,running=true]`, `trtr:steel_ladle[facing=south,running=false]`, `trtr:steel_ladle[facing=west,running=true]`, `trtr:steel_ladle[facing=west,running=false]`, `trtr:steel_ladle[facing=east,running=true]`

### synthesis_5.png

Left to right, back row first: `trtr:steel_ladle[facing=east,running=false]`, `trtr:stoneware_scrubber[facing=north]`, `trtr:stoneware_scrubber[facing=south]`, `trtr:stoneware_scrubber[facing=west]`, `trtr:stoneware_scrubber[facing=east]`, `trtr:thermite_pot[facing=north]`, `trtr:thermite_pot[facing=south]`, `trtr:thermite_pot[facing=west]`, `trtr:thermite_pot[facing=east]`, `trtr:tube_furnace[facing=north]`, `trtr:tube_furnace[facing=south]`, `trtr:tube_furnace[facing=west]`, `trtr:tube_furnace[facing=east]`

### synthesis_items_1.png

Row by row: `trtr:shift_catalyst`, `trtr:raw_iron_catalyst`, `trtr:iron_catalyst`, `trtr:platinum_gauze`, `trtr:soft_iron_liner`, `trtr:green_anode`, `trtr:carbon_anode`, `trtr:alloy_steel_ingot`, `trtr:thermite_regulus`, `trtr:ammonium_nitrate`, `trtr:gas_producer`, `trtr:shift_converter`, `trtr:gas_scrubber`, `trtr:stoneware_scrubber`, `trtr:lead_scrubber`, `trtr:gas_compressor`, `trtr:ammonia_converter`, `trtr:ammonia_condenser`, `trtr:ammonia_burner`, `trtr:bayer_digester`, `trtr:rotary_kiln`, `trtr:lead_retort`, `trtr:thermite_pot`, `trtr:steel_ladle`, `trtr:tube_furnace`

