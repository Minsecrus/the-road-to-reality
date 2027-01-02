package com.trtr.vacuum;

import java.util.ArrayList;
import java.util.List;

import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.LampBlock;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.vacuum.LampRules.Lamp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 钨丝灯、充气灯、日光灯。方块光最高 15 级，一只碳丝灯已经到顶；流明多出十倍的灯靠在远处的空气里
 * 再放几格看不见的光源来显出它照得远（{@link LampRules#reach}），灯一灭就收回。
 */
public class VacuumLampBlockEntity extends ElectricBlockEntity implements LampBlock.Worn, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    private static final int SPREAD_SECONDS = 5;

    private double wear;
    private int spread;
    private final List<BlockPos> glows = new ArrayList<>();

    public VacuumLampBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.LAMP_ENTITY.get(), pos, state);
    }

    public Lamp lamp() {
        BlockState state = getBlockState();
        return state.is(VacuumModule.TUNGSTEN_LAMP.get()) ? Lamp.TUNGSTEN : state.is(VacuumModule.GAS_FILLED_LAMP.get()) ? Lamp.GAS_FILLED : Lamp.FLUORESCENT;
    }

    @Override
    public boolean wornOut() {
        return wear >= 1;
    }

    /** 直接改寿命（测试用）。 */
    public void setWear(double value) {
        wear = value;
        setChanged();
    }

    public List<BlockPos> glows() {
        return glows;
    }

    @Override
    public double demandWatts() {
        return wornOut() ? 0 : lamp().watts;
    }

    /** 日光灯要镇流器限流，镇流器是线圈，只在交流里管用。 */
    @Override
    public boolean accepts(ElectricSupply supply) {
        return super.accepts(supply) && (lamp() != Lamp.FLUORESCENT || supply.alternating());
    }

    /** 带铁芯镇流器的日光灯，功率因数约 0.5。 */
    @Override
    public double reactiveVars() {
        return lamp() == Lamp.FLUORESCENT && !wornOut() ? lamp().watts * Math.sqrt(3) : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        if (!wornOut() && ratio > 0) {
            wear += LampRules.wear(lamp(), ratio);
            setChanged();
        }
        // An arc in mercury vapour goes out below three quarters of the voltage; a filament only dims.
        int light = wornOut() || lamp() == Lamp.FLUORESCENT && ratio < 0.55 ? 0 : (int) Math.ceil(15 * Math.min(1, ratio));
        BlockState state = getBlockState();
        if (state.getValue(LampBlock.LEVEL) != light) level.setBlock(worldPosition, state.setValue(LampBlock.LEVEL, light), 3);
        if (light < 12) {
            gather();
        } else if (--spread <= 0) {
            spread = SPREAD_SECONDS;
            spreadLight();
        }
    }

    private static boolean ours(BlockState state) {
        return state.is(Blocks.LIGHT) && state.getValue(LightBlock.LEVEL) == 15;
    }

    private void spreadLight() {
        int reach = LampRules.reach(lamp());
        if (reach == 0) return;
        glows.removeIf(pos -> level.isLoaded(pos) && !ours(level.getBlockState(pos)));
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos far = null;
            for (int step = 1; step <= reach; step++) {
                BlockPos pos = worldPosition.relative(side, step);
                if (!level.isLoaded(pos)) break;
                BlockState state = level.getBlockState(pos);
                if (ours(state) && glows.contains(pos)) {
                    far = null; // this way is lit already
                    break;
                }
                if (state.isAir()) far = step >= reach / 2 ? pos : far;
                else if (state.canOcclude()) break;
            }
            if (far == null) continue;
            level.setBlock(far, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), Block.UPDATE_CLIENTS);
            glows.add(far.immutable());
            setChanged();
        }
    }

    /** 收回远处的光。 */
    private void gather() {
        if (glows.isEmpty()) return;
        for (BlockPos pos : glows) if (level.isLoaded(pos) && ours(level.getBlockState(pos))) level.removeBlock(pos, false);
        glows.clear();
        spread = 0;
        setChanged();
    }

    @Override
    public void dropContents() {
        gather();
    }

    @Override
    public boolean wants(ItemStack held) {
        return wornOut() && held.is(getBlockState().getBlock().asItem());
    }

    /** 换灯泡：旧的敲下来，瓷灯座留着能用。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        wear = held.getOrDefault(VacuumModule.LAMP_WEAR.get(), 0.0);
        held.consume(1, player);
        LampBlock.giveHolder(player);
        setChanged();
    }

    @Override
    public Component status() {
        return Component.translatable(wornOut() ? "message.trtr.lamp.worn" : "message.trtr.lamp.life", Math.round(100 * (1 - wear)))
                .append(" · ").append(super.status());
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        wear = input.getOrDefault(VacuumModule.LAMP_WEAR.get(), 0.0);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        // Hundredths, so that lamps of about the same age stack; a nearly new one is a new one.
        double hundredths = Math.floor(wear * 100) / 100;
        if (hundredths > 0) builder.set(VacuumModule.LAMP_WEAR.get(), hundredths);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("wear");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("wear", wear);
        tag.putLongArray("glows", glows.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wear = tag.getDouble("wear");
        glows.clear();
        for (long pos : tag.getLongArray("glows")) glows.add(BlockPos.of(pos));
    }
}
