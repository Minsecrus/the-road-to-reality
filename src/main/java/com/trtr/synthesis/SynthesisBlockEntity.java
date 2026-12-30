package com.trtr.synthesis;

import java.util.Locale;

import com.trtr.block.RunningState;
import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.FluidItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 本模块设备的方块实体基类。一步 = 一秒（{@link #stepSecond}，游戏测试直接调用）；规则全在 com.trtr.process。
 */
public abstract class SynthesisBlockEntity extends BlockEntity {
    public static final int STEP_TICKS = 20;
    /** 设备进气口的缓冲：常压一格。 */
    public static final double BUFFER_MOL = 40;
    public static final double CAMPFIRE_K = 900;
    public static final double FURNACE_K = 1100;

    protected SynthesisBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    static void serverTick(Level level, BlockPos pos, SynthesisBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
            com.trtr.integration.ReactionWatch.step(entity, entity::stepSecond);
            entity.setChanged();
            entity.showState();
        }
    }

    /** 走一秒。 */
    public abstract void stepSecond();

    /** 点着了、盛着钢水：看得见的那种。带 running 状态的方块据此换模型。 */
    protected boolean showsRunning() {
        return false;
    }

    /** 让方块状态跟上 {@link #showsRunning}：每秒一次，交互之后也调一次。 */
    public final void showState() {
        RunningState.show(this, showsRunning());
    }

    /** 一行状态，空手右键显示。 */
    public abstract Component status();

    /** 这件物品右键上来有没有用。客户端也调用，不能改状态。 */
    public boolean wants(ItemStack held) {
        return false;
    }

    /** 服务端：拿着 {@link #wants} 认可的物品右键。 */
    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    /** 服务端：空手右键。 */
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
    }

    /** 方块被拆掉时掉出内容物。 */
    public void dropContents() {
    }

    public Direction facing() {
        BlockState state = getBlockState();
        return state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING)
                : Direction.NORTH;
    }

    protected void send(Mixture gas) {
        GasRouting.send(this, facing(), gas);
    }

    protected void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    protected void sound(net.minecraft.sounds.SoundEvent event, float pitch) {
        if (level != null) {
            level.playSound(null, worldPosition, event, SoundSource.BLOCKS, 0.7F, pitch);
        }
    }

    /** 设备下面的火的温度；没有火返回 NaN。与容器的规则相同：篝火 900 K，炉窑取炉温，其余点着的炉子 1100 K。 */
    public static double fireBelowK(Level level, BlockPos pos) {
        if (level == null) {
            return Double.NaN;
        }
        BlockPos below = pos.below();
        BlockState state = level.getBlockState(below);
        if (level.getBlockEntity(below) instanceof com.trtr.block.entity.SmallFurnaceBlockEntity small) {
            return small.isLit() ? small.temperature() : Double.NaN;
        }
        if (level.getBlockEntity(below) instanceof ThermalBlockEntity thermal) {
            return thermal.isLit() ? thermal.temperature() : Double.NaN;
        }
        if (state.is(BlockTags.FIRE) || state.getFluidState().is(FluidTags.LAVA)) {
            return CAMPFIRE_K;
        }
        if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) {
            return state.is(BlockTags.CAMPFIRES) ? CAMPFIRE_K : FURNACE_K;
        }
        return Double.NaN;
    }

    protected double fireBelowK() {
        return fireBelowK(level, worldPosition);
    }

    // —— 手里的东西 ——

    /** 手持的液体容器（水桶、陶罐、釉陶罐、木桶）。 */
    public static boolean isContainer(ItemStack stack) {
        return stack.is(Items.WATER_BUCKET) || FluidItems.capacity(stack) > 0;
    }

    /** 带成分的固体料：不是容器、不是工具。 */
    public static Mixture solidsOf(ItemStack stack) {
        return isContainer(stack) || stack.isDamageableItem() ? Mixture.empty(Heat.AMBIENT_K) : Compositions.of(stack);
    }

    /** 容器里的东西（水桶算 1000 mB 清水）。 */
    protected static Solution held(ItemStack stack) {
        return stack.is(Items.WATER_BUCKET) ? Solution.water(1000) : FluidItems.content(stack);
    }

    /** 倒掉 acceptedMb 之后把容器放回手里。 */
    protected static void afterPouring(Player player, InteractionHand hand, ItemStack stack, Solution held, double acceptedMb) {
        if (acceptedMb <= 0 || player.hasInfiniteMaterials()) {
            return;
        }
        if (stack.is(Items.WATER_BUCKET)) {
            player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
            return;
        }
        double volume = held.volumeMb();
        FluidItems.setContent(stack, acceptedMb >= volume - 1e-6 ? Solution.EMPTY : held.scaled(1 - acceptedMb / volume));
    }

    /** 用空容器舀走 taken。 */
    protected static void afterScooping(Player player, InteractionHand hand, ItemStack stack, Solution taken) {
        ItemStack filled = stack.copyWithCount(1);
        FluidItems.setContent(filled, taken);
        player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, filled));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.6F, 1.2F);
    }

    protected static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    // —— 显示 ——

    protected static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    protected static Component name(Substance substance) {
        return Component.translatable("substance.trtr." + substance.id());
    }

    /** 混合物里最多的三种成分。 */
    protected static MutableComponent top(MutableComponent text, Mixture mixture) {
        mixture.asMap().entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(3)
                .forEach(entry -> text.append(" · ").append(name(entry.getKey())).append(" " + number(entry.getValue())));
        return text;
    }

    // —— 存档 ——

    protected static CompoundTag writeSolution(Solution solution) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("water", solution.waterMb());
        tag.putDouble("temperature", solution.temperatureK());
        tag.put("solutes", MixtureNbt.write(solution.solutes()));
        tag.put("suspended", MixtureNbt.write(solution.suspended()));
        return tag;
    }

    protected static Solution readSolution(CompoundTag tag) {
        return Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")),
                MixtureNbt.read(tag.getCompound("suspended")),
                tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
    }

    protected static void writeStack(CompoundTag tag, String key, ItemStack stack, HolderLookup.Provider registries) {
        if (!stack.isEmpty()) {
            tag.put(key, stack.save(registries));
        }
    }

    protected static ItemStack readStack(CompoundTag tag, String key, HolderLookup.Provider registries) {
        return tag.contains(key) ? ItemStack.parseOptional(registries, tag.getCompound(key)) : ItemStack.EMPTY;
    }

    /** 从缓冲里取至多 mol 的一份；返回 {取出的, 剩下的}。 */
    protected static Mixture[] split(Mixture buffer, double mol) {
        double total = buffer.totalMoles();
        if (total <= mol + 1e-9) {
            return new Mixture[] {buffer, Mixture.empty(Heat.AMBIENT_K)};
        }
        double fraction = mol / total;
        return new Mixture[] {buffer.scaled(fraction), buffer.scaled(1 - fraction)};
    }

    /** 往缓冲里收气，至多装到 capacity；返回 {新的缓冲, 没收下的}。 */
    protected static Mixture[] accept(Mixture buffer, Mixture incoming, double capacity) {
        double room = Math.max(0, capacity - buffer.totalMoles());
        double total = incoming.totalMoles();
        if (total <= 0 || room <= 1e-9) {
            return new Mixture[] {buffer, incoming};
        }
        double fraction = Math.min(1, room / total);
        return new Mixture[] {buffer.plusAll(incoming.scaled(fraction)), incoming.scaled(1 - fraction)};
    }

    /** 状态变了就把外观属性对上（docs/033）；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
