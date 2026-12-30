package com.trtr.block;

import com.trtr.process.SensoryCues;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 火色 → 炉口亮度（docs/022 二·火色）：暗红 4、樱红 7、橙红 10、橙黄 12、黄白 14、耀白 15。
 * 炉子刚点着、膛里还不发光时，看得见的是燃料的火苗；火灭了炉膛还热，也还亮着。
 * 夜里隔着老远就能看出哪座炉到了温度。
 */
public final class FireGlow {
    /** {@link SensoryCues.Glow} 的序号。模型不用它，方块状态文件里不必写。 */
    public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, SensoryCues.Glow.values().length - 1);
    /** 刚点着，膛温不到 800 K：火苗的光。 */
    public static final int KINDLING_LIGHT = 5;

    /** 没有炉温可看的（热风炉这类只有 lit 的设备）点着就是 13。 */
    public static int light(BlockState state) {
        if (!state.hasProperty(GLOW)) return state.getValue(BlockStateProperties.LIT) ? 13 : 0;
        int glow = SensoryCues.Glow.values()[state.getValue(GLOW)].light();
        return state.getValue(BlockStateProperties.LIT) ? Math.max(KINDLING_LIGHT, glow) : glow;
    }

    /** 按炉温刷新亮度；方块没有这个属性就不管。只在换档时写方块，只通知客户端。 */
    public static void refresh(Level level, BlockEntity furnace, double temperatureK) {
        BlockState state = furnace.getBlockState();
        if (level.isClientSide() || furnace.isRemoved() || !state.hasProperty(GLOW)) return;
        int glow = SensoryCues.Glow.of(temperatureK).ordinal();
        if (state.getValue(GLOW) != glow && level.getBlockState(furnace.getBlockPos()) == state) {
            level.setBlock(furnace.getBlockPos(), state.setValue(GLOW, glow), Block.UPDATE_CLIENTS);
        }
    }

    private FireGlow() {}
}
