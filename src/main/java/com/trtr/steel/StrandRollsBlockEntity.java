package com.trtr.steel;

import java.util.Locale;

import com.trtr.block.RunningState;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.Cooling;
import com.trtr.forge.Workpieces;
import com.trtr.furnacegear.Outlet;
import com.trtr.ironworks.IronworksModule;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Flaw;
import com.trtr.process.Shafting;
import com.trtr.process.SteelCasting;
import com.trtr.process.SteelCasting.Strand;
import com.trtr.process.Steelmaking;
import com.trtr.synthesis.LadleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 连铸机最底下的拉矫辊（docs/014 钢锭与连铸）。从上到下：钢包、水冷铜模、几段带喷水的夹辊、拉矫辊。辊子把凝了壳的坯往下拉，
 * 剪成钢条，从正面推出去，前面是轧机、落锤就趁热直接进去。拉多快由人定，也听红石的；拉太快、水不够、钢水太烫，坯壳兜不住就漏钢。
 * 规则全在 {@link SteelCasting}。
 */
public class StrandRollsBlockEntity extends MechanicalBlockEntity {
    /** 夹着坯往下拉、剪断，W。 */
    public static final double WATTS = 2000;
    /** 凝透了的坯到剪子那里，心比皮热，平均一千一百八十摄氏度：比浇锭再开坯的热得多，直接进轧机。 */
    private static final double CUT_K = 1450;
    /** 漏出来的凝在机器里，凉多久才凿得下手，刻。 */
    private static final int COOLS_TICKS = 20 * 30;
    /** 铜模烧穿了要几块铜补。 */
    public static final int LINING_COPPER = 2;

    /** 从拉矫辊往上找到的一整台：几段夹辊，铜模在哪，上面的钢包。 */
    private record Line(int guides, BlockPos mould, @Nullable LadleBlockEntity ladle) {}

    private int setting = SteelCasting.NEW_SPEED;
    /** 凑不满一根的钢，和剪下来还没推出去的那根：它后面不再有坯，就是坯尾。 */
    private Mixture pending = Mixture.empty(Heat.AMBIENT_K);
    private ItemStack last = ItemStack.EMPTY;
    private boolean running;
    /** 这一炉的头一根已经剪下来了。 */
    private boolean begun;
    /** 轴停了，坯在辊子里站了几秒。 */
    private int stood;
    /** 漏在机器里凝住的钢，和漏的时候。 */
    private Mixture skull = Mixture.empty(Heat.AMBIENT_K);
    private long leakedAt;
    private boolean burnt;
    private double water = 1;
    private Strand state = Strand.SOUND;

    public StrandRollsBlockEntity(BlockPos pos, BlockState state) {
        super(SteelModule.STRAND_ROLLS_ENTITY.get(), pos, state);
    }

    @Nullable
    private Line line() {
        BlockPos at = worldPosition.above();
        int guides = 0;
        while (level.isLoaded(at) && level.getBlockState(at).is(SteelModule.STRAND_GUIDE.get())) {
            guides++;
            at = at.above();
        }
        if (!level.isLoaded(at) || !level.getBlockState(at).is(SteelModule.STRAND_MOULD.get())) return null;
        return new Line(guides, at, level.getBlockEntity(at.above()) instanceof LadleBlockEntity ladle ? ladle : null);
    }

    /** 钢包底下接着的连铸机，照它此刻的拉速和水；没接、没砌全是 null。漏过还没修好的也当没有。 */
    @Nullable
    public static com.trtr.process.LadleTrial.Caster under(net.minecraft.world.level.Level level, BlockPos ladle) {
        BlockPos at = ladle.below();
        if (!level.isLoaded(at) || !level.getBlockState(at).is(SteelModule.STRAND_MOULD.get())) return null;
        do at = at.below(); while (level.isLoaded(at) && level.getBlockState(at).is(SteelModule.STRAND_GUIDE.get()));
        if (!level.isLoaded(at) || !(level.getBlockEntity(at) instanceof StrandRollsBlockEntity rolls) || rolls.leaked()) return null;
        return new com.trtr.process.LadleTrial.Caster(ladle.getY() - at.getY() - 2, rolls.speed(), rolls.water);
    }

    /** 人定的，或者红石定的拉速，m/s。红石信号 15 是最快。 */
    public double speed() {
        int signal = level == null ? 0 : level.getBestNeighborSignal(worldPosition);
        return signal > 0 ? SteelCasting.MAX_SPEED * signal / 15 : SteelCasting.SPEEDS[setting];
    }

    public void setSpeed(int step) {
        setting = Math.floorMod(step, SteelCasting.SPEEDS.length);
        setChanged();
    }

    public boolean leaked() {
        return !skull.isEmpty() || burnt;
    }

    private boolean fed(@Nullable Line line) {
        return line != null && line.ladle() != null && SteelCasting.feeds(line.ladle().melt(), line.ladle().temperatureK());
    }

    @Override
    public double ratedSpeed() {
        return Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return level != null && !leaked() && (running || fed(line())) ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return running;
    }

    @Override
    protected void work(double ratio) {
        if (leaked()) return;
        Line line = line();
        if (!fed(line)) {
            if (running) finish(line);
            return;
        }
        LadleBlockEntity ladle = line.ladle();
        double speed = speed() * Math.min(1, ratio), iron = speed * SteelCasting.IRON_PER_METRE;
        if (speed <= 0) {
            if (running && ++stood > SteelCasting.setsIn(SteelCasting.superheat(ladle.melt(), ladle.temperatureK()), water)) jam(line); // it has set through between the rolls
            return;
        }
        stood = 0;
        double wanted = iron / Steelmaking.INGOT_FE_MOL * SteelCasting.WATER_PER_BAR;
        water = wanted <= 0 ? 1 : Math.min(1, Cooling.take(level, line.mould(), wanted) / wanted);
        double superheat = SteelCasting.superheat(ladle.melt(), ladle.temperatureK());
        SteelCasting.Pull pull = SteelCasting.pull(ladle.melt(), ladle.temperatureK(), line.guides(), speed, water);
        state = pull.strand();
        if (pull.broke()) {
            breakOut(line);
            return;
        }
        if (!running) show(line, true);
        pending = pending.plusAll(ladle.teem(iron).atTemperature(Heat.AMBIENT_K));
        Flaw flaw = SteelCasting.centre(superheat);
        int cut = (int) Math.floor(IronProperties.ironMol(pending) / Steelmaking.INGOT_FE_MOL + 1e-9);
        if (cut > 0) {
            Mixture each = pending.scaled(Steelmaking.INGOT_FE_MOL / IronProperties.ironMol(pending));
            pending = pending.minus(each.scaled(cut));
            for (int i = 0; i < cut; i++) {
                push(last);
                last = bar(each, begun ? flaw : SteelCasting.head());
                begun = true;
            }
            level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.5F, 0.6F);
        }
        running = true;
        if (level instanceof ServerLevel server) {
            BlockPos mould = line.mould();
            server.sendParticles(ParticleTypes.CLOUD, mould.getX() + 0.5, mould.getY() - 0.2, mould.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0.02);
            if (state == Strand.BULGING) {
                server.sendParticles(ParticleTypes.LAVA, mould.getX() + 0.5, mould.getY(), mould.getZ() + 0.5, 3, 0.2, 0, 0.2, 0);
                level.playSound(null, mould, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1, 0.6F);
            }
        }
        setChanged();
    }

    private ItemStack bar(Mixture each, Flaw flaw) {
        return IronworksModule.steelBar(each, flaw, 1, CUT_K, level.getGameTime(), Atmosphere.ambientK(level, worldPosition));
    }

    /** 推出去：正面挨着轧机、落锤就直接进去，不收的进容器，再不然落在地上。坯头坯尾剪下来不进机器，丢在一边。 */
    private void push(ItemStack bar) {
        if (bar.isEmpty()) return;
        BlockPos front = worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
        HotStock machine = level.isLoaded(front) && level.getBlockEntity(front) instanceof HotStock found ? found : null;
        if (machine != null && com.trtr.ironworks.Castings.flaw(bar).shrink() == 0) machine.insert(bar);
        if (bar.isEmpty()) return;
        if (machine == null) Outlet.give(level, front, front, bar);
        else net.minecraft.world.Containers.dropItemStack(level, front.getX() + 0.5, front.getY() + 1, front.getZ() + 0.5, bar);
    }

    /** 钢包空了，或者水口冻住了：坯尾拉出来，里头有缩管。凑不满一根的是一块碎铁。 */
    private void finish(@Nullable Line line) {
        if (!last.isEmpty()) push(com.trtr.ironworks.Castings.with(last, SteelCasting.head()));
        last = ItemStack.EMPTY;
        IronworksModule.skulls(pending).forEach(rest -> push(Workpieces.hot(rest, CUT_K, level, worldPosition)));
        stop(line);
    }

    private void stop(@Nullable Line line) {
        pending = Mixture.empty(Heat.AMBIENT_K);
        running = begun = false;
        state = Strand.SOUND;
        if (line != null) show(line, false);
        setChanged();
    }

    private void show(Line line, boolean hot) {
        for (BlockPos at = worldPosition.above(); at.getY() <= line.mould().getY(); at = at.above()) {
            BlockState part = level.getBlockState(at);
            BlockState now = part.hasProperty(StrandPartBlock.CLOGGED) ? part.setValue(RunningState.RUNNING, hot).setValue(StrandPartBlock.CLOGGED, !skull.isEmpty()) : part;
            if (now != part) level.setBlock(at, now, 2);
        }
    }

    /** 机器里从铜模到拉矫辊装着多少铁，mol。 */
    private static double inside(Line line) {
        return SteelCasting.IRON_PER_METRE * (SteelCasting.MOULD + line.guides());
    }

    /** 停得太久：坯冻在夹辊里，没漏，可是要凿出来。 */
    private void jam(Line line) {
        skull = pending.plusAll(line.ladle().teem(inside(line)).atTemperature(Heat.AMBIENT_K));
        if (!last.isEmpty()) push(last);
        last = ItemStack.EMPTY;
        leakedAt = level.getGameTime();
        level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.8F, 0.5F);
        stop(line);
    }

    /** 漏钢：坯壳破了，铜模到辊子里的钢水全淌出来，烧着近处的人和木头，凝在机器上。从铜模口漏的连铜模一起烧坏。 */
    private void breakOut(Line line) {
        boolean thin = state == Strand.THIN;
        skull = pending.plusAll(line.ladle().teem(inside(line)).atTemperature(Heat.AMBIENT_K));
        burnt = thin;
        if (!last.isEmpty()) push(last);
        last = ItemStack.EMPTY;
        leakedAt = level.getGameTime();
        BlockPos from = thin ? line.mould() : worldPosition;
        level.playSound(null, from, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 2, 0.5F);
        level.playSound(null, from, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.6F, 1.5F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, from.getX() + 0.5, from.getY(), from.getZ() + 0.5, 40, 0.5, 0.3, 0.5, 0);
            for (LivingEntity near : server.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).minmax(new AABB(from)).inflate(2))) {
                near.hurt(server.damageSources().lava(), 6);
                near.igniteForSeconds(5);
            }
            for (BlockPos ground : BlockPos.betweenClosed(worldPosition.offset(-2, -1, -2), worldPosition.offset(2, 1, 2))) {
                if (server.isEmptyBlock(ground) && server.getBlockState(ground.below()).isFlammable(server, ground.below(), net.minecraft.core.Direction.UP)) {
                    server.setBlockAndUpdate(ground, BaseFireBlock.getState(server, ground));
                }
            }
        }
        stop(line);
    }

    @Override
    public boolean wants(ItemStack held) {
        return burnt && held.is(Items.COPPER_INGOT);
    }

    /** 拿铜补铜模。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (burnt && skull.isEmpty() && (held.getCount() >= LINING_COPPER || player.hasInfiniteMaterials())) {
            held.consume(LINING_COPPER, player);
            burnt = false;
            level.playSound(null, worldPosition, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6F, 1.2F);
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    /** 空手：凿掉漏钢，看状态；潜行换拉速。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            setSpeed(setting + 1);
        } else if (!skull.isEmpty() && level.getGameTime() - leakedAt >= COOLS_TICKS) {
            IronworksModule.skulls(skull).forEach(piece -> KnappingMenu.give(player, piece));
            skull = Mixture.empty(Heat.AMBIENT_K);
            if (line() instanceof Line line) show(line, false);
            level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.6F, 1.4F);
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (!skull.isEmpty()) return Component.translatable("message.trtr.strand." + (level.getGameTime() - leakedAt < COOLS_TICKS ? "leaked_hot" : "leaked"));
        if (burnt) return Component.translatable("message.trtr.strand.burnt", LINING_COPPER);
        if (networkRefused()) return super.status();
        Line line = line();
        if (line == null) return Component.translatable("message.trtr.strand.no_mould");
        MutableComponent text = Component.translatable("message.trtr.strand.status", perMinute(speed()), line.guides());
        LadleBlockEntity ladle = line.ladle();
        if (ladle == null || ladle.melt().isEmpty()) return text.append(Component.translatable("message.trtr.strand." + (ladle == null ? "no_ladle" : "waiting")));
        if (!fed(line)) return text.append(Component.translatable("message.trtr.strand.cold"));
        if (SteelCasting.boil(ladle.melt()) > 0) text.append(Component.translatable("message.trtr.strand.boiling"));
        if (SteelCasting.centre(SteelCasting.superheat(ladle.melt(), ladle.temperatureK())).gas() > 0) text.append(Component.translatable("message.trtr.strand.hot"));
        if (running && water < 0.99) text.append(Component.translatable("message.trtr.strand.dry", Math.round(100 * water)));
        if (state == Strand.BULGING) text.append(Component.translatable("message.trtr.strand.bulging"));
        return text.append(Component.translatable("message.trtr.strand.fastest",
                perMinute(SteelCasting.fastest(line.guides(), SteelCasting.superheat(ladle.melt(), ladle.temperatureK()), 1))));
    }

    private static String perMinute(double speed) {
        return String.format(Locale.ROOT, "%.1f", 60 * speed);
    }

    @Override
    public void dropContents() {
        drop(last);
        IronworksModule.skulls(pending.plusAll(skull)).forEach(this::drop);
        last = ItemStack.EMPTY;
        pending = skull = Mixture.empty(Heat.AMBIENT_K);
        if (level != null && line() instanceof Line line) show(line, false);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("speed", setting);
        tag.put("pending", MixtureNbt.write(pending));
        if (!last.isEmpty()) tag.put("last", last.save(registries));
        tag.putBoolean("casting", running);
        tag.putBoolean("begun", begun);
        tag.put("skull", MixtureNbt.write(skull));
        tag.putLong("leaked_at", leakedAt);
        tag.putBoolean("burnt", burnt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        setting = Math.floorMod(tag.getInt("speed"), SteelCasting.SPEEDS.length);
        pending = MixtureNbt.read(tag.getCompound("pending"));
        last = ItemStack.parseOptional(registries, tag.getCompound("last"));
        running = tag.getBoolean("casting");
        begun = tag.getBoolean("begun");
        skull = MixtureNbt.read(tag.getCompound("skull"));
        leakedAt = tag.getLong("leaked_at");
        burnt = tag.getBoolean("burnt");
    }
}
