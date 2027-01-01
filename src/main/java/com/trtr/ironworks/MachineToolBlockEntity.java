package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;

import com.trtr.crafting.KnappingMenu;
import com.trtr.knowledge.Milestones;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MachineTools;
import com.trtr.process.MachineTools.Tool;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 机床（docs/014 机床）：脚踏车床、镗床、丝杠车床、刨铣床、磨床共用。一个进料格、一个出料格，8 秒一件。
 * 脚踏车床不接传动：空手右键踩踏板，踩一下转两秒。丝杠车床要装一根丝杠，出品精度是丝杠精度加一。
 * 加工表在 IronworksModule.machined；成品物品按精度归入标签 trtr:precision/1..4。
 */
public class MachineToolBlockEntity extends MechanicalBlockEntity {
    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    /** 床身下面的屑盘：切下来的都在这里，和零件一起取走。 */
    private final List<ItemStack> chips = new ArrayList<>();
    private ItemStack screw = ItemStack.EMPTY;
    /** 装着的刀具：锻造模块的凿头。高速钢（W ≥ 18%）的刀切削快三倍（chem.AlloySteel）；不装刀按原速。 */
    private ItemStack cutter = ItemStack.EMPTY;
    private double progress;
    private long treadledUntil = Long.MIN_VALUE;

    public MachineToolBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.MACHINE_TOOL_ENTITY.get(), pos, state);
    }

    public Tool tool() {
        return IronworksModule.toolOf(getBlockState().getBlock());
    }

    public ItemStack input() {
        return input;
    }

    public ItemStack output() {
        return output;
    }

    public int screwPrecision() {
        return IronworksModule.screwPrecision(screw);
    }

    public ItemStack cutter() {
        return cutter;
    }

    /** 磨床换上碳化硅砂轮要的磨料，mol；磨得比原装的石砂轮快三倍（docs/017 碳化硅磨料 9.5）。 */
    public static final double WHEEL_GRIT_MOL = 5;
    public static final double CARBORUNDUM_SPEED = 3;

    /** 能装进这台机床的刀具：磨床认一份碳化硅，其余认锻打出来的凿头。 */
    public boolean isCutter(ItemStack stack) {
        return tool() == Tool.GRINDER ? isGrit(stack) : com.trtr.forge.ToolKind.ofHead(stack) == com.trtr.forge.ToolKind.CHISEL;
    }

    private static boolean isGrit(ItemStack stack) {
        return stack.is(com.trtr.fluid.FluidModule.CRYSTALS.get())
                && com.trtr.component.Compositions.of(stack).amountOf(com.trtr.chem.LateChemSubstances.SILICON_CARBIDE) >= WHEEL_GRIT_MOL;
    }

    /** 切削速度的倍数：由刀具的钢决定，高速钢 ×3；磨床看有没有碳化硅砂轮。 */
    public double cuttingSpeed() {
        if (tool() == Tool.GRINDER) return isGrit(cutter) ? CARBORUNDUM_SPEED : 1.0;
        return cutter.isEmpty() ? 1.0 : com.trtr.chem.AlloySteel.cuttingSpeedFactor(com.trtr.component.Compositions.of(cutter));
    }

    /** 装刀（换下来的那把返回）；不是刀具返回 null。 */
    public ItemStack installCutter(ItemStack stack) {
        if (!isCutter(stack)) return null;
        ItemStack old = cutter;
        cutter = stack.split(1);
        setChanged();
        return old;
    }

    public ItemStack result() {
        return input.isEmpty() ? ItemStack.EMPTY : IronworksModule.machined(tool(), input, screwPrecision());
    }

    public List<ItemStack> chips() {
        return chips;
    }

    /** 倒掉屑盘，返回里面的东西。 */
    public List<ItemStack> takeChips() {
        List<ItemStack> taken = List.copyOf(chips);
        chips.clear();
        if (!taken.isEmpty()) setChanged();
        return taken;
    }

    /** 屑落进盘里，一样的归到一摞。 */
    private void drop(List<ItemStack> cut) {
        for (ItemStack bit : cut) {
            ItemStack left = bit.copy();
            for (ItemStack pile : chips) {
                if (!ItemStack.isSameItemSameComponents(pile, left)) continue;
                int moved = Math.min(left.getCount(), pile.getMaxStackSize() - pile.getCount());
                pile.grow(moved);
                left.shrink(moved);
            }
            if (!left.isEmpty()) chips.add(left);
        }
    }

    private boolean canWork() {
        ItemStack result = result();
        return !result.isEmpty() && (output.isEmpty() || ItemStack.isSameItemSameComponents(output, result)
                && output.getCount() + result.getCount() <= output.getMaxStackSize());
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return !tool().humanPowered() && super.connects(side, other) && !other.isReciprocating();
    }

    /** 刀快几倍，一秒切下的铁屑就多几倍，吃的功率也多几倍。 */
    @Override
    public double demandWatts() {
        return canWork() ? tool().watts() * cuttingSpeed() : 0;
    }

    @Override
    protected void work(double ratio) {
        double speed = tool().humanPowered() ? (level.getGameTime() <= treadledUntil ? 1 : 0) : ratio;
        if (speed <= 0 || !canWork()) return;
        double[] step = MechanicalPower.advance(progress, speed * cuttingSpeed(), MachineTools.SECONDS);
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            IronworksModule.Machined made = IronworksModule.machining(tool(), input, screwPrecision());
            ItemStack result = made.part();
            drop(made.chips());
            input.shrink(1);
            if (output.isEmpty()) output = result; else output.grow(result.getCount());
            if (result.is(IronworksModule.BORED_CYLINDER.get()) && level instanceof ServerLevel server) {
                Milestones.awardNear(server, worldPosition, 16, "steam/precision");
            }
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.2F, 1.2F);
        setChanged();
    }

    /** 踩一下踏板。 */
    public void treadle() {
        treadledUntil = level.getGameTime() + MachineTools.TREADLE_HOLD_SECONDS * 20L;
    }

    /** 放料；返回收下的件数。这台机床加工不了的东西不收。 */
    public int insert(ItemStack stack) {
        if (IronworksModule.machined(tool(), stack, screwPrecision()).isEmpty()) return 0;
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, stack)) return 0;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - input.getCount());
        if (moved <= 0) return 0;
        if (input.isEmpty()) input = stack.copyWithCount(moved); else input.grow(moved);
        stack.shrink(moved);
        setChanged();
        return moved;
    }

    /** 装丝杠（换下来的那根返回）；不是丝杠车床或不是丝杠时返回 null。 */
    public ItemStack installScrew(ItemStack stack) {
        if (tool() != Tool.SCREW_LATHE || IronworksModule.screwPrecision(stack) <= 0) return null;
        ItemStack old = screw;
        screw = stack.split(1);
        progress = 0;
        setChanged();
        return old;
    }

    public ItemStack takeOutput() {
        ItemStack taken = output;
        output = ItemStack.EMPTY;
        setChanged();
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return isCutter(held) || tool() == Tool.SCREW_LATHE && IronworksModule.screwPrecision(held) > 0
                || !IronworksModule.machined(tool(), held, Math.max(1, screwPrecision())).isEmpty()
                || IronworksModule.refusal(tool(), held, screwPrecision()) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        ItemStack old = installCutter(held);
        if (old == null) old = installScrew(held);
        if (old != null) {
            if (!old.isEmpty()) KnappingMenu.give(player, old);
        } else if (insert(held) == 0) {
            String refusal = IronworksModule.refusal(tool(), held, screwPrecision());
            if (refusal != null) {
                player.displayClientMessage(Component.translatable("message.trtr.machine_tool." + refusal), true);
                return;
            }
        }
        player.displayClientMessage(toolStatus(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!output.isEmpty() || !chips.isEmpty() && !canWork()) {
            if (!output.isEmpty()) KnappingMenu.give(player, takeOutput());
            takeChips().forEach(stack -> KnappingMenu.give(player, stack));
        } else if (tool().humanPowered() && canWork()) {
            treadle();
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            setChanged();
        }
        player.displayClientMessage(toolStatus(), true);
    }

    public Component toolStatus() {
        int precision = tool() == Tool.SCREW_LATHE ? MachineTools.screwLathePrecision(screwPrecision()) : tool().precision();
        return Component.translatable("message.trtr.machine_tool.status", precision, input.getCount(), output.getCount(),
                (int) Math.round(100 * progress / MachineTools.SECONDS));
    }

    @Override
    public void dropContents() {
        drop(input);
        drop(output);
        drop(screw);
        drop(cutter);
        takeChips().forEach(this::drop);
        cutter = ItemStack.EMPTY;
        input = ItemStack.EMPTY;
        output = ItemStack.EMPTY;
        screw = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!output.isEmpty()) tag.put("output", output.save(registries));
        if (!screw.isEmpty()) tag.put("screw", screw.save(registries));
        if (!cutter.isEmpty()) tag.put("cutter", cutter.save(registries));
        tag.putDouble("progress", progress);
        ListTag tray = new ListTag();
        chips.forEach(stack -> tray.add(stack.save(registries)));
        tag.put("chips", tray);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = tag.contains("input") ? ItemStack.parseOptional(registries, tag.getCompound("input")) : ItemStack.EMPTY;
        output = tag.contains("output") ? ItemStack.parseOptional(registries, tag.getCompound("output")) : ItemStack.EMPTY;
        screw = tag.contains("screw") ? ItemStack.parseOptional(registries, tag.getCompound("screw")) : ItemStack.EMPTY;
        cutter = tag.contains("cutter") ? ItemStack.parseOptional(registries, tag.getCompound("cutter")) : ItemStack.EMPTY;
        progress = tag.getDouble("progress");
        chips.clear();
        for (Tag stack : tag.getList("chips", Tag.TAG_COMPOUND)) ItemStack.parse(registries, stack).ifPresent(chips::add);
    }
}
