package com.trtr.power;

import java.util.EnumSet;
import java.util.Set;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.process.Cam;
import com.trtr.power.FlangedShaftBlock.Flange;
import com.trtr.process.Shafting;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Upkeep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 纯传动件：木轴、铁轴、齿轮箱、凸轮轴、离合器。几何、齿比和损耗都在方块上，这里只有人动手改过的两样：
 * 凸轮轴上的一圈凸块（{@link Cam}），铁轴法兰眼里穿的东西：剪切销，或者套在螺栓上的软圈。齿轮箱的齿磨薄了几成也在这里。
 */
public class TransmissionBlockEntity extends MechanicalBlockEntity implements Measured {
    /** 凸轮轴上的凸块。 */
    private Cam cam = Cam.PLAIN;
    /** 铁轴：法兰里穿着的钉子，或者一张剪成圈的皮、橡胶；空的是拿整圈螺栓上死的。 */
    private ItemStack pins = ItemStack.EMPTY;
    /** 销断了，钉子还卡在眼里：轴的那一头（坐标大的一端）脱开。 */
    private boolean sheared;
    /** 软圈压烂了的那一种，等着换；没有是 null。 */
    @org.jetbrains.annotations.Nullable
    private Flange chewed;
    /** 齿轮箱：小齿轮的齿磨薄了几成。 */
    private double teeth;

    public TransmissionBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.TRANSMISSION_ENTITY.get(), pos, state);
    }

    @Override
    public boolean isCamshaft() {
        return getBlockState().getBlock() instanceof ShaftBlock shaft && shaft.isCamshaft();
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        if (sheared && side.getAxisDirection() == Direction.AxisDirection.POSITIVE) return false;
        if (super.connects(side, other)) {
            // A camshaft's ends carry rotation onwards; a reciprocating load belongs on its side.
            return !other.isReciprocating();
        }
        return isCamshaft() && other.isReciprocating();
    }

    private boolean gearbox() {
        return getBlockState().getBlock() instanceof GearboxBlock;
    }

    @Override
    public double faceRatio(Direction side) {
        return gearbox() && side.getAxis() != getBlockState().getValue(GearboxBlock.AXIS) ? getBlockState().getValue(GearboxBlock.RATIO) : 1;
    }

    @Override
    protected boolean turnsInView() {
        return true;
    }

    @Override
    protected boolean hasPace() {
        return false;
    }

    /** 齿轮箱各面转得不一样快，要看量的是哪一面。别的传动件两头一样，由 {@link com.trtr.measure.Turning} 报。 */
    @Override
    public Set<Quantity> quantities(Direction side) {
        return gearbox() && side != null ? EnumSet.of(Quantity.SPEED, Quantity.TORQUE) : Set.of();
    }

    @Override
    public double measure(Quantity quantity, Direction side) {
        return quantity == Quantity.SPEED ? measuredRpm() * faceRatio(side) : quantity == Quantity.TORQUE ? measuredTorque() / faceRatio(side) : Double.NaN;
    }

    // ---- 凸轮轴

    public Cam cam() {
        return cam;
    }

    public void setCam(Cam cam) {
        this.cam = cam;
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** 站在 follower 那一格的杆，在轴的哪个方位上，rad。从轴转的方向数过去，零在上面（竖轴在南面），和画法一致。 */
    double bearing(BlockPos follower) {
        Direction side = Direction.fromDelta(follower.getX() - worldPosition.getX(), follower.getY() - worldPosition.getY(), follower.getZ() - worldPosition.getZ());
        Direction[] round = switch (getBlockState().getValue(ShaftBlock.AXIS)) {
            case X -> new Direction[] {Direction.UP, Direction.SOUTH, Direction.DOWN, Direction.NORTH};
            case Y -> new Direction[] {Direction.SOUTH, Direction.EAST, Direction.NORTH, Direction.WEST};
            case Z -> new Direction[] {Direction.UP, Direction.EAST, Direction.DOWN, Direction.WEST};
        };
        return Math.max(0, java.util.Arrays.asList(round).indexOf(side)) * Math.PI / 2;
    }

    private boolean carves(ItemStack held) {
        String tool = isCamshaft() ? WoodworkingRecipes.toolKind(held) : null;
        return "chisel".equals(tool) || "plane".equals(tool);
    }

    private Component camText() {
        return Component.translatable("message.trtr.cam", cam.lobes(), Math.round(100 * cam.height()), cam.turn(), Cam.PLACES);
    }

    // ---- 铁轴上的剪切销

    private boolean flanged() {
        return getBlockState().is(PowerModule.IRON_SHAFT.get());
    }

    public int pins() {
        return pins.getCount();
    }

    public boolean sheared() {
        return sheared;
    }

    /** 法兰里穿的这几样传得了多大的扭矩，N·m；上死的没有限度。 */
    public double pinTorque() {
        Shafting.Bush bush = bush();
        return pins.isEmpty() ? Double.POSITIVE_INFINITY : bush != null ? bush.torque : pins.getCount() * Shafting.pinTorque(Compositions.of(pins));
    }

    /** 套在螺栓上的是什么软圈；没有是 null。 */
    @org.jetbrains.annotations.Nullable
    private Shafting.Bush bush() {
        return flanged() ? getBlockState().getValue(FlangedShaftBlock.FLANGE).bush : null;
    }

    @org.jetbrains.annotations.Nullable
    private static Flange soft(ItemStack held) {
        return held.is(Items.LEATHER) ? Flange.LEATHER : held.is(com.trtr.polymer.PolymerModule.VULCANISED_RUBBER.get()) ? Flange.RUBBER : null;
    }

    /** 法兰看上去该是什么样。 */
    private void showFlange() {
        if (!flanged() || level == null || level.isClientSide()) return;
        Flange now = pins.isEmpty() ? Flange.BOLTED : soft(pins) != null ? soft(pins) : sheared ? Flange.SHEARED : Flange.PINNED;
        if (getBlockState().getValue(FlangedShaftBlock.FLANGE) != now) level.setBlock(worldPosition, getBlockState().setValue(FlangedShaftBlock.FLANGE, now), 3);
    }

    /** 一格轴连着它那一道法兰：套了软圈，软的就是那一圈。 */
    @Override
    public double stiffness() {
        Shafting.Bush bush = bush();
        return bush == null ? super.stiffness() : 1 / (1 / super.stiffness() + 1 / bush.stiffness);
    }

    @Override
    public double twistLoss() {
        Shafting.Bush bush = bush();
        return bush == null ? super.twistLoss() : (super.twistLoss() / super.stiffness() + Shafting.BUSH_LOSS / bush.stiffness) * stiffness();
    }

    // ---- 齿轮箱的齿

    /** 齿磨薄了几成。 */
    public double teeth() {
        return teeth;
    }

    /** 换上一只新齿轮：大小轮的齿都按它重新镶过。 */
    void recogged() {
        teeth = 0;
        setChanged();
    }

    /** 齿磨掉的那么厚，就是两只齿之间的空，毫米。 */
    @Override
    protected double slack() {
        return teeth * 37.5;
    }

    @Override
    protected void work(double ratio) {
        if (!gearbox() || speed() <= 0) return;
        double before = teeth;
        teeth = Math.min(0.95, teeth + Shafting.teethWorn(lastResult().twist(), swayTorque(), speed(), journal().oiling().dryness()));
        if ((int) (before * 1000) != (int) (teeth * 1000)) level.blockEntityChanged(worldPosition);
    }

    /** 磨薄的齿咬得不对，滑得多，损耗跟着涨。 */
    @Override
    public double loss() {
        return Math.min(0.5, super.loss() * (1 + teeth));
    }

    @Override
    void ownWear(java.util.function.BiConsumer<String, Double> tell) {
        super.ownWear(tell);
        tell.accept("teeth", teeth);
    }

    @Override
    void wornOwn(String what, double share) {
        super.wornOwn(what, share);
        if (what.equals("teeth")) teeth = share;
    }

    /** 薄了这么多，哗啦哗啦听得见，劲大了就崩。 */
    private static final double THIN_TEETH = 0.3;

    @Override
    protected double breaksAt() {
        return gearbox() ? Shafting.teethHold(teeth) : flanged() ? Math.min(pinTorque(), Shafting.IRON_SHAFT_TORQUE) : super.breaksAt();
    }

    /** 劲大过头：有销的断销，软圈压烂，齿轮箱崩齿，铁轴拧断。 */
    @Override
    protected void snapped(double torque) {
        if (bush() != null && torque < Shafting.IRON_SHAFT_TORQUE) {
            chewed = soft(pins);
            pins = ItemStack.EMPTY;
            level.playSound(null, worldPosition, SoundEvents.LEASH_KNOT_BREAK, SoundSource.BLOCKS, 1, 0.6F);
            setChanged();
            showFlange();
            rejoinNetwork();
        } else if (!pins.isEmpty() && bush() == null) {
            sheared = true;
            again = pinnedAt != Long.MIN_VALUE && level.getGameTime() - pinnedAt < CLEARED_TICKS;
            level.playSound(null, worldPosition, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1, 0.7F);
            setChanged();
            showFlange();
            rejoinNetwork();
        } else if (gearbox()) {
            journal().fail();
        } else {
            level.playSound(null, worldPosition, SoundEvents.ANVIL_BREAK, SoundSource.BLOCKS, 0.8F, 0.7F);
            level.removeBlock(worldPosition, false);
            drop(IronworksModule.chips(Compositions.of(new ItemStack(Items.IRON_INGOT)))); // one bar went into it
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        return flanged() && (held.is(ForgeModule.IRON_NAILS.get()) || soft(held) != null) || carves(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (speed() > 0) {
            player.displayClientMessage(Component.translatable("message.trtr.bearing.stop_first"), true);
            return;
        }
        if (carves(held)) {
            setCam("chisel".equals(WoodworkingRecipes.toolKind(held)) ? cam.withNextLobes() : cam.withNextLift());
            held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            level.playSound(null, worldPosition, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 0.7F, 1.1F);
            player.displayClientMessage(camText(), true);
            return;
        }
        boolean alike = pins.isEmpty() || ItemStack.isSameItemSameComponents(pins, held);
        if (sheared || !alike) knockOut(player);
        chewed = null;
        if (pins.getCount() < (soft(held) != null ? 1 : Shafting.PIN_HOLES)) {
            if (pins.isEmpty()) pins = held.split(1);
            else {
                pins.grow(1);
                held.shrink(1);
            }
            level.playSound(null, worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.4F, 1.7F);
            setChanged();
            showFlange();
            if (soft(pins) != null) rejoinNetwork(); // it is softer now, and twists otherwise
        }
        player.displayClientMessage(pinText(), true);
    }

    /** 起出法兰里的钉子：好的还能用，断了的是碎铁。 */
    private void knockOut(Player player) {
        ItemStack out = pins;
        pins = ItemStack.EMPTY;
        if (sheared) {
            out = IronworksModule.chips(Compositions.of(out).scaled(out.getCount()));
            sheared = false;
            pinnedAt = level.getGameTime();
            rejoinNetwork();
        }
        setChanged();
        boolean soft = bush() != null;
        showFlange();
        if (soft) rejoinNetwork();
        if (!out.isEmpty()) KnappingMenu.give(player, out);
    }

    /** 换上新销以后转了这么久还没再断，就是清干净了。 */
    private static final int CLEARED_TICKS = 1200;
    /** 上一回换上新销是哪一刻；刚换上又断了。 */
    private long pinnedAt = Long.MIN_VALUE;
    private boolean again;

    /** 断了的销换成一样多的新钉子。刚换上又断，是后面卡着东西：再换也是断，只告诉主人。 */
    @Override
    @org.jetbrains.annotations.Nullable
    protected Fault ailment() {
        if (chewed != null) {
            Fault.Spare ring = Upkeep.just(chewed == Flange.LEATHER ? Items.LEATHER : com.trtr.polymer.PolymerModule.VULCANISED_RUBBER.get(), 1);
            return Fault.of(this, "bushes", "bushes", Fault.Urgency.SOON, stopFirst(), 250, java.util.List.of(ring), who -> who.click(worldPosition, ring.part()));
        }
        if (gearbox() && teeth >= THIN_TEETH && !apart()) return journal().recog();
        if (!sheared) return null;
        int count = pins.getCount();
        Fault.Spare nails = Upkeep.just(ForgeModule.IRON_NAILS.get(), count);
        return Fault.of(this, again ? "pins.again" : "pins", again ? "clear" : "pins", Fault.Urgency.STOPPED, speed() > 0 ? Fault.First.STOP : Fault.First.NOTHING, 250, java.util.List.of(nails), again ? null : who -> {
            for (int nail = 0; nail < count; nail++) who.click(worldPosition, nails.part());
        });
    }

    private Component pinText() {
        if (bush() != null) return Component.translatable("message.trtr.flange_bush", pins.getHoverName(), Math.round(pinTorque() / 50) * 50);
        return pins.isEmpty() ? Component.translatable(chewed != null ? "message.trtr.flange_bush.chewed" : "message.trtr.shear_pin.none")
                : Component.translatable(sheared ? "message.trtr.shear_pin.sheared" : "message.trtr.shear_pin.fitted", pins.getCount(), Math.round(pinTorque() / 50) * 50);
    }

    @Override
    public Component status() {
        Component status = super.status();
        if (gearbox() && teeth >= THIN_TEETH) status = status.copy().append(" · ").append(Component.translatable("sense.trtr.gears.thin"));
        return pins.isEmpty() && chewed == null ? status : pinText().copy().append(" · ").append(status);
    }

    @Override
    public void dropContents() {
        drop(sheared ? IronworksModule.chips(Compositions.of(pins).scaled(pins.getCount())) : pins);
        pins = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!pins.isEmpty()) tag.put("pins", pins.save(registries));
        if (sheared) tag.putBoolean("sheared", true);
        if (sheared && again) tag.putBoolean("sheared_again", true);
        if (chewed != null) tag.putString("chewed", chewed.name());
        if (teeth > 0) tag.putDouble("teeth", teeth);
        writeCam(tag);
    }

    private void writeCam(CompoundTag tag) {
        if (!cam.equals(Cam.PLAIN)) tag.putIntArray("cam", new int[] {cam.lobes(), cam.lift(), cam.turn()});
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pins = tag.contains("pins") ? ItemStack.parseOptional(registries, tag.getCompound("pins")) : ItemStack.EMPTY;
        sheared = tag.getBoolean("sheared") && !pins.isEmpty();
        again = tag.getBoolean("sheared_again");
        chewed = tag.contains("chewed") ? Flange.valueOf(tag.getString("chewed")) : null;
        teeth = tag.getDouble("teeth");
        int[] carved = tag.getIntArray("cam");
        cam = carved.length == 3 ? new Cam(carved[0], carved[1], carved[2]) : Cam.PLAIN;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        writeCam(tag);
        return tag;
    }

    // ---- 齿轮箱

    /** 换大齿轮；连着的轴从此按新的齿比转。 */
    public void setRatio(int ratio) {
        if (!gearbox() || getBlockState().getValue(GearboxBlock.RATIO) == ratio) return;
        leaveNetwork();
        level.setBlock(worldPosition, getBlockState().setValue(GearboxBlock.RATIO, ratio), 3);
        rejoinNetwork();
        setChanged();
    }

    /**
     * 齿轮箱：潜行空手换一只大齿轮，一到六倍轮着来。转着的时候换不了，齿会崩。
     * 凸轮轴：潜行空手把凸块挪到下一个方位。铁轴：潜行空手起出剪切销，重新上死。
     */
    @Override
    public void useEmpty(Player player) {
        if (isCamshaft() || flanged()) {
            if (!player.isShiftKeyDown()) {
                player.displayClientMessage(isCamshaft() ? camText().copy().append(" · ").append(status()) : status(), true);
            } else if (speed() > 0) {
                player.displayClientMessage(Component.translatable("message.trtr.bearing.stop_first"), true);
            } else if (isCamshaft()) {
                setCam(cam.turnedOn());
                level.playSound(null, worldPosition, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.7F, 0.8F);
                player.displayClientMessage(camText(), true);
            } else {
                knockOut(player);
                player.displayClientMessage(pinText(), true);
            }
            return;
        }
        if (!gearbox()) {
            super.useEmpty(player);
            return;
        }
        if (player.isShiftKeyDown()) {
            if (speed() > 0) {
                player.displayClientMessage(Component.translatable("message.trtr.gearbox.turning"), true);
                return;
            }
            setRatio(getBlockState().getValue(GearboxBlock.RATIO) % Shafting.MAX_GEAR + 1);
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.7F);
        }
        int ratio = getBlockState().getValue(GearboxBlock.RATIO);
        player.displayClientMessage(Component.translatable("message.trtr.gearbox", Shafting.gearTeeth(ratio), Shafting.PINION_TEETH, ratio)
                .append(" · ").append(status()), true);
    }
}
