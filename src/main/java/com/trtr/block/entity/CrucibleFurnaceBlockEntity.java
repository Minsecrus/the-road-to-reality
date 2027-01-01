package com.trtr.block.entity;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRItems;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.process.ChargeLook;
import com.trtr.process.Crucible;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/** 坩埚炉（docs/012）：炉温、鼓风、炉料和反应在通用炉窑模型里，坩埚的分相与倒铜在 process.Crucible。 */
public class CrucibleFurnaceBlockEntity extends SmallFurnaceBlockEntity {
    public static final double RECYCLE_WEAR_LOSS = 0.2;

    private static final java.util.List<java.util.function.Predicate<ItemStack>> CHARGEABLE =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块登记可以装入坩埚的物品（成分由 Compositions 给出）。 */
    public static void registerChargeable(java.util.function.Predicate<ItemStack> rule) {
        CHARGEABLE.add(rule);
    }

    private static final java.util.List<java.util.function.BiFunction<TRTRItems.CastShape, Mixture, ItemStack>> CAST_RESULTS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块决定某种金属液浇进某种范得到什么物品（返回 null 表示不管）。先登记的优先。 */
    public static void registerCastResult(java.util.function.BiFunction<TRTRItems.CastShape, Mixture, ItemStack> rule) {
        CAST_RESULTS.add(rule);
    }

    private final Crucible crucible = new Crucible(furnace);
    private final CastingDies dies = new CastingDies();

    /**
     * docs/017 抗热震：夹砂坩埚受得住 20 次急冷急热。寿命记在炉子里的这只坩埚上（物品不带耐久，照旧能堆叠、能进配方）：
     * 烧过 {@link #HOT_K} 再凉到 {@link #COLD_K} 以下算一次；一直不熄火就不磨损。第 20 次凉下来时开裂，
     * 要拿一只新坩埚对着炉口换上，凝在裂坩埚里的料随它倒出来。
     */
    public static final int CRUCIBLE_HEATS = 20;
    public static final double HOT_K = 1000;
    public static final double COLD_K = 450;
    private int heats;
    private boolean hot;

    public boolean cracked() {
        return heats >= CRUCIBLE_HEATS;
    }

    /** 这只坩埚还能受几次冷热。 */
    public int heatsLeft() {
        return Math.max(0, CRUCIBLE_HEATS - heats);
    }

    private void wearCrucible() {
        if (temperature() > HOT_K) {
            hot = true;
        } else if (hot && temperature() < COLD_K) {
            hot = false;
            if (!cracked() && ++heats >= CRUCIBLE_HEATS && level != null) {
                level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.DECORATED_POT_SHATTER,
                        net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.8F);
            }
        }
    }

    /** 换上一只新坩埚；裂坩埚里凝着的料交回来（可能是空的）。只换裂了的。 */
    public ItemStack replaceCrucible() {
        Mixture rest = crucible.dump();
        heats = 0;
        hot = temperature() > HOT_K;
        setChanged();
        return lumps(rest);
    }

    public CrucibleFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.CRUCIBLE_FURNACE.get(), pos, state);
    }

    public Crucible crucible() {
        return crucible;
    }

    /** 炉边摆着的三只范。 */
    public CastingDies dies() {
        return dies;
    }

    /**
     * 往炉边的第几只范里浇。铸件留在范里凝固；范磨掉一次，用到头就碎（broken）。
     * 炉盖、熔没熔、够不够由调用方先问过，这里只在浇得出来时动手。
     */
    public boolean castInto(int index, net.minecraft.server.level.ServerLevel level,
            @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity who, Runnable broken) {
        CastingDies.Die die = dies.get(index);
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofMold(die.mold());
        if (shape == null || !die.casting().isEmpty() || !canCast(shape)) return false;
        dies.fill(index, cast(shape));
        die.mold().hurtAndBreak(1, level, who, item -> broken.run());
        setChanged();
        return true;
    }

    public boolean lidOpen() {
        return getBlockState().getValue(com.trtr.block.CrucibleFurnaceBlock.OPEN);
    }

    public int blastSeconds() {
        return furnace.blastSeconds();
    }

    /** 裂了的坩埚兜不住东西：凝在里面的料不再反应，换了才能接着炼。 */
    @Override
    public FurnaceParams params() {
        FurnaceParams params = FurnaceParams.crucibleFurnace();
        return cracked() ? params.toBuilder().reactions(null).build() : params;
    }

    @Override
    protected boolean isOpen() {
        return lidOpen();
    }

    @Override
    protected void process() {
        wearCrucible();
        crucible.noteMelt(temperature());
        dies.cool();
    }

    // ---- 揭开盖看见的炉料

    private ChargeLook look = ChargeLook.EMPTY;

    /** 锅里看上去是什么样。服务端随炉料更新，客户端由同步得来；世界里和界面里画的是同一份。 */
    public ChargeLook look() {
        return look;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide() || isRemoved()) return;
        com.trtr.block.Looks.refresh(this);
        ChargeLook now = ChargeLook.of(crucible, temperature());
        if (now.equals(look)) return;
        look = now;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putIntArray("look", ChargeLook.of(crucible, temperature()).encode());
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        look = ChargeLook.decode(tag.getIntArray("look"));
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    /** 这件物品能否从炉口装进坩埚。 */
    public static boolean chargeable(ItemStack stack) {
        for (var rule : CHARGEABLE) {
            if (rule.test(stack)) return true;
        }
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get())
                || stack.is(TRTRItems.SLAG.get()) || stack.is(TRTRItems.CRUDE_COPPER.get())
                || stack.is(Items.COPPER_INGOT) || stack.is(Items.CHARCOAL)
                || TRTRItems.CastShape.ofMetalItem(stack) != null;
    }

    /** 一件物品带进坩埚的物料。用过的铜器按磨损折损（docs/012 回炉）。 */
    public static Mixture chargeOf(ItemStack stack) {
        Mixture mixture = Compositions.of(stack);
        if (TRTRItems.CastShape.ofTool(stack) != null && stack.isDamageableItem() && stack.getMaxDamage() > 0) {
            double wear = (double) stack.getDamageValue() / stack.getMaxDamage();
            mixture = mixture.scaled(1.0 - RECYCLE_WEAR_LOSS * wear);
        }
        return mixture;
    }

    /** 装不下这一件，只因为剩下的地方要留给木炭：还缺几块。别的原因返回 0。 */
    public int charcoalWantedFor(ItemStack stack) {
        Mixture charge = chargeOf(stack);
        if (crucible.fits(charge) || !crucible.fitsAlone(charge)) return 0;
        return (int) Math.round(Crucible.reductantRoom(crucible.contents()) / com.trtr.process.CharcoalHeap.CHARCOAL_PIECE_MOL);
    }

    /** 此刻装不装得下这一件（漏斗先问再给）。 */
    public boolean wouldCharge(ItemStack stack) {
        return crucible.fits(chargeOf(stack));
    }

    /** 装入一件；装不下返回 false。 */
    public boolean charge(ItemStack stack) {
        boolean added = !cracked() && crucible.add(chargeOf(stack));
        if (added) setChanged();
        return added;
    }

    public boolean canCast(TRTRItems.CastShape shape) {
        return !cracked() && crucible.canPour(temperature(), shape.metalMol());
    }

    /** 浇铸一件。锭范出铜锭（铜 ≥ 98%）或粗铜；其余出带成分的工具头。 */
    public ItemStack cast(TRTRItems.CastShape shape) {
        Mixture poured = crucible.pour(shape.metalMol());
        setChanged();
        for (var rule : CAST_RESULTS) {
            ItemStack result = rule.apply(shape, poured);
            if (result != null) return result;
        }
        if (shape == TRTRItems.CastShape.INGOT) {
            return MaterialProperties.isIngotGrade(poured) ? new ItemStack(Items.COPPER_INGOT)
                    : Compositions.with(TRTRItems.CRUDE_COPPER.get(), poured);
        }
        // 没有工具头的范（钟范）而没有模块接手：浇出来的东西只能回炉。
        return Compositions.with(shape.head() == null ? TRTRItems.CRUDE_COPPER.get() : shape.head(), poured);
    }

    /** 从坩埚里弄出来的料，成分一样的几块叠成一摞，每块都装得回坩埚。 */
    private static ItemStack lumps(Mixture removed) {
        if (removed.isEmpty()) return ItemStack.EMPTY;
        int pieces = Crucible.lumps(removed);
        return Compositions.with(TRTRItems.SLAG.get(), removed.scaled(1.0 / pieces)).copyWithCount(pieces);
    }

    /** 扒渣；没熔化时等于清空坩埚。没有东西可扒返回空。 */
    public ItemStack skim() {
        Mixture removed = crucible.molten(temperature()) ? crucible.skim() : crucible.dump();
        setChanged();
        return lumps(removed);
    }

    /**
     * 熔体的一句话：以铜为主的（铜、青铜、砷铜）报成色，青铜按含锡量说颜色；别的金属（铅、锡、银、锌……）
     * 说是哪种金属的熔液，不再一律叫"铜液"。
     */
    public static Component moltenText(Mixture metal, double ingots) {
        String amount = String.format(java.util.Locale.ROOT, "%.1f", ingots);
        com.trtr.chem.Substance main = null;
        double most = 0;
        for (var entry : metal.asMap().entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                main = entry.getKey();
            }
        }
        if (main == null || main == com.trtr.chem.TRTRSubstances.COPPER
                || MaterialProperties.weightPercent(metal, com.trtr.chem.Element.CU) >= 50) {
            return Component.translatable("message.trtr.crucible_molten", amount,
                    Component.translatable("tooltip.trtr.copper." + com.trtr.chem.CopperAlloy.appearance(metal)));
        }
        return Component.translatable("message.trtr.crucible_molten_other",
                Component.translatable("substance.trtr." + main.id()), amount);
    }

    @Override
    public Component status() {
        Component contents;
        if (cracked()) {
            contents = Component.translatable("message.trtr.crucible_cracked");
        } else if (crucible.isEmpty()) {
            contents = Component.translatable("message.trtr.crucible_empty");
        } else if (crucible.molten(temperature())) {
            contents = moltenText(crucible.metal(), crucible.pourable() / Compositions.INGOT_MOL);
        } else {
            contents = Component.translatable("message.trtr.crucible_solid");
        }
        if (!cracked() && heatsLeft() <= 5) {
            contents = Component.empty().append(contents).append(Component.translatable("message.trtr.crucible_worn", heatsLeft()));
        }
        return Component.translatable("message.trtr.furnace_status", fireColorText(), fuelCount(), contents);
    }

    public void dropContents() {
        drop(lumps(crucible.dump()));
        dies.empty(this::drop);
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("heats", heats);
        tag.putBoolean("hot", hot);
        tag.putDouble("once_molten", crucible.onceMolten());
        tag.put("dies", dies.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("crucible")) { // saved before the shared furnace model
            crucible.setContents(MixtureNbt.read(tag.getCompound("crucible")));
        }
        heats = tag.getInt("heats");
        hot = tag.getBoolean("hot");
        crucible.restoreMolten(tag.getDouble("once_molten")); // 旧存档没记：还化着的下一秒就补上
        dies.load(tag.getList("dies", net.minecraft.nbt.Tag.TAG_COMPOUND), registries);
    }
}
