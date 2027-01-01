package com.trtr.power;

import java.util.EnumSet;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.engine.EngineModule;
import com.trtr.fit.Serviced;
import com.trtr.fluid.LiquidPort;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.process.PetroleumRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 滴油杯（docs/018 集中润滑）：倒扣的玻璃瓶，底下几根细铜管伸到旁边的轴承上。针搁在轴上，轴转起来才一滴一滴往下走，轴承缺多少补多少，
 * 停着不漏。管得着四周一圈和下面一层的轴承。
 *
 * <p>手里的油倒得进，接上管道，高处一只油桶就供得起一整排（{@link LiquidPort}，走的是和水一样的管子）。玻璃里看得见还有多少：
 * 空了的那一只，就是断了油的那一支。牛油要靠轴的热化下来，管子里走不动，只能用手加。
 */
public final class DripOilerBlockEntity extends BlockEntity implements LiquidPort, Measured, Serviced {
    /** 瓶子装多少，mL：正好一件牛油、一壶油。 */
    public static final double BOTTLE_MB = 250;

    private double oilMb;
    /** 是矿物油：两样混在一起，哪样多算哪样。 */
    private boolean mineral;

    /** 瓶里还有多少，带在拆下来的物品上。 */
    public record Oil(int mb, boolean mineral) {
        public static final Codec<Oil> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.INT.fieldOf("mb").forGetter(Oil::mb),
                Codec.BOOL.optionalFieldOf("mineral", false).forGetter(Oil::mineral)).apply(instance, Oil::new));
    }

    public DripOilerBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.DRIP_OILER_ENTITY.get(), pos, state);
    }

    public double oilMb() {
        return oilMb;
    }

    public boolean mineral() {
        return mineral;
    }

    static void tick(Level level, BlockPos pos, BlockState state, DripOilerBlockEntity oiler) {
        if (!level.isClientSide() && (level.getGameTime() + pos.hashCode()) % 20 == 0) oiler.second();
    }

    /** 走一秒：看看管得着的轴承，缺油的补上。 */
    public void second() {
        boolean dripping = false;
        double before = oilMb;
        for (MechanicalBlockEntity machine : served()) {
            dripping |= machine.speed() > 0;
            if (oilMb > 0) oilMb = Math.max(0, oilMb - machine.journal().dripped(oilMb, mineral));
        }
        if (oilMb != before) changed();
        if (dripping && oilMb > 0 && level instanceof ServerLevel server && server.getRandom().nextInt(3) == 0) {
            server.sendParticles(ParticleTypes.FALLING_HONEY, worldPosition.getX() + 0.5, worldPosition.getY() + 0.15, worldPosition.getZ() + 0.5, 1, 0.15, 0, 0.15, 0);
        }
    }

    /** 管得着、要人上油的轴承。 */
    private java.util.List<MechanicalBlockEntity> served() {
        java.util.List<MechanicalBlockEntity> served = new java.util.ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(worldPosition.offset(-1, -1, -1), worldPosition.offset(1, 0, 1))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof MechanicalBlockEntity machine && machine.journal().oiledByHand()) served.add(machine);
        }
        return served;
    }

    private void changed() {
        setChanged();
        int shown = oilMb < 1 ? 0 : 1 + (int) Math.min(2, 3 * oilMb / BOTTLE_MB);
        if (level != null && !level.isClientSide() && getBlockState().getValue(DripOilerBlock.OIL) != shown) {
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(DripOilerBlock.OIL, shown));
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** 倒进去，返回收下多少。 */
    public double pour(double mb, boolean mineral) {
        double taken = Math.min(mb, BOTTLE_MB - oilMb);
        if (taken <= 0) return 0;
        if (taken > oilMb) this.mineral = mineral;
        oilMb += taken;
        changed();
        return taken;
    }

    // ---- 管道

    @Override
    public double freeMb() {
        return BOTTLE_MB - oilMb;
    }

    /** 只收润滑油；水、汽油、沥青都不要。 */
    @Override
    public double fill(Solution incoming) {
        Mixture oil = Oils.layer(incoming);
        return incoming.waterMb() > 0.01 * incoming.volumeMb() || !PetroleumRules.lubricant(oil) ? 0 : pour(incoming.volumeMb(), true);
    }

    // ---- 测点

    @Override
    public Set<Quantity> quantities(@Nullable Direction side) {
        return EnumSet.of(Quantity.LEVEL);
    }

    @Override
    public double measure(Quantity quantity, @Nullable Direction side) {
        return quantity == Quantity.LEVEL ? 100 * oilMb / BOTTLE_MB : Double.NaN;
    }

    /** 空了就该加；接着管道的空了，是油桶空了或者管子断了，手加一瓶也顶一阵。 */
    @Override
    @Nullable
    public Repair due() {
        if (oilMb >= 1 || served().isEmpty()) return null;
        return Repair.of("oiler_empty", "oil", Urgency.SOON, First.NOTHING, stack -> stack.is(EngineModule.LUBRICANTS), new ItemStack(com.trtr.life.LifeModule.TALLOW.get()), 1, hands -> {
            if (!hands.getMainHandItem().is(EngineModule.LUBRICANTS) || pour(BOTTLE_MB, false) <= 0) return false;
            hands.getMainHandItem().consume(1, hands);
            return true;
        });
    }

    // ---- 存盘

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("oil", oilMb);
        tag.putBoolean("mineral", mineral);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        oilMb = tag.getDouble("oil");
        mineral = tag.getBoolean("mineral");
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        Oil oil = input.get(PowerModule.BOTTLED_OIL.get());
        oilMb = oil == null ? 0 : Math.clamp(oil.mb(), 0, BOTTLE_MB);
        mineral = oil != null && oil.mineral();
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (oilMb >= 1) builder.set(PowerModule.BOTTLED_OIL.get(), new Oil((int) oilMb, mineral));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("oil");
        tag.remove("mineral");
    }

    /** 人站在跟前看：还有多少，滴不滴。 */
    net.minecraft.network.chat.Component status() {
        java.util.List<MechanicalBlockEntity> served = served();
        boolean turning = served.stream().anyMatch(machine -> machine.speed() > 0);
        String key = served.isEmpty() ? "nothing" : oilMb < 1 ? "empty" : turning ? "dripping" : "waiting";
        return net.minecraft.network.chat.Component.translatable("message.trtr.drip_oiler." + key, served.size(), Math.round(10 * oilMb / BOTTLE_MB));
    }

    /** 拿着油右键。返回要说的话；不是油返回 null。 */
    @Nullable
    net.minecraft.network.chat.Component oil(Player player, ItemStack held) {
        boolean can = held.getItem() instanceof com.trtr.petroleum.OilCanItem;
        if (!can && !held.is(EngineModule.LUBRICANTS)) return null;
        if (freeMb() < (can ? 1 : BOTTLE_MB / 2)) return net.minecraft.network.chat.Component.translatable("message.trtr.drip_oiler.full");
        if (can) {
            double poured = com.trtr.petroleum.OilCanItem.pourOut(held, freeMb());
            if (poured <= 0) return net.minecraft.network.chat.Component.translatable("message.trtr.oil_can_empty");
            pour(poured, true);
        } else {
            pour(BOTTLE_MB, false);
            held.consume(1, player);
        }
        level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.BOTTLE_EMPTY, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 0.9F);
        return status();
    }
}
