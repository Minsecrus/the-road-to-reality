package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ToolKind;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Profession;
import com.trtr.settler.Professions;
import com.trtr.settler.RouteFlagBlock;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Settlements;
import com.trtr.settler.WorkOrderItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/** Ware that wants a hot kiln, coins, water from lead, a shaft hot enough to hurt; the craft quarter of the settlement and its site store. */
final class CraftRigs {
    static void register() {
        add(Hall.LIME, "fired_ware", 11, 4, rig -> {
            rig.set(1, 0, 1, "kiln_hearth");
            rig.ring(1, 0, 1, 3, rig.s("mortared_refractory_bricks[cured=true]"));
            rig.set(1, 0, 2, "bellows[facing=north]");
            MultiblockCoreBlockEntity kiln = rig.be(1, 0, 1);
            rig.check(kiln.scan().valid(), "high-fire kiln: " + kiln.scan().failure());
            for (String ware : new String[] {"raw_porcelain_insulator", "raw_ceramic_pipe", "raw_stoneware_vat", "raw_refractory_brick"}) {
                rig.use(1, 0, 1, rig.stack(ware, ware.equals("raw_stoneware_vat") ? 1 : 4), NORTH);
            }
            rig.use(5, 1, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), NORTH);
            rig.chain(4, 1, "fireclay_ball", "raw_porcelain_insulator", "porcelain_insulator", "raw_ceramic_pipe");
            rig.chain(4, 3, "tempered_clay", "raw_stoneware_vat", "raw_refractory_brick", "refractory_brick");
            rig.supply("raw_porcelain_insulator", 8);
            rig.supply("raw_ceramic_pipe", 16);
            rig.supply("raw_stoneware_vat", 2);
            rig.supply("minecraft:charcoal", 64);
            rig.supply("minecraft:torch", 4);
        });
        add(Hall.SETTLER, "mint", 9, 3, rig -> {
            rig.set(1, 0, 1, "crucible_furnace");
            rig.set(1, 0, 2, "bellows[facing=north]");
            rig.use(4, 1, 0, 1, "minecraft:charcoal", EAST);
            rig.use(1, 0, 1, ItemStack.EMPTY, UP);
            rig.use(4, 1, 0, 1, "silver_ingot", UP);
            rig.use(1, 0, 1, ItemStack.EMPTY, UP);
            rig.use(1, 0, 1, new ItemStack(Items.TORCH), EAST);
            rig.hopper(0, 0, 1, "east", rig.charcoal());
            rig.chain(3, 0, rig.stack("raw_coin_mold"), rig.stack("coin_mold"), coin(rig, TRTRSubstances.COPPER), coin(rig, ElectricSubstances.SILVER),
                    coin(rig, ElectricSubstances.GOLD));
            rig.supply("coin_mold", 1);
            rig.supply("silver_ingot", 8);
            rig.supply("minecraft:copper_ingot", 8);
            rig.supply("minecraft:gold_ingot", 4);
            rig.supply("minecraft:charcoal", 32);
        });
        add(Hall.SETTLER, "site_store", 16, 6, rig -> {
            // A charcoal burner's yard of the settlement, two rows behind it. Two minutes to a heap of four pieces: the barrel lasts him
            // for some fifteen hours, and what he makes in that time does not fill the store at home.
            var level = rig.stage.level;
            BlockPos flag = rig.p(9, 0, 3), route = rig.p(12, 0, 3);
            Settlement settlement = SettlementData.get(level).nearestManaged(flag, rig.player);
            rig.check(settlement != null && !settlement.contains(flag), "the yard does not lie outside a settlement of ours");
            rig.fill(1, -1, 1, 6, -1, 5, "minecraft:coarse_dirt");
            rig.set(2, 0, 3, "heap_flag[facing=east]");
            // Out of the carter's reach: he would take the wood home too.
            rig.set(7, 0, 3, "minecraft:barrel[facing=up]");
            FinalRigs.stock(rig, 7, 0, 3, rig.stack("firewood", 64));
            ((Container) level.getBlockEntity(rig.p(7, 0, 3))).setItem(0, new ItemStack(Items.DIRT, 16));
            rig.set(10, 0, 3, "minecraft:chest");
            rig.set(9, 0, 3, "storage_flag");
            rig.use(9, 0, 3, ItemStack.EMPTY, UP);
            rig.check(settlement.storageFlags().contains(flag), "the storage flag belongs to nobody");
            rig.set(12, 0, 3, "route_flag");
            Component refused = RouteFlagBlock.link(level, rig.player, route, settlement.center().offset(LateRigs.YARD_ROUTE));
            rig.check(refused == null, "the route is not linked: " + (refused == null ? "" : refused.getString()));
            hire(rig, settlement, Professions.CHARCOAL_BURNER, rig.p(2, 0, 3), rig.p(6, 0, 1));
            hire(rig, settlement, Professions.CARTER, route, rig.p(13, 0, 1));
            rig.supply("storage_flag", 1);
            rig.supply("route_flag", 2);
            rig.supply("work_tag", 2);
            rig.supply("firewood", 64);
        });
        add(Hall.LEADSILVER, "lead_water", 10, 3, rig -> {
            rig.vessel(1, 0, 1, "lead_tank", Solution.water(1000));
            rig.vessel(3, 0, 1, "stoneware_vat", Solution.water(3000));
            rig.set(4, 0, 1, "lead_pipe");
            rig.vessel(7, 0, 1, "stoneware_vat", Solution.water(3000));
            rig.set(8, 0, 1, "ceramic_pipe");
            rig.supply("minecraft:glass_bottle", 16);
            rig.supply("minecraft:water_bucket", 1);
        });
        hazard(Hall.LIME, "hot_shaft", 6, 3, rig -> {
            // Three steps lead to the mouth of a burning kiln.
            for (int step = 0; step < 3; step++) rig.fill(step, 0, 1, step, step, 1, "minecraft:stone_bricks");
            rig.set(4, 0, 1, "kiln_hearth");
            rig.ring(4, 0, 1, 3, rig.s("minecraft:bricks"));
            rig.use(5, 4, 0, 1, "minecraft:charcoal", NORTH);
            rig.use(4, 0, 1, new ItemStack(Items.TORCH), NORTH);
            // Limestone with charcoal between the layers keeps the fire in; the lime leaves by a hopper under the hearth.
            rig.hopper(5, 0, 1, "west", rig.stack("limestone", 64), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64),
                    new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64));
            rig.hopper(4, -1, 1, "west");
            rig.set(3, -1, 1, "minecraft:chest");
        });
    }

    private static ItemStack coin(Rig rig, Substance metal) {
        return Compositions.with(rig.i("coin"), Mixture.of(Heat.AMBIENT_K, metal, com.trtr.process.Coinage.COIN_MOL)).copyWithCount(10);
    }

    /** East of the plaza: the smithy, the quarry, a heading into a rock, and the road the ox cart hauls stone along. */
    static void craftQuarter(Rig rig, Settlement settlement) {
        var level = rig.stage.level;
        // What the trades take from the store, in barrels beside its chest.
        rig.stage.chest(rig.p(23, 0, 8), java.util.List.of(new ItemStack(ToolKind.HAMMER.tool()), rig.stack("iron_tongs"), rig.stack("punch"),
                rig.stack("wrought_iron_bar", 32), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64), rig.stack("stone_hammer"), rig.stack("stone_hammer"),
                rig.stack("wooden_wedge", 32), rig.stack("copper_chisel"), new ItemStack(Items.WATER_BUCKET), new ItemStack(ToolKind.PICKAXE.tool()),
                new ItemStack(ToolKind.SHOVEL.tool()), rig.stack("timber_prop", 32), new ItemStack(Items.TORCH, 16), new ItemStack(Items.WATER_BUCKET)));
        rig.set(23, 0, 9, "minecraft:barrel");
        // Or the charcoal burner here goes to the site store for wood, and two of them live on one barrel.
        Container wood = (Container) level.getBlockEntity(rig.p(23, 0, 9));
        for (int slot = 0; slot < 8; slot++) wood.setItem(slot, rig.stack("firewood", 64));
        // The smithy, open to the road.
        rig.set(32, 0, 13, "forge_hearth");
        rig.set(34, 0, 13, "iron_anvil");
        rig.set(33, 0, 15, "minecraft:water_cauldron[level=3]");
        SettlerEntity smith = hire(rig, settlement, Professions.SMITH, rig.p(32, 0, 13), 30);
        smith.giveSheet(WorkOrderItem.of("forge/hoe_head"));
        // The quarry: bedded sandstone beside the flag that stands there already.
        for (BlockPos stone : BlockPos.betweenClosed(24, 0, 18, 28, 2, 20)) { // quarried away in time: not on the list of what must stay
            rig.loose(stone.getX(), stone.getY(), stone.getZ(), "minecraft:sandstone");
        }
        hire(rig, settlement, Professions.MASON, rig.p(26, 0, 17), 27);
        // A heading into a rock of its own. The rock is meant to go: it is not on the list of what must stay.
        for (int x = 35; x <= 43; x++) {
            for (int y = 0; y <= 3; y++) {
                for (int z = 18; z <= 23; z++) rig.loose(x, y, z, "minecraft:granite");
            }
        }
        rig.set(39, 0, 17, SettlerModule.MINE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.SOUTH));
        hire(rig, settlement, Professions.MINER, rig.p(39, 0, 17), 37);
        // The watch: a clock beside a lodge with three bunks, one man for the day and one for the night.
        rig.shell(31, -1, 1, 37, 3, 5, rig.s("ashlar"), true);
        rig.set(34, 0, 5, Blocks.AIR);
        rig.set(34, 1, 5, Blocks.AIR);
        rig.set(34, 2, 4, "minecraft:torch");
        for (int x = 32; x <= 36; x += 2) {
            BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
            rig.stage.set(rig.p(x, 0, 3), bed.setValue(BedBlock.PART, BedPart.FOOT));
            rig.stage.set(rig.p(x, 0, 2), bed.setValue(BedBlock.PART, BedPart.HEAD));
        }
        rig.loose(30, 0, 3, "watchman_clock[facing=north]"); // its lamp goes on and off with the watch
        rig.set(29, 0, 3, "watch_drum[facing=north]");
        for (int x = 34; x <= 35; x++) hire(rig, settlement, Professions.WATCHMAN, rig.p(30, 0, 3), x);
        // The depot at the far end of the road, and the cart that stands by it.
        rig.set(41, 0, 8, "route_flag");
        rig.set(42, 0, 8, "minecraft:barrel");
        if (level.getBlockEntity(rig.p(42, 0, 8)) instanceof Container barrel) {
            for (int slot = 0; slot < barrel.getContainerSize(); slot++) barrel.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        settlement.link(rig.p(41, 0, 8), rig.p(20, 0, 9));
        for (OxCart old : level.getEntitiesOfClass(OxCart.class, new net.minecraft.world.phys.AABB(rig.p(38, 0, 8)).inflate(8))) old.discard();
        OxCart cart = HaulageModule.OX_CART.get().create(level);
        BlockPos stand = rig.p(38, 0, 7);
        cart.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, 90, 0);
        level.addFreshEntity(cart);
        Cow ox = EntityType.COW.create(level);
        ox.moveTo(stand.getX() - 1.7, stand.getY(), stand.getZ() + 0.5, 90, 0);
        ox.setPersistenceRequired();
        level.addFreshEntity(ox);
        cart.hitch(ox);
        hire(rig, settlement, Professions.CARTER, rig.p(41, 0, 8), 36);
    }

    static SettlerEntity hire(Rig rig, Settlement settlement, Profession profession, BlockPos station, int x) {
        return hire(rig, settlement, profession, station, rig.p(x, 0, 11));
    }

    private static SettlerEntity hire(Rig rig, Settlement settlement, Profession profession, BlockPos station, BlockPos at) {
        SettlerEntity settler = Settlements.spawnSettler(rig.stage.level, settlement, at);
        settler.addTag(Stage.TAG);
        settler.setPersistenceRequired();
        settler.assign(profession, station);
        return settler;
    }

    private CraftRigs() {}
}
