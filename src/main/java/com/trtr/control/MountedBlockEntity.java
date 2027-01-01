package com.trtr.control;

import java.util.List;

import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 旋在设备身上的测头：一头伸进设备里量一个数，另一头把它送出去。自己不从电网上取电。 */
public abstract class MountedBlockEntity extends BlockEntity implements Panel, ControllerBlockEntity.Scaled {
    protected final Channel channel = new Channel();

    protected MountedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 被测的那台设备在哪一面。 */
    public Direction toward() {
        return getBlockState().getValue(MountedBlock.FACING);
    }

    public BlockPos measuredPos() {
        return worldPosition.relative(toward());
    }

    /** 量的是设备的哪一面。 */
    public Direction measuredSide() {
        return toward().getOpposite();
    }

    /** 出线的那一面：背着设备的一头。 */
    public Direction outlet() {
        return toward().getOpposite();
    }

    @Override
    public Channel scale() {
        return channel;
    }

    /** 放下去就看一眼量得了什么。设备此刻闲着的，量程取最大的一档，免得一开机就把测头撑坏。 */
    void pick() {
        if (channel.pick(level, measuredPos(), measuredSide())) {
            double now = channel.now(level, measuredPos(), measuredSide());
            if (Double.isNaN(now) || now <= channel.dial().low() + 0.02 * channel.dial().span()) channel.widest();
        }
        begin();
        setChanged();
    }

    /** 刚装上：把端子报上去，线那一头当场就认得出它。 */
    protected abstract void begin();

    /** 测量范围：拨到下一样量、下一档。设定过的量和量程由面板上的两只旋钮管。 */
    public void dial(com.trtr.measure.Quantity quantity, int range) {
        channel.set(quantity);
        for (int k = 0; k < range; k++) channel.nextRange();
        setChanged();
    }

    abstract void tick(long time);

    protected final void report(SignalLines.Terminal terminal) {
        if (level instanceof ServerLevel server) SignalLines.get(server).set(worldPosition, outlet(), terminal);
    }

    /** 线上此刻走着多少。 */
    public SignalLines.Probe probe() {
        return level instanceof ServerLevel server ? SignalLines.get(server).probe(worldPosition, outlet()) : new SignalLines.Probe(0, 0);
    }

    /** 柜面上自己那几样：指针、横杆、触点。 */
    protected abstract void face(CompoundTag tag);

    protected abstract void lines(List<Component> lines);

    boolean wants(ItemStack held) {
        return false;
    }

    void use(Player player, InteractionHand hand, ItemStack held) {
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        channel.panel(tag);
        face(tag);
        List<Component> lines = new java.util.ArrayList<>();
        lines(lines);
        tag.put("lines", Panel.texts(lines, registries));
        return tag;
    }

    @Override
    public net.minecraft.world.inventory.MenuType<ControlMenu> menu() {
        return ControlModule.HEAD_MENU.get();
    }

    @Override
    public boolean takes(ItemStack stack) {
        return wants(stack);
    }

    protected final double fraction(double reading) {
        return (reading - channel.dial().low()) / channel.dial().span();
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        switch (action.what()) {
            case Panel.MEASURE -> channel.next(level, measuredPos(), measuredSide());
            case Panel.RANGE -> channel.nextRange();
            default -> {
                return;
            }
        }
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        channel.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        channel.load(tag);
    }
}
