package com.trtr.lime;

import com.trtr.multiblock.MasonryTags;
import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 砂浆（docs/013 石灰）：对着砌好的砖块右键勾缝，砖块变成砂浆砌筑的砖块。
 * 石灰砂浆要吸收 CO2 慢慢硬化（{@link LimeRules#MORTAR_CURE_TICKS}），硬化前不算砂浆砌筑；水硬砂浆当场凝结，水下也行。
 */
public class MortarItem extends Item {
    private final boolean hydraulic;

    private final boolean raw;

    public MortarItem(Properties properties, boolean hydraulic) {
        this(properties, hydraulic, false);
    }

    /** raw：没陈伏的石灰膏拌的砂浆，照样能勾缝，过几分钟爆裂。 */
    public MortarItem(Properties properties, boolean hydraulic, boolean raw) {
        super(properties);
        this.hydraulic = hydraulic;
        this.raw = raw;
    }

    /** 这种方块勾缝后变成什么；不能勾缝返回 null。 */
    public static Block mortared(BlockState state) {
        if (state.is(Blocks.BRICKS)) return LimeModule.MORTARED_BRICKS.get();
        if (state.is(LimeModule.REFRACTORY_BRICKS.get())) return LimeModule.MORTARED_REFRACTORY_BRICKS.get();
        return null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Block target = mortared(level.getBlockState(pos));
        if (target == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, target.defaultBlockState().setValue(MasonryTags.CURED, hydraulic), 3);
            if (raw) {
                MortarSetting.layRaw((ServerLevel) level, pos, LimeRules.POP_MIN_TICKS
                        + level.getRandom().nextInt(LimeRules.POP_MAX_TICKS - LimeRules.POP_MIN_TICKS));
            } else if (!hydraulic) {
                MortarSetting.lay((ServerLevel) level, pos, context.getPlayer(), level.getGameTime());
            }
            level.playSound(null, pos, SoundEvents.MUD_PLACE, SoundSource.BLOCKS, 0.7F, 1.1F);
            if (context.getPlayer() == null || !context.getPlayer().hasInfiniteMaterials()) {
                context.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
