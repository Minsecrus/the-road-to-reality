package com.trtr.heat;

import com.trtr.chem.Heat;
import com.trtr.chem.Solution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.InlineDevice;
import com.trtr.fluid.LiquidPort;
import com.trtr.ironworks.Device;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.knowledge.Cues;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Heated;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.process.PipeFlow;
import com.trtr.process.PipeHeat;
import com.trtr.process.SensoryCues;
import com.trtr.process.Solutions;
import com.trtr.process.Steam;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Serviced;
import com.trtr.upkeep.Upkeep;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 汽管上的几样设备（docs/059）：疏水器、减压阀、汽水换热器、暖气片、蓄汽器。 */
public final class SteamDevices {
    /** 五样共用的那一半：挨着汽管，空手右键看状态，每秒走一步。 */
    private abstract static class Base extends BlockEntity implements Device, SteamPort, Heated, Serviced {
        /** 上次有汽进来时的压力，atm；没有是 0。 */
        protected double atm;

        Base(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state);
        }

        protected Direction facing() {
            return getBlockState().getValue(DeviceBlock.FACING);
        }

        protected double ambientK() {
            return Atmosphere.ambientK(level, worldPosition);
        }

        @Override
        public boolean wants(ItemStack held) {
            return false;
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {}

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            second(server);
            SteamMains.second(server, this);
            setChanged();
        }

        protected void second(ServerLevel server) {}

        @Override
        @Nullable
        public Fault due() {
            return SteamMains.flooded(this);
        }

        protected void hot(boolean hot) {
            DeviceBlock.setLit(level, worldPosition, hot);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            save(tag);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            load(tag);
        }

        protected abstract void save(CompoundTag tag);

        protected abstract void load(CompoundTag tag);
    }

    // ---- 疏水器

    /**
     * 疏水器：浮子浮起来就放水，汽一来就关上。装在汽管最低的那一格旁边，别处的水淌不到它那儿。
     * 放出来的水滚烫，后面有汽压顶着，能自己爬上高处的回水管；没接管子就漏在地上。
     *
     * <p>水夹着锈冲过阀座，放得多了就关不严，汽跟着水一起跑。换一只铜阀芯就好。
     */
    public static final class Trap extends Base implements LiquidPort {
        /** 一寸的浮子式疏水器每小时放得下几百公斤。 */
        private static final double PASSES_MB = 200;
        /** 留着一口水做水封。 */
        private static final double HOLDS_MB = 400;
        /** 顶着背压也排得动，可是得留一半压差让水快些走（疏水器选型的老规矩）。 */
        private static final double LIFTS = 0.5;
        /** 阀孔只有针眼大，再高的汽压过了它也只剩这么几格水头，不会把回水管胀破。 */
        private static final double MOST_LIFT = 6;
        /** 放过这么多水，阀座就冲出了沟。真的要好几年，这里一天到晚放着水也就二十来天（为玩而定）。 */
        private static final double SEAT_MB = 400_000;
        /** 关不严的一寸疏水器，一小时白跑二三十公斤汽。 */
        private static final double LEAKS_W = 15_000;
        private double water, worn;
        private boolean spills;

        public Trap(BlockPos pos, BlockState state) {
            super(HeatModule.STEAM_TRAP_ENTITY.get(), pos, state);
        }

        @Override
        public boolean joins(boolean live, Direction side) {
            return true;
        }

        @Override
        public double drainRoom() {
            return Math.max(0, Math.min(PASSES_MB, HOLDS_MB - water));
        }

        @Override
        public void drained(double milliBuckets, double atm) {
            water += milliBuckets;
            worn += milliBuckets / SEAT_MB;
            this.atm = atm;
        }

        /** 阀座冲坏了几成；到一就漏汽。 */
        public double worn() {
            return worn;
        }

        @Override
        public Demand demands(boolean live) {
            return worn < 1 ? null : new Demand(1.02, LEAKS_W, 0, 0);
        }

        @Override
        public void delivered(boolean live, double joules, double atm) {
            if (joules <= 0 || !(level instanceof ServerLevel server)) return;
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 0.2, worldPosition.getZ() + 0.5, 6, 0.15, 0.05, 0.15, 0.05);
            if (level.random.nextInt(3) == 0) Cues.sound(server, worldPosition, SensoryCues.Sound.LEAK);
        }

        @Override
        public boolean wants(ItemStack held) {
            return worn > 0.5 && held.is(net.minecraft.world.item.Items.COPPER_INGOT);
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (!wants(held)) return;
            held.consume(1, player);
            worn = 0;
            level.playSound(null, worldPosition, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 0.8F, 1.2F);
            setChanged();
        }

        @Override
        @Nullable
        public Fault due() {
            Fault flooded = super.due();
            if (worn < 0.8) return flooded;
            Fault.Spare seat = Upkeep.just(net.minecraft.world.item.Items.COPPER_INGOT, 1);
            return Serviced.worse(flooded, Fault.of(this, worn < 1 ? "steam.trap_worn" : "steam.trap_leaks", "trap_seat", worn < 1 ? Fault.Urgency.SOON : Fault.Urgency.BAD, Fault.First.NOTHING, 250,
                    java.util.List.of(seat), who -> who.click(worldPosition, seat.part())));
        }

        @Override
        protected void second(ServerLevel server) {
            if (water > 1e-6 && server.getBlockEntity(worldPosition.below()) instanceof LiquidPort tank) {
                water -= Math.min(water, tank.fill(peek(water)));
            }
            double sent = water > 1e-6 ? FluidTransport.push(this) : 0;
            hot(water > 1e-6);
            spills = sent <= 0 && water > PASSES_MB;
            if (!spills) return;
            // Nowhere to go: it runs out on the ground, and the heat and the softened water with it.
            water -= PASSES_MB;
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 0.1, worldPosition.getZ() + 0.5, 4, 0.2, 0.05, 0.2, 0.02);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.DRIPPING_WATER, worldPosition.getX() + 0.5, worldPosition.getY() + 0.1, worldPosition.getZ() + 0.5, 4, 0.2, 0, 0.2, 0);
            Cues.sound(server, worldPosition, SensoryCues.Sound.HISS);
        }

        @Override
        public double freeMb() {
            return 0;
        }

        @Override
        public double fill(Solution incoming) {
            return 0;
        }

        @Override
        public double outflowMb() {
            return water;
        }

        @Override
        public double headY() {
            return worldPosition.getY() + 0.5 + Math.min(MOST_LIFT, LIFTS * PipeFlow.ATMOSPHERE * Math.max(0, atm - 1));
        }

        @Override
        public Solution peek(double milliBuckets) {
            return Solution.water(Math.min(milliBuckets, water)).atTemperature(Solutions.BOILING_K);
        }

        @Override
        public Solution drain(double milliBuckets) {
            Solution out = peek(milliBuckets);
            water -= out.waterMb();
            return out;
        }

        @Override
        public double measuredK() {
            return water > 1e-6 ? Solutions.BOILING_K : ambientK();
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage(Component.translatable("message.trtr.steam_trap." + (worn >= 1 ? "leaks" : spills ? "spills" : water > 1e-6 ? "draining" : "dry")), true);
        }

        @Override
        protected void save(CompoundTag tag) {
            tag.putDouble("water", water);
            tag.putDouble("worn", worn);
        }

        @Override
        protected void load(CompoundTag tag) {
            water = tag.getDouble("water");
            worn = tag.getDouble("worn");
        }
    }

    // ---- 减压阀

    /**
     * 减压阀：背面接生汽，正面接乏汽管。乏汽管里的压力掉到设定以下它才开，把生汽放过去补上。热一点不少，
     * 可是那股汽本来还能推一回机器：能用乏汽就别用它。设定压在蒸汽机的乏汽压力下面，所以总是先用乏汽。
     */
    public static final class Reducer extends Base {
        private static final double[] GAUGES = {0.1, 0.2, 0.3};
        /** 这么大一只阀一秒放得过多少汽，J：五百千瓦，一小时七八百公斤。 */
        private static final double PASSES = 500_000;
        private int setting = 2;
        private double held, passed;

        public Reducer(BlockPos pos, BlockState state) {
            super(HeatModule.REDUCING_VALVE_ENTITY.get(), pos, state);
        }

        @Override
        public boolean joins(boolean live, Direction side) {
            return side == (live ? facing().getOpposite() : facing());
        }

        public double setAtm() {
            return 1 + GAUGES[setting];
        }

        /** 上一秒放过去多少汽，W。 */
        public double passing() {
            return passed;
        }

        @Override
        public Demand demands(boolean live) {
            return live ? new Demand(setAtm() + 0.1, PASSES - held, 0, 0) : null;
        }

        @Override
        public void delivered(boolean live, double joules, double atm) {
            held += joules;
            this.atm = atm;
        }

        @Override
        public Supply supplies(boolean live) {
            return live ? null : new Supply(setAtm(), held);
        }

        @Override
        public void supplied(boolean live, double joules, double atm) {
            held = Math.max(0, held - joules);
            passed = joules;
            hot(joules > 1);
        }

        @Override
        public double measuredK() {
            return atm > 0.1 ? Steam.saturationK(atm) : ambientK();
        }

        @Override
        public void useEmpty(Player player) {
            if (player.isShiftKeyDown()) {
                setting = (setting + 1) % GAUGES.length;
                level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.5F, 1.3F);
                setChanged();
            }
            player.displayClientMessage(Component.translatable("message.trtr.reducing_valve", String.format(java.util.Locale.ROOT, "%.1f", GAUGES[setting]),
                    Component.translatable("message.trtr.reducing_valve." + (passed > 1 ? "open" : held > 1 ? "shut" : "starved"))), true);
        }

        @Override
        protected void save(CompoundTag tag) {
            tag.putInt("setting", setting);
            tag.putDouble("held", held);
        }

        @Override
        protected void load(CompoundTag tag) {
            setting = tag.contains("setting") ? Math.clamp(tag.getInt("setting"), 0, GAUGES.length - 1) : 2;
            held = tag.getDouble("held");
        }
    }

    // ---- 汽水换热器

    /**
     * 汽水换热器：水从一捆铜管里穿过，汽在管外面凝。一头接乏汽，另一头水管里出来的就是热水；
     * 挨着烟囱、炉子，烟气也烧得热它（省煤器就是这样）。给水从这里过一遍，锅炉少烧一截煤。
     */
    public static final class Calorifier extends Base implements InlineDevice, WasteHeat.Taker {
        private static final PipeFlow.Bore TUBES = new PipeFlow.Bore(0.08, 130);
        /** 一平方米的铜管，里面走水外面凝汽，每平方米每度约两千瓦。 */
        private static final double WATTS_PER_K = 2000;
        /** 管外面存得下多少热，J：水多起来之前先备着。 */
        private static final double HOLDS = 400_000;
        /**
         * 管子里结了 1 mol 碳酸钙，约四十微米厚，传热多隔这么多，K/W。真的水垢约是它的五六分之一：和锅炉一样，一般的河水满流一天一夜就隔掉一半
         * （为玩而定，{@link com.trtr.process.SteamRules#SCALE_PER_SECOND}）。
         */
        private static final double SCALE_K_PER_W = 1.4e-4;
        /** 水热过这里，溶着的碳酸氢钙开始往管壁上结；再热 SPAN_K 结掉一半。 */
        private static final double SCALES_FROM_K = 325, SPAN_K = 50;
        private double scale;
        private double held, shellK = Heat.AMBIENT_K, outK = Heat.AMBIENT_K, passed;
        private double drunk;

        public Calorifier(BlockPos pos, BlockState state) {
            super(HeatModule.CALORIFIER_ENTITY.get(), pos, state);
        }

        @Override
        public boolean joins(boolean live, Direction side) {
            return side.getAxis().isVertical() || side.getAxis() == facing().getAxis();
        }

        @Override
        public boolean drains() {
            return true;
        }

        /** 上一秒水带走多少热，W。 */
        public double watts() {
            return passed;
        }

        @Override
        public Demand demands(boolean live) {
            return new Demand(0, Math.max(0, HOLDS - held), 0, 0);
        }

        @Override
        public void delivered(boolean live, double joules, double atm) {
            if (joules <= 0) return;
            soak(joules, Steam.saturationK(atm));
            this.atm = atm;
        }

        private void soak(double joules, double kelvin) {
            shellK = held <= 0 ? kelvin : (shellK * held + kelvin * joules) / (held + joules);
            held += joules;
        }

        @Override
        public double takeHeat(double joules, double kelvin) {
            double taken = Math.min(joules, HOLDS - held);
            if (taken <= 0 || kelvin <= outK) return 0;
            soak(taken, Math.min(kelvin, 450)); // smoke is hotter, but it is the water side that sets the metal
            return taken;
        }

        @Override
        public PipeFlow.Bore bore() {
            return TUBES;
        }

        @Override
        public double metres() {
            return 4 * (1 + scale / 5);
        }

        /** 结了多厚：传热的本事剩几成。 */
        public double clean() {
            return 1 / (1 + WATTS_PER_K * SCALE_K_PER_W * scale);
        }

        /** 这份水热到 kelvin，一路上在管子里结下多少，mol。转着圈的水里钙只结一回，总添新水才一直结。 */
        private static double settles(Solution liquid, double kelvin) {
            return 0.5 * liquid.solutes().amountOf(com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE) * Math.clamp((kelvin - SCALES_FROM_K) / SPAN_K, 0, 1);
        }

        @Override
        public Solution through(Solution liquid) {
            double capacity = Solutions.heatCapacity(liquid), in = liquid.temperatureK();
            if (capacity <= 0 || held <= 0 || shellK <= in) return liquid;
            double wanted = capacity * (shellK - in) * (1 - Math.exp(-WATTS_PER_K * clean() / capacity)), out = in + Math.min(wanted, held) / capacity;
            double settled = settles(liquid, out);
            return (settled <= 0 ? liquid : liquid.plusSolute(com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE, -settled)).atTemperature(out);
        }

        @Override
        public void passed(Solution before, Solution after) {
            double taken = Solutions.heatCapacity(before) * (after.temperatureK() - before.temperatureK());
            held = Math.max(0, held - taken);
            drunk += taken;
            outK = after.temperatureK();
            scale += before.solutes().amountOf(com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE) - after.solutes().amountOf(com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE);
        }

        /** 灌一罐稀盐酸，垢就溶了：CaCO₃ + 2HCl → CaCl₂ + CO₂ + H₂O。酸用掉多少算多少。 */
        @Override
        public boolean wants(ItemStack held) {
            return scale > 1e-3 && com.trtr.ironworks.BoilerBlockEntity.descales(held);
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (!wants(held)) return;
            Solution acid = com.trtr.fluid.FluidItems.content(held);
            double dissolved = Math.min(scale, acid.solutes().amountOf(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID) / 2);
            scale -= dissolved;
            com.trtr.fluid.FluidItems.setContent(held, acid.plusSolute(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, -2 * dissolved).plusSolute(com.trtr.chem.FluidSubstances.CALCIUM_CHLORIDE, dissolved));
            level.playSound(null, worldPosition, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.7F, 1.2F);
            setChanged();
            useEmpty(player);
        }

        @Override
        @Nullable
        public Fault due() {
            Fault flooded = super.due();
            if (clean() > 0.7) return flooded;
            Fault.Spare acid = new Fault.Spare(com.trtr.ironworks.BoilerBlockEntity::descales, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR)), 1);
            return Serviced.worse(flooded, Fault.of(this, "calorifier.scaled", "descale_tubes", clean() < 0.4 ? Fault.Urgency.BAD : Fault.Urgency.SOON, Fault.First.NOTHING, 500, java.util.List.of(acid),
                    who -> who.click(worldPosition, acid.part())));
        }

        @Override
        protected void second(ServerLevel server) {
            passed = drunk;
            drunk = 0;
            hot(passed > 1);
        }

        @Override
        public double measuredK() {
            return outK;
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage((passed > 1 ? Component.translatable("message.trtr.calorifier.working", Senses.heat(this, outK))
                    : Component.translatable("message.trtr.calorifier." + (held > 1 ? "no_water" : "no_steam")))
                    .append(clean() < 0.9 ? Component.translatable("message.trtr.calorifier." + (clean() < 0.4 ? "caked" : "scaled")) : Component.empty()), true);
        }

        @Override
        protected void save(CompoundTag tag) {
            tag.putDouble("held", held);
            tag.putDouble("shell", shellK);
            tag.putDouble("scale", scale);
        }

        @Override
        protected void load(CompoundTag tag) {
            held = tag.getDouble("held");
            if (tag.contains("shell")) shellK = tag.getDouble("shell");
            scale = tag.getDouble("scale");
        }
    }

    // ---- 暖气片

    /**
     * 暖气片：铸铁的，里面走乏汽或者热水都行。汽管从背面、下面、两头接；热水管从左右两头穿过去，一片接一片串着，越往后水越凉。
     * 一组的散热面约五六平方米。屋里有了它，居民就少烧柴；挨着晾架、湿柴垛，就是一间烘房。
     */
    public static final class Radiator extends Base implements InlineDevice, RoomHeater {
        private static final PipeFlow.Bore WAYS = new PipeFlow.Bore(0.05, 100);
        private static final double WATTS_PER_K = 60;
        private boolean open = true;
        private double watts, got, given;
        /** 屋里的空气和墙慢慢才热起来；散多少热按这么多秒匀开，屋子和暖气片才不会一秒冷一秒热地打架。 */
        private static final double SMOOTH_SECONDS = 20;
        private double steady;

        public Radiator(BlockPos pos, BlockState state) {
            super(HeatModule.RADIATOR_ENTITY.get(), pos, state);
        }

        @Override
        public boolean joins(boolean live, Direction side) {
            return !live && side != facing() && side != Direction.UP;
        }

        @Override
        public boolean drains() {
            return true;
        }

        @Override
        public Demand demands(boolean live) {
            return open ? new Demand(0, Double.MAX_VALUE, WATTS_PER_K, ambientK()) : null;
        }

        @Override
        public void delivered(boolean live, double joules, double atm) {
            got += joules;
            this.atm = atm;
        }

        @Override
        public PipeFlow.Bore bore() {
            return WAYS;
        }

        /** 关上的时候水从旁通管过去，后面的照样暖。 */
        @Override
        public double metres() {
            return 3;
        }

        @Override
        public Solution through(Solution liquid) {
            double around = ambientK(), capacity = Solutions.heatCapacity(liquid);
            if (!open || capacity <= 0 || liquid.temperatureK() <= around) return liquid;
            return liquid.atTemperature(PipeHeat.arrives(liquid.temperatureK(), around, WATTS_PER_K, capacity / com.trtr.process.WaterScale.HEAT_J_PER_MB_K));
        }

        @Override
        public void passed(Solution before, Solution after) {
            got += Solutions.heatCapacity(before) * (before.temperatureK() - after.temperatureK());
        }

        @Override
        protected void second(ServerLevel server) {
            watts = got;
            given += got;
            got = 0;
            steady += (watts - steady) / SMOOTH_SECONDS;
            hot(watts > WATTS_PER_K * 15);
        }

        @Override
        public double watts() {
            return steady;
        }

        @Override
        public double collect() {
            double all = given;
            given = 0;
            return all;
        }

        @Override
        public double measuredK() {
            return ambientK() + watts / WATTS_PER_K;
        }

        @Override
        public void useEmpty(Player player) {
            if (player.isShiftKeyDown()) {
                open = !open;
                level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.5F, open ? 1.4F : 1.1F);
                setChanged();
            }
            player.displayClientMessage(open ? Component.translatable("message.trtr.cast_iron_radiator.open", Senses.heat(this, measuredK()))
                    : Component.translatable("message.trtr.cast_iron_radiator.shut"), true);
        }

        @Override
        public void setLevel(Level level) {
            super.setLevel(level);
            if (level instanceof ServerLevel server) RoomHeater.join(server, this);
        }

        @Override
        public void setRemoved() {
            if (level instanceof ServerLevel server) RoomHeater.leave(server, this);
            super.setRemoved();
        }

        @Override
        protected void save(CompoundTag tag) {
            tag.putBoolean("open", open);
            tag.putDouble("given", given);
        }

        @Override
        protected void load(CompoundTag tag) {
            open = !tag.contains("open") || tag.getBoolean("open");
            given = tag.getDouble("given");
        }
    }

    // ---- 蓄汽器

    /**
     * 蓄汽器（Ruths，1913）：一只包着保温层的厚壁圆筒，里面大半筒水。汽多的时候通进水里，水吸了热，压力跟着升；
     * 汽不够用了，管里的压力一掉，滚烫的水自己沸腾，把汽还出来。存的是热，也就是锅炉半夜白烧的那一份。
     * 一只装六十桶水，从十五个大气压放到半个，约二十兆焦（和锅炉同一把尺，一毫桶一克水）；要多存就多摆几只。
     */
    public static final class Accumulator extends Base implements LiquidPort, Measured, Away.Cools {
        public static final double CAPACITY_MB = 60_000;
        /** 上面要留一成半的汽空间，水面才不会让汽带走。 */
        private static final double FILL = 0.85;
        private static final double MAX_ATM = 16;
        /** 包着保温层的圆筒，几平方米的面。 */
        private static final double LOSS_W_PER_K = 8;
        /** 一秒进出至多这么多：水里的喷嘴只有那么几只。 */
        private static final double PASSES = 500_000;
        private double water;
        private double kelvin = Heat.AMBIENT_K;

        public Accumulator(BlockPos pos, BlockState state) {
            super(HeatModule.ACCUMULATOR_ENTITY.get(), pos, state);
        }

        @Override
        public boolean joins(boolean live, Direction side) {
            return true;
        }

        private double heat() {
            return water * Solutions.SPECIFIC_HEAT;
        }

        public double waterMb() {
            return water;
        }

        public double kelvin() {
            return kelvin;
        }

        /** 里面的水顶着多大的汽压，atm。 */
        public double innerAtm() {
            return water <= 1 ? 0 : Steam.saturationAtm(kelvin);
        }

        @Override
        public Demand demands(boolean live) {
            double inner = innerAtm();
            if (water <= 1 || water >= CAPACITY_MB * 0.98 || inner >= MAX_ATM) return null;
            return new Demand(inner + 0.05, Math.min(PASSES, heat() * (Steam.saturationK(MAX_ATM) - kelvin)), 0, 0);
        }

        @Override
        public void delivered(boolean live, double joules, double atm) {
            if (joules <= 0) return;
            // Up to the pressure it came at and no further: what it could not take in a second was never more than that.
            double condensed = joules / Solutions.VAPORISATION_J_PER_MB;
            kelvin = (heat() * kelvin + condensed * Solutions.SPECIFIC_HEAT * Solutions.BOILING_K + joules) / (heat() + condensed * Solutions.SPECIFIC_HEAT);
            water += condensed;
            this.atm = atm;
        }

        @Override
        public Supply supplies(boolean live) {
            double inner = innerAtm();
            if (inner <= 1.02) return null;
            return new Supply(live ? inner : Math.min(inner, SteamMains.SPENT_ATM - 0.05), Math.min(PASSES, heat() * (kelvin - Solutions.BOILING_K)));
        }

        @Override
        public void supplied(boolean live, double joules, double atm) {
            if (joules <= 0) return;
            double flashed = Math.min(water - 1, joules / Solutions.VAPORISATION_J_PER_MB);
            kelvin = (heat() * kelvin - joules - flashed * Solutions.SPECIFIC_HEAT * Solutions.BOILING_K) / (heat() - flashed * Solutions.SPECIFIC_HEAT);
            water -= flashed;
        }

        @Override
        protected void second(ServerLevel server) {
            kelvin = ambientK() + (kelvin - ambientK()) * keptEachSecond();
            hot(kelvin > Solutions.BOILING_K);
        }

        // —— 先灌大半筒水 ——

        @Override
        public double freeMb() {
            return Math.max(0, CAPACITY_MB * FILL - water);
        }

        @Override
        public double fill(Solution incoming) {
            double taken = Math.min(freeMb(), incoming.waterMb());
            if (taken <= 1e-6 || !com.trtr.ironworks.BoilerBlockEntity.feedWater(incoming) || innerAtm() > 1.5) return 0;
            kelvin = water + taken <= 0 ? kelvin : (water * kelvin + taken * incoming.temperatureK()) / (water + taken);
            water += taken;
            setChanged();
            return incoming.volumeMb() * taken / incoming.waterMb();
        }

        // —— 测点 ——

        @Override
        public Set<Quantity> quantities(Direction side) {
            return Set.of(Quantity.PRESSURE, Quantity.LEVEL, Quantity.TEMPERATURE);
        }

        @Override
        public double measure(Quantity quantity, Direction side) {
            return switch (quantity) {
                case PRESSURE -> Quantity.ATM_KPA * Math.max(0, innerAtm() - 1);
                case LEVEL -> 100 * water / CAPACITY_MB;
                case TEMPERATURE -> kelvin;
                default -> Double.NaN;
            };
        }

        @Override
        public double measuredK() {
            return kelvin;
        }

        // —— 走远以后 ——

        @Override
        public double heldK() {
            return kelvin;
        }

        @Override
        public void holdK(double kelvin) {
            this.kelvin = kelvin;
            setChanged();
        }

        @Override
        public double keptEachSecond() {
            double capacity = heat() + 50_000; // the shell itself: a hundred kilos of plate
            return capacity / (capacity + LOSS_W_PER_K);
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage(water <= 1 ? Component.translatable("message.trtr.steam_accumulator.empty")
                    : Component.translatable("message.trtr.steam_accumulator.status", Math.round(20 * water / CAPACITY_MB) * 5,
                            Senses.atmText(level, Math.max(0, innerAtm() - 1), MAX_ATM - 1)), true);
        }

        @Override
        protected void save(CompoundTag tag) {
            tag.putDouble("water", water);
            tag.putDouble("kelvin", kelvin);
        }

        @Override
        protected void load(CompoundTag tag) {
            water = tag.getDouble("water");
            if (tag.contains("kelvin")) kelvin = tag.getDouble("kelvin");
        }
    }

    private SteamDevices() {}
}
