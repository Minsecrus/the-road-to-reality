package com.trtr.block;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * 按邻居画连接臂的方块（管、槽、阀、导线、母线）。连接属性只在放下和邻居变化时算，
 * 所以从没有这些属性的旧存档读进来的方块，六面都是“没接”（docs/033 缺陷）。
 * 区块载入时，给这样的方块排一个下一刻的计划刻，由它自己重算一遍；真正孤立的那几个算完没变化，什么也不写。
 */
public interface Reconnecting {
    /** 一面都没接：可能是旧存档留下的，值得重算。 */
    boolean unconnected(BlockState state);

    /** 按此刻的邻居重算连接。 */
    BlockState reconnected(BlockState state, LevelAccessor level, BlockPos pos);

    /** 方块的计划刻里调用。 */
    static void repair(BlockState state, ServerLevel level, BlockPos pos) {
        if (state.getBlock() instanceof Reconnecting block) {
            BlockState now = block.reconnected(state, level, pos);
            if (now != state) {
                level.setBlock(pos, now, Block.UPDATE_CLIENTS);
            }
        }
    }

    @EventBusSubscriber(modid = TRTR.MODID)
    final class OnChunkLoad {
        @SubscribeEvent
        public static void onLoad(ChunkEvent.Load event) {
            if (event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
                return;
            }
            LevelChunkSection[] sections = chunk.getSections();
            for (int index = 0; index < sections.length; index++) {
                LevelChunkSection section = sections[index];
                if (section.hasOnlyAir() || !section.maybeHas(state -> state.getBlock() instanceof Reconnecting)) {
                    continue;
                }
                int baseY = chunk.getSectionYFromSectionIndex(index) << 4;
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            BlockState state = section.getBlockState(x, y, z);
                            if (state.getBlock() instanceof Reconnecting block && block.unconnected(state)) {
                                level.scheduleTick(new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y,
                                        chunk.getPos().getMinBlockZ() + z), state.getBlock(), 1);
                            }
                        }
                    }
                }
            }
        }

        private OnChunkLoad() {}
    }
}
