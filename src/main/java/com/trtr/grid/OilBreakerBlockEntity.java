package com.trtr.grid;

import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.SwitchBlock;
import com.trtr.furnacegear.Commanded;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.process.Conductors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 油断路器：触头浸在油里，拉开时电弧把油烧成气，气把弧吹灭。过载或线路短路自己跳开，和熔断器比，合一下就又能用。
 *
 * <p>跳闸只要松开一个钩子：手扳、过流、或者给它红石，都行；红石不撤就合不上。合闸要把弹簧压回去，靠手，
 * 或者贴着的电磁开关（{@link Commanded}）——两样接起来就是自动重合闸。每断一次弧油里就多些炭，断够了要换油。
 */
public class OilBreakerBlockEntity extends ElectricBlockEntity implements ElectricNetwork.Protective, Commanded {
    public enum Kind { OIL_BREAKER }

    /** 过流整定的几档，A。都低于导线的载流上限。 */
    private static final double[] SETTINGS = {60, 90, 30, 10};
    /** 要灌几份油；换一次油断得了多少次带电的弧。真的油断路器断过几次短路就要换油，这里取得宽。 */
    public static final int OIL = 4, BREAKS = 20;

    private boolean open;
    private int setting;
    private int oil;
    private int breaks;
    private double heat;

    public OilBreakerBlockEntity(BlockPos pos, BlockState state) {
        super(GridModule.OIL_BREAKER_ENTITY.get(), pos, state);
        open = state.getValue(SwitchBlock.OPEN);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("message.trtr.breaker." + key, args);
    }

    public double setting() {
        return SETTINGS[setting];
    }

    public boolean isOpen() {
        return open;
    }

    @Override
    public boolean conducts() {
        return !open;
    }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return true;
    }

    @Override
    public boolean isFuse() {
        return true;
    }

    @Override
    public boolean overCurrent() {
        return !open && heat >= Conductors.WIRE_HEAT;
    }

    /** 和导线按同一条规矩攒热，额定换成整定的电流；整定都低于导线，所以总是它先跳。 */
    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        heat = Conductors.heat(heat, amperes, setting());
    }

    @Override
    public void trip() {
        if (open) return;
        if (energised()) {
            breaks++;
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 8, 0.2, 0.1, 0.2, 0.02);
            }
        }
        move(true);
    }

    private void move(boolean value) {
        open = value;
        heat = 0;
        setChanged();
        rejoinNetwork();
        level.playSound(null, worldPosition, value ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 0.7F);
        level.setBlock(worldPosition, getBlockState().setValue(SwitchBlock.OPEN, open), Block.UPDATE_CLIENTS);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    /** 合闸：手或电磁开关。合上了返回 null。 */
    @Override
    public Component command() {
        if (!open) return say("closed");
        if (oil < OIL) return say("needs_oil", oil, OIL);
        if (breaks >= BREAKS) return say("charred");
        if (level.hasNeighborSignal(worldPosition)) return say("held_open");
        move(false);
        return null;
    }

    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (level != null && !level.isClientSide() && !open && level.hasNeighborSignal(worldPosition)) trip();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(GridModule.INSULATING_OIL);
    }

    /** 灌油；油里炭多了，新油灌进去，旧的放掉。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!open) {
            player.displayClientMessage(say("open_first"), true);
            return;
        }
        if (oil >= OIL && breaks == 0) {
            player.displayClientMessage(status(), true);
            return;
        }
        if (oil >= OIL) {
            oil = 0;
            breaks = 0;
        }
        int poured = Math.min(OIL - oil, held.getCount());
        held.consume(poured, player);
        oil += poured;
        setChanged();
        level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 1.0F, 0.8F);
        player.displayClientMessage(status(), true);
    }

    /** 空手分合；蹲下换整定电流。 */
    @Override
    public void useEmpty(Player player) {
        Component problem = null;
        if (player.isShiftKeyDown()) {
            setting = (setting + 1) % SETTINGS.length;
            setChanged();
        } else if (open) {
            problem = command();
        } else {
            trip();
        }
        player.displayClientMessage(problem == null ? status() : problem, true);
    }

    @Override
    public Component status() {
        MutableComponent text = Component.empty().append(say(open ? "is_open" : "is_closed")).append(" · ").append(say("setting", number(amperes()), number(setting())));
        if (oil < OIL) text.append(" · ").append(say("needs_oil", oil, OIL));
        else text.append(" · ").append(say("oil_left", Math.max(0, BREAKS - breaks)));
        return text;
    }

    /** 比较器：合着是 15。 */
    @Override
    public int analogSignal() {
        return open ? 0 : 15;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("open", open);
        tag.putInt("setting", setting);
        tag.putInt("oil", oil);
        tag.putInt("breaks", breaks);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        open = tag.getBoolean("open");
        setting = Math.floorMod(tag.getInt("setting"), SETTINGS.length);
        oil = tag.getInt("oil");
        breaks = tag.getInt("breaks");
    }
}
