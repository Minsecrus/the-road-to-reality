package com.trtr.ironworks;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.knowledge.Milestones;
import com.trtr.life.LifeModule;
import com.trtr.multiblock.Cell;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.ColdCharge;
import com.trtr.process.ConverterBath;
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
    public static final double CAPACITY_FE_MOL = ConverterBath.CAPACITY_FE_MOL;
    private static final int BLAST_HOLD_TICKS = 30;

    /** 炉里的一切；每秒一步，试算（{@link com.trtr.process.SteelTrial}）走的也是它。 */
    private final ConverterBath inside = new ConverterBath();
    private long blastTick = Long.MIN_VALUE / 2; // halved: a difference from it must not run over
    /** 上一秒吹进来几成的风。 */
    private double blastRatio = 1;

    public ConverterBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.CONVERTER_ENTITY.get(), pos, state);
    }

    public Cell.Lining lining() {
        return getBlockState().is(IronworksModule.BASIC_CONVERTER.get()) ? Cell.Lining.BASIC : Cell.Lining.ACIDIC;
    }

    /** 离凝固点不到这么多度，铁水面上就开始结皮：再加冷料就要凝死了。 */
    private static final double SKIN_K = 60;

    /** 炉里的一切，别动它。 */
    public ConverterBath inside() {
        return inside;
    }

    @Override
    public Mixture bath() {
        return inside.bath();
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
        return inside.hasCharge();
    }

    public Phase phase() {
        return inside.phase(lining());
    }

    public int blownSeconds() {
        return inside.blown();
    }

    public double liningLeft() {
        return inside.liningLeft();
    }

    /** 上一秒吹进来几成的风；还没吹过是足风。 */
    public double blastRatio() {
        return blastRatio;
    }

    public boolean blowing() {
        return level != null && level.getGameTime() - blastTick <= BLAST_HOLD_TICKS;
    }

    public double temperature() {
        return hasCharge() ? inside.temperatureK() : Atmosphere.ambientK(level, worldPosition);
    }

    /** 鼓风机对着它有没有活干。 */
    public boolean wantsBlast() {
        return inside.wantsBlast();
    }

    /** 还没化的冷生铁，mol 铁。 */
    public double coldIronMol() {
        return inside.coldIronMol();
    }

    /** 炉里还没烧的焦炭，mol C。 */
    public double cokeCarbonMol() {
        return inside.cokeCarbonMol();
    }

    /** 冷料加多了，整炉凝死：吹不动，凉透后空手凿出来。 */
    public boolean frozen() {
        return inside.frozen();
    }

    /** 装一份冷生铁（成分已把渗碳体拆开）：返回收下的铁量，mol。 */
    public double chargeCold(Mixture pig) {
        double taken = inside.chargeCold(pig);
        if (taken > 0) setChanged();
        return taken;
    }

    /** 装焦炭当化铁的燃料。 */
    public void chargeCoke(Mixture fuel) {
        inside.chargeCoke(fuel);
        setChanged();
    }

    /** 凿出凝死的一炉：金属按生铁锭掉在炉前，渣另成几块；炉衬伤掉一截。返回锭数。 */
    public int digOut() {
        if (!frozen() || level == null) return 0;
        BlockPos out = worldPosition.relative(getBlockState().getValue(DeviceBlock.FACING));
        ConverterBath.Poured all = inside.dugOut();
        int ingots = 0;
        for (ItemStack pigs : IronworksModule.pigs(all.steel().plusAll(all.solid()))) {
            ingots += pigs.getCount();
            throwOut(out, pigs);
        }
        IronworksModule.slagPieces(all.slag(), Heat.AMBIENT_K, level, worldPosition).forEach(stack -> throwOut(out, stack));
        setChanged();
        if (inside.liningLeft() <= 0) level.destroyBlock(worldPosition, false);
        return ingots;
    }

    /** 兑铁水：返回收下的铁量，mol。吹过的炉子要先出钢才能再兑。 */
    public double accept(Mixture hotMetal) {
        double taken = inside.accept(IronworksModule.freeCarbon(hotMetal));
        if (taken > 0) setChanged();
        return taken;
    }

    /** 鼓风机吹一秒。 */
    public void blow(double ratio) {
        if (level == null) return;
        Phase was = phase();
        ConverterBath.Second second = inside.second(ratio, lining());
        if (second == ConverterBath.Second.IDLE || second == ConverterBath.Second.WASTED) return;
        blastTick = level.getGameTime();
        blastRatio = Math.clamp(ratio, 0, 1);
        com.trtr.steel.Scrap.smoke(level, worldPosition, inside.fumed());
        DeviceBlock.setLit(level, worldPosition, !frozen());
        Phase now = phase();
        if (second != ConverterBath.Second.MELTING && now != was && level instanceof ServerLevel server) {
            if (now == Phase.END) Milestones.awardNear(server, worldPosition, 16, "steam/ninety_seconds");
            if (was == Phase.AFTERBLOW && now != Phase.AFTERBLOW) Milestones.awardNear(server, worldPosition, 16, "steam/phosphorus");
        }
        if (second == ConverterBath.Second.THROUGH) breakOut();
        setChanged();
    }

    private void throwOut(BlockPos out, ItemStack stack) {
        Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5, stack);
    }

    /** 炉衬吃穿：钢水漏到地上凝成一摊碎铁，转炉报废。 */
    private void breakOut() {
        double kelvin = temperature();
        ConverterBath.Poured all = inside.dugOut();
        IronworksModule.skulls(all.steel().plusAll(all.solid()))
                .forEach(stack -> throwOut(worldPosition, com.trtr.forge.Workpieces.hot(stack, Math.min(kelvin, 1500), level, worldPosition)));
        IronworksModule.slagPieces(all.slag(), kelvin, level, worldPosition).forEach(stack -> throwOut(worldPosition, stack));
        level.destroyBlock(worldPosition, false);
    }

    /** 出钢：炉口前面（或者低一格）有钢包就倒进包里，装不下的和没有包的浇成钢锭，和渣一起落在转炉前面。返回钢锭根数。 */
    public int pour() {
        if (!hasCharge() || frozen() || level == null) return 0;
        BlockPos out = worldPosition.relative(getBlockState().getValue(DeviceBlock.FACING));
        ConverterBath.Poured all = inside.pour();
        dropCold(out, all.solid(), all.coke());
        double kelvin = all.kelvin();
        Mixture steel = com.trtr.steel.Tapping.into(level, ladlePlaces(), all.steel(), kelvin);
        Mixture slag = all.slag();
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
        for (ItemStack lump : IronworksModule.slagPieces(rest, kelvin, level, worldPosition)) {
            if (Steelmaking.isVanadiumSlag(rest)) {
                lump = com.trtr.forge.Workpieces.hot(Compositions.with(com.trtr.chemworks.ChemWorksModule.VANADIUM_SLAG.get(), Compositions.of(lump))
                        .copyWithCount(lump.getCount()), kelvin, level, worldPosition);
            }
            throwOut(out, lump);
        }
        DeviceBlock.setLit(level, worldPosition, false);
        setChanged();
        return bars;
    }

    /** 出钢时钢包放在哪几格接得住。 */
    public java.util.List<BlockPos> ladlePlaces() {
        BlockPos out = worldPosition.relative(getBlockState().getValue(DeviceBlock.FACING));
        return java.util.List.of(out, out.below());
    }

    /** 没化完的冷生铁和没烧的焦炭原样倒出来。 */
    private void dropCold(BlockPos out, Mixture solid, Mixture coke) {
        IronworksModule.pigs(solid).forEach(stack -> throwOut(out, stack));
        double carbon = coke.amountOf(TRTRSubstances.CARBON);
        if (carbon <= 1e-3) return;
        int lumps = Math.max(1, (int) Math.floor(carbon / com.trtr.process.Coking.COKE_CARBON_MOL + 1e-9));
        ItemStack lump = Compositions.ingot(IronworksModule.COKE.get(), coke.scaled(1.0 / lumps));
        for (int left = lumps; left > 0; left -= 64) throwOut(out, lump.copyWithCount(Math.min(64, left)));
    }

    /** 往炉里加这一摞：冷生铁、废钢装得下几件装几件，镜铁一块一块加，焦炭、石灰整摞倒。返回用掉几件。界面的试算先往抄出来的那份里加。 */
    public static int add(ConverterBath inside, ItemStack held) {
        if (inside.frozen() || com.trtr.steel.Scrap.refusal(held) != null) return 0;
        Mixture each = held.is(IronworksModule.SPIEGELEISEN.get()) ? null : com.trtr.steel.Scrap.ironCharge(held);
        if (each != null) { // cold pig, or scrap to keep a hot blow down
            int taken = 0;
            while (taken < held.getCount() && inside.room() >= IronProperties.ironMol(each) - 1e-6 && inside.chargeCold(each) > 0) taken++;
            return taken;
        }
        if (IronworksModule.isCoke(held)) {
            inside.chargeCoke(Compositions.of(held).scaled(held.getCount()));
            return held.getCount();
        }
        if (held.is(IronworksModule.SPIEGELEISEN.get())) {
            if (!inside.hasCharge()) return 0;
            inside.recarburise(IronworksModule.freeCarbon(Compositions.of(held)));
            return 1;
        }
        double lime = limeMol(held);
        if (lime <= 0) return 0;
        inside.addLime(lime * held.getCount()); // lime may go in before the iron: the whole stack at once
        return held.getCount();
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
        while (used < bricks.getCount() && inside.wear() > 0.5 * each) {
            inside.patch(each);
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
        int count = (int) Math.clamp(Math.ceil(inside.wear() / (com.trtr.component.Weights.kgEach(brick) * 1000 / 60)), 1, brick.getMaxStackSize());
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
        if (frozen()) {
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
            if (!blowing()) inside.setBath(Samples.scoop(player, this, bath(), hasCharge()));
            else player.displayClientMessage(Component.translatable("message.trtr.sample.blowing"), true);
            setChanged();
            return;
        }
        Component refusal = com.trtr.steel.Scrap.refusal(held);
        if (refusal != null) {
            player.displayClientMessage(refusal, true);
            return;
        }
        held.consume(add(inside, held), player);
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!player.isShiftKeyDown() && com.trtr.scene.BathMenu.open(player, this)) return;
        empty(player);
    }

    /** 出钢；凝死的是凿出来。 */
    public void empty(Player player) {
        if (frozen()) {
            int ingots = digOut();
            player.displayClientMessage(Component.translatable("message.trtr.converter.dug_out", ingots), true);
            return;
        }
        if (canPour()) {
            int bars = pour();
            player.displayClientMessage(coldIronMol() > 1e-6 ? Component.translatable("message.trtr.converter.skull", bars,
                    String.format(Locale.ROOT, "%.1f", coldIronMol() / Steelmaking.INGOT_FE_MOL))
                    : bars == 0 ? Component.translatable("message.trtr.converter.in_ladle") : Component.translatable("message.trtr.converter.poured", bars), true);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    /** 停了风、吹过的才倒得出钢。 */
    public boolean canPour() {
        return hasCharge() && !frozen() && !blowing() && blownSeconds() > 0;
    }

    public Component status() {
        Mixture bath = bath();
        if (frozen()) {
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
                Component.translatable("message.trtr.converter.flame." + (blownSeconds() == 0 ? "waiting" : phase().key())),
                blownSeconds(), (int) Math.round(liningLeft() * 100));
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
            dropCold(worldPosition, inside.solid(), inside.coke());
            inside.clearCold();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        com.trtr.component.SteelNbt.write(inside, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        com.trtr.component.SteelNbt.read(tag, inside);
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature();
    }
}
