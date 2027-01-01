package com.trtr.block.entity;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRItems;
import com.trtr.chem.CopperAlloy;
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
public class CrucibleFurnaceBlockEntity extends SmallFurnaceBlockEntity implements com.trtr.fit.Serviced {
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

    /** 磨损和料都记在坩埚自己身上（{@link Crucible.State}）；物品不带耐久，照旧能堆叠、能进配方。裂了要拿一只新的对着炉口换上。 */
    public static final int CRUCIBLE_HEATS = Crucible.HEATS;
    public static final double COLD_K = Crucible.COLD_K;

    public boolean cracked() {
        return crucible.cracked();
    }

    /** 这只坩埚还能受几次冷热。 */
    public int heatsLeft() {
        readLife();
        return crucible.heatsLeft();
    }

    /** 一只坩埚受得住几次冷热：看它是什么泥做的。 */
    public static int lifeOf(ItemStack crucible) {
        return com.trtr.clay.Clays.body(crucible).heats(CRUCIBLE_HEATS);
    }

    /** 炉子是拿哪只坩埚砌的，就按那只算；旧炉子没记，是从前那一种。 */
    private void readLife() {
        if (lifeKnown || level == null || level.isClientSide()) return;
        lifeKnown = true;
        for (ItemStack part : com.trtr.fit.Assembly.parts(this)) {
            if (!part.is(TRTRItems.CRUCIBLE.get())) continue;
            Crucible.State now = crucible.state(temperature());
            crucible.restore(new Crucible.State(now.contents(), now.temperatureK(), now.onceMolten(), now.heats(), lifeOf(part), now.hot()));
        }
    }

    private boolean lifeKnown;

    /** 裂了的坩埚换一只。坩埚是急冷急热裂开的，不是磨薄的，受得住几次看泥料（{@link Crucible}）。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public Repair due() {
        if (!cracked()) return null;
        return Repair.of("crucible_cracked", "crucible", Urgency.STOPPED, First.NOTHING, stack -> stack.is(TRTRItems.CRUCIBLE.get()), new ItemStack(TRTRItems.CRUCIBLE.get()), 1, hands -> {
            ItemStack fresh = hands.getMainHandItem();
            if (!fresh.is(TRTRItems.CRUCIBLE.get())) return false;
            ItemStack rest = replaceCrucible(fresh);
            if (!rest.isEmpty()) com.trtr.crafting.KnappingMenu.give(hands, rest);
            com.trtr.crafting.KnappingMenu.give(hands, com.trtr.handwork.Sherds.crucible());
            fresh.consume(1, hands);
            return true;
        });
    }

    /** 换上一只新坩埚；裂坩埚里凝着的料交回来（可能是空的）。只换裂了的。 */
    public ItemStack replaceCrucible(ItemStack fresh) {
        Mixture rest = crucible.dump();
        crucible.restore(Crucible.State.fresh(temperature(), lifeOf(fresh)));
        lifeKnown = true;
        setChanged();
        return hot(lumps(rest), Double.MAX_VALUE);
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
        readLife();
        if (crucible.second(temperature()) && level != null) {
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.DECORATED_POT_SHATTER,
                    net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.8F);
        }
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            // 矿里烧出来的硫、汞随烟走，和陶窑焙烧时一样归大气管；炭还原放的 CO₂ 同各小炉的燃料烟气一样不单算。
            Mixture fumes = furnace.offGas().filter(CrucibleFurnaceBlockEntity::noxious);
            if (!fumes.isEmpty()) com.trtr.fluid.Atmosphere.release(server, worldPosition, fumes.atTemperature(com.trtr.chem.Heat.AMBIENT_K));
        }
        dies.cool();
    }

    private static boolean noxious(com.trtr.chem.Substance gas) {
        var atoms = gas.formula().atoms().keySet();
        return atoms.contains(com.trtr.chem.Element.S) || atoms.contains(com.trtr.chem.Element.HG);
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

    /** 玩家装入手上的一件：扣掉它，成品工具的木柄还回来。世界里和界面里都走这里。 */
    public boolean chargeFrom(net.minecraft.world.entity.player.Player player, ItemStack held) {
        ItemStack one = held.copyWithCount(1);
        if (!charge(one)) return false;
        held.consume(1, player);
        if (TRTRItems.CastShape.ofTool(one) != null && !player.hasInfiniteMaterials()) {
            com.trtr.crafting.KnappingMenu.give(player, new ItemStack(Items.STICK));
        }
        return true;
    }

    public boolean canCast(TRTRItems.CastShape shape) {
        return !cracked() && crucible.canPour(temperature(), shape.metalMol());
    }

    /** 浇铸一件，带着锅里的成分，出范时还是烫的。锭范出铜锭（铜 ≥ 98%）或粗铜；其余出工具头。 */
    public ItemStack cast(TRTRItems.CastShape shape) {
        Mixture poured = crucible.pour(shape.metalMol());
        setChanged();
        return hot(solidified(shape, poured), com.trtr.chem.MaterialProperties.liquidus(poured));
    }

    /** 刚离开这座炉子的东西：和炉子一样热，金属至多热到刚凝住，从这一刻起在周围的空气里凉。 */
    private ItemStack hot(ItemStack stack, double atMostK) {
        return com.trtr.forge.Workpieces.hot(stack, Math.min(temperature(), atMostK), level, worldPosition);
    }

    private static ItemStack solidified(TRTRItems.CastShape shape, Mixture poured) {
        for (var rule : CAST_RESULTS) {
            ItemStack result = rule.apply(shape, poured);
            if (result != null) return result;
        }
        if (shape == TRTRItems.CastShape.INGOT) {
            return CopperAlloy.isIngotGrade(poured) ? Compositions.ingot(Items.COPPER_INGOT, poured)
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
        return hot(lumps(removed), Double.MAX_VALUE);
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
                || metal.weightPercent(com.trtr.chem.Element.CU) >= 50) {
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
        drop(hot(lumps(crucible.dump()), Double.MAX_VALUE));
        dies.empty(this::drop);
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Crucible.State pot = crucible.state(temperature()); // 料和温度已经在炉窑模型那一份里
        tag.putInt("heats", pot.heats());
        if (lifeKnown) tag.putInt("life", pot.life());
        tag.putBoolean("hot", pot.hot());
        tag.putDouble("once_molten", pot.onceMolten());
        tag.put("dies", dies.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // "crucible" on its own: saved before the shared furnace model. Saves without once_molten make it up in the next second if still molten.
        Mixture contents = tag.contains("crucible") ? MixtureNbt.read(tag.getCompound("crucible")) : furnace.contents();
        crucible.restore(new Crucible.State(contents, temperature(), tag.getDouble("once_molten"), tag.getInt("heats"),
                tag.contains("life") ? tag.getInt("life") : CRUCIBLE_HEATS, tag.getBoolean("hot")));
        lifeKnown = tag.contains("life");
        dies.load(tag.getList("dies", net.minecraft.nbt.Tag.TAG_COMPOUND), registries);
    }
}
