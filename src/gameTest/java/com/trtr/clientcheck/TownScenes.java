package com.trtr.clientcheck;

import java.util.List;
import java.util.UUID;

import com.trtr.life.FacingBlock;
import com.trtr.settler.Amenities;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.town.DrawingItem;
import com.trtr.town.FireWatch;
import com.trtr.town.TownBoardBlockEntity;
import com.trtr.town.TownModule;
import com.trtr.town.WorksBoardBlockEntity;
import com.trtr.water.Waters;
import com.trtr.yard.Notice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** {@link ClientCheck} 拍镇上用的摆设，只在服务端搭。镜头从南边往北看，牌子朝南。 */
final class TownScenes {
    private static final UUID NOBODY = new UUID(0x74727472L, 0x746f776eL);
    private static int settlement;
    private static BlockPos well, wall;

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    private static Settlement found(ServerLevel level, BlockPos fire) {
        set(level, fire, Blocks.CAMPFIRE.defaultBlockState());
        Settlement town = Settlements.found(level, fire, NOBODY);
        settlement = town.id();
        return town;
    }

    private static Container store(ServerLevel level, Settlement town, BlockPos barrel) {
        set(level, barrel, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
        set(level, barrel.east(), SettlerModule.STORAGE_FLAG.get().defaultBlockState());
        town.addStorage(barrel.east());
        return (Container) level.getBlockEntity(barrel);
    }

    /** 告示牌在 at，井在它东边，干着；一张床上躺着病人，还有两个人。 */
    static void dry(ServerLevel level, BlockPos at) {
        Settlement town = found(level, at.offset(-4, 0, -4));
        Container shelf = store(level, town, at.offset(-3, 0, -2));
        shelf.setItem(0, new ItemStack(Items.BREAD, 6));
        shelf.setItem(1, new ItemStack(Items.TORCH, 2));
        well = at.offset(3, 0, 0);
        set(level, well.below(2), Blocks.DIRT.defaultBlockState());
        set(level, well.below(), Blocks.WATER.defaultBlockState());
        set(level, well, SettlerModule.WELL.get().defaultBlockState());
        Waters.openSpring(level, well.below(), 0);
        Waters.draw(level, well.below(), Waters.available(level, well.below(), well.below()));
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        set(level, at.offset(-4, 0, 1), bed.setValue(BedBlock.PART, BedPart.FOOT));
        set(level, at.offset(-3, 0, 1), bed.setValue(BedBlock.PART, BedPart.HEAD));
        wall = at.offset(-1, 0, -3);
        for (int x = 0; x < 4; x++) for (int y = 0; y < 2; y++) set(level, wall.offset(x, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
        SettlerEntity[] people = new SettlerEntity[3];
        for (int i = 0; i < people.length; i++) {
            people[i] = Settlements.spawnSettler(level, town, at.offset(i, 0, 2));
            people[i].setPersistenceRequired();
        }
        people[0].setOffWorkDays(3);
        set(level, at, TownModule.TOWN_BOARD.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        Amenities.forget(town);
        ((TownBoardBlockEntity) level.getBlockEntity(at)).look();
    }

    /** 井里有了水，木墙着了火。 */
    static void fire(ServerLevel level) {
        Waters.openSpring(level, well.below(), 500);
        set(level, well.below(), Blocks.WATER.defaultBlockState());
        for (int x = 0; x < 4; x += 2) set(level, wall.offset(x, 2, 0), Blocks.FIRE.defaultBlockState());
        set(level, wall.offset(1, 0, 1), Blocks.FIRE.defaultBlockState());
    }

    static boolean out(ServerLevel level) {
        Settlement town = SettlementData.get(level).byId(settlement);
        return town != null && FireWatch.burning(level, town).isEmpty();
    }

    static boolean holding(ServerLevel level, Item item) {
        Settlement town = SettlementData.get(level).byId(settlement);
        return town != null && Settlements.residents(level, town).stream().anyMatch(one -> one.held().is(item));
    }

    private static void hut(ServerLevel level, BlockPos corner) {
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                for (int y = 0; y < 2; y++) if (x != 1 || z != 1 && z != 2) set(level, corner.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState());
                set(level, corner.offset(x, 2, z), Blocks.OAK_SLAB.defaultBlockState());
            }
        }
    }

    /** 工程牌在 at，西边一座造好的小屋，东边照同一张图再起一座。 */
    static void works(ServerLevel level, BlockPos at) {
        Settlement town = found(level, at.offset(0, 0, -6));
        Container shelf = store(level, town, at.offset(1, 0, 0));
        ItemStack[] stuff = {new ItemStack(Items.OAK_PLANKS, 12), new ItemStack(Items.OAK_SLAB, 9)};
        for (int slot = 0; slot < stuff.length; slot++) shelf.setItem(slot, stuff[slot]);
        BlockPos hut = at.offset(-4, 0, -3);
        hut(level, hut);
        set(level, at, TownModule.WORKS_BOARD.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        WorksBoardBlockEntity board = (WorksBoardBlockEntity) level.getBlockEntity(at);
        ItemStack sheet = DrawingItem.draw(level, hut, hut.offset(2, 2, 2));
        board.hang(sheet);
        sheet.set(TownModule.SHEET.get(), DrawingItem.sheet(sheet).placed(at.offset(3, 0, -3), 0));
        board.hang(sheet);
        SettlerEntity builder = Settlements.spawnSettler(level, town, at.south());
        builder.setPersistenceRequired();
        builder.assign(Professions.get("builder"), at);
    }

    /** 第二座砌好了几块。 */
    static int built(ServerLevel level, BlockPos at) {
        int laid = 0;
        for (BlockPos cell : BlockPos.betweenClosed(at.offset(3, 0, -3), at.offset(5, 2, -1))) if (!level.getBlockState(cell).isAir()) laid++;
        return laid;
    }

    static String said(ServerLevel level, BlockPos board) {
        return level.getBlockEntity(board) instanceof Notice notice ? notice.lines().stream().map(Component::getString).toList().toString() : "no board";
    }

    static void disband(ServerLevel level) {
        SettlementData data = SettlementData.get(level);
        Settlement town = data.byId(settlement);
        if (town == null) return;
        List.copyOf(Settlements.residents(level, town)).forEach(SettlerEntity::discard);
        data.remove(town);
    }

    private TownScenes() {}
}
