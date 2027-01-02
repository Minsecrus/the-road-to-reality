package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.haulage.Brakes;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.haulage.Sections;
import com.trtr.haulage.SteamLocomotive;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Fits;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** Railway, yard and repair shop (docs/018): goods changing vehicles by crane, a single line kept by its staff, a fitter at his board. */
final class YardRigs {
    static void register() {
        // ---- what the wagon brings the cart takes on: a derrick on a wheel, two boards, two barrels between them
        add(Hall.MINEWORKS, "transfer_yard", 14, 8, rig -> {
            clear(rig);
            for (int x = 0; x <= 12; x++) rig.set(x, 0, 0, "minecraft:rail[shape=east_west]");
            rig.wheel(4, 6, 3);
            rig.set(4, 0, 5, "gearbox[axis=z,ratio=5]");
            rig.bearing(4, 0, 5);
            // The box gears up only round a corner: the wheel comes in along its own axis, the crane goes off the side, five times as fast.
            rig.set(4, 0, 4, net.minecraft.world.level.block.Blocks.AIR);
            rig.set(4, 0, 3, net.minecraft.world.level.block.Blocks.AIR);
            rig.set(5, 0, 5, "gearbox[axis=y,ratio=1]");
            rig.set(5, 0, 4, "derrick_crane[facing=north]");
            rig.set(6, 0, 2, "yard_board[facing=north,loading=false]");
            rig.set(7, 0, 2, "minecraft:barrel[facing=up]");
            rig.set(8, 0, 2, "minecraft:barrel[facing=up]");
            rig.set(9, 0, 2, "yard_board[facing=north,loading=true]");
            for (int x = 9; x <= 13; x++) rig.set(x, -1, 4, "stone_slab_road");
            MinecartChest wagon = wagon(rig, 5.5, 0);
            for (int slot = 0; slot < 27; slot++) wagon.setItem(slot, rig.stack("minecraft:raw_iron", 64));
            OxCart cart = HaulageModule.OX_CART.get().create(rig.stage.level);
            BlockPos road = rig.p(11, 0, 4);
            cart.moveTo(road.getX() + 0.5, road.getY(), road.getZ() + 0.5, -90, 0);
            cart.addTag(Stage.TAG);
            rig.stage.level.addFreshEntity(cart);
            rig.supply("yard_board", 2);
            rig.supply("tote", 4);
            rig.supply("minecraft:raw_iron", 64);
        });
        // ---- a train in steam held at the arm, because somebody left a wagon on the single line
        add(Hall.MINEWORKS, "single_line", 20, 4, rig -> {
            clear(rig);
            for (int x = 0; x <= 15; x++) rig.set(x, 0, 2, "minecraft:rail[shape=east_west]");
            for (int x = 16; x <= 19; x++) rig.set(x, 0, 2, "minecraft:powered_rail[shape=east_west]");
            for (int x = 7; x <= 13; x++) rig.set(x, 0, 1, "signal_wire");
            rig.set(6, 0, 1, "token_post[facing=north]");
            rig.set(14, 0, 1, "token_post[facing=north]");
            Component refused = Sections.get(rig.stage.level).link(rig.stage.level, rig.p(6, 0, 1), rig.p(14, 0, 1));
            rig.check(refused == null, "the section is not made: " + (refused == null ? "" : refused.getString()));
            MinecartChest left = wagon(rig, 10.5, 2);
            left.setItem(0, rig.stack("minecraft:raw_iron", 64));
            for (double x : new double[] {2.2, 0.7}) {
                MinecartChest cart = wagon(rig, x, 2);
                cart.setItem(0, rig.stack("minecraft:iron_ore", 64));
                Brakes.fit(cart, rig.stack("brake_gear"));
            }
            SteamLocomotive engine = SteamLocomotive.onRail(rig.stage.level, rig.p(3, 0, 2), -90);
            engine.boiler().addWater(16_000, true);
            for (int slot = 0; slot < SteamLocomotive.BUNKER; slot++) engine.bunker().insertItem(slot, new ItemStack(Items.COAL, 64), false);
            engine.boiler().addFuel(3.3e6);
            engine.boiler().ignite();
            engine.addTag(Stage.TAG);
            rig.stage.level.addFreshEntity(engine);
            engine.couple();
            engine.setRegulator(1);
            rig.supply("brake_gear", 2);
            rig.supply("token_post", 2);
        });
        // ---- a saw with a worn bearing on a wheel's shaft, a clutch with its lever, a board, and a fitter with his stores
        add(Hall.SETTLER, "repair_shop", 15, 8, rig -> {
            var level = rig.stage.level;
            BlockPos flag = rig.p(9, 0, 2), board = rig.p(5, 1, 1);
            Settlement settlement = SettlementData.get(level).nearestManaged(flag, rig.player);
            rig.check(settlement != null && !settlement.contains(flag), "the shop does not lie outside a settlement of ours");
            rig.wheel(2, 6, 3);
            rig.set(2, 0, 5, "wooden_shaft[axis=z]");
            rig.set(2, 0, 4, "clutch[axis=z]");
            rig.set(3, 0, 4, "minecraft:lever[face=floor,facing=north]");
            rig.set(2, 0, 3, "saw[facing=north]");
            FinalRigs.stock(rig, 2, 0, 3, rig.stack("minecraft:oak_log", 64));
            rig.use(2, 0, 3, rig.stack("minecraft:oak_log", 64));
            MechanicalBlockEntity saw = rig.be(2, 0, 3);
            saw.refit(new Fits.Bearing(new Fits.Running(0.7 * saw.wornOut(), 0), saw.bearing().journal(), 1, com.trtr.chem.Heat.AMBIENT_K));
            rig.fill(5, 0, 2, 5, 1, 2, "minecraft:spruce_planks");
            rig.set(5, 1, 1, "repair_board[facing=north]");
            rig.set(8, 0, 2, "minecraft:barrel[facing=up]");
            var shelf = (net.minecraft.world.Container) level.getBlockEntity(rig.p(8, 0, 2));
            ItemStack[] spares = {rig.stack("minecraft:oak_planks", 16), rig.stack("turned_bushing", 4), rig.stack("stone_hammer"), rig.stack("tallow", 16), rig.stack("iron_file"), rig.stack("brake_gear", 1)};
            for (int slot = 0; slot < spares.length; slot++) shelf.setItem(slot, spares[slot]);
            rig.set(9, 0, 2, "storage_flag");
            rig.use(9, 0, 2, ItemStack.EMPTY, UP);
            rig.check(settlement.storageFlags().contains(flag), "the storage flag belongs to nobody");
            CraftRigs.hire(rig, settlement, Professions.get("fitter"), board, rig.p(6, 0, 1));
            rig.supply("repair_board", 1);
            rig.supply("turned_bushing", 4);
            rig.supply("tallow", 8);
        });
    }

    /** Wagons and engines an earlier build of this plot left behind. */
    private static void clear(Rig rig) {
        for (var old : rig.stage.level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(rig.p(0, 0, 0)).inflate(1).expandTowards(rig.spec.width(), 2, rig.spec.deep()),
                entity -> entity instanceof AbstractMinecart || entity instanceof OxCart)) old.discard();
    }

    private static MinecartChest wagon(Rig rig, double x, int z) {
        MinecartChest cart = EntityType.CHEST_MINECART.create(rig.stage.level);
        BlockPos at = rig.p(0, 0, z);
        cart.moveTo(at.getX() + x, at.getY() + 0.0625, at.getZ() + 0.5);
        cart.addTag(Stage.TAG);
        rig.stage.level.addFreshEntity(cart);
        return cart;
    }

    private YardRigs() {}
}
