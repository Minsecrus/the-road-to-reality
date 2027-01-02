package com.trtr.steel;

import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.Workpieces;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.DieForging;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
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
 * 夹板落锤（docs/014 模锻，1860 年代起造枪、造缝纫机的厂里都有）：两只转着的辊夹着木板把锤头提起来，一松就落。
 * 装一副锻模，喂烧热的钢条，几下一件。模越磨越秃，磨到头就裂成两半。
 */
public class DropHammerBlockEntity extends MechanicalBlockEntity implements HotStock {
    private ItemStack die = ItemStack.EMPTY, input = ItemStack.EMPTY, output = ItemStack.EMPTY, flash = ItemStack.EMPTY;
    /** 裂掉的那副模刻的是什么，等着装一副一样的。 */
    private String lost = "";
    /** 手上这件已经挨了多少焦。 */
    private double joules;
    /** 上一次有锻件裂开是什么时候。 */
    private long split = Long.MIN_VALUE / 2;

    public DropHammerBlockEntity(BlockPos pos, BlockState state) {
        super(SteelModule.DROP_HAMMER_ENTITY.get(), pos, state);
    }

    public ItemStack die() {
        return die;
    }

    /** 型腔磨到只剩这么一点，锻出来就塌角，该备下一副了。 */
    private static final double LOW = 0.15;

    /** 模快磨到头了，或者刚裂成两半。从没装过模的不算。 */
    @Override
    @org.jetbrains.annotations.Nullable
    protected com.trtr.upkeep.Fault ailment() {
        boolean gone = die.isEmpty() && !lost.isEmpty();
        if (!gone && (die.isEmpty() || die.getDamageValue() < (1 - LOW) * DieForging.DIE_LIFE)) return null;
        String shape = gone ? lost : die.getOrDefault(SteelModule.DIE.get(), "");
        ItemStack sample = new ItemStack(SteelModule.FORGING_DIE.get());
        sample.set(SteelModule.DIE.get(), shape);
        var sharp = new com.trtr.upkeep.Fault.Spare(held -> held.is(SteelModule.FORGING_DIE.get()) && shape.equals(held.get(SteelModule.DIE.get())) && held.getDamageValue() < DieForging.DIE_LIFE / 2, sample, 1);
        return com.trtr.upkeep.Fault.of(this, gone ? "die.split" : "die.worn", "die", gone ? com.trtr.upkeep.Fault.Urgency.STOPPED : com.trtr.upkeep.Fault.Urgency.SOON,
                com.trtr.upkeep.Fault.First.NOTHING, 250, java.util.List.of(sharp), who -> who.click(worldPosition, sharp.part()));
    }

    public ItemStack output() {
        return output;
    }

    private double heat() {
        return Workpieces.temperature(input, level.getGameTime());
    }

    /** 为什么不锤；能锤返回 null。 */
    private String refusal() {
        Dies.Shape shape = Dies.shape(die);
        if (shape == null) return "no_die";
        if (input.getCount() < shape.bars()) return input.isEmpty() ? "waiting" : "too_few";
        if (heat() < DieForging.MIN_K) return "too_cold";
        return !output.isEmpty() && (output.getCount() + shape.count() > output.getMaxStackSize() || !alike(output, Dies.forged(shape, input)[0])) ? "blocked" : null;
    }

    private static boolean alike(ItemStack there, ItemStack made) {
        ItemStack warm = there.copy(), fresh = made.copy();
        warm.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        fresh.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        return ItemStack.isSameItemSameComponents(warm, fresh);
    }

    @Override
    public double ratedSpeed() {
        return Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return level != null && refusal() == null ? DieForging.WATTS : 0;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || refusal() != null) return;
        Dies.Shape shape = Dies.shape(die);
        double kelvin = heat(), needed = DieForging.joules(shape.bars(), kelvin);
        joules += DieForging.WATTS * ratio;
        level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 0.45F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5, 4, 0.2, 0.05, 0.2, 0);
        }
        setChanged();
        if (joules < needed) return;
        joules = 0;
        ItemStack[] made = Dies.forged(shape, input);
        boolean cracked = level.getRandom().nextDouble() < Workpieces.hotShortness(input);
        input.shrink(shape.bars());
        if (cracked) {
            drop(com.trtr.ironworks.IronworksModule.chips(com.trtr.component.Compositions.of(made[0]).scaled(made[0].getCount())));
            split = level.getGameTime();
            level.playSound(null, worldPosition, SoundEvents.ANVIL_BREAK, SoundSource.BLOCKS, 0.7F, 1.2F);
        } else if (output.isEmpty()) output = made[0]; else output.grow(made[0].getCount());
        if (!flash.isEmpty() && ItemStack.isSameItemSameComponents(flash, made[1]) && flash.getCount() < flash.getMaxStackSize()) flash.grow(1);
        else {
            drop(flash);
            flash = made[1];
        }
        int worn = die.getDamageValue() + DieForging.wear(shape.bars(), kelvin, Workpieces.hardness(die));
        if (worn < DieForging.DIE_LIFE && level.getRandom().nextDouble() >= DieForging.cracks(Workpieces.toughness(die, false))) {
            die.setDamageValue(worn);
            return;
        }
        drop(com.trtr.ironworks.IronworksModule.chips(com.trtr.component.Compositions.of(die)));
        lost = die.getOrDefault(SteelModule.DIE.get(), "");
        die = ItemStack.EMPTY;
        level.playSound(null, worldPosition, SoundEvents.ANVIL_DESTROY, SoundSource.BLOCKS, 1, 0.7F);
    }

    @Override
    public int insert(ItemStack stack) {
        if (!Workpieces.isBar(stack) || Workpieces.stock(stack).bars() != 1 || !input.isEmpty() && !alike(input, stack)) return 0;
        int moved = Math.min(stack.getCount(), input.isEmpty() ? stack.getMaxStackSize() : input.getMaxStackSize() - input.getCount());
        if (moved <= 0) return 0;
        if (input.isEmpty()) input = stack.copyWithCount(moved);
        else { // laid in one pile they come to one heat
            double mean = (input.getCount() * heat() + moved * Workpieces.temperature(stack, level.getGameTime())) / (input.getCount() + moved);
            input.grow(moved);
            Workpieces.setTemperature(input, mean, level.getGameTime(), com.trtr.fluid.Atmosphere.ambientK(level, worldPosition));
        }
        stack.shrink(moved);
        setChanged();
        return moved;
    }

    /** 换模：返回原来的那副。 */
    public ItemStack fit(ItemStack fresh) {
        ItemStack old = die;
        die = fresh;
        lost = "";
        joules = 0;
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
        return held.is(SteelModule.FORGING_DIE.get()) || Workpieces.isBar(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(SteelModule.FORGING_DIE.get())) {
            ItemStack fresh = held.copyWithCount(1);
            fresh.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
            held.consume(1, player);
            ItemStack old = fit(fresh);
            if (!old.isEmpty()) KnappingMenu.give(player, old);
        } else {
            insert(held);
        }
        player.displayClientMessage(status(), true);
    }

    /** 空手：取锻件和飞边，再取回料；都没有时潜行卸模。 */
    @Override
    public void useEmpty(Player player) {
        if (!output.isEmpty() || !flash.isEmpty()) {
            KnappingMenu.give(player, takeOutput());
            KnappingMenu.give(player, flash);
            flash = ItemStack.EMPTY;
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            joules = 0;
        } else if (player.isShiftKeyDown() && !die.isEmpty()) {
            KnappingMenu.give(player, fit(ItemStack.EMPTY));
        }
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (networkRefused()) return super.status();
        String why = refusal();
        Dies.Shape shape = Dies.shape(die);
        if (shape == null) return Component.translatable("message.trtr.drop_hammer.no_die");
        return Component.translatable("message.trtr.drop_hammer.status", shape.item().getDescription(), 100 - 100 * die.getDamageValue() / DieForging.DIE_LIFE, input.getCount(), shape.bars(), output.getCount())
                .append(level.getGameTime() - split < 20 * 30 ? Component.translatable("message.trtr.red_short") : Component.empty())
                .append(why == null || why.equals("waiting") ? Component.empty() : Component.translatable("message.trtr.drop_hammer." + why));
    }

    @Override
    public void dropContents() {
        for (ItemStack stack : new ItemStack[] {die, input, output, flash}) drop(stack);
        die = input = output = flash = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!die.isEmpty()) tag.put("die", die.save(registries));
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!output.isEmpty()) tag.put("output", output.save(registries));
        if (!flash.isEmpty()) tag.put("flash", flash.save(registries));
        tag.putDouble("joules", joules);
        if (!lost.isEmpty()) tag.putString("lost_die", lost);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        die = ItemStack.parseOptional(registries, tag.getCompound("die"));
        input = ItemStack.parseOptional(registries, tag.getCompound("input"));
        output = ItemStack.parseOptional(registries, tag.getCompound("output"));
        flash = ItemStack.parseOptional(registries, tag.getCompound("flash"));
        joules = tag.getDouble("joules");
        lost = tag.getString("lost_die");
    }
}
