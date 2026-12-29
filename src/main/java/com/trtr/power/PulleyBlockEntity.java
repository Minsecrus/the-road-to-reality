package com.trtr.power;

import java.util.Map;
import com.trtr.network.PowerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** 皮带轮：记住皮带另一头的位置。皮带是一条不相邻的连接，损耗 5%，拉杆松开时断开。 */
public class PulleyBlockEntity extends MechanicalBlockEntity {
    private BlockPos partner;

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
        if (other != null && engaged() && other.engaged()) {
            links.put(partner, MechLink.BELT);
        }
    }

    /** 沿垂直于轴的四个方向找最近的、同向且没挂皮带的皮带轮；中间不能有东西挡着。 */
    private PulleyBlockEntity findFree() {
        PulleyBlockEntity best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (Direction side : Direction.values()) {
            if (side.getAxis() == axis()) continue;
            for (int distance = 1; distance <= PowerSettlement.BELT_SPAN && distance < bestDistance; distance++) {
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
        setChanged();
        other.setChanged();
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
        setChanged();
        if (other != null) {
            other.partner = null;
            other.setChanged();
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
        return held.is(PowerModule.DRIVE_BELT.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (partner != null) {
            player.displayClientMessage(Component.translatable("message.trtr.belt_already"), true);
        } else if (hangBelt()) {
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.LEASH_KNOT_PLACE, SoundSource.BLOCKS, 0.8F, 0.8F);
            player.displayClientMessage(Component.translatable("message.trtr.belt_hung"), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.belt_no_pulley", PowerSettlement.BELT_SPAN), true);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            super.useEmpty(player);
            return;
        }
        setEngaged(!engaged());
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, engaged() ? 0.6F : 0.5F);
        player.displayClientMessage(Component.translatable(engaged() ? "message.trtr.belt_engaged" : "message.trtr.belt_released"), true);
    }

    @Override
    public void dropContents() {
        if (unlink()) {
            drop(new ItemStack(PowerModule.DRIVE_BELT.get()));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (partner != null) {
            tag.putLong("partner", partner.asLong());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        partner = tag.contains("partner") ? BlockPos.of(tag.getLong("partner")) : null;
    }
}
