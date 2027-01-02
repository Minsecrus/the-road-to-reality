package com.trtr.electric;

import com.trtr.network.ElectricSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 用电的小件（docs/014 M4c 通信与照明）。
 *
 * <pre>
 * 电报机    5 W。电键 = 空手右键，或正下方来的红石信号；按下时同一电网上其余的电报机向四周和上方输出红石信号 15，
 *           不论多远。没有电就不通
 * 白炽灯    60 W，亮度随供电比例（电网吃紧就变暗）
 * 没抽气的碳丝灯  一通电碳丝就在空气里烧断，见 {@link LampBlock}
 * 弧光灯    500 W，亮度 15；电压不到一半起不了弧
 * </pre>
 */
public class ApplianceBlockEntity extends ElectricBlockEntity implements ElectricNetwork.Telegraph, LampBlock.Worn, Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    public enum Kind {
        TELEGRAPH(5), INCANDESCENT_LAMP(60), ARC_LAMP(500), AIR_FILLED_LAMP(60);

        private final double watts;

        Kind(double watts) {
            this.watts = watts;
        }

        public double watts() { return watts; }
    }

    public static final double ARC_STRIKE_RATIO = 0.5;

    private boolean keyDown;
    private boolean receiving;
    /** 读档以后有没有跟四周说过一次：旁边的红石线还是存档时的样子，线可能早断了。不存档。 */
    private boolean told;
    private boolean powered;
    /** 碳丝灯用掉的寿命，0～1。 */
    private double worn;

    public ApplianceBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.APPLIANCE_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ElectricBlock block ? block.kind() : Kind.INCANDESCENT_LAMP;
    }

    @Override
    public double demandWatts() {
        return wornOut() ? 0 : kind().watts();
    }

    @Override
    public boolean wornOut() {
        return worn >= 1;
    }

    @Override
    public boolean wants(net.minecraft.world.item.ItemStack held) {
        return wornOut() && held.is(getBlockState().getBlock().asItem());
    }

    /** 换灯泡。 */
    @Override
    public void use(Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.item.ItemStack held) {
        worn = 0;
        held.consume(1, player);
        LampBlock.giveHolder(player);
        setChanged();
    }

    /** 灯不挑直流交流；电报机靠电流的有无传信号，只认直流。 */
    @Override
    public boolean accepts(com.trtr.network.ElectricSupply supply) {
        return super.accepts(supply) && !(kind() == Kind.TELEGRAPH && supply.alternating());
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        powered = ratio > 0;
        Kind kind = kind();
        if (kind == Kind.TELEGRAPH) return;
        if (kind == Kind.INCANDESCENT_LAMP && ratio > 0 && !wornOut()) {
            worn += com.trtr.vacuum.LampRules.wear(com.trtr.vacuum.LampRules.Lamp.CARBON, ratio);
            setChanged();
        }
        int light = wornOut() ? 0 : kind == Kind.ARC_LAMP ? (ratio >= ARC_STRIKE_RATIO ? 15 : 0) : (int) Math.ceil(15 * Math.min(1, ratio));
        BlockState state = getBlockState();
        if (kind == Kind.AIR_FILLED_LAMP && light > 0) {
            light = 15; // a last flash; the block breaks when the tick comes
            level.scheduleTick(worldPosition, state.getBlock(), LampBlock.BURN_OUT_TICKS);
        }
        if (state.hasProperty(LampBlock.LEVEL) && state.getValue(LampBlock.LEVEL) != light) {
            level.setBlock(worldPosition, state.setValue(LampBlock.LEVEL, light), 3);
        }
    }

    /** 灯此刻的亮度 0～15。 */
    public int light() {
        return getBlockState().hasProperty(LampBlock.LEVEL) ? getBlockState().getValue(LampBlock.LEVEL) : 0;
    }

    // ---- telegraph

    public boolean isReceiving() {
        return receiving;
    }

    /** 按下或松开电键（测试和交互用）。 */
    public void setKey(boolean down) {
        keyDown = down;
        setChanged();
        if (level != null && !level.isClientSide() && ensureJoined()) ElectricNetwork.relayTelegraphs(level, worldPosition);
    }

    @Override
    public boolean keyed() {
        if (kind() != Kind.TELEGRAPH || !powered || level == null) return false;
        return keyDown || level.getSignal(worldPosition.below(), Direction.DOWN) > 0;
    }

    @Override
    public void receive(boolean signal) {
        signal = signal && powered && kind() == Kind.TELEGRAPH;
        if (told && receiving == signal || level == null) return;
        boolean changed = receiving != signal;
        told = true;
        receiving = signal;
        setChanged();
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        if (signal && changed) level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.6F, 2.0F);
    }

    @Override
    public int signal() {
        return receiving ? 15 : 0;
    }

    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (kind() == Kind.TELEGRAPH && level != null && ensureJoined()) ElectricNetwork.relayTelegraphs(level, worldPosition);
    }

    @Override
    public void useEmpty(Player player) {
        if (kind() != Kind.TELEGRAPH || player.isShiftKeyDown()) {
            player.displayClientMessage(kind() != Kind.INCANDESCENT_LAMP ? status() : Component.translatable(wornOut() ? "message.trtr.lamp.worn"
                    : "message.trtr.lamp.life", Math.round(100 * (1 - worn))).append(" · ").append(status()), true);
            return;
        }
        setKey(!keyDown);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, keyDown ? 1.6F : 1.3F);
        player.displayClientMessage(Component.translatable(!powered ? "message.trtr.telegraph_dead"
                : keyDown ? "message.trtr.telegraph_down" : "message.trtr.telegraph_up"), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("key", keyDown);
        tag.putDouble("worn", worn);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        keyDown = tag.getBoolean("key");
        worn = tag.getDouble("worn");
    }
}
