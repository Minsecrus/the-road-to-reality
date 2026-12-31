package com.trtr.vacuum;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * X 光机：里面一台升压变压器，所以只吃交流；装一只热阴极 X 射线管（Coolidge 1913）。装上整流管，两个半波都用上，亮一倍；
 * 不装，管子自己整流，只有半波。
 *
 * <p>空手右键照五秒；有红石信号就一直照。靶子的热散得慢，连照一分钟就熔了。
 */
public class XRayApparatusBlockEntity extends ElectricBlockEntity {
    private static final int EXPOSURE_SECONDS = 5;
    /** 靶连着受热这么多秒就熔。歇着的时候一秒凉回半秒。 */
    public static final int MELT_SECONDS = 60;
    /** 电压不到七成，高压不够，出不了束。 */
    private static final double STRIKES = 0.5;

    private ItemStack tube = ItemStack.EMPTY;
    private ItemStack rectifier = ItemStack.EMPTY;
    private int kilovolts = 1;
    private int remaining;
    private double heat;

    public XRayApparatusBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.XRAY_APPARATUS_ENTITY.get(), pos, state);
    }

    public ItemStack tube() { return tube; }
    public double kilovolts() { return XRayRules.KILOVOLTS[kilovolts]; }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return super.accepts(supply) && supply.alternating();
    }

    private boolean exposing() {
        return tube.is(VacuumModule.XRAY_TUBE.get()) && (remaining > 0 || level != null && level.hasNeighborSignal(worldPosition));
    }

    /** 按下快门（交互和测试用）。 */
    public void expose() {
        remaining = EXPOSURE_SECONDS;
        setChanged();
    }

    @Override
    public double demandWatts() {
        return exposing() ? XRayRules.watts(kilovolts()) : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        boolean on = exposing() && ratio >= STRIKES;
        if (on && level instanceof ServerLevel server) {
            double grays = XRayRules.grayPerSecond(kilovolts()) * (rectifier.isEmpty() ? 0.5 : 1);
            XRays.fire(server, new XRays.Beam(worldPosition, getBlockState().getValue(ElectricBlock.FACING), 1, kilovolts(), grays));
            level.playSound(null, worldPosition, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.4F, 2.0F);
            heat++;
            if (heat >= MELT_SECONDS) {
                ItemStack dead = new ItemStack(VacuumModule.DUD_VALVE.get());
                dead.set(VacuumModule.BUILD.get(), tube.get(VacuumModule.BUILD.get()));
                dead.set(VacuumModule.FAULT.get(), "melted");
                tube = dead;
                remaining = 0;
                level.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.8F, 0.8F);
            }
        } else {
            heat = Math.max(0, heat - 0.5);
        }
        if (remaining > 0) remaining--;
        setChanged();
        look(on);
    }

    private void look(boolean on) {
        VacuumDeviceBlock.show(this, tube.isEmpty() ? 0 : on ? 2 : 1);
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(VacuumModule.XRAY_TUBE.get()) || held.is(VacuumModule.RECTIFIER_VALVE.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        boolean isTube = held.is(VacuumModule.XRAY_TUBE.get());
        ItemStack old = isTube ? tube : rectifier;
        ItemStack fresh = held.copyWithCount(1);
        held.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        if (isTube) tube = fresh;
        else rectifier = fresh;
        setChanged();
        look(false);
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (tube.is(VacuumModule.DUD_VALVE.get())) {
            KnappingMenu.give(player, tube);
            tube = ItemStack.EMPTY;
            look(false);
        } else if (player.isShiftKeyDown()) {
            kilovolts = (kilovolts + 1) % XRayRules.KILOVOLTS.length;
        } else if (!tube.isEmpty()) {
            expose();
        }
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (tube.isEmpty()) return Component.translatable("message.trtr.xray_apparatus.no_tube");
        if (tube.is(VacuumModule.DUD_VALVE.get())) return Component.translatable("message.trtr.xray_apparatus.melted");
        if (lastResult().generation() + lastResult().battery() > 0 && !lastResult().supply().alternating()) {
            return Component.translatable("message.trtr.xray_apparatus.needs_ac");
        }
        return Component.translatable("message.trtr.xray_apparatus", XRayRules.KILOVOLTS[kilovolts],
                Component.translatable(rectifier.isEmpty() ? "message.trtr.xray_apparatus.half" : "message.trtr.xray_apparatus.full"),
                Math.round(100 * heat / MELT_SECONDS)).append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        drop(tube);
        drop(rectifier);
        tube = rectifier = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!tube.isEmpty()) tag.put("tube", tube.save(registries));
        if (!rectifier.isEmpty()) tag.put("rectifier", rectifier.save(registries));
        tag.putInt("kilovolts", kilovolts);
        tag.putInt("remaining", remaining);
        tag.putDouble("heat", heat);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tube = ItemStack.parseOptional(registries, tag.getCompound("tube"));
        rectifier = ItemStack.parseOptional(registries, tag.getCompound("rectifier"));
        kilovolts = Math.floorMod(tag.contains("kilovolts") ? tag.getInt("kilovolts") : 1, XRayRules.KILOVOLTS.length);
        remaining = tag.getInt("remaining");
        heat = tag.getDouble("heat");
    }
}
