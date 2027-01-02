package com.trtr.ironworks;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.knowledge.Milestones;
import com.trtr.life.LifeModule;
import com.trtr.multiblock.Cell;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.CastIron;
import com.trtr.process.ColdCharge;
import com.trtr.process.Steelmaking;
import com.trtr.process.Steelmaking.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 转炉（docs/014）：梨形炉，底吹空气。铁水从鼓风炉的砂沟流进来（转炉挨着砂沟或出铁口），活塞鼓风机对着它吹。
 * 酸性转炉是硅砖衬，碱性转炉是白云石衬，要先加石灰；看火焰（空手右键）判断终点，停风后空手出钢。
 * 吹完加镜铁回碳脱氧。出的钢是带成分的铁条，渣是炉渣，碱性炉的磷渣是托马斯磷肥。
 */
public class ConverterBlockEntity extends BlockEntity implements HotMetalReceiver, Device, com.trtr.measure.Heated, com.trtr.steel.SteelBath, com.trtr.upkeep.Serviced {
    public static final double CAPACITY_FE_MOL = Steelmaking.CONVERTER_INGOTS * Steelmaking.INGOT_FE_MOL;
    private static final int BLAST_HOLD_TICKS = 30;

    private Mixture bath = Mixture.empty(Steelmaking.CHARGE_K);
    private Mixture charged = Mixture.empty(Steelmaking.CHARGE_K);
    private double liningWear;
    private int blownSeconds;
    private long blastTick = Long.MIN_VALUE / 2; // halved: a difference from it must not run over
    /** 冷铁料（docs/014 冷料重熔）：还没化的生铁、一起装的焦炭、熔池为化冷料亏欠的温度、凝死的炉子。 */
    private Mixture solid = Mixture.empty(Heat.AMBIENT_K);
    private Mixture coke = Mixture.empty(Heat.AMBIENT_K);
    private double chillK;
    private boolean frozen;

    public ConverterBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.CONVERTER_ENTITY.get(), pos, state);
    }

    public Cell.Lining lining() {
        return getBlockState().is(IronworksModule.BASIC_CONVERTER.get()) ? Cell.Lining.BASIC : Cell.Lining.ACIDIC;
    }

    /** 离凝固点不到这么多度，铁水面上就开始结皮：再加冷料就要凝死了。 */
    private static final double SKIN_K = 60;

    @Override
    public Mixture bath() {
        return bath;
    }

    @Override
    public double bathK() {
        return temperature();
    }

    @Override
    public boolean fluid() {
        return hasCharge();
    }

    public boolean hasCharge() {
        return Steelmaking.ironMol(bath) > 1e-6;
    }

    public Phase phase() {
        return Steelmaking.phase(bath, lining(), temperature());
    }

    public int blownSeconds() {
        return blownSeconds;
    }

    public double liningLeft() {
        return Math.max(0, 1 - liningWear / Steelmaking.CONVERTER_LINING_MOL);
    }

    public boolean blowing() {
        return level != null && level.getGameTime() - blastTick <= BLAST_HOLD_TICKS;
    }

    public double temperature() {
        return hasCharge() ? Steelmaking.blowTemperature(charged, bath) - chillK : Atmosphere.ambientK(level, worldPosition);
    }

    /** 鼓风机对着它有没有活干：有铁水，或者有冷料和化它的焦炭；凝死的炉子吹不动。 */
    public boolean wantsBlast() {
        return !frozen && (hasCharge() || coldIronMol() > 1e-6 && cokeCarbonMol() > 1e-6);
    }

    /** 还没化的冷生铁，mol 铁。 */
    public double coldIronMol() {
        return Steelmaking.ironMol(solid);
    }

    /** 炉里还没烧的焦炭，mol C。 */
    public double cokeCarbonMol() {
        return coke.amountOf(TRTRSubstances.CARBON);
    }

    /** 冷料加多了，整炉凝死：吹不动，凉透后空手凿出来。 */
    public boolean frozen() {
        return frozen;
    }

    /** 装一份冷生铁、废钢（成分已把渗碳体拆开）：返回收下的铁量，mol。凝死的炉子不收；铁水加冷料不超过容量。 */
    public double chargeCold(Mixture pig) {
        double room = CAPACITY_FE_MOL - Steelmaking.ironMol(bath) - coldIronMol();
        double available = IronProperties.ironMol(pig);
        if (frozen || room <= 1e-6 || available <= 1e-6) {
            return 0;
        }
        double taken = Math.min(room, available);
        solid = solid.plusAll(CastIron.portion(pig, taken).atTemperature(Heat.AMBIENT_K));
        setChanged();
        return taken;
    }

    /** 装焦炭当化铁的燃料。 */
    public void chargeCoke(Mixture fuel) {
        coke = coke.plusAll(fuel.atTemperature(Heat.AMBIENT_K));
        setChanged();
    }

    /**
     * 化铁期的一秒：炉里有焦炭、又有冷料（或熔池还欠着温度）时，这一秒的风全烧焦炭，不吹炼。
     * 只有冷料、没有焦炭也没有铁水时风白吹。返回 true 表示这一秒已经用掉。
     */
    private boolean meltSecond(double ratio) {
        double cold = coldIronMol();
        double carbon = cokeCarbonMol();
        if (carbon <= 1e-6 || cold <= 1e-6 && chillK <= 1e-6) {
            return cold > 1e-6 && !hasCharge();
        }
        double liquid = Steelmaking.ironMol(bath);
        double oxygen = (liquid + cold) * Steelmaking.BLOW_O2_PER_FE * Math.max(0, Math.min(1, ratio));
        ColdCharge.Melt melt = ColdCharge.meltWithCoke(cold, carbon, oxygen);
        if (melt.carbonBurnt() <= 0) {
            return true;
        }
        double share = Math.min(1, melt.carbonBurnt() / carbon);
        Mixture ash = coke.scaled(share).filter(substance -> substance != TRTRSubstances.CARBON).atTemperature(Steelmaking.CHARGE_K);
        coke = share >= 1 - 1e-9 ? Mixture.empty(Heat.AMBIENT_K) : coke.scaled(1 - share);
        if (melt.ironMelted() > 0) {
            Mixture portion = CastIron.portion(solid, melt.ironMelted()).atTemperature(Steelmaking.CHARGE_K);
            solid = melt.ironMelted() >= cold - 1e-9 ? Mixture.empty(Heat.AMBIENT_K) : solid.scaled(1 - melt.ironMelted() / cold);
            bath = bath.plusAll(portion);
            charged = charged.plusAll(portion);
            chillK = ColdCharge.mixedChill(chillK, liquid, melt.ironMelted(), 0);
        }
        bath = bath.plusAll(ash);
        charged = charged.plusAll(ash);
        chillK = ColdCharge.reheated(chillK, Steelmaking.ironMol(bath), melt.spareKj());
        blastTick = level.getGameTime();
        DeviceBlock.setLit(level, worldPosition, true);
        setChanged();
        return true;
    }

    /** 吹炼的一秒之后：泡在铁水里的冷料化进去一些，热从熔池里出；炉温掉到凝固点以下就凝死。 */
    private void dissolveCold() {
        double cold = coldIronMol();
        double liquid = Steelmaking.ironMol(bath);
        ColdCharge.Dissolve step = ColdCharge.dissolve(cold, liquid, chillK);
        if (step.ironMelted() > 0) {
            Mixture portion = CastIron.portion(solid, step.ironMelted()).atTemperature(Steelmaking.CHARGE_K);
            solid = step.ironMelted() >= cold - 1e-9 ? Mixture.empty(Heat.AMBIENT_K) : solid.scaled(1 - step.ironMelted() / cold);
            bath = bath.plusAll(portion);
            charged = charged.plusAll(portion);
            chillK = step.chillK();
        }
        if (chillK > 0 && ColdCharge.frozen(bath, temperature())) {
            frozen = true;
            DeviceBlock.setLit(level, worldPosition, false);
        }
    }

    /** 凿出凝死的一炉：金属按生铁锭掉在炉前，渣另成几块；炉衬伤掉一截。返回锭数。 */
    public int digOut() {
        if (!frozen || level == null) return 0;
        BlockPos out = worldPosition.relative(getBlockState().getValue(DeviceBlock.FACING));
        Mixture metal = IronProperties.metalPart(bath).plusAll(solid);
        int ingots = 0;
        for (ItemStack pigs : IronworksModule.pigs(metal)) {
            ingots += pigs.getCount();
            throwOut(out, pigs);
        }
        IronworksModule.slagPieces(bath.filter(IronProperties::isSlag), Heat.AMBIENT_K, level, worldPosition).forEach(stack -> throwOut(out, stack));
        bath = Mixture.empty(Steelmaking.CHARGE_K);
        charged = bath;
        solid = Mixture.empty(Heat.AMBIENT_K);
        coke = solid;
        chillK = 0;
        frozen = false;
        blownSeconds = 0;
        liningWear += ColdCharge.SKULL_LINING_DAMAGE * Steelmaking.CONVERTER_LINING_MOL;
        setChanged();
        if (liningWear >= Steelmaking.CONVERTER_LINING_MOL) {
            level.destroyBlock(worldPosition, false);
        }
        return ingots;
    }

    /** 兑铁水：返回收下的铁量，mol。吹过的炉子要先出钢才能再兑。 */
    public double accept(Mixture hotMetal) {
        double room = CAPACITY_FE_MOL - Steelmaking.ironMol(bath) - coldIronMol();
        double available = IronProperties.ironMol(hotMetal);
        if (blownSeconds > 0 || frozen || room <= 1e-6 || available <= 1e-6) {
            return 0;
        }
        double taken = Math.min(room, available);
        Mixture portion = IronworksModule.freeCarbon(CastIron.portion(hotMetal, taken)).atTemperature(Steelmaking.CHARGE_K);
        chillK = ColdCharge.mixedChill(chillK, Steelmaking.ironMol(bath), taken, 0);
        bath = bath.plusAll(portion);
        charged = charged.plusAll(portion);
        setChanged();
        return taken;
    }

    /** 鼓风机吹一秒。 */
    public void blow(double ratio) {
        if (level == null || frozen || meltSecond(ratio)) return;
        if (!hasCharge()) return;
        blastTick = level.getGameTime();
        Mixture before = bath;
        Phase was = phase();
        bath = com.trtr.steel.Scrap.fume(level, worldPosition, Steelmaking.blowSecond(bath, lining(), Steelmaking.blowOxygen(bath, ratio), temperature()));
        blownSeconds++;
        liningWear += Steelmaking.liningAttack(bath, lining(), before) * 1000 / Math.max(1, Steelmaking.ironMol(bath));
        DeviceBlock.setLit(level, worldPosition, true);
        Phase now = phase();
        if (now != was && level instanceof ServerLevel server) {
            if (now == Phase.END) Milestones.awardNear(server, worldPosition, 16, "steam/ninety_seconds");
            if (was == Phase.AFTERBLOW && now != Phase.AFTERBLOW) Milestones.awardNear(server, worldPosition, 16, "steam/phosphorus");
        }
        if (liningWear >= Steelmaking.CONVERTER_LINING_MOL) {
            breakOut();
            setChanged();
            return;
        }
        dissolveCold();
        setChanged();
    }

    private void throwOut(BlockPos out, ItemStack stack) {
        Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5, stack);
    }

    /** 炉衬吃穿：钢水漏到地上凝成一摊碎铁，转炉报废。 */
    private void breakOut() {
        double kelvin = temperature();
        IronworksModule.skulls(IronProperties.metalPart(bath).plusAll(solid))
                .forEach(stack -> throwOut(worldPosition, com.trtr.forge.Workpieces.hot(stack, Math.min(kelvin, 1500), level, worldPosition)));
        IronworksModule.slagPieces(bath.filter(IronProperties::isSlag), kelvin, level, worldPosition).forEach(stack -> throwOut(worldPosition, stack));
        bath = Mixture.empty(Steelmaking.CHARGE_K);
        charged = bath;
        solid = Mixture.empty(Heat.AMBIENT_K);
        coke = solid;
        level.destroyBlock(worldPosition, false);
    }

    /** 出钢：炉口前面（或者低一格）有钢包就倒进包里，装不下的和没有包的浇成钢锭，和渣一起落在转炉前面。返回钢锭根数。 */
    public int pour() {
        if (!hasCharge() || frozen || level == null) return 0;
        BlockPos out = worldPosition.relative(getBlockState().getValue(DeviceBlock.FACING));
        dropCold(out);
        double skull = ColdCharge.skullShare(bath, temperature());
        Mixture whole = Steelmaking.steel(bath);
        Mixture steel = com.trtr.steel.Tapping.into(level, java.util.List.of(out, out.below()), whole.scaled(1 - skull), temperature());
        Mixture slag = Steelmaking.slag(bath);
        int bars = 0;
        for (ItemStack stack : IronworksModule.steelBars(steel, 1500, level.getGameTime(), Atmosphere.ambientK(level, worldPosition))) {
            if (com.trtr.forge.Workpieces.isBar(stack)) bars += stack.getCount();
            throwOut(out, stack);
        }
        int phosphate = Steelmaking.thomasPhosphate(slag);
        for (int left = phosphate; left > 0; left -= 64) {
            Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5,
                    new ItemStack(LifeModule.THOMAS_PHOSPHATE.get(), Math.min(64, left)));
        }
        Mixture rest = slag.plus(com.trtr.chem.IronworksChemistry.TRICALCIUM_PHOSPHATE, -phosphate * Steelmaking.PHOSPHATE_PER_FERTILIZER);
        double kelvin = temperature();
        for (ItemStack lump : IronworksModule.slagPieces(rest, kelvin, level, worldPosition)) {
            if (Steelmaking.isVanadiumSlag(rest)) {
                lump = com.trtr.forge.Workpieces.hot(Compositions.with(com.trtr.chemworks.ChemWorksModule.VANADIUM_SLAG.get(), Compositions.of(lump))
                        .copyWithCount(lump.getCount()), kelvin, level, worldPosition);
            }
            throwOut(out, lump);
        }
        bath = Mixture.empty(Steelmaking.CHARGE_K);
        charged = bath;
        // 凝在炉壁上的钢留给下一炉，和冷料一样化进铁水。
        solid = skull > 0 ? IronProperties.metalPart(whole).scaled(skull).atTemperature(Heat.AMBIENT_K) : Mixture.empty(Heat.AMBIENT_K);
        blownSeconds = 0;
        chillK = 0;
        DeviceBlock.setLit(level, worldPosition, false);
        setChanged();
        return bars;
    }

    /** 没化完的冷生铁和没烧的焦炭原样倒出来。 */
    private void dropCold(BlockPos out) {
        IronworksModule.pigs(solid).forEach(stack -> throwOut(out, stack));
        if (cokeCarbonMol() > 1e-3) {
            int lumps = Math.max(1, (int) Math.floor(cokeCarbonMol() / com.trtr.process.Coking.COKE_CARBON_MOL + 1e-9));
            ItemStack lump = Compositions.ingot(IronworksModule.COKE.get(), coke.scaled(1.0 / lumps));
            for (int left = lumps; left > 0; left -= 64) throwOut(out, lump.copyWithCount(Math.min(64, left)));
        }
        solid = Mixture.empty(Heat.AMBIENT_K);
        coke = solid;
    }

    private static double limeMol(ItemStack stack) {
        if (IronworksModule.isPig(stack) || IronworksModule.isCoke(stack)) return 0;
        Mixture mixture = Compositions.of(stack);
        return BlastFurnaceRules.ironMol(mixture) > 0 ? 0 : mixture.amountOf(TRTRSubstances.CALCIUM_OXIDE);
    }

    /** 补炉的砖：酸性炉用硅砖，碱性炉用白云石砖。 */
    private boolean isLiningBrick(ItemStack held) {
        return held.is(lining() == Cell.Lining.BASIC ? IronworksModule.DOLOMITE_BRICK.get() : IronworksModule.SILICA_BRICK.get());
    }

    /** 空炉子，凉着，把吃薄的地方一块块补上。补多少看砖有多重（硅石、白云石都按 60 g 一 mol 砖算）。返回用掉几块。 */
    private int patch(ItemStack bricks) {
        double each = com.trtr.component.Weights.kgEach(bricks) * 1000 / 60;
        int used = 0;
        while (used < bricks.getCount() && liningWear > 0.5 * each) {
            liningWear = Math.max(0, liningWear - each);
            used++;
        }
        return used;
    }

    /** 炉衬吃掉一半就补，别等它穿。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        if (liningLeft() > 0.5) return null;
        ItemStack brick = new ItemStack(lining() == Cell.Lining.BASIC ? IronworksModule.DOLOMITE_BRICK.get() : IronworksModule.SILICA_BRICK.get());
        int count = (int) Math.clamp(Math.ceil(liningWear / (com.trtr.component.Weights.kgEach(brick) * 1000 / 60)), 1, brick.getMaxStackSize());
        return com.trtr.upkeep.Fault.of(this, "lining", "line", liningLeft() < 0.2 ? com.trtr.upkeep.Fault.Urgency.BAD : com.trtr.upkeep.Fault.Urgency.SOON,
                hasCharge() || blowing() ? com.trtr.upkeep.Fault.First.DRAIN : com.trtr.upkeep.Fault.First.NOTHING, 1000,
                java.util.List.of(new com.trtr.upkeep.Fault.Spare(this::isLiningBrick, brick, count)), who -> who.click(worldPosition, this::isLiningBrick));
    }

    @Override
    public boolean wants(ItemStack held) {
        return isLiningBrick(held) || held.is(IronworksModule.SAMPLING_SPOON.get()) || held.is(IronworksModule.SPIEGELEISEN.get()) || limeMol(held) > 0
                || IronworksModule.isCoke(held) || com.trtr.steel.Scrap.ironCharge(held) != null || com.trtr.steel.Scrap.refusal(held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (frozen) {
            player.displayClientMessage(status(), true);
            return;
        }
        if (isLiningBrick(held)) {
            if (hasCharge() || blowing()) {
                player.displayClientMessage(Component.translatable("message.trtr.converter.patch_empty"), true);
                return;
            }
            int used = patch(held);
            held.consume(used, player);
            if (used > 0) level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.STONE_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 0.9F);
            setChanged();
            player.displayClientMessage(status(), true);
            return;
        }
        if (held.is(IronworksModule.SAMPLING_SPOON.get())) {
            if (!blowing()) bath = Samples.scoop(player, this, bath, hasCharge());
            else player.displayClientMessage(Component.translatable("message.trtr.sample.blowing"), true);
            setChanged();
            return;
        }
        Component refusal = com.trtr.steel.Scrap.refusal(held);
        if (refusal != null) {
            player.displayClientMessage(refusal, true);
            return;
        }
        Mixture each = held.is(IronworksModule.SPIEGELEISEN.get()) ? null : com.trtr.steel.Scrap.ironCharge(held);
        if (each != null) {
            // cold pig, or scrap to keep a hot blow down: as many of the stack as there is room for
            int taken = 0;
            while (taken < held.getCount()
                    && CAPACITY_FE_MOL - Steelmaking.ironMol(bath) - coldIronMol() >= IronProperties.ironMol(each) - 1e-6
                    && chargeCold(each) > 0) {
                taken++;
            }
            held.consume(taken, player);
        } else if (IronworksModule.isCoke(held)) {
            chargeCoke(Compositions.of(held).scaled(held.getCount()));
            held.consume(held.getCount(), player);
        } else if (held.is(IronworksModule.SPIEGELEISEN.get())) {
            if (hasCharge()) {
                bath = Steelmaking.recarburise(bath, IronworksModule.freeCarbon(Compositions.of(held)));
                held.consume(1, player);
            }
        } else {
            // lime may go in before the iron: the whole stack at once
            bath = bath.plus(TRTRSubstances.CALCIUM_OXIDE, limeMol(held) * held.getCount());
            held.consume(held.getCount(), player);
        }
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (frozen) {
            int ingots = digOut();
            player.displayClientMessage(Component.translatable("message.trtr.converter.dug_out", ingots), true);
            return;
        }
        if (hasCharge() && !blowing() && blownSeconds > 0) {
            int bars = pour();
            player.displayClientMessage(coldIronMol() > 1e-6 ? Component.translatable("message.trtr.converter.skull", bars,
                    String.format(Locale.ROOT, "%.1f", coldIronMol() / Steelmaking.INGOT_FE_MOL))
                    : bars == 0 ? Component.translatable("message.trtr.converter.in_ladle") : Component.translatable("message.trtr.converter.poured", bars), true);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    public Component status() {
        if (frozen) {
            return Component.translatable("message.trtr.converter.frozen",
                    String.format(Locale.ROOT, "%.0f", (Steelmaking.ironMol(bath) + coldIronMol()) / Steelmaking.INGOT_FE_MOL));
        }
        if (coldIronMol() > 1e-6 || cokeCarbonMol() > 1e-6) {
            return Component.translatable("message.trtr.converter.cold",
                    String.format(Locale.ROOT, "%.0f", Steelmaking.ironMol(bath) / Steelmaking.INGOT_FE_MOL),
                    String.format(Locale.ROOT, "%.0f", coldIronMol() / Steelmaking.INGOT_FE_MOL),
                    String.format(Locale.ROOT, "%.0f", cokeCarbonMol() / com.trtr.process.Coking.COKE_CARBON_MOL),
                    !hasCharge() ? "-" : com.trtr.knowledge.Senses.heat(this, temperature()),
                    !hasCharge() ? "-" : Component.translatable("message.trtr.converter.bath."
                            + (temperature() < ColdCharge.freezingK(bath) + SKIN_K ? "skinning" : "fluid")),
                    (int) Math.round(liningLeft() * 100));
        }
        if (!hasCharge()) {
            return Component.translatable("message.trtr.converter.empty", (int) Math.round(liningLeft() * 100));
        }
        Component plain = Component.translatable("message.trtr.converter.status",
                String.format(Locale.ROOT, "%.0f", Steelmaking.ironMol(bath) / Steelmaking.INGOT_FE_MOL),
                Component.translatable("message.trtr.converter.flame." + (blownSeconds == 0 ? "waiting" : phase().key())),
                blownSeconds, (int) Math.round(liningLeft() * 100));
        double limeNeeded = com.trtr.process.ThomasSlag.limeNeeded(bath);
        if (lining() != Cell.Lining.BASIC || limeNeeded <= 1e-6) {
            return plain;
        }
        // a basic vessel with phosphorus still in the iron: is there lime enough to hold it (docs/014 托马斯磷肥)
        return Component.empty().append(plain).append(" · ").append(Component.translatable("message.trtr.converter.lime",
                String.format(Locale.ROOT, "%.0f", bath.amountOf(TRTRSubstances.CALCIUM_OXIDE)),
                String.format(Locale.ROOT, "%.0f", limeNeeded),
                String.format(Locale.ROOT, "%.0f", com.trtr.process.ThomasSlag.phosphateFrom(bath, bath.amountOf(TRTRSubstances.CALCIUM_OXIDE)))));
    }

    @Override
    public void dropContents() {
        // molten charge is lost with the vessel; what never melted falls out
        if (level != null && (coldIronMol() > 1e-6 || cokeCarbonMol() > 1e-6)) {
            dropCold(worldPosition);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("bath", MixtureNbt.write(bath));
        tag.put("charged", MixtureNbt.write(charged));
        tag.putDouble("lining_wear", liningWear);
        tag.putInt("blown", blownSeconds);
        tag.put("solid", MixtureNbt.write(solid));
        tag.put("coke", MixtureNbt.write(coke));
        tag.putDouble("chill", chillK);
        tag.putBoolean("frozen", frozen);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bath = MixtureNbt.read(tag.getCompound("bath")).atTemperature(Steelmaking.CHARGE_K);
        charged = MixtureNbt.read(tag.getCompound("charged")).atTemperature(Steelmaking.CHARGE_K);
        liningWear = tag.getDouble("lining_wear");
        blownSeconds = tag.getInt("blown");
        solid = MixtureNbt.read(tag.getCompound("solid")).atTemperature(Heat.AMBIENT_K);
        coke = MixtureNbt.read(tag.getCompound("coke")).atTemperature(Heat.AMBIENT_K);
        chillK = tag.getDouble("chill");
        frozen = tag.getBoolean("frozen");
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature();
    }
}
