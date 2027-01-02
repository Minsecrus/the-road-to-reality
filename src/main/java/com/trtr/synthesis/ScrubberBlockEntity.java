package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.GasReceiver;
import com.trtr.process.Corrosion;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.Scrubbing;
import com.trtr.process.Solutions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 洗涤塔（docs/014：CO2 用水或碱液洗去；氨氧化后的吸收；氟化氢的吸收与冰晶石合成）。
 * 塔底存洗液；气体从别的面进来，穿过洗液，尾气从出口那一面走。塔底也是反应槽：可以投固体，
 * 生成的沉淀慢慢沉底，空手取走。壳体按耐蚀表腐蚀，蚀穿就漏。
 */
public class ScrubberBlockEntity extends SynthesisBlockEntity implements GasReceiver, com.trtr.fluid.LiquidPort, com.trtr.fluid.Patching.Walled, com.trtr.heat.Away.Cools {
    public static final double THROUGHPUT_MOL = 20;
    public static final double SETTLE_FRACTION = 0.1;
    public static final double LEAK_MB = 100;
    /** 接了管道时塔底留住的洗液（占容量的比例）：多出来的才沿管道流走，气体总有东西可洗。 */
    public static final double HEEL_FRACTION = 0.5;

    private Solution solution = Solution.EMPTY;
    private Mixture sediment = Mixture.empty(Heat.AMBIENT_K);
    private Mixture buffer = Mixture.empty(Heat.AMBIENT_K);
    private int integrity = Corrosion.FULL_INTEGRITY;
    private int corrosionClock;

    public ScrubberBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.SCRUBBER_ENTITY.get(), pos, state);
    }

    public MaterialCompatibility.Material material() {
        return getBlockState().getBlock() instanceof ScrubberBlock block ? block.material() : MaterialCompatibility.Material.IRON;
    }

    public double capacityMb() {
        return getBlockState().getBlock() instanceof ScrubberBlock block ? block.capacityMb() : 1000;
    }

    public Solution solution() {
        return solution;
    }

    public Mixture sediment() {
        return sediment;
    }

    @Override
    public MaterialCompatibility.Material wall() {
        return material();
    }

    @Override
    public boolean drained() {
        return solution.isEmpty();
    }

    @Override
    public void mend(int points) {
        integrity = Math.min(Corrosion.FULL_INTEGRITY, integrity + points);
        setChanged();
    }

    @Override
    public int integrity() {
        return integrity;
    }

    public MaterialCompatibility.Rating rating() {
        return MaterialCompatibility.rating(material(), solution);
    }

    public double freeMb() {
        return integrity <= 0 ? 0 : Math.max(0, capacityMb() - solution.volumeMb());
    }

    /** 倒入洗液，返回收下的体积。 */
    public double fill(Solution incoming) {
        double free = freeMb();
        if (incoming.isEmpty() || free <= 1e-6) {
            return 0;
        }
        double volume = incoming.volumeMb();
        Solutions.Mixed mixed = Solutions.mix(solution, volume <= free ? incoming : incoming.portion(free), Scrubbing.registry());
        solution = mixed.solution();
        send(mixed.gas());
        setChanged();
        return Math.min(volume, free);
    }

    /** 进气口缓冲里还没洗的气体。 */
    public Mixture inlet() {
        return buffer;
    }

    /** 液口（docs/027 LiquidPort）：洗液随来随收，超过半塔的那部分沿管道流走。 */
    @Override
    public double outflowMb() {
        return Math.max(0, solution.volumeMb() - HEEL_FRACTION * capacityMb());
    }

    @Override
    public Solution peek(double milliBuckets) {
        return solution.portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = solution.portion(milliBuckets);
        double volume = solution.volumeMb();
        solution = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6 ? Solution.EMPTY : solution.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    public void addSolids(Mixture solids) {
        sediment = sediment.plusAll(solids);
        setChanged();
    }

    public Mixture takeSediment() {
        Mixture taken = sediment;
        sediment = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
        return taken;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        if (GasRouting.busy(this)) {
            return gas;
        }
        Mixture[] result = accept(buffer, gas, BUFFER_MOL);
        buffer = result[0];
        setChanged();
        return result[1];
    }

    @Override
    public void stepSecond() {
        if (integrity <= 0 && !solution.isEmpty()) {
            if (solution.solutes().contains(SynthesisSubstances.HYDROFLUORIC_ACID) && level != null) {
                level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(worldPosition).inflate(2),
                        victim -> victim instanceof Player || victim instanceof com.trtr.settler.SettlerEntity).forEach(victim -> SynthesisEvents.exposeToHf(victim, 1));
            }
            drain(LEAK_MB);
        }
        if (!solution.isEmpty()) {
            if (!sediment.isEmpty()) {
                Solutions.Separation dissolved = Solutions.dissolve(solution, sediment);
                solution = dissolved.solution();
                sediment = dissolved.solids();
            }
            Solutions.Reacted reacted = Solutions.react(solution, sediment, Scrubbing.registry());
            if (reacted.occurred()) {
                solution = reacted.solution();
                sediment = reacted.sediment();
                send(reacted.gas());
            }
        }
        Mixture[] parts = split(buffer, THROUGHPUT_MOL);
        buffer = parts[1];
        if (!parts[0].isEmpty()) {
            Scrubbing.Pass pass = Scrubbing.pass(parts[0], solution, Scrubbing.registry());
            solution = pass.liquid();
            send(pass.exhaust());
        }
        if (!solution.isEmpty()) {
            double capacity = Solutions.heatCapacity(solution) + com.trtr.heat.Fires.BODY_J_PER_K;
            double kelvin = com.trtr.heat.Fires.cool(level, worldPosition, solution.temperatureK(), capacity, SHELL_W_PER_K, Atmosphere.liquorK(level, worldPosition));
            if (level instanceof net.minecraft.server.level.ServerLevel server) kelvin -= com.trtr.heat.WasteHeat.chill(server, worldPosition, kelvin, capacity, TUBES_W_PER_K) / capacity;
            solution = solution.atTemperature(kelvin);
            Mixture suspended = solution.suspended();
            if (!suspended.isEmpty()) {
                Mixture down = suspended.totalMoles() < 1e-3 ? suspended : suspended.scaled(SETTLE_FRACTION);
                Mixture rest = suspended;
                for (var entry : down.asMap().entrySet()) {
                    rest = rest.plus(entry.getKey(), -entry.getValue());
                }
                sediment = sediment.plusAll(down);
                solution = solution.withSuspended(rest);
            }
        }
        if (++corrosionClock >= 60) {
            corrosionClock = 0;
            corrodeMinute();
        }
        com.trtr.fluid.FluidTransport.push(this);
    }

    /** 塔身自己散的，和挨着凉水时塔底盘管带走的，W/K。 */
    private static final double SHELL_W_PER_K = 60, TUBES_W_PER_K = 400;

    @Override
    public double keptEachSecond() {
        return com.trtr.heat.Fires.kept(level, worldPosition, solution.temperatureK(), Solutions.heatCapacity(solution) + com.trtr.heat.Fires.BODY_J_PER_K, SHELL_W_PER_K);
    }

    /** 一分钟的腐蚀；测试可以直接调用。 */
    public void corrodeMinute() {
        if (solution.isEmpty()) {
            return;
        }
        Corrosion.Result result = Corrosion.minute(material(), solution);
        solution = result.solution();
        send(result.gas());
        if (result.integrityLoss() > 0) {
            boolean sound = integrity > 0;
            integrity = Math.max(0, integrity - result.integrityLoss());
            if (sound && integrity <= 0) {
                sound(SoundEvents.ITEM_BREAK, 0.7F);
            }
        }
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return isContainer(held) || !solidsOf(held).isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (isContainer(held)) {
            Solution content = held(held);
            if (!content.isEmpty()) {
                afterPouring(player, hand, held, content, fill(content));
                sound(SoundEvents.BUCKET_EMPTY, 1.2F);
            } else if (FluidItems.capacity(held) > 0) {
                Solution taken = drain(FluidItems.capacity(held));
                if (!taken.isEmpty()) {
                    afterScooping(player, hand, held, taken);
                }
            }
        } else {
            addSolids(solidsOf(held));
            held.consume(1, player);
            sound(SoundEvents.SAND_PLACE, 1.0F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!sediment.isEmpty()) {
            give(player, FluidItems.crystals(takeSediment()));
            sound(SoundEvents.ITEM_PICKUP, 1.0F);
        }
        super.useEmpty(player);
    }

    @Override
    public void dropContents() {
        if (!sediment.isEmpty()) {
            drop(FluidItems.crystals(takeSediment()));
        }
    }

    @Override
    public Component status() {
        MutableComponent text = Component.translatable("message.trtr.scrubber", Math.round(solution.volumeMb()),
                Math.round(capacityMb()), integrity);
        top(text, solution.solutes());
        if (!sediment.isEmpty()) {
            text.append(" · ").append(Component.translatable("message.trtr.vessel_sediment", number(sediment.totalMoles())));
        }
        return text;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("solution", writeSolution(solution));
        tag.put("sediment", MixtureNbt.write(sediment));
        tag.put("buffer", MixtureNbt.write(buffer));
        tag.putInt("integrity", integrity);
        tag.putInt("corrosion_clock", corrosionClock);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        solution = tag.contains("solution") ? readSolution(tag.getCompound("solution")) : Solution.EMPTY;
        sediment = MixtureNbt.read(tag.getCompound("sediment"));
        buffer = MixtureNbt.read(tag.getCompound("buffer"));
        integrity = tag.contains("integrity") ? tag.getInt("integrity") : Corrosion.FULL_INTEGRITY;
        corrosionClock = tag.getInt("corrosion_clock");
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return solution.temperatureK();
    }

    @Override
    public void holdK(double kelvin) {
        solution = solution.atTemperature(kelvin);
    }

    @Override
    public double restK() {
        return solution.waterMb() > 0 ? com.trtr.fluid.Atmosphere.liquorK(level, worldPosition) : com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
    }
}
