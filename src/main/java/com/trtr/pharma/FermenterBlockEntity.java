package com.trtr.pharma;

import java.util.Locale;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PharmaReactions;
import com.trtr.chem.PharmaSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.LiquidPort;
import com.trtr.heat.Fires;
import com.trtr.life.Perishables;
import com.trtr.process.Culture;
import com.trtr.process.MedicineRules;
import com.trtr.synthesis.SynthesisBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 发酵罐（docs/050）：青霉素不是合成出来的，是霉长出来的。一炉分四步，缺一不可——
 * <ol>
 * <li><b>配料</b>：倒水，投 {@link MedicineRules#FEED_PER_BATCH} 份淀粉料（标签 trtr:fermenter_feed）和一份硫酸铵，
 *     顶上装一块滤布当空气滤筒（不装就没法通气）。</li>
 * <li><b>灭菌</b>：下面生火把料液烧开，保 {@link MedicineRules#STERILISE_SECONDS} 秒；别的菌先死掉，霉才长得过来。</li>
 * <li><b>放凉接种</b>：撤火，凉到 {@link MedicineRules#SEED_K} 以下，拿霉种（或一块长了霉的坏食物）右键。</li>
 * <li><b>长菌</b>：全程要冷。旁边两格内有冷库（方块标签 {@code trtr:machines/cold_store}，一间冰窖就算）跑得最快；
 *     只有贴着罐身的水当夹套，慢一倍；两样都没有，代谢的热把自己烧熟，一炉就废了。底下再生火同样是煮熟。</li>
 * </ol>
 * 成了以后罐里是培养液：滤掉菌丝，在蒸发锅里晾着浓缩，青霉素结晶出来刮成一支一支。加热浓缩只会把它水解掉
 * （{@link PharmaReactions#PENICILLIN_HYDROLYSIS}，40 ℃ 以上）。
 */
public class FermenterBlockEntity extends SynthesisBlockEntity implements LiquidPort, com.trtr.measure.Heated {
    /** 一炉走到哪一步。 */
    public enum Phase {
        /** 空罐、或者料还没配齐。 */
        CHARGING,
        /** 灭过菌，正在放凉；凉透了就能接种。 */
        STERILE,
        /** 接了种，正在长。 */
        GROWING,
        /** 长好了，罐里是培养液。 */
        DONE,
        /** 这一炉废了：倒掉重来。 */
        SPOILED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private Solution broth = Solution.EMPTY;
    private int feed;
    private int salt;
    private boolean filter;
    private Phase phase = Phase.CHARGING;
    private int seconds;
    private int warmSeconds;
    /** 这一罐霉和杂菌各长到哪儿了（{@link Culture}）；null 是还没接种。 */
    private Culture.Batch batch;
    /** 这一罐贴了签没有，和第几炉：贴了的，从罐里拿走的东西都系着这口罐、这一批（docs/057 来历要靠人记）。 */
    private boolean labelled;
    private int number;
    private long started;

    public FermenterBlockEntity(BlockPos pos, BlockState state) {
        super(PharmaModule.FERMENTER_ENTITY.get(), pos, state);
    }

    public Solution broth() {
        return broth;
    }

    public Phase phase() {
        return phase;
    }

    public boolean filterFitted() {
        return filter;
    }

    /** 料配齐了：水满、料够、滤布装上。 */
    public boolean charged() {
        return broth.waterMb() >= MedicineRules.BROTH_MB - 1e-6 && feed >= MedicineRules.FEED_PER_BATCH
                && salt >= MedicineRules.NUTRIENT_SALT_PER_BATCH && filter;
    }

    @Override
    protected boolean showsRunning() {
        return phase == Phase.GROWING;
    }

    // ---- 冷源

    /** 站在冷库里，或者两格内有冷源：冰、装着冰的冰窖、冷着的冷藏柜、正在出冷的盘管。停了机的、冰化完了的不算。 */
    public boolean coldStore() {
        if (level == null) return false;
        if (com.trtr.cold.ColdRooms.coldStore(level, worldPosition)) return true;
        int range = MedicineRules.COLD_RANGE;
        for (BlockPos pos : BlockPos.betweenClosed(worldPosition.offset(-range, -range, -range),
                worldPosition.offset(range, range, range))) {
            if (level.isLoaded(pos) && com.trtr.cold.ColdRooms.coldSource(level, pos)) return true;
        }
        return false;
    }

    /** 贴着罐身的水或淋着水的冷却塔，当冷却夹套用。 */
    public boolean waterJacket() {
        if (com.trtr.heat.CoolingTower.beside(level, worldPosition) != null) return true;
        BlockPos water = com.trtr.water.Waters.beside(level, worldPosition);
        return water != null && (!(level instanceof net.minecraft.server.level.ServerLevel server)
                || com.trtr.water.Waters.temperatureK(server, water) <= MedicineRules.GROW_K + 5);
    }

    // ---- 一秒

    @Override
    public void stepSecond() {
        double fire = Fires.underK(level, worldPosition);
        switch (phase) {
            case CHARGING -> {
                if (!charged() || Double.isNaN(fire) || fire < MedicineRules.STERILISE_K) {
                    seconds = 0;
                    if (Double.isNaN(fire)) cool();
                    return;
                }
                broth = broth.atTemperature(Fires.warm(level, worldPosition, broth.temperatureK(), com.trtr.chem.Mixture.empty(Heat.AMBIENT_K),
                        Fires.BODY_J_PER_K + com.trtr.process.Solutions.heatCapacity(broth), MedicineRules.STERILISE_K));
                if (broth.temperatureK() < MedicineRules.STERILISE_K - 1) return; // the whole tank has to be at the boil before the minute counts
                if (++seconds >= MedicineRules.STERILISE_SECONDS) {
                    phase = Phase.STERILE;
                    seconds = 0;
                    sound(SoundEvents.FIRE_EXTINGUISH, 0.8F);
                }
            }
            case STERILE -> {
                if (!Double.isNaN(fire) && fire >= MedicineRules.STERILISE_K) {
                    broth = broth.atTemperature(Fires.warm(level, worldPosition, broth.temperatureK(), com.trtr.chem.Mixture.empty(Heat.AMBIENT_K),
                            Fires.BODY_J_PER_K + com.trtr.process.Solutions.heatCapacity(broth), MedicineRules.STERILISE_K));
                } else {
                    cool();
                }
            }
            case GROWING -> grow(fire);
            default -> {
            }
        }
    }

    private void cool() {
        boolean cold = coldStore();
        double capacity = Fires.BODY_J_PER_K + com.trtr.process.Solutions.heatCapacity(broth);
        // 旁边有冷源时再热的天也凉得到能接种的温度；没有冷源就只能凉到气温，盛夏的中午要等到傍晚。
        double floor = cold ? Math.min(Heat.AMBIENT_K, Atmosphere.liquorK(level, worldPosition)) : Atmosphere.liquorK(level, worldPosition);
        double kelvin = Fires.cool(level, worldPosition, broth.temperatureK(), capacity, MedicineRules.SHELL_W_PER_K + (cold ? MedicineRules.JACKET_W_PER_K : 0), floor);
        if (!cold && level instanceof net.minecraft.server.level.ServerLevel server) kelvin -= com.trtr.heat.WasteHeat.chill(server, worldPosition, kelvin, capacity, MedicineRules.JACKET_W_PER_K) / capacity;
        broth = broth.atTemperature(Math.max(floor, kelvin));
    }

    /**
     * 长菌：罐里的霉和杂菌按 {@link Culture} 同一条规律各按温度长，分同一罐养料。
     * 冷源把罐压在霉最适的温度上，霉跑在前头；罐一热，杂菌（最适是人的体温）长得更快，先占满罐子，这一炉就废了。
     * 所以"要冷"不是一条单独的规矩，是两种菌在赛跑。
     */
    private void grow(double fire) {
        boolean cold = coldStore();
        if (!Double.isNaN(fire)) {
            // 底下再生火就是煮：霉烫死了，剩下的是一罐熟汤。
            spoil();
            return;
        }
        double capacity = Fires.BODY_J_PER_K + com.trtr.process.Solutions.heatCapacity(broth);
        double around = Atmosphere.liquorK(level, worldPosition);
        double kelvin = broth.temperatureK() + MedicineRules.METABOLIC_WATTS / capacity;
        if (cold) {
            warmSeconds = 0;
            // 冷库夹套走冷盐水、罐壁对空气散热：两者一起把代谢热拉在最适温区。
            double shell = Fires.cool(level, worldPosition, kelvin, capacity, MedicineRules.SHELL_W_PER_K, around);
            double jacket = Fires.cool(level, worldPosition, kelvin, capacity, MedicineRules.JACKET_W_PER_K, MedicineRules.COLD_JACKET_K);
            kelvin = kelvin - (kelvin - shell) - (kelvin - jacket);
        } else {
            kelvin = Fires.cool(level, worldPosition, kelvin, capacity, MedicineRules.SHELL_W_PER_K, around);
            double chilled = level instanceof ServerLevel server
                    ? com.trtr.heat.WasteHeat.chill(server, worldPosition, kelvin, capacity, MedicineRules.JACKET_W_PER_K) : 0;
            kelvin -= chilled / capacity;
            warmSeconds = chilled > 0 ? 0 : warmSeconds + 1;
        }
        broth = broth.atTemperature(kelvin);
        // 超过霉长得动的最高温度，霉就烫死了，罐里剩下的全是杂菌：这一炉废了。
        if (broth.temperatureK() >= MedicineRules.MOULD.maxK()) {
            spoil();
            return;
        }
        seconds++;
        batch = Culture.step(batch, MedicineRules.BROTH, broth.temperatureK(), 1 / MedicineRules.SECONDS_PER_HOUR);
        if (batch.spoiled()) spoil();
        else if (batch.finished()) finish();
    }

    /** 烧熟了：霉死了，长出来的也水解掉，只剩一罐酸汤。 */
    private void spoil() {
        phase = Phase.SPOILED;
        seconds = 0;
        warmSeconds = 0;
        broth = broth.withSolutes(broth.solutes().filter(substance -> !substance.equals(PharmaSubstances.PENICILLIN)));
        sound(SoundEvents.BREWING_STAND_BREW, 0.6F);
    }

    /**
     * 一炉长完：按 {@link PharmaReactions#PENICILLIN_FERMENTATION} 把该进药的那份淀粉变成青霉素，
     * 其余的按 {@link PharmaReactions#STARCH_RESPIRATION} 被霉自己烧掉。二氧化碳从罐顶排走。
     */
    private void finish() {
        double temperature = MedicineRules.GROW_K;
        Mixture solutes = broth.solutes();
        double starch = solutes.amountOf(PharmaSubstances.STARCH);
        // 罐里不是只有霉：杂菌占去的那一份糖也烧掉了，只是不出药。霉占了几成，药就出几成。
        double share = batch == null ? 1 : Math.min(1, Math.pow(10, batch.good() - Culture.FULL));
        double fermented = starch * MedicineRules.PENICILLIN_SHARE * share;
        double nitrogen = Math.min(solutes.amountOf(ChemWorksSubstances.AMMONIUM_SULFATE), fermented / 4);
        fermented = Math.min(fermented, nitrogen * 4);
        Mixture brew = Mixture.of(temperature, PharmaSubstances.STARCH, fermented)
                .plus(ChemWorksSubstances.AMMONIUM_SULFATE, nitrogen)
                .plus(TRTRSubstances.OXYGEN, fermented * 11 / 8);
        brew = PharmaReactions.PENICILLIN_FERMENTATION.solve(brew).output();
        double burnt = starch - fermented;
        Mixture respired = Mixture.of(temperature, PharmaSubstances.STARCH, burnt)
                .plus(TRTRSubstances.OXYGEN, burnt * 6);
        respired = PharmaReactions.STARCH_RESPIRATION.solve(respired).output();
        Mixture made = solutes.plus(PharmaSubstances.STARCH, -starch)
                .plus(ChemWorksSubstances.AMMONIUM_SULFATE, -nitrogen).plusAll(brew).plusAll(respired);
        double water = made.amountOf(TRTRSubstances.WATER) * Solution.WATER_MOLAR_MASS;
        double carbonDioxide = made.amountOf(TRTRSubstances.CARBON_DIOXIDE);
        made = made.filter(substance -> !substance.equals(TRTRSubstances.WATER)
                && !substance.equals(TRTRSubstances.CARBON_DIOXIDE) && !substance.equals(TRTRSubstances.OXYGEN));
        broth = Solution.of(broth.waterMb() + water, made, temperature);
        if (level instanceof ServerLevel server && carbonDioxide > 0) {
            Atmosphere.releaseUp(server, worldPosition, Mixture.of(temperature, TRTRSubstances.CARBON_DIOXIDE, carbonDioxide));
        }
        phase = Phase.DONE;
        seconds = 0;
        filter = false; // 滤筒一炉一换
        sound(SoundEvents.BREWING_STAND_BREW, 1.3F);
    }

    // ---- 右键

    /** 能当霉种的：霉种本身，或者长了霉的坏食物。 */
    public static boolean seedStock(ItemStack stack, net.minecraft.world.level.Level level) {
        return stack.is(PharmaModule.MOULD_CULTURE.get()) || Perishables.spoiled(stack, level);
    }

    @Override
    public boolean wants(ItemStack held) {
        if (level == null || held.isEmpty()) return false;
        if (held.is(PharmaModule.FEED) && phase == Phase.CHARGING && feed < MedicineRules.FEED_PER_BATCH) return true;
        if (held.is(com.trtr.life.LifeModule.AMMONIUM_SULFATE.get()) && phase == Phase.CHARGING
                && salt < MedicineRules.NUTRIENT_SALT_PER_BATCH) return true;
        if (held.is(com.trtr.fluid.FluidModule.FILTER_CLOTH.get()) && !filter) return true;
        if (held.is(com.trtr.knowledge.KnowledgeModule.SAMPLE_TAG.get()) && !labelled) return true;
        if (seedStock(held, level) && phase == Phase.STERILE && broth.temperatureK() <= MedicineRules.SEED_K) return true;
        if (isContainer(held) && phase == Phase.CHARGING && held(held).waterMb() > 0) return true;
        return isContainer(held) && held(held).isEmpty() && broth.waterMb() > 0;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (level == null) return;
        if (held.is(com.trtr.fluid.FluidModule.FILTER_CLOTH.get()) && !filter) {
            filter = true;
            held.consume(1, player);
            sound(SoundEvents.WOOL_PLACE, 1.0F);
            return;
        }
        if (phase == Phase.CHARGING && held.is(PharmaModule.FEED) && feed < MedicineRules.FEED_PER_BATCH) {
            int taken = Math.min(MedicineRules.FEED_PER_BATCH - feed, held.getCount());
            feed += taken;
            held.consume(taken, player);
            broth = broth.plusSolute(PharmaSubstances.STARCH, taken * MedicineRules.STARCH_MOL_PER_FEED);
            sound(SoundEvents.SAND_PLACE, 1.1F);
            return;
        }
        if (phase == Phase.CHARGING && held.is(com.trtr.life.LifeModule.AMMONIUM_SULFATE.get())
                && salt < MedicineRules.NUTRIENT_SALT_PER_BATCH) {
            Mixture one = solidsOf(held.copyWithCount(1));
            salt++;
            held.consume(1, player);
            broth = broth.withSolutes(broth.solutes().plusAll(one));
            sound(SoundEvents.SAND_PLACE, 1.3F);
            return;
        }
        if (held.is(com.trtr.knowledge.KnowledgeModule.SAMPLE_TAG.get()) && !labelled) {
            labelled = true;
            held.consume(1, player);
            sound(SoundEvents.ITEM_FRAME_ADD_ITEM, 1.0F);
            return;
        }
        if (seedStock(held, level) && phase == Phase.STERILE && broth.temperatureK() <= MedicineRules.SEED_K) {
            phase = Phase.GROWING;
            seconds = 0;
            warmSeconds = 0;
            number++;
            started = level.getDayTime();
            // 灭过菌的罐里什么都没有；霉种是一碟纯的，拿长了霉的坏食物顶替就把一身杂菌也带进来了。
            boolean clean = held.is(PharmaModule.MOULD_CULTURE.get());
            batch = new Culture.Batch(Culture.PITCHED, clean && filter ? Culture.SCALDED : clean ? Culture.WILD : Culture.DIRTY, 0);
            held.consume(1, player);
            sound(SoundEvents.COMPOSTER_FILL_SUCCESS, 1.2F);
            return;
        }
        if (!isContainer(held)) return;
        Solution content = held(held);
        if (phase == Phase.CHARGING && content.waterMb() > 0) {
            double room = Math.max(0, MedicineRules.BROTH_MB - broth.waterMb());
            double poured = Math.min(room, content.waterMb());
            if (poured <= 0) return;
            broth = broth.withWater(broth.waterMb() + poured).atTemperature(Heat.AMBIENT_K);
            afterPouring(player, hand, held, content, poured);
            sound(SoundEvents.BUCKET_EMPTY, 1.0F);
            return;
        }
        if (content.isEmpty() && broth.waterMb() > 0) {
            double capacity = FluidItems.capacity(held.copyWithCount(1));
            Solution scooped = broth.portion(capacity > 0 ? capacity : 1000);
            broth = broth.portion(Math.max(0, broth.volumeMb() - scooped.volumeMb()));
            afterScooping(player, hand, held, scooped);
            if (broth.waterMb() <= 0) reset();
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (phase == Phase.DONE && level != null) {
            // 长好了的罐里挂着菌丝：刮一碟下来当下一炉的霉种。贴了签的，这一碟系着这口罐、这一批。
            give(player, stamped(new ItemStack(PharmaModule.MOULD_CULTURE.get())));
            phase = Phase.CHARGING;
            sound(SoundEvents.COMPOSTER_FILL_SUCCESS, 0.9F);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    private void reset() {
        broth = Solution.EMPTY;
        feed = 0;
        salt = 0;
        phase = Phase.CHARGING;
        seconds = 0;
        warmSeconds = 0;
        batch = null;
        labelled = false;
    }

    /**
     * 从罐里拿走的一件：贴了签的系上这口罐、这一批的签，病了查得回去（{@code KnowledgeModule.SAMPLED}）。
     * 液体沿管子流走就混成一堆，来历留不住——那是物质那本账的规矩（docs/057），不在这里补。
     */
    private ItemStack stamped(ItemStack stack) {
        if (labelled && level != null) {
            stack.set(com.trtr.knowledge.KnowledgeModule.SAMPLED.get(), new com.trtr.process.NotebookData.Stamp(
                    started, level.dimension().location().toString(), worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    "block.trtr.fermenter", number));
        }
        return stack;
    }

    // ---- 管路：水从管子进来，长好的培养液从管子出去

    @Override
    public double freeMb() {
        return phase == Phase.CHARGING ? Math.max(0, MedicineRules.BROTH_MB - broth.waterMb()) : 0;
    }

    @Override
    public double fill(Solution incoming) {
        if (phase != Phase.CHARGING || !com.trtr.process.WaterQuality.fresh(incoming)) return 0;
        double poured = Math.min(freeMb(), incoming.waterMb());
        if (poured <= 0) return 0;
        broth = broth.withWater(broth.waterMb() + poured).atTemperature(Heat.AMBIENT_K);
        setChanged();
        return poured;
    }

    @Override
    public double outflowMb() {
        return phase == Phase.DONE ? broth.volumeMb() : 0;
    }

    @Override
    public Solution peek(double milliBuckets) {
        double volume = broth.volumeMb();
        if (phase != Phase.DONE || volume <= 0) return Solution.EMPTY;
        return broth.scaled(Math.min(1, milliBuckets / volume));
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = peek(milliBuckets);
        if (taken.isEmpty()) return Solution.EMPTY;
        broth = broth.portion(Math.max(0, broth.volumeMb() - taken.volumeMb()));
        if (broth.waterMb() <= 0) reset();
        setChanged();
        return taken;
    }

    @Override
    public Component status() {
        int left = switch (phase) {
            case CHARGING -> charged() ? MedicineRules.STERILISE_SECONDS - seconds : 0;
            case GROWING -> (int) Math.round(Math.max(0, 1 - (batch == null ? 0 : batch.done())) * MedicineRules.GROW_SECONDS);
            default -> 0;
        };
        return Component.translatable("message.trtr.fermenter.status",
                Component.translatable("message.trtr.fermenter." + phase.key()),
                String.format(Locale.ROOT, "%.0f", broth.waterMb()),
                com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, broth.temperatureK(), 200),
                Component.translatable("message.trtr.fermenter.cooling." + cooling()),
                feed + "/" + MedicineRules.FEED_PER_BATCH, salt + "/" + MedicineRules.NUTRIENT_SALT_PER_BATCH,
                Component.translatable("message.trtr.fermenter." + (filter ? "filter_on" : "filter_off")), left);
    }

    private String cooling() {
        return coldStore() ? "cold_store" : waterJacket() ? "water" : "none";
    }

    @Override
    public void dropContents() {
        // 拆罐子，一罐料液就泼了；料和滤布还拿得回来。
        for (int left = feed; left > 0; left -= 64) {
            drop(new ItemStack(com.trtr.life.LifeModule.FLOUR.get(), Math.min(64, left)));
        }
        for (int left = salt; left > 0; left -= 64) {
            drop(new ItemStack(com.trtr.life.LifeModule.AMMONIUM_SULFATE.get(), Math.min(64, left)));
        }
        if (filter) drop(new ItemStack(com.trtr.fluid.FluidModule.FILTER_CLOTH.get()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("broth", writeSolution(broth));
        tag.putInt("feed", feed);
        tag.putInt("salt", salt);
        tag.putBoolean("filter", filter);
        tag.putString("phase", phase.name());
        tag.putInt("seconds", seconds);
        tag.putInt("warm", warmSeconds);
        tag.putBoolean("labelled", labelled);
        tag.putInt("number", number);
        tag.putLong("started", started);
        if (batch != null) {
            tag.putDouble("good", batch.good());
            tag.putDouble("bad", batch.bad());
            tag.putDouble("done", batch.done());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        broth = readSolution(tag.getCompound("broth"));
        feed = tag.getInt("feed");
        salt = tag.getInt("salt");
        filter = tag.getBoolean("filter");
        phase = tag.contains("phase") ? Phase.valueOf(tag.getString("phase")) : Phase.CHARGING;
        seconds = tag.getInt("seconds");
        warmSeconds = tag.getInt("warm");
        labelled = tag.getBoolean("labelled");
        number = tag.getInt("number");
        started = tag.getLong("started");
        // 旧存档里长到一半的罐子没有菌数：按接了种、还没长起来算，接着长。
        batch = tag.contains("good") ? new Culture.Batch(tag.getDouble("good"), tag.getDouble("bad"), tag.getDouble("done"))
                : phase == Phase.GROWING ? new Culture.Batch(Culture.PITCHED, Culture.SCALDED, 0) : null;
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return broth.isEmpty() ? Double.NaN : broth.temperatureK();
    }
}
