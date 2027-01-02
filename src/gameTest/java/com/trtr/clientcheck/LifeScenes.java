package com.trtr.clientcheck;

import java.util.List;

import com.trtr.life.Crock;
import com.trtr.life.CoppiceStoolBlock;
import com.trtr.life.FieldLooks;
import com.trtr.life.LifeModule;
import com.trtr.life.LifeWorks;
import com.trtr.life.Perishables;
import com.trtr.life.YoungTreeBlock;
import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * {@link ClientCheck} 拍土地与生命用的摆设，只在服务端搭（docs/020）：一排大小不同的小树和冒着萌条的树桩、
 * 玻璃房里发霉和打蔫的苗、一排看得出里面是什么的酿缸、翻了塘漂着白肚皮的鱼。
 *
 * <p>和 {@link SteelScenes} 一样，{@code LifeGameTests} 也搭一遍，免得到了真客户端才知道搭错了。
 */
public final class LifeScenes {
    private static final int PLACE = Block.UPDATE_ALL;

    /**
     * 一排林子：栽下的小树一年比一年高（三档），砍倒的阔叶树留下树桩，桩上的萌条一年比一年多（四档，
     * 从光桩到一丛）。西边是小树，东边是树桩。
     */
    public static List<String> wood(ServerLevel level, BlockPos west) {
        for (int size = 1; size <= 3; size++) {
            level.setBlock(west.east(2 * (size - 1)), LifeWorks.YOUNG_TREE.get().defaultBlockState()
                    .setValue(YoungTreeBlock.SIZE, size).setValue(YoungTreeBlock.WOOD, YoungTreeBlock.Wood.OAK), PLACE);
        }
        for (int shoots = 0; shoots <= 3; shoots++) {
            level.setBlock(west.east(6 + 2 * shoots), LifeWorks.COPPICE_STOOL.get().defaultBlockState()
                    .setValue(CoppiceStoolBlock.SHOOTS, shoots).setValue(CoppiceStoolBlock.WOOD, CoppiceStoolBlock.Wood.OAK), PLACE);
        }
        return List.of("young tree, first size", "young tree, second size", "young tree, third size",
                "stool just cut, no shoots", "stool, one year of shoots", "stool, two years", "stool, three years");
    }

    /**
     * 玻璃房里的三块苗：好的、闷潮起灰霉的、晒蔫卷边的。霉和蔫要天时地利才凑得齐，这里直接画成那个样子
     * （{@link FieldLooks#showAs}），照片要看的是画得对不对。
     */
    public static List<String> glasshouse(ServerLevel level, BlockPos west) {
        FieldLooks.Leaf[] leaves = {FieldLooks.Leaf.GREEN, FieldLooks.Leaf.MOULDY, FieldLooks.Leaf.WILTED};
        for (int i = 0; i < leaves.length; i++) {
            BlockPos farmland = west.east(2 * i);
            level.setBlock(farmland, Blocks.FARMLAND.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), PLACE);
            level.setBlock(farmland.above(), ((CropBlock) Blocks.WHEAT).getStateForAge(5), PLACE);
            // 一间真的玻璃房：四面和顶上都是玻璃，关严了。
            for (Direction side : Direction.Plane.HORIZONTAL) {
                level.setBlock(farmland.above().relative(side), Blocks.GLASS.defaultBlockState(), PLACE);
                level.setBlock(farmland.relative(side), Blocks.GLASS.defaultBlockState(), PLACE);
            }
            level.setBlock(farmland.above(2), Blocks.GLASS.defaultBlockState(), PLACE);
            FieldLooks.showAs(level, farmland, new FieldLooks.Look(leaves[i], FieldLooks.Tilth.BLACK, FieldLooks.Crust.NONE));
        }
        return List.of("a sound plot", "grey mould on the leaves: shut up too damp", "wilted and curled: shut up too hot");
    }

    /** 一排酿缸，里面装的各不相同；发着的那几口冒泡。 */
    public static List<String> crocks(ServerLevel level, BlockPos west) {
        Crock.Content[] shown = {Crock.Content.MASH, Crock.Content.ALE, Crock.Content.VINEGAR, Crock.Content.MILK,
                Crock.Content.CHEESE, Crock.Content.ROT, Crock.Content.BRINE, Crock.Content.PICKLE, Crock.Content.SLIME};
        // 还在做的冒泡：麦汁在发、奶在凝、菜在腌。坏了的和做成的都不冒。
        boolean[] working = {true, false, false, true, false, false, true, false, false};
        for (int i = 0; i < shown.length; i++) {
            BlockState crock = LifeWorks.CROCK.get().defaultBlockState()
                    .setValue(Crock.CONTENT, shown[i]).setValue(Looks.RUNNING, working[i]);
            level.setBlock(west.east(2 * i), crock, PLACE);
        }
        return List.of("mash, working", "ale", "soured to vinegar", "milk, setting", "cheese", "rotted",
                "brine, pickling", "pickled", "gone to slime");
    }

    /**
     * 翻了塘：一池死水，水面上漂着几条白肚皮的鱼。鱼是坏了的鱼（{@code Freshness}），所以漂着的看得出不是刚打的。
     * 真实的翻塘由 {@code life.Fisheries.settle} 自己抛出来，这里摆的是它抛出来的那几条。
     */
    public static List<String> pond(ServerLevel level, BlockPos middle) {
        for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, -1, -2), middle.offset(2, -1, 2))) {
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), PLACE);
        }
        for (int i = 0; i < 4; i++) {
            ItemStack fish = new ItemStack(Items.COD);
            fish.set(LifeModule.MADE_DAY.get(), com.trtr.process.Freshness.madeFrom(
                    com.trtr.process.Freshness.Kind.FRESH, true, Perishables.today(level)));
            var floating = new net.minecraft.world.entity.item.ItemEntity(level,
                    middle.getX() - 1.5 + i * 0.9, middle.getY() - 0.4, middle.getZ() + 0.5 + (i % 2) * 0.8, fish);
            floating.setDeltaMovement(0, 0, 0);
            floating.setNoGravity(true);
            level.addFreshEntity(floating);
        }
        return List.of("a pond that has turned over: dead fish floating");
    }

    private LifeScenes() {}
}
