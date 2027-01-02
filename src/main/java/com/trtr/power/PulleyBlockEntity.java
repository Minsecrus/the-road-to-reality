package com.trtr.power;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 皮带轮：记住皮带另一头的位置。皮带是一条不相邻的连接，靠摩擦带，拉杆松开时断开。
 * 拉力过了皮带的本事就打滑：带这头的轮照转，那头的慢下来、停住，皮带在轮上磨得发烫，冒烟，久了焦断。
 */
public class PulleyBlockEntity extends MechanicalBlockEntity {
    /** 挂得上的皮带：皮的，和聚合物模块的橡胶帆布带、尼龙带。 */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> BELTS =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "drive_belts"));

    private BlockPos partner;
    /** 挂着的那条皮带的物品 id；旧存档里没有，按皮带算。 */
    private String beltItem;
    /** 皮带绕在这只轮上的那一段多热，K；没打过滑的是 NaN，按气温算。 */
    private double beltK = Double.NaN;
    /** 皮带磨薄了几成；和 beltItem 一样两头各记一份。 */
    private double beltWorn;
    /** 断掉的那条是什么，等着挂新的。 */
    private String snapped;

    private static final Map<String, Double> PULLS = new ConcurrentHashMap<>();

    /** 扩展点：一种皮带（物品 id）拉得动多少，N；没登记的按双层牛皮带算。 */
    public static void registerBelt(String item, double newtons) {
        PULLS.put(item, newtons);
    }

    public PulleyBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.PULLEY_ENTITY.get(), pos, state);
    }

    public BlockPos partner() {
        return partner;
    }

    public boolean engaged() {
        return getBlockState().getValue(PulleyBlock.ENGAGED);
    }

    private Direction.Axis axis() {
        return getBlockState().getValue(ShaftBlock.AXIS);
    }

    private PulleyBlockEntity partnerEntity() {
        if (partner == null || level == null || !level.isLoaded(partner)) return null;
        return level.getBlockEntity(partner) instanceof PulleyBlockEntity other && worldPosition.equals(other.partner)
                ? other : null;
    }

    @Override
    protected void addRemoteLinks(Map<BlockPos, MechLink> links) {
        PulleyBlockEntity other = partnerEntity();
        if (other != null && engaged() && other.engaged() && !other.apart()) {
            links.put(partner, MechLink.BELT);
        }
    }

    // ---- 皮带

    /** 皮带绕在第几级上。 */
    public int step() {
        return getBlockState().getValue(PulleyBlock.STEP);
    }

    @Override
    public double beltRadius() {
        return Shafting.coneRadius(step());
    }

    @Override
    public double beltPull() {
        return (beltItem == null ? Shafting.LEATHER_BELT_PULL : PULLS.getOrDefault(beltItem, Shafting.LEATHER_BELT_PULL)) * (1 - beltWorn);
    }

    @Override
    public double beltSpan() {
        return partner == null ? 1 : Math.max(1, Math.sqrt(partner.distSqr(worldPosition)));
    }

    /** 皮带磨薄了几成。 */
    public double beltWorn() {
        return beltWorn;
    }

    /** 薄到这样，边上起毛、接头豁口，快断了。 */
    private static final double FRAYED = 0.4, PARTS = 0.6;

    /** 焦断、磨断的皮带要挂一条新的；快磨断的先备着。 */
    @Override
    @org.jetbrains.annotations.Nullable
    protected com.trtr.upkeep.Fault ailment() {
        boolean gone = partner == null && snapped != null, frayed = partner != null && beltWorn >= FRAYED;
        if (!gone && !frayed) return null;
        net.minecraft.world.item.Item belt = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(gone ? snapped : beltItem == null ? "trtr:drive_belt" : beltItem));
        var fresh = new com.trtr.upkeep.Fault.Spare(held -> wants(held) && com.trtr.forge.Workpieces.wear(held) < FRAYED / 2, new ItemStack(belt), 1);
        return com.trtr.upkeep.Fault.of(this, gone ? "belt.gone" : "belt.frayed", "belt", gone ? com.trtr.upkeep.Fault.Urgency.STOPPED : com.trtr.upkeep.Fault.Urgency.SOON,
                stopFirst(), 250, java.util.List.of(fresh), who -> who.click(worldPosition, fresh.part()));
    }

    /** 皮带此刻多热，K。 */
    public double beltKelvin() {
        return Double.isNaN(beltK) ? Atmosphere.ambientK(level, worldPosition) : beltK;
    }

    @Override
    public void beltRan(double slip, double heatWatts, boolean slipping) {
        beltWorn += Shafting.beltWorn(heatWatts, beltSpan()) / 2; // the other end tells of its half
        PulleyBlockEntity end = partnerEntity();
        if (end != null) beltWorn = end.beltWorn = Math.max(beltWorn, end.beltWorn);
        if (beltWorn > PARTS) burnt = true;
        if (Double.isNaN(beltK) && !slipping) return;
        double ambient = Atmosphere.ambientK(level, worldPosition);
        beltK = Shafting.beltTemperature(beltKelvin(), heatWatts / 2, ambient); // each end rubs off half of it
        if (!slipping && beltK < ambient + 1) beltK = Double.NaN;
        if (!(level instanceof ServerLevel server)) return;
        if (slipping) {
            level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.5F, 1.8F);
        }
        if (beltK > Shafting.BELT_SMOKES_K) {
            server.sendParticles(beltK > (Shafting.BELT_SMOKES_K + Shafting.BELT_BURNS_K) / 2 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.01);
        }
        if (beltK > Shafting.BELT_BURNS_K) burnt = true;
    }

    /** 焦了：等这一秒结算完再摘，结算中不动连接。 */
    private boolean burnt;

    @Override
    protected void work(double ratio) {
        if (!burnt) return;
        burnt = false;
        PulleyBlockEntity other = partnerEntity();
        snapped = beltItem == null ? "trtr:drive_belt" : beltItem;
        unlink();
        beltItem = null;
        beltK = Double.NaN;
        beltWorn = 0;
        if (other != null) {
            other.beltItem = null;
            other.beltWorn = 0;
        }
        level.playSound(null, worldPosition, SoundEvents.LEASH_KNOT_BREAK, SoundSource.BLOCKS, 1.0F, 0.5F);
    }

    /** 把皮带拨到另一级；那一头跟着到对着的一级。松着的时候才拨得动。 */
    public boolean shiftBelt(int step) {
        if (engaged()) return false;
        PulleyBlockEntity other = partnerEntity();
        level.setBlock(worldPosition, getBlockState().setValue(PulleyBlock.STEP, step), 3);
        if (other != null) other.face(this);
        return true;
    }

    /** 配合皮带那一头：塔轮掉头对着它，带绕在对着的一级上。 */
    private void face(PulleyBlockEntity other) {
        level.setBlock(worldPosition, getBlockState().setValue(PulleyBlock.STEP, Shafting.facingStep(other.step()))
                .setValue(PulleyBlock.FLIPPED, !other.getBlockState().getValue(PulleyBlock.FLIPPED)), 3);
    }

    @Override
    protected boolean turnsInView() {
        return true;
    }

    @Override
    protected boolean hasPace() {
        return false;
    }

    /** 客户端要画皮带：挂上、摘下时把另一头告诉它。 */
    private void showBelt() {
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        if (partner != null) tag.putLong("partner", partner.asLong());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 沿垂直于轴的四个方向找最近的、同向且没挂皮带的皮带轮；中间不能有东西挡着。 */
    private PulleyBlockEntity findFree() {
        PulleyBlockEntity best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Direction side : Direction.values()) {
            if (side.getAxis() == axis()) continue;
            for (int distance = 1; distance <= Shafting.BELT_SPAN && distance < bestDistance; distance++) {
                BlockPos next = worldPosition.relative(side, distance);
                if (!level.isLoaded(next)) break;
                if (level.getBlockEntity(next) instanceof PulleyBlockEntity other) {
                    if (other.partner == null && other.axis() == axis()) {
                        best = other;
                        bestDistance = distance;
                    }
                    break;
                }
                if (!level.getBlockState(next).getCollisionShape(level, next).isEmpty()) break;
            }
        }
        return best;
    }

    /** 与另一只皮带轮挂上皮带。 */
    public boolean linkTo(PulleyBlockEntity other) {
        if (partner != null || other.partner != null || other == this) return false;
        partner = other.worldPosition;
        other.partner = worldPosition;
        other.face(this);
        showBelt();
        other.showBelt();
        rejoinNetwork();
        other.rejoinNetwork();
        return true;
    }

    /** 挂皮带：找到合适的另一头返回 true。 */
    public boolean hangBelt() {
        PulleyBlockEntity other = partner == null ? findFree() : null;
        return other != null && linkTo(other);
    }

    /** 摘下皮带；原来挂着返回 true。 */
    public boolean unlink() {
        if (partner == null) return false;
        PulleyBlockEntity other = partnerEntity();
        partner = null;
        showBelt();
        if (other != null) {
            other.partner = null;
            other.showBelt();
            other.rejoinNetwork();
        }
        rejoinNetwork();
        return true;
    }

    /** 扳拉杆。 */
    public void setEngaged(boolean engaged) {
        if (engaged == engaged()) return;
        level.setBlock(worldPosition, getBlockState().setValue(PulleyBlock.ENGAGED, engaged), 3);
        rejoinNetwork();
        PulleyBlockEntity other = partnerEntity();
        if (other != null) other.rejoinNetwork();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(PowerModule.DRIVE_BELT.get()) || held.is(BELTS);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        boolean renewed = partner != null && beltWorn >= 0.1 && speed() <= 0;
        if (partner != null && !renewed) {
            player.displayClientMessage(Component.translatable(beltWorn >= 0.1 ? "message.trtr.bearing.stop_first" : "message.trtr.belt_already"), true);
        } else if (renewed || hangBelt()) {
            if (renewed) com.trtr.crafting.KnappingMenu.give(player, strap());
            snapped = null;
            beltWorn = com.trtr.forge.Workpieces.wear(held);
            if (partnerEntity() != null) {
                partnerEntity().beltWorn = beltWorn;
                partnerEntity().snapped = null;
            }
            beltItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
            if (partnerEntity() != null) {
                partnerEntity().beltItem = beltItem;
                partnerEntity().setChanged();
            }
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.8F, 0.8F);
            player.displayClientMessage(Component.translatable("message.trtr.belt_hung"), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.belt_no_pulley", Shafting.BELT_SPAN), true);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            if (partner != null && shiftBelt((step() + 1) % Shafting.CONE_STEPS)) {
                level.playSound(null, worldPosition, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.6F, 1.1F);
            }
            player.displayClientMessage(Component.translatable(engaged() ? "message.trtr.pulley.tight" : "message.trtr.pulley.shifted",
                    Component.translatable("message.trtr.pulley.step." + step())).append(" · ").append(status()), true);
            return;
        }
        setEngaged(!engaged());
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, engaged() ? 0.6F : 0.5F);
        player.displayClientMessage(Component.translatable(engaged() ? "message.trtr.belt_engaged" : "message.trtr.belt_released"), true);
    }

    @Override
    public void dropContents() {
        if (unlink()) drop(strap());
    }

    /** 挂着的那条摘下来：磨薄的还是磨薄的。 */
    private ItemStack strap() {
        net.minecraft.world.item.Item item = beltItem == null ? null
                : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(beltItem));
        ItemStack belt = new ItemStack(item == null || item == net.minecraft.world.item.Items.AIR ? PowerModule.DRIVE_BELT.get() : item);
        com.trtr.forge.Workpieces.setWear(belt, beltWorn);
        return belt;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (partner != null) {
            tag.putLong("partner", partner.asLong());
        }
        if (beltItem != null) {
            tag.putString("belt_item", beltItem);
        }
        if (!Double.isNaN(beltK)) tag.putDouble("belt_kelvin", beltK);
        if (beltWorn > 0) tag.putDouble("belt_worn", beltWorn);
        if (snapped != null) tag.putString("belt_snapped", snapped);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        partner = tag.contains("partner") ? BlockPos.of(tag.getLong("partner")) : null;
        beltItem = tag.contains("belt_item") ? tag.getString("belt_item") : null;
        beltK = tag.contains("belt_kelvin") ? tag.getDouble("belt_kelvin") : Double.NaN;
        beltWorn = tag.getDouble("belt_worn");
        snapped = tag.contains("belt_snapped") ? tag.getString("belt_snapped") : null;
    }
}
