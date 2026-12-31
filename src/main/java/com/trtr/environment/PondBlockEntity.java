package com.trtr.environment;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Solution;
import com.trtr.process.PollutionRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 石灰中和池与尾矿（沉淀）池（docs/018 污染治理）。
 * 中和池：投石灰，每秒从所在区块的水里中和掉 1 个废水当量；废液直接倒进来时先在池里中和，石灰不够的部分才溢出去。
 * 尾矿池：尾矿放进来不进水体，沉实两分钟后原样取回（成分不变，可以再选）；不加药，每秒也能沉下 0.2 个当量。
 */
public class PondBlockEntity extends BlockEntity {
    /** 中和池最多存 8 份石灰。 */
    public static final double MAX_LIME = 8 * PollutionRules.LIME_UNITS;

    /** 中和池最多存 8 件硫磺，mol。 */
    public static final double MAX_SULFUR = 8 * com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL;

    private double lime;
    private double sulfur;
    private double treated;
    private final List<ItemStack> tailings = new ArrayList<>();
    private int settleLeft;

    public PondBlockEntity(BlockPos pos, BlockState state) {
        super(EnvironmentModule.POND_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PondBlockEntity entity) {
        if (level.getGameTime() % 20 == 0) {
            long sample = com.trtr.integration.StepProbe.enter(); // docs/053
            entity.stepSecond();
            com.trtr.integration.StepProbe.exit(entity, sample);
        }
    }

    public boolean neutralizing() {
        return getBlockState().is(EnvironmentModule.NEUTRALIZATION_POND.get());
    }

    /** 池子坐在三合土上，水不往地里渗。 */
    public boolean lined() {
        return level != null && level.getBlockState(worldPosition.below()).is(com.trtr.lime.LimeModule.TABBY.get());
    }

    /** 池里还剩的石灰（废水当量）。 */
    public double lime() {
        return lime;
    }

    /** 这个池子累计处理掉的废水当量。 */
    public double treated() {
        return treated;
    }

    public int tailingsCount() {
        return tailings.stream().mapToInt(ItemStack::getCount).sum();
    }

    public boolean settled() {
        return !tailings.isEmpty() && settleLeft <= 0;
    }

    public int settleSecondsLeft() {
        return settleLeft;
    }

    /** 投一份石灰。池满返回 false。 */
    public boolean addLime() {
        if (!neutralizing() || lime + PollutionRules.LIME_UNITS > MAX_LIME + 1e-9) {
            return false;
        }
        lime += PollutionRules.LIME_UNITS;
        setChanged();
        return true;
    }

    /** 投一件硫磺，收水里的汞。满了返回 false。 */
    public boolean addSulfur() {
        if (!neutralizing() || sulfur + com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL > MAX_SULFUR + 1e-9) {
            return false;
        }
        sulfur += com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL;
        setChanged();
        return true;
    }

    /** 把一份废液倒进中和池。返回溢出去的废水当量（已经记到区块上）。 */
    public double pour(Solution solution) {
        double units = Pollution.wasteUnits(solution);
        double[] result = PollutionRules.pourIntoPond(neutralizing() ? lime : 0, units);
        lime -= result[0];
        treated += result[0];
        setChanged();
        if (result[1] > 0 && level instanceof ServerLevel server) {
            Pollution.addWastewater(server, worldPosition, result[1]);
        }
        return result[1];
    }

    /** 放尾矿。返回收下的件数；每次放入都重新开始沉。 */
    public int addTailings(ItemStack stack) {
        if (neutralizing() || stack.isEmpty()) {
            return 0;
        }
        int accepted = Math.min(stack.getCount(), PollutionRules.TAILINGS_POND_CAPACITY - tailingsCount());
        if (accepted > 0) {
            tailings.add(stack.copyWithCount(accepted));
            settleLeft = PollutionRules.TAILINGS_SETTLE_SECONDS;
            setChanged();
        }
        return accepted;
    }

    /** 取出沉实的尾矿；还没沉实返回空表。拆池子时 force 取出全部。 */
    public List<ItemStack> takeTailings(boolean force) {
        if (!force && !settled()) {
            return List.of();
        }
        List<ItemStack> taken = new ArrayList<>(tailings);
        tailings.clear();
        settleLeft = 0;
        setChanged();
        return taken;
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (settleLeft > 0) {
            settleLeft--;
            setChanged();
        }
        if (!Pollution.enabled(server)) {
            return;
        }
        if (neutralizing() && sulfur > 1e-9) {
            double fixed = Pollution.removeMercury(server, worldPosition, Math.min(PollutionRules.MERCURY_POND_RATE, sulfur));
            if (fixed > 0) {
                sulfur -= fixed; // Hg + S, mole for mole; the sulfide stays in the pond's mud
                com.trtr.integration.ReactionWatch.near(server, worldPosition, com.trtr.chem.EnvironmentSubstances.MERCURY_FIXATION);
                setChanged();
            }
        }
        double present = Pollution.stored(server, new net.minecraft.world.level.ChunkPos(worldPosition)).wastewater();
        double want = neutralizing() ? PollutionRules.neutralized(lime, present, lined()) : PollutionRules.settled(present, lined());
        if (want > 1e-9) {
            double removed = Pollution.removeWastewater(server, worldPosition, want);
            if (neutralizing()) {
                lime -= removed;
            }
            treated += removed;
            setChanged();
        }
    }

    public Component status() {
        return lined() ? contents().append(Component.translatable("message.trtr.pond_lined")) : contents();
    }

    private net.minecraft.network.chat.MutableComponent contents() {
        if (neutralizing()) {
            double mercury = level instanceof ServerLevel server ? Pollution.at(server, worldPosition).mercury() : 0;
            net.minecraft.network.chat.MutableComponent text = Component.translatable("message.trtr.neutralization_pond", (int) Math.round(lime / PollutionRules.LIME_UNITS * 100) / 100.0,
                    String.format(java.util.Locale.ROOT, "%.1f", level == null ? 7.0 : Pollution.waterPh(level, worldPosition)));
            if (mercury >= 0.001 || sulfur > 0) {
                text.append(Component.translatable("message.trtr.pond_mercury", String.format(java.util.Locale.ROOT, "%.2f", mercury),
                        String.format(java.util.Locale.ROOT, "%.1f", sulfur / com.trtr.leadsilver.LeadSilverModule.SULFUR_MOL)));
            }
            return text;
        }
        return tailings.isEmpty() ? Component.translatable("message.trtr.tailings_pond_empty")
                : Component.translatable("message.trtr.tailings_pond", tailingsCount(), settleLeft);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("lime", lime);
        tag.putDouble("sulfur", sulfur);
        tag.putDouble("treated", treated);
        tag.putInt("settle", settleLeft);
        ListTag list = new ListTag();
        for (ItemStack stack : tailings) {
            list.add(stack.save(registries));
        }
        tag.put("tailings", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lime = tag.getDouble("lime");
        sulfur = tag.getDouble("sulfur");
        treated = tag.getDouble("treated");
        settleLeft = tag.getInt("settle");
        tailings.clear();
        for (Tag entry : tag.getList("tailings", Tag.TAG_COMPOUND)) {
            ItemStack.parse(registries, entry).ifPresent(tailings::add);
        }
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
