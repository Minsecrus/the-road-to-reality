package com.trtr.power;

import java.util.function.Function;
import com.trtr.crafting.KnappingMenu;
import com.trtr.network.TorqueCurve;
import com.trtr.process.Cam;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 加工机（docs/018 负载）：捣矿机 400 W、4 秒 1 块；磨盘 300 W、4 秒 1 份；锯 300 W、6 秒 1 根原木出 6 块板。
 * 一个进料格、一个出料格；右键投料，空手取货，也接漏斗（进料格只进，出料格只出）。
 * 没料或出料格满了就空转，不占功率。
 */
public class ProcessorBlockEntity extends MechanicalBlockEntity implements IItemHandler {
    public enum Kind {
        STAMP_MILL(MechanicalPower.STAMP_KG * MechanicalPower.GRAVITY * Cam.FULL_LIFT, MechanicalPower.STAMP_MILL_SECONDS, true, PowerRecipes::stamp, SoundEvents.STONE_BREAK),
        MILLSTONE(MechanicalPower.MILLSTONE_WATTS, MechanicalPower.MILLSTONE_SECONDS, false, PowerRecipes::mill, SoundEvents.GRINDSTONE_USE),
        SAW(MechanicalPower.SAW_WATTS, MechanicalPower.SAW_SECONDS, false, PowerRecipes::saw, SoundEvents.WOOD_BREAK);

        private final double watts;
        private final double seconds;
        private final boolean reciprocating;
        private final Function<ItemStack, ItemStack> recipe;
        private final SoundEvent sound;

        Kind(double watts, double seconds, boolean reciprocating, Function<ItemStack, ItemStack> recipe, SoundEvent sound) {
            this.watts = watts;
            this.seconds = seconds;
            this.reciprocating = reciprocating;
            this.recipe = recipe;
            this.sound = sound;
        }

        public double watts() {
            return watts;
        }

        public double seconds() {
            return seconds;
        }

        public ItemStack result(ItemStack input) {
            return input.isEmpty() ? ItemStack.EMPTY : recipe.apply(input);
        }
    }

    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    private double progress;

    public ProcessorBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.PROCESSOR_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ProcessorBlock block ? block.kind() : Kind.SAW;
    }

    public ItemStack input() {
        return input;
    }

    public ItemStack output() {
        return output;
    }

    @Override
    public boolean isReciprocating() {
        return kind().reciprocating;
    }

    @Override
    protected boolean turnsInView() {
        return kind() == Kind.MILLSTONE;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return isReciprocating() ? other.isCamshaft() : super.connects(side, other) && !other.isReciprocating();
    }

    private boolean fits(ItemStack result) {
        return output.isEmpty() || (ItemStack.isSameItemSameComponents(output, result)
                && output.getCount() + result.getCount() <= output.getMaxStackSize());
    }

    private boolean canWork() {
        ItemStack result = kind().result(input);
        return !result.isEmpty() && fits(result);
    }

    /** 捣杆、磨盘和锯都跟着水轮那样的慢轴走；磨和锯要的快，自己带着一级升速齿轮。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return !canWork() ? 0 : kind() == Kind.STAMP_MILL ? resistance().at(ratedSpeed()) * ratedSpeed() : kind().watts();
    }

    /** 捣杆由凸块一次次顶起，一圈顶几次、顶多高看凸轮轴怎么刻；磨和锯一圈一圈都一样重。 */
    @Override
    public TorqueCurve resistance() {
        if (kind() != Kind.STAMP_MILL) return super.resistance();
        return canWork() ? pushedBy().torque(MechanicalPower.STAMP_KG * MechanicalPower.GRAVITY, MechanicalPower.GRAVITY) : null;
    }

    /** 这一秒顶额定转速几秒的活。捣杆落到底才算数。 */
    private double pace(double ratio) {
        if (kind() != Kind.STAMP_MILL) return ratio;
        int lifts = lifted(ratio);
        return pushedBy().lands(speed(), MechanicalPower.GRAVITY) ? lifts * pushedBy().height() / Cam.FULL_LIFT : 0;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !canWork()) {
            return;
        }
        double pace = pace(ratio);
        if (pace <= 0) return;
        double[] step = MechanicalPower.advance(progress, pace, kind().seconds());
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            ItemStack result = kind().result(input);
            input.shrink(1);
            if (output.isEmpty()) output = result; else output.grow(result.getCount());
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, kind().sound, SoundSource.BLOCKS, 0.3F, 0.8F + (float) ratio * 0.4F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                            (kind() == Kind.SAW ? Blocks.OAK_PLANKS : Blocks.GRAVEL).defaultBlockState()),
                    worldPosition.getX() + 0.5, worldPosition.getY() + 1.05, worldPosition.getZ() + 0.5, 3, 0.2, 0.02, 0.2, 0.01);
        }
        setChanged();
    }

    /** 投料：放得进多少放多少，返回放进去的件数。 */
    public int insert(ItemStack stack) {
        if (kind().result(stack).isEmpty()) return 0;
        int before = stack.getCount();
        ItemStack rest = insertItem(0, stack, false);
        return before - rest.getCount();
    }

    @Override
    public boolean wants(ItemStack held) {
        return !kind().result(held).isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        int moved = insert(held);
        if (moved > 0) {
            held.shrink(moved);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.processor_full"), true);
        }
    }

    /** 空手：先取成品，没有成品取回原料，都没有就看网络状态。 */
    @Override
    public void useEmpty(Player player) {
        if (!output.isEmpty()) {
            KnappingMenu.give(player, output);
            output = ItemStack.EMPTY;
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            progress = 0;
        } else {
            super.useEmpty(player);
            return;
        }
        setChanged();
    }

    @Override
    public void dropContents() {
        drop(input);
        drop(output);
        input = ItemStack.EMPTY;
        output = ItemStack.EMPTY;
    }

    // —— IItemHandler：0 进料，1 出料 ——

    @Override
    public int getSlots() {
        return 2;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? input : output;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot != 0 || stack.isEmpty() || kind().result(stack).isEmpty()) return stack;
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, stack)) return stack;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - input.getCount());
        if (moved <= 0) return stack;
        if (!simulate) {
            if (input.isEmpty()) input = stack.copyWithCount(moved); else input.grow(moved);
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot != 1 || output.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int moved = Math.min(amount, output.getCount());
        ItemStack taken = output.copyWithCount(moved);
        if (!simulate) {
            output.shrink(moved);
            if (output.isEmpty()) output = ItemStack.EMPTY;
            setChanged();
        }
        return taken;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && !kind().result(stack).isEmpty();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!output.isEmpty()) tag.put("output", output.save(registries));
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = tag.contains("input") ? ItemStack.parseOptional(registries, tag.getCompound("input")) : ItemStack.EMPTY;
        output = tag.contains("output") ? ItemStack.parseOptional(registries, tag.getCompound("output")) : ItemStack.EMPTY;
        progress = tag.getDouble("progress");
    }
}
