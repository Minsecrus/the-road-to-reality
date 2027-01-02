package com.trtr.ironworks;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.forge.Blooms;
import com.trtr.knowledge.Milestones;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.FurnaceParams;
import com.trtr.process.PuddleBath;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 搅炼炉（docs/014 炒钢、搅炼）：砖砌的封闭反射炉，火焰不接触炉料，靠炉顶上的高烟囱抽风。
 * 装生铁（至多 20 锭），烧到 1600 K 以上，拿搅棒不停地搅：每锭要搅 90 秒。搅好了空手取出铁团，回锻炉挤渣。
 * 没搅完就取，得到的是含碳较高的料。
 */
public class PuddlingFurnaceBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation, com.trtr.steel.SteelBath {

    /** 炉里的铁；每秒一步，试算（{@link com.trtr.process.SteelTrial}）走的也是它。 */
    private final PuddleBath inside = new PuddleBath();
    private long stirUntil = Long.MIN_VALUE;

    public PuddlingFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.PUDDLING_FURNACE_ENTITY.get(), pos, state);
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.closed().withMinRating(1850);
    }

    /** 炉顶上方的烟囱节数：内膛正上方任何一列，从炉顶那层往上数带烟囱标签的方块。 */
    static int chimneyCells(Level level, MasonryScan scan) {
        int top = Integer.MIN_VALUE;
        for (MasonryScan.Pos cell : scan.interior()) top = Math.max(top, cell.y());
        int best = 0;
        for (MasonryScan.Pos cell : scan.interior()) {
            if (cell.y() != top) continue;
            int count = 0;
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(cell.x(), top + 2, cell.z());
            while (level.getBlockState(cursor).is(Atmosphere.CHIMNEY)) {
                count++;
                cursor.move(0, 1, 0);
            }
            best = Math.max(best, count);
        }
        return best;
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.stack(chimneyCells(level, scan))
                .air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL).build();
    }

    @Override
    public Mixture bath() {
        return inside.bath();
    }

    /** 炉里的铁，别动它。 */
    public PuddleBath inside() {
        return inside;
    }

    /** 搅一下还管几秒。 */
    public double stirringSeconds() {
        return level == null || stirUntil <= level.getGameTime() ? 0 : (stirUntil - level.getGameTime()) / 20.0;
    }

    @Override
    public double bathK() {
        return furnace.temperature();
    }

    @Override
    public boolean fluid() {
        return inside.fluid(furnace.temperature());
    }

    /** 池子里的碳按搅到几成算，装进去的成分不动。 */
    @Override
    public com.trtr.process.Refining.Reading reading() {
        Steelmaking.Puddled now = inside.now();
        return com.trtr.process.Refining.read(now.metal().plusAll(now.slag()), fluid() ? Math.max(bathK(), com.trtr.chem.TRTRSubstances.IRON.meltK()) : 0);
    }

    public double ingots() {
        return Steelmaking.ironMol(bath()) / Steelmaking.INGOT_FE_MOL;
    }

    public double progress() {
        return inside.progress();
    }

    /** 装一锭生铁；开始搅了或装满了返回 false。 */
    /** 此刻收不收这一份生铁（漏斗先问再给）。 */
    public boolean wouldCharge(Mixture pig) {
        return structureValid() && inside.takes(pig);
    }

    public boolean charge(Mixture pig) {
        if (!wouldCharge(pig)) {
            return false;
        }
        inside.charge(pig);
        setChanged();
        return true;
    }

    /** 搅一下：之后 10 秒内算在搅。炉子不够热时搅不动。 */
    public boolean stir() {
        if (level == null || !inside.fluid(furnace.temperature())) {
            return false;
        }
        stirUntil = level.getGameTime() + Steelmaking.STIR_HOLD_SECONDS * 20L;
        return true;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return bath();
    }

    @Override
    protected void process() {
        furnace.takeBurnt(com.trtr.process.FurnaceFuel.COAL, Integer.MAX_VALUE);
        furnace.takeBurnt(com.trtr.process.FurnaceFuel.COKE, Integer.MAX_VALUE);
        if (level != null) inside.second(furnace.temperature(), level.getGameTime() <= stirUntil);
    }

    /** 取出铁团：按搅炼进度得到的铁，裹上一成渣，分成每团 25 mol 铁左右；裹不下的渣另外扒出来。 */
    public java.util.List<ItemStack> takeBalls() {
        java.util.List<ItemStack> balls = new java.util.ArrayList<>();
        if (bath().isEmpty() || level == null) return balls;
        Steelmaking.Puddled heat = inside.now();
        double total = IronProperties.ironMol(heat.metal());
        int count = Math.max(1, (int) Math.ceil(total / Steelmaking.PUDDLE_BALL_FE_MOL - 1e-9));
        double wrapped = heat.metal().totalMass() * Steelmaking.PUDDLE_BALL_SLAG_PERCENT / (100 - Steelmaking.PUDDLE_BALL_SLAG_PERCENT);
        double held = heat.slag().isEmpty() ? 0 : Math.min(1, wrapped / heat.slag().totalMass());
        Mixture each = heat.metal().plusAll(heat.slag().scaled(held)).scaled(1.0 / count);
        for (int i = 0; i < count; i++) {
            balls.add(Blooms.createHot(each, Math.max(1200, furnace.temperature() - 200), level.getGameTime(), ambientK()));
        }
        balls.addAll(IronworksModule.slagPieces(heat.slag().scaled(1 - held), furnace.temperature(), level, worldPosition));
        if (level instanceof ServerLevel server) Atmosphere.release(server, worldPosition, heat.gases());
        if (progress() >= 1 && level instanceof ServerLevel server) {
            Milestones.awardNear(server, worldPosition, 16, "steam/puddling");
        }
        inside.clear();
        setChanged();
        return balls;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return IronworksModule.isPig(stack) || stack.is(IronworksModule.RABBLE.get()) || stack.is(IronworksModule.SAMPLING_SPOON.get());
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(IronworksModule.RABBLE.get())) {
            if (!stir()) return false;
            stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            return true;
        }
        if (stack.is(IronworksModule.SAMPLING_SPOON.get())) {
            inside.restore(Samples.scoop(player, this, bath(), inside.now().metal(), furnace.temperature() >= Steelmaking.PUDDLE_MIN_K), inside.stirred());
            setChanged();
            return true;
        }
        if (charge(IronworksModule.freeCarbon(com.trtr.component.Compositions.of(stack)))) {
            stack.consume(1, player);
            return true;
        }
        return false;
    }

    /** 空手打开界面（{@link com.trtr.scene.BathMenu}）；没砌好的说哪里不对，蹲下空手还是取铁团。 */
    @Override
    public boolean open(Player player) {
        return structureValid() && com.trtr.scene.BathMenu.open(player, this);
    }

    @Override
    public void useEmpty(Player player) {
        if (inside.stirred() > 0) {
            takeBalls().forEach(ball -> KnappingMenu.give(player, ball));
        }
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.puddling.status", fireColorText(), fuelCount(),
                String.format(Locale.ROOT, "%.0f", ingots()), Component.translatable("sense.trtr.puddle." + look()));
    }

    /** 搅炼工看的就是这几样：碳烧得旺时液面冒蓝火苗，碳少了铁的熔点升上去，池子发稠，最后收成一团。 */
    private String look() {
        if (bath().isEmpty()) return "empty";
        if (progress() >= 1) return "balled";
        if (furnace.temperature() < Steelmaking.PUDDLE_MIN_K) return "pasty";
        return inside.stirred() <= 0 ? "waiting" : progress() < 0.3 ? "fluid" : progress() < 0.75 ? "candles" : "thick";
    }

    @Override
    protected void spill() {
        // a furnace that falls in loses its bath as cold pig
        IronworksModule.pigs(bath()).forEach(this::drop);
        inside.clear();
    }

    @Override
    public void dropContents() {
        spill();
        dropFuel();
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
}
