package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.Solution;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.town.DrawingItem;
import com.trtr.town.WorksBoardBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Exhibits of the town: the tap on the main, and the works board with a builder who mends and builds from one drawing. */
final class TownRigs {
    static void register() {
        add(Hall.SETTLER, "town_works", 16, 8, rig -> {
            var level = rig.stage.level;
            BlockPos flag = rig.p(7, 0, 1), board = rig.p(5, 0, 1), hut = rig.p(3, 0, 4), plot = rig.p(9, 0, 4);
            Settlement settlement = SettlementData.get(level).nearestManaged(flag, rig.player);
            rig.check(settlement != null && !settlement.contains(flag), "the works do not lie outside a settlement of ours");
            rig.set(1, 0, 1, "ceramic_pipe");
            rig.vessel(1, 1, 1, "stoneware_vat", Solution.water(3000));
            rig.set(2, 0, 1, "standpipe[facing=north]");
            // The hut as it ought to be, drawn from corner to corner; then a corner of it comes down.
            house(rig, 3, 4);
            ItemStack sheet = DrawingItem.draw(level, hut, hut.offset(2, 2, 2));
            for (BlockPos cell : BlockPos.betweenClosed(plot, plot.offset(2, 2, 2))) level.removeBlock(cell, false);
            for (int y = 1; y <= 2; y++) level.removeBlock(hut.offset(2, y, 0), false);
            rig.set(5, 0, 1, "works_board[facing=north]");
            rig.set(6, 0, 1, "minecraft:barrel[facing=up]");
            var shelf = (net.minecraft.world.Container) level.getBlockEntity(rig.p(6, 0, 1));
            ItemStack[] stuff = {rig.stack("minecraft:oak_planks", 20), rig.stack("minecraft:oak_slab", 10), rig.stack("minecraft:oak_door"), rig.stack("minecraft:scaffolding", 8)};
            for (int slot = 0; slot < stuff.length; slot++) shelf.setItem(slot, stuff[slot]);
            rig.set(7, 0, 1, "storage_flag");
            rig.use(7, 0, 1, ItemStack.EMPTY, UP);
            rig.check(settlement.storageFlags().contains(flag), "the storage flag belongs to nobody");
            level.getBlockState(board).getBlock().setPlacedBy(level, board, level.getBlockState(board), rig.player, ItemStack.EMPTY);
            rig.use(5, 0, 1, sheet);
            sheet.set(com.trtr.town.TownModule.SHEET.get(), DrawingItem.sheet(sheet).placed(plot, 0));
            rig.use(5, 0, 1, sheet);
            rig.check(((WorksBoardBlockEntity) level.getBlockEntity(board)).lines().size() > 1, "nothing hangs on the works board");
            CraftRigs.hire(rig, settlement, Professions.get("builder"), board, rig.p(6, 0, 2));
            rig.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            rig.supply("survey_drawing", 2);
            rig.supply("works_board", 1);
            rig.supply("town_board", 1);
            rig.supply("standpipe", 1);
            rig.supply("minecraft:oak_planks", 32);
        });
    }

    /** 三格见方的小屋，门朝北；拆掉的会有人补，所以不算进“该留着的”。 */
    private static void house(Rig rig, int x, int z) {
        for (int dx = 0; dx < 3; dx++) {
            for (int dz = 0; dz < 3; dz++) {
                for (int y = 0; y < 2; y++) rig.loose(x + dx, y, z + dz, dx == 1 && dz < 2 ? "minecraft:air" : "minecraft:oak_planks");
                rig.loose(x + dx, 2, z + dz, "minecraft:oak_slab[type=bottom]");
            }
        }
        rig.loose(x + 1, 0, z, "minecraft:oak_door[facing=south,half=lower]");
        rig.loose(x + 1, 1, z, "minecraft:oak_door[facing=south,half=upper]");
    }

    private TownRigs() {}
}
