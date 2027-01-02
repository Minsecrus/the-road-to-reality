package com.trtr.synthesis;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.CastForm;
import com.trtr.process.JawPlates;
import com.trtr.process.Thermite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 钢包（docs/014 合金钢）。盛钢水：别的设备用 {@link #pour} 把钢水倒进来（铝热罐放在它正上方即可）。
 * 钢水还是液态时把铁合金、金属料右键加进去，熔进钢里，每加一次钢水降一点温；每秒自然降 2 K，
 * 降到液相线以下就凝住，不能再加。拿颚板的砂型来浇一副颚板。空手右键浇成钢锭（每锭 10 mol 金属，成分就是这包钢的成分），
 * 前几根是锭头；正下方接着连铸机（steel.StrandRollsBlockEntity）就自己往下流。转炉口、平炉旁边放一只，出的钢先到这里，
 * 在包里脱氧、配合金。
 */
public class LadleBlockEntity extends SynthesisBlockEntity implements com.trtr.measure.Heated {
    public static final double INGOT_MOL = Compositions.INGOT_MOL;

    private Mixture melt = Mixture.empty(Heat.AMBIENT_K);
    private double temperature = Heat.AMBIENT_K;
    /** 搁在包边上、浇锭时扣到锭模上的那套保温帽。 */
    private ItemStack hotTops = ItemStack.EMPTY;

    public LadleBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.LADLE_ENTITY.get(), pos, state);
    }

    public Mixture melt() {
        return melt;
    }

    public ItemStack hotTops() {
        return hotTops;
    }

    /** 一套保温帽换一套；返回原来的。 */
    public ItemStack fitHotTops(ItemStack fresh) {
        ItemStack old = hotTops;
        hotTops = fresh;
        setChanged();
        return old;
    }

    /** 浇了 bars 根：帽子里的砖被钢水啃掉一层，用完了就碎了。 */
    private void wearHotTops(int bars) {
        if (hotTops.isEmpty()) return;
        hotTops.setDamageValue(hotTops.getDamageValue() + Math.max(1, (bars + 9) / 10));
        if (hotTops.getDamageValue() >= hotTops.getMaxDamage()) hotTops = ItemStack.EMPTY;
    }

    public double temperatureK() {
        return temperature;
    }

    public boolean molten() {
        return Thermite.molten(melt, temperature);
    }

    /** 倒进一股钢水（公共接口：转炉、平炉、坩埚钢炉出钢用）。返回收下的 mol。 */
    public double pour(Mixture metal, double temperatureK) {
        double total = metal.totalMoles();
        double room = Math.max(0, Thermite.LADLE_CAPACITY_MOL - melt.totalMoles());
        if (total <= 0 || room <= 0) {
            return 0;
        }
        Mixture taken = total <= room ? metal : metal.scaled(room / total);
        temperature = Thermite.merged(melt, temperature, taken, temperatureK);
        melt = melt.plusAll(taken);
        setChanged();
        return taken.totalMoles();
    }

    /** 往液态的钢水里加料：只有金属部分熔进去，氧化物浮成渣返回。凝住了或装不下返回 null。 */
    public Mixture alloy(Mixture added) {
        Mixture metal = IronProperties.metalPart(added);
        if (!molten() || metal.isEmpty() || melt.totalMoles() + metal.totalMoles() > Thermite.LADLE_CAPACITY_MOL + 1e-9) {
            return null;
        }
        temperature = Thermite.chilled(melt, temperature, metal);
        Mixture[] killed = com.trtr.process.SteelCasting.deoxidised(melt.plusAll(metal)); // manganese, silicon and aluminium take the oxygen out first
        melt = killed[0];
        setChanged();
        return added.filter(IronProperties::isSlag).plusAll(killed[1]);
    }

    /** 从包底放出 ironMol 的钢水，不够就全放；凝住了放不出，返回空。 */
    public Mixture teem(double ironMol) {
        double iron = IronProperties.ironMol(melt);
        if (!molten() || iron <= 0 || ironMol <= 0) return Mixture.empty(temperature);
        Mixture out = melt.scaled(Math.min(1, ironMol / iron));
        melt = ironMol >= iron - 1e-6 ? Mixture.empty(Heat.AMBIENT_K) : melt.minus(out);
        setChanged();
        return out.atTemperature(temperature);
    }

    /** 浇锭：整锭 10 mol，零头并成一块小锭；钢包清空，锭还是红的。碳钢是钢条，合金钢是合金钢锭。凝在包里的没有锭模，缩孔散在每一块里。 */
    public java.util.List<ItemStack> cast() {
        java.util.List<ItemStack> ingots = new java.util.ArrayList<>();
        double total = melt.totalMoles();
        if (total < 1e-6) {
            return ingots;
        }
        boolean set = !molten(), topped = !set && !hotTops.isEmpty();
        double kelvin = Math.min(temperature, AlloySteel.liquidusK(melt));
        if (!AlloySteel.isAlloySteel(melt) && IronProperties.ironMol(melt) >= 0.9 * total && IronProperties.carbonPercent(melt) < 2 && level != null) {
            ingots.addAll(IronworksModule.steelBars(melt, kelvin, level.getGameTime(), Atmosphere.ambientK(level, worldPosition), topped));
            if (topped) wearHotTops((int) (IronProperties.ironMol(melt) / INGOT_MOL));
            if (set) ingots.replaceAll(bar -> com.trtr.forge.Workpieces.isBar(bar) ? com.trtr.ironworks.Castings.with(bar, com.trtr.process.SteelCasting.head()) : bar);
            melt = Mixture.empty(Heat.AMBIENT_K);
            temperature = Heat.AMBIENT_K;
            setChanged();
            return ingots;
        }
        int whole = (int) Math.floor(total / INGOT_MOL + 1e-9);
        boolean even = whole > 0 && total - whole * INGOT_MOL < 0.1; // 差一点点就是整数：摊匀
        Mixture each = whole <= 0 ? melt.scaled(0) : melt.scaled(even ? 1.0 / whole : INGOT_MOL / total);
        int heads = set ? whole : com.trtr.process.SteelCasting.heads(each, whole, topped);
        if (topped) wearHotTops(whole);
        for (int left = whole - heads; left > 0; left -= 64) ingots.add(com.trtr.ironworks.Castings.with(ingot(each, kelvin).copyWithCount(Math.min(64, left)), com.trtr.process.SteelCasting.body(each)));
        for (int left = heads; left > 0; left -= 64) ingots.add(com.trtr.ironworks.Castings.with(ingot(each, kelvin).copyWithCount(Math.min(64, left)), com.trtr.process.SteelCasting.head()));
        Mixture rest = melt.minus(each.scaled(whole));
        if (!even && rest.totalMoles() > 1e-3) ingots.add(ingot(rest, kelvin));
        melt = Mixture.empty(Heat.AMBIENT_K);
        temperature = Heat.AMBIENT_K;
        setChanged();
        return ingots;
    }

    private ItemStack ingot(Mixture metal, double kelvin) {
        return com.trtr.forge.Workpieces.hot(Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), metal.atTemperature(Heat.AMBIENT_K)), kelvin, level, worldPosition);
    }

    /** 往颚板的砂型里浇一副：钢水还是液态、够一副连冒口的量才浇得成；否则返回空。后面跟着锯下来的冒口。钢缩得多，冒口要大。 */
    public java.util.List<ItemStack> castJawPlate(ItemStack mold) {
        double total = melt.totalMoles();
        int risers = com.trtr.ironworks.Castings.risers(mold);
        double wanted = JawPlates.PLATE_MOL * (1 + com.trtr.process.Soundness.RISER * risers);
        if (!molten() || total < wanted - 1e-6) {
            return java.util.List.of();
        }
        Mixture poured = melt.scaled(wanted / total), plate = poured.scaled(JawPlates.PLATE_MOL / wanted);
        melt = melt.minus(poured);
        setChanged();
        double kelvin = Math.min(temperature, AlloySteel.liquidusK(poured)), wet = level == null ? 0 : com.trtr.clay.Clays.wetness(mold, level.getGameTime());
        com.trtr.process.Flaw flaw = com.trtr.process.Flaw.of(com.trtr.process.Soundness.cavity(plate, risers), com.trtr.process.Soundness.blowholes(CastForm.JAW_PLATE, wet));
        java.util.List<ItemStack> made = new java.util.ArrayList<>();
        made.add(com.trtr.forge.Workpieces.hot(IronworksModule.castItem(CastForm.JAW_PLATE, plate, flaw), kelvin, level, worldPosition));
        if (risers > 0) made.add(com.trtr.forge.Workpieces.hot(IronworksModule.chips(poured.minus(plate)), kelvin, level, worldPosition));
        return made;
    }

    private static boolean isPlateMold(ItemStack held) {
        return held.is(IronworksModule.SAND_MOLD.get()) && IronworksModule.moldKind(held) == CastForm.JAW_PLATE;
    }

    @Override
    protected boolean showsRunning() {
        return !melt.isEmpty() && molten();
    }

    @Override
    public void stepSecond() {
        double around = Atmosphere.ambientK(level, worldPosition);
        temperature = melt.isEmpty() ? around : Math.max(around, temperature - Thermite.ladleCooling(melt.totalMoles()));
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(com.trtr.steel.SteelModule.HOT_TOPS.get()) || isPlateMold(held) || !IronProperties.metalPart(solidsOf(held)).isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(com.trtr.steel.SteelModule.HOT_TOPS.get())) {
            ItemStack old = fitHotTops(held.copyWithCount(1));
            held.consume(1, player);
            if (!old.isEmpty()) give(player, old);
            player.displayClientMessage(status(), true);
            return;
        }
        if (isPlateMold(held)) {
            java.util.List<ItemStack> made = castJawPlate(held);
            if (!made.isEmpty()) {
                held.consume(1, player);
                made.forEach(stack -> give(player, stack));
                give(player, new ItemStack(IronworksModule.MOLDING_FLASK.get()));
                sound(SoundEvents.LAVA_POP, 0.8F);
            }
            player.displayClientMessage(status(), true);
            return;
        }
        Mixture slag = alloy(solidsOf(held));
        if (slag != null) {
            held.consume(1, player);
            if (!slag.isEmpty()) {
                give(player, FluidItems.crystals(slag));
            }
            sound(SoundEvents.LAVA_EXTINGUISH, 0.6F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (melt.isEmpty()) {
            if (player.isShiftKeyDown() && !hotTops.isEmpty()) give(player, fitHotTops(ItemStack.EMPTY));
            else super.useEmpty(player);
            return;
        }
        cast().forEach(stack -> give(player, stack));
        sound(SoundEvents.LAVA_POP, 0.8F);
    }

    @Override
    public void dropContents() {
        cast().forEach(this::drop);
        drop(fitHotTops(ItemStack.EMPTY));
    }

    @Override
    public Component status() {
        net.minecraft.network.chat.MutableComponent line = Component.translatable("message.trtr.ladle", number(melt.totalMoles()), com.trtr.knowledge.Senses.heat(this, temperature),
                Component.translatable(molten() ? "message.trtr.ladle_molten" : "message.trtr.ladle_frozen"));
        if (!hotTops.isEmpty()) line.append(Component.translatable("message.trtr.ladle_hot_tops", 10 * (hotTops.getMaxDamage() - hotTops.getDamageValue())));
        return top(line, melt);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("melt", MixtureNbt.write(melt));
        tag.putDouble("temperature", temperature);
        if (!hotTops.isEmpty()) tag.put("hot_tops", hotTops.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        melt = MixtureNbt.read(tag.getCompound("melt"));
        hotTops = ItemStack.parseOptional(registries, tag.getCompound("hot_tops"));
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return melt.isEmpty() ? Double.NaN : temperature;
    }
}
