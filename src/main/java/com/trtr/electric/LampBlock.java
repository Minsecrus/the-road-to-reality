package com.trtr.electric;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 电灯：亮度记在方块状态里，由方块实体按供电比例改。没抽气的碳丝灯通电闪一下，碳丝烧断，灯泡碎掉，只剩瓷灯座。 */
public class LampBlock extends ElectricBlock {
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 15);

    public static final int BURN_OUT_TICKS = 10;

    public LampBlock(Properties properties, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties.lightLevel(state -> state.getValue(LEVEL)), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(LEVEL, 0));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (kind() != ApplianceBlockEntity.Kind.AIR_FILLED_LAMP) return;
        level.removeBlock(pos, false);
        level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.8F, 1.3F);
        level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 12, 0.1, 0.1, 0.1, 0.01);
        popResource(level, pos, new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get()));
        for (Player player : level.players()) {
            if (player.distanceToSqr(pos.getCenter()) < 144) {
                player.displayClientMessage(Component.translatable("message.trtr.lamp_burnt_out"), true);
            }
        }
    }

    /** 有寿命的灯：烧断了只剩灯座，换一只新的右键装上（vacuum.LampRules）。 */
    public interface Worn {
        boolean wornOut();
    }

    /** 换下来的灯座。 */
    public static void giveHolder(Player player) {
        com.trtr.crafting.KnappingMenu.give(player, new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get()));
    }

    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        return params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof Worn lamp && lamp.wornOut()
                ? java.util.List.of(new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get())) : super.getDrops(state, params);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEVEL);
    }
}
