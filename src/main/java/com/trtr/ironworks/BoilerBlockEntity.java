package com.trtr.ironworks;

import java.util.Locale;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.Combustion;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.SteamRules;
import com.trtr.process.SteamRules.Boiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 锅炉（docs/014 蒸汽）：铜锅炉 0.5 atm、熟铁铆接锅炉 5 atm、钢水管锅炉 15 atm。规则在 process.SteamRules.Boiler。
 * 右键加燃料、火把点火、水桶或盛水的容器加水（溶了纯碱的水是软水；稀盐酸洗垢）；纯碱直接投进去也能软化。
 * 安全阀、压力表、水位计是装上去的零件：没有压力表看不到压力，没有水位计看不到水位，没有安全阀负载一掉就炸。
 */
public class BoilerBlockEntity extends BlockEntity implements Device, com.trtr.fluid.LiquidPort, com.trtr.fluid.GasReceiver, com.trtr.measure.Measured, com.trtr.heat.Away.Cools, com.trtr.upkeep.Serviced,
        com.trtr.forge.BlastTarget, com.trtr.heat.SteamPort {
    private Boiler boiler;
    private boolean pressureGauge;
    private boolean waterGauge;
    /** 给水泵（docs/014 自动给水）：浮子管开停，从挨着的水里抽。规则在 process.EngineGoverning。 */
    private boolean feedPump;
    private boolean pumping;
    private final com.trtr.heat.Flue flue = new com.trtr.heat.Flue();
    /** 挨着的水喂不得锅炉：咸的，或者溶着酸、盐。 */
    private boolean badWater;

    public BoilerBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.BOILER_ENTITY.get(), pos, state);
        boiler = new Boiler(IronworksModule.boilerTierOf(state.getBlock()));
    }

    public Boiler boiler() {
        return boiler;
    }

    public boolean hasPressureGauge() {
        return pressureGauge;
    }

    public boolean hasWaterGauge() {
        return waterGauge;
    }

    public boolean hasFeedPump() {
        return feedPump;
    }

    /** 给水泵此刻想抽水；{@link #badWater} 是旁边的水喂不得锅。 */
    public boolean pumping() {
        return pumping;
    }

    public boolean badWater() {
        return badWater;
    }

    public boolean fitFeedPump() {
        if (feedPump) return false;
        feedPump = true;
        setChanged();
        return true;
    }

    /** 给水泵的一秒：浮子定开停，汽压够就从挨着的容器或水方块里抽水进锅。 */
    private void feed() {
        if (!feedPump) return;
        pumping = com.trtr.process.EngineGoverning.pumping(pumping, boiler.waterFraction());
        double wanted = com.trtr.process.EngineGoverning.feedWanted(boiler, pumping);
        if (wanted <= 1e-6) return;
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof com.trtr.fluid.VesselBlockEntity vessel
                    && vessel.solution().waterMb() > 1e-6 && feedWater(vessel.solution())) {
                Solution drawn = vessel.drain(wanted);
                double taken = addWater(drawn);
                boiler.bleed(taken * com.trtr.process.EngineGoverning.FEED_JOULES_PER_MB);
                return;
            }
        }
        badWater = false;
        BlockPos water = com.trtr.water.Waters.beside(level, worldPosition);
        if (water == null || !(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        if (!feedWater(com.trtr.water.Waters.sample(server, water))) {
            badWater = true;
            return;
        }
        boiler.bleed(addWater(com.trtr.water.Waters.draw(server, water, wanted, worldPosition)) * com.trtr.process.EngineGoverning.FEED_JOULES_PER_MB);
    }

    private static boolean isSoda(Mixture mixture) {
        var soda = TRTRSubstances.byId("sodium_carbonate");
        var potash = TRTRSubstances.byId("potassium_carbonate");
        return soda != null && mixture.amountOf(soda) > 0 || potash != null && mixture.amountOf(potash) > 0;
    }

    /** 水垢厚到 {@link #SCALE_WASH} 就值得洗，到 {@link #SCALE_STOP} 不能再烧：再厚一点就炸。 */
    public static final double SCALE_WASH = 0.1, SCALE_STOP = 0.4;

    /** 洗得掉水垢的：一罐稀盐酸。 */
    public static boolean descales(ItemStack stack) {
        var acid = TRTRSubstances.byId("hydrochloric_acid");
        return acid != null && FluidItems.capacity(stack) > 0 && FluidItems.content(stack).solutes().amountOf(acid) > 0;
    }

    /** 水垢是水里析出来粘上去的，不是磨掉的，所以厚薄归锅炉自己算；该不该洗、拿什么洗，在这里说。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        com.trtr.upkeep.Fault flooded = com.trtr.heat.SteamMains.flooded(this);
        if (boiler.scale() < SCALE_WASH) return flooded;
        var acid = new com.trtr.upkeep.Fault.Spare(BoilerBlockEntity::descales, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR)), 1);
        return com.trtr.upkeep.Serviced.worse(flooded, com.trtr.upkeep.Fault.of(this, "boiler.scaled", DESCALING, boiler.scale() >= SCALE_STOP ? com.trtr.upkeep.Fault.Urgency.BAD : com.trtr.upkeep.Fault.Urgency.SOON,
                boiler.lit() ? com.trtr.upkeep.Fault.First.STOP : com.trtr.upkeep.Fault.First.NOTHING, 1000, java.util.List.of(acid), who -> who.click(worldPosition, acid.part())));
    }

    /** 洗垢那样活的名字：司炉自己也会做。 */
    public static final String DESCALING = "descale";

    /** 加一份溶液当给水：返回收下的 mB。 */
    public double addWater(Solution water) {
        var acid = TRTRSubstances.byId("hydrochloric_acid");
        if (acid != null && water.solutes().amountOf(acid) > 0) {
            boiler.descale();
        }
        double taken = boiler.addWater(water.waterMb(), com.trtr.process.WaterQuality.hardness(water), water.temperatureK() == com.trtr.chem.Heat.AMBIENT_K
                ? com.trtr.fluid.Atmosphere.waterK(level, worldPosition) : water.temperatureK());
        setChanged();
        return taken;
    }

    // —— 液口（docs/027 LiquidPort）：给水管。清水，或只溶着软化用的碱、洗垢用的盐酸的水；别的溶液（盐水、酸）不收 ——

    public static boolean feedWater(Solution water) {
        double grams = 0;
        for (var entry : water.solutes().asMap().entrySet()) {
            String id = entry.getKey().id();
            if (id.equals("sodium_carbonate") || id.equals("potassium_carbonate") || id.equals("hydrochloric_acid")) continue;
            grams += entry.getValue() * entry.getKey().molarMass();
        }
        // Mud is worse than salt: it bakes onto the tubes.
        if (com.trtr.process.WaterQuality.turbidity(water) > MUDDY_GRAMS_PER_LITRE) return false;
        return grams <= FRESH_GRAMS_PER_LITRE * water.waterMb() / 1000;
    }

    /** 河水井水每升零点几克盐，海水三十五克：咸到这个份上，锅里的水就起沫、跟着汽跑。 */
    private static final double FRESH_GRAMS_PER_LITRE = 2;
    /** 下过大雨的河水，浑得像泥汤：沉过或者滤过才喂得进锅炉。 */
    private static final double MUDDY_GRAMS_PER_LITRE = 0.3;

    @Override
    public double freeMb() {
        return Math.max(0, SteamRules.WATER_CAPACITY_MB - boiler.waterMb());
    }

    @Override
    public double fill(Solution incoming) {
        double free = freeMb();
        if (incoming.waterMb() <= 1e-6 || free <= 1e-6 || !feedWater(incoming)) {
            return 0;
        }
        Solution part = incoming.waterMb() <= free ? incoming : incoming.scaled(free / incoming.waterMb());
        return part.volumeMb() * addWater(part) / part.waterMb();
    }

    // —— 机力通风：活塞鼓风机对着锅炉吹，炉排下面多进一份风，就多烧一份煤 ——

    @Override
    public boolean blow(double mol, double kelvin) {
        if (!boiler.lit()) return false;
        boiler.blow(mol);
        return true;
    }

    @Override
    public boolean isLit() {
        return boiler.lit();
    }

    // —— 气口：高炉、焦炉、发生炉的煤气从气管来，在炉膛里烧掉，省下煤 ——

    /** 这一秒还能烧进多少煤气，J：不超过炉火上一秒的热量，煤气顶替多少煤就少烧多少煤。 */
    private double gasRoom;

    /** 只有点着的炉膛才收煤气。能烧的烧成二氧化碳，和不能烧的一起顺着烟道走。 */
    @Override
    public Mixture receiveGas(Mixture gas) {
        if (!boiler.lit() || gasRoom <= 0) return gas;
        double heat = Combustion.joules(gas);
        if (heat <= 0) return gas;
        double fraction = Math.min(1, gasRoom / heat);
        gasRoom -= heat * fraction;
        boiler.addFuel(heat * fraction);
        setChanged();
        return Combustion.burnGas(gas, fraction);
    }

    @Override
    public void stepSecond() {
        if (level == null) return;
        feed();
        SteamRules.Failure failure = boiler.step(com.trtr.fluid.Atmosphere.ambientK(level, worldPosition));
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            // The flue runs past whatever stands against the boiler: a feed tank there is warmed for nothing.
            Mixture smoke = boiler.flueGas();
            double spare = Combustion.gasJoulesPerK(smoke) * Math.max(0, smoke.temperatureK() - com.trtr.process.Solutions.BOILING_K);
            if (spare > 0) com.trtr.heat.WasteHeat.offer(server, worldPosition, spare, smoke.temperatureK());
            flue.second(server, worldPosition, smoke);
        }
        gasRoom = boiler.fireWatts();
        if (level instanceof net.minecraft.server.level.ServerLevel server) com.trtr.heat.SteamMains.second(server, this);
        DeviceBlock.setLit(level, worldPosition, boiler.lit());
        setChanged();
        if (failure != SteamRules.Failure.NONE) {
            explode();
        }
    }

    // —— 汽管（heat.SteamPort）：锅顶的主汽阀，挨着汽管就往里送。铜锅炉压力低，粗的乏汽管也承得住 ——

    @Override
    public boolean joins(boolean live, net.minecraft.core.Direction side) {
        return live || boiler.tier().ratedGaugeAtm() <= com.trtr.heat.SteamMains.SPENT_ATM - 1;
    }

    @Override
    public Supply supplies(boolean live) {
        return new Supply(1 + boiler.gaugeAtm(), boiler.spareSteam());
    }

    @Override
    public void supplied(boolean live, double joules, double atm) {
        boiler.send(joules);
    }

    /** 爆炸：威力随压力和水量。 */
    public void explode() {
        float power = boiler.explosionPower();
        Level world = level;
        BlockPos pos = worldPosition;
        world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        world.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, power, Level.ExplosionInteraction.BLOCK);
    }

    @Override
    public boolean wants(ItemStack held) {
        return FurnaceBlockEntity.fuelOf(held) != null || FirewoodStackBlock.isTorch(held) || held.is(Items.WATER_BUCKET)
                || FluidItems.capacity(held) > 0 || held.is(IronworksModule.SAFETY_VALVE.get())
                || held.is(IronworksModule.PRESSURE_GAUGE.get()) || held.is(IronworksModule.WATER_GAUGE.get())
                || held.is(IronworksModule.BOILER_FEED_PUMP.get())
                || isSoda(Compositions.of(held));
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(held);
        if (held.is(IronworksModule.SAFETY_VALVE.get())) {
            if (!boiler.safetyValve()) {
                boiler.setSafetyValve(true);
                held.consume(1, player);
            }
        } else if (held.is(IronworksModule.PRESSURE_GAUGE.get())) {
            if (!pressureGauge) {
                pressureGauge = true;
                held.consume(1, player);
            }
        } else if (held.is(IronworksModule.BOILER_FEED_PUMP.get())) {
            if (fitFeedPump()) {
                held.consume(1, player);
            }
        } else if (held.is(IronworksModule.WATER_GAUGE.get())) {
            if (!waterGauge) {
                waterGauge = true;
                held.consume(1, player);
            }
        } else if (fuel != null) {
            if (stoke(player, held, 1) == 0) {
                player.displayClientMessage(Component.translatable("message.trtr.boiler.needs_fire"), true);
                return;
            }
        } else if (FirewoodStackBlock.isTorch(held)) {
            if (boiler.ignite()) {
                level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else if (held.is(Items.WATER_BUCKET)) {
            if (addWater(Solution.water(1000)) > 0 && !player.hasInfiniteMaterials()) {
                player.setItemInHand(hand, new ItemStack(Items.BUCKET));
            }
        } else if (FluidItems.capacity(held) > 0) {
            Solution content = FluidItems.content(held);
            if (!content.isEmpty() && !feedWater(content)) {
                player.displayClientMessage(Component.translatable("message.trtr.boiler.not_feed_water"), true);
                return;
            }
            if (!content.isEmpty()) {
                double taken = addWater(content);
                if (taken > 0) {
                    FluidItems.setContent(held, content.waterMb() <= taken + 1e-6 ? Solution.EMPTY
                            : content.scaled(1 - taken / content.waterMb()));
                }
            }
        } else if (isSoda(Compositions.of(held))) {
            boiler.soften();
            held.consume(1, player);
        }
        setChanged();
        player.displayClientMessage(status(), true);
    }

    /** 往炉排上添至多 most 件，返回添了几件。无烟煤火把点不着，只能添到已经烧着的火上。 */
    public int stoke(Player player, ItemStack held, int most) {
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(held);
        if (fuel == null || !boiler.lit() && FurnaceFuel.kindlingK(fuel) > 0) return 0;
        int added = Math.min(most, held.getCount());
        for (int i = 0; i < added; i++) boiler.addFuel(fuel);
        held.consume(added, player);
        level.playSound(null, worldPosition, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        setChanged();
        return added;
    }

    /** 空手打开界面（{@link com.trtr.scene.BoilerMenu}）；潜行空手还是只说一句炉况。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) player.displayClientMessage(status(), true); else com.trtr.scene.BoilerMenu.open(player, worldPosition);
    }

    public Component status() {
        if (feedPump) {
            return Component.empty().append(plainStatus()).append(" · ").append(Component.translatable(
                    pumping && badWater ? "message.trtr.boiler.not_feed_water"
                            : pumping ? "message.trtr.boiler.feed_on" : "message.trtr.boiler.feed_off"))
                    .append(boiler.blown() ? Component.literal(" · ").append(Component.translatable("message.trtr.boiler.blown")) : Component.empty());
        }
        return boiler.blown() ? Component.empty().append(plainStatus()).append(" · ").append(Component.translatable("message.trtr.boiler.blown")) : plainStatus();
    }

    private Component plainStatus() {
        return Component.translatable("message.trtr.boiler.status",
                Component.translatable(boiler.lit() ? "message.trtr.boiler.fired" : "message.trtr.boiler.cold"),
                String.format(Locale.ROOT, "%.0f", boiler.fuelJoules() / 1e6),
                pressureGauge ? com.trtr.knowledge.Senses.atmText(level, boiler.gaugeAtm(), boiler.tier().ratedGaugeAtm()) : Component.literal("?"),
                waterGauge ? Math.round(boiler.waterFraction() * 20) * 5 + "%" : "?",
                Component.translatable(boiler.safetyValve() ? "message.trtr.boiler.valve" : "message.trtr.boiler.no_valve"),
                Component.translatable("sense.trtr.scale." + (boiler.scale() < 0.02 ? "clean" : boiler.scale() < 0.15 ? "thin" : boiler.scale() < 0.35 ? "thick" : "caked")));
    }

    @Override
    public void dropContents() {
        if (level == null) return;
        if (boiler.safetyValve()) drop(new ItemStack(IronworksModule.SAFETY_VALVE.get()));
        if (pressureGauge) drop(new ItemStack(IronworksModule.PRESSURE_GAUGE.get()));
        if (waterGauge) drop(new ItemStack(IronworksModule.WATER_GAUGE.get()));
        if (feedPump) drop(new ItemStack(IronworksModule.BOILER_FEED_PUMP.get()));
        FurnaceBlockEntity.piecesIn(boiler.grate()).forEach(this::drop);
    }

    private void drop(ItemStack stack) {
        net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", boiler.waterMb());
        tag.putDouble("steam", boiler.steamJoules());
        tag.putDouble("gas_fuel", boiler.gasJoules());
        tag.put("grate", com.trtr.component.MixtureNbt.write(boiler.grate()));
        tag.putDouble("water_k", boiler.storedWaterK());
        tag.putDouble("fire", boiler.fireWatts());
        tag.putDouble("scale", boiler.scale());
        tag.putBoolean("hard", boiler.hardWater());
        tag.putDouble("calcium", boiler.calcium());
        tag.putBoolean("valve", boiler.safetyValve());
        tag.putBoolean("fired", boiler.lit());
        tag.putInt("dry", boiler.drySeconds());
        tag.putBoolean("pressure_gauge", pressureGauge);
        tag.putBoolean("water_gauge", waterGauge);
        tag.putBoolean("feed_pump", feedPump);
        tag.putBoolean("pumping", pumping);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        boiler = new Boiler(IronworksModule.boilerTierOf(getBlockState().getBlock()));
        boiler.restore(tag.getDouble("water"), tag.getDouble("steam"), tag.contains("grate") ? tag.getDouble("gas_fuel") : 0, tag.getDouble("fire"),
                tag.getDouble("scale"), !tag.contains("hard") || tag.getBoolean("hard"), tag.getBoolean("valve"),
                tag.getBoolean("fired"), tag.getInt("dry"));
        if (tag.contains("calcium")) boiler.recall(tag.getDouble("calcium"));
        if (tag.contains("grate")) {
            boiler.recall(com.trtr.component.MixtureNbt.read(tag.getCompound("grate")), tag.getDouble("water_k"));
        } else { // saved when the boiler only knew joules: call them coal, and the water hot if there was steam over it
            boiler.recall(FurnaceFuel.COAL.made().scaled(tag.getDouble("fuel") / FurnaceFuel.COAL.joules()),
                    tag.getDouble("steam") > 0 ? com.trtr.process.Solutions.BOILING_K : com.trtr.chem.Heat.AMBIENT_K);
        }
        pressureGauge = tag.getBoolean("pressure_gauge");
        waterGauge = tag.getBoolean("water_gauge");
        feedPump = tag.getBoolean("feed_pump");
        pumping = tag.getBoolean("pumping");
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    // ---- 测点

    @Override
    public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
        return java.util.Set.of(com.trtr.measure.Quantity.LEVEL, com.trtr.measure.Quantity.PRESSURE, com.trtr.measure.Quantity.TEMPERATURE);
    }

    @Override
    public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
        return switch (quantity) {
            case LEVEL -> 100 * boiler.waterFraction();
            case PRESSURE -> com.trtr.measure.Quantity.ATM_KPA * boiler.gaugeAtm();
            case TEMPERATURE -> boiler.waterMb() <= 0 ? Double.NaN : boiler.waterK();
            default -> Double.NaN;
        };
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return boiler.waterK();
    }

    @Override
    public void holdK(double kelvin) {}

    /** 没人的时候照样烧着：没有机器要汽，火压得很小；燃料烧完就熄，汽凝回水里，水慢慢凉。 */
    @Override
    public void away(long seconds) {
        double around = com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
        for (long left = seconds; left > 0; left--) {
            if (!boiler.lit() && boiler.steamJoules() < 1 && Math.abs(boiler.waterK() - around) < 0.1) break;
            if (boiler.step(around) != SteamRules.Failure.NONE) {
                explode();
                return;
            }
        }
        DeviceBlock.setLit(level, worldPosition, boiler.lit());
        setChanged();
    }
}
