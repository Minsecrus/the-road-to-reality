package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.lime.LimeModule;
import com.trtr.lime.MortarItem;
import com.trtr.lime.MortaredBlock;
import com.trtr.mining.RockHardness;
import com.trtr.process.RockDamage;
import com.trtr.rockbreak.DrillHoleBlockEntity;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.rockbreak.StoneGrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 石匠（docs/021 职业表"采石场、凿台：取石、修石、砌筑标记好的墙"；docs/007 楔裂）。工位是一面采石旗。
 *
 * <ul>
 * <li><b>取石</b>：旗周围 {@value #RADIUS} 格内露着一面的岩石。层状岩（标签 {@code trtr:layered_rock}）用石锤敲出裂纹，
 * 打进干木楔，泼水胀开；花岗岩这样没有层理的，用钢钎打一个眼，再用铁楔羽楔劈。裂下来的都是石坯。
 * 工具照常磨损，木楔用掉，水要在手边（几步内有水，或仓库里有一桶）。</li>
 * <li><b>修石</b>：石坯用凿子修成方石，一坯一石，凿子磨损；硬石要钢凿，软石铜凿就行（{@link StoneGrade}）。</li>
 * <li><b>砌墙</b>：手里有标好的图纸（{@link BlueprintItem}）时，照图纸自下而上砌。有方石就砌料石墙（干砌，本模组没有勾缝的料石），
 * 没有方石就用仓库里的砖。墙上的砖，仓库里有石灰砂浆或水硬砂浆就勾上缝，变成砂浆砌砖；没陈伏的生灰砂浆他不用。
 * 只砌在自己聚落的范围里，只往空处砌，不拆任何东西。墙没砌完之前方石不交仓库。</li>
 * </ul>
 * "带徒弟"的凭据：主人背包里有过方石。
 */
public final class MasonJob extends Profession {
    public static final int RADIUS = 3;
    private static final int WEDGES = 4;
    private static final Predicate<ItemStack> BLANK = stack -> stack.is(RockBreakModule.STONE_BLANK.get());
    private static final Predicate<ItemStack> SQUARED = stack -> stack.is(RockBreakModule.SQUARED_STONE.get());
    private static final Predicate<ItemStack> BRICKS = stack -> stack.is(Items.BRICKS);
    private static final Predicate<ItemStack> HYDRAULIC = stack -> stack.is(LimeModule.HYDRAULIC_MORTAR.get());
    private static final Predicate<ItemStack> MORTAR = HYDRAULIC.or(stack -> stack.is(LimeModule.LIME_MORTAR.get()));
    private static final Predicate<ItemStack> TOOLS = RockWork.HAMMER.or(RockWork.WOODEN_WEDGE).or(RockWork.DRILL)
            .or(RockWork.IRON_WEDGE).or(RockWork.PAIL).or(StoneGrade::isChisel);

    MasonJob() {
        super("mason", 2);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.QUARRY_FLAG.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(RockBreakModule.SQUARED_STONE.get());
    }

    /** 图纸上下一个要砌的格子；没有图纸、砌完了返回 null。 */
    @Nullable
    public static BlockPos nextCourse(SettlerEntity worker, ServerLevel level) {
        BlueprintItem.Wall plan = worker.sheet().get(SettlerModule.WALL_PLAN.get());
        Settlement settlement = worker.settlement();
        if (plan == null || settlement == null) return null;
        for (BlockPos cell : plan.cells()) {
            if (level.isLoaded(cell) && settlement.contains(cell) && level.getBlockState(cell).canBeReplaced()) return cell;
        }
        return null;
    }

    /** 图纸上下一块还没勾缝的砖；没有返回 null。 */
    @Nullable
    private static BlockPos nextJoint(SettlerEntity worker, ServerLevel level) {
        BlueprintItem.Wall plan = worker.sheet().get(SettlerModule.WALL_PLAN.get());
        Settlement settlement = worker.settlement();
        if (plan == null || settlement == null) return null;
        for (BlockPos cell : plan.cells()) {
            if (level.isLoaded(cell) && settlement.contains(cell) && MortarItem.mortared(level.getBlockState(cell)) != null) return cell;
        }
        return null;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos course = nextCourse(worker, level);
        Predicate<ItemStack> keep = TOOLS.or(course != null ? SQUARED.or(BRICKS) : stack -> false)
                .or(worker.sheet().has(SettlerModule.WALL_PLAN.get()) ? MORTAR : stack -> false);
        if (worker.carried(BLANK) > 0) {
            Task dress = dress(worker, level, station, keep);
            if (dress != null) return dress;
        }
        if (course != null) {
            Task lay = lay(worker, level, course);
            if (lay != null) return lay;
        }
        BlockPos joint = nextJoint(worker, level);
        if (joint != null) {
            Task point = point(worker, level, joint);
            if (point != null) return point;
        }
        if (worker.carried(keep.negate()) > 0 && (course == null || worker.carriedCount() >= CARRY_LIMIT)) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
        return quarry(worker, level, station);
    }

    // ---- 修石

    /** 石坯配一把修得动它的凿子修成方石，凿子掉一点耐久（和凿石配方一样）。没有合用的凿子返回 null，石坯原样交仓库。 */
    @Nullable
    private Task dress(SettlerEntity worker, ServerLevel level, BlockPos station, Predicate<ItemStack> keep) {
        ItemStack next = worker.findCarried(BLANK);
        Predicate<ItemStack> chisel = stack -> StoneGrade.isChisel(stack) && StoneGrade.of(next).cutBy(stack);
        Task fetch = equip(worker, level, keep.or(BLANK), new Need(chisel, 1));
        if (fetch != null) {
            if (available(worker, level, new Need(chisel, 1))) return fetch;
            report(worker, level, "message.trtr.mason_no_chisel");
            return null;
        }
        if (worker.carried(chisel) == 0) return null;
        settled(worker);
        return new Task(station, 40, () -> {
            ItemStack blade = worker.findCarried(chisel);
            ItemStack blank = worker.findCarried(BLANK);
            if (blade.isEmpty() || !StoneGrade.of(blank).cutBy(blade) || worker.takeCarried(BLANK).isEmpty()) return;
            blade.hurtAndBreak(1, level, worker, broken -> {});
            worker.carry(new ItemStack(RockBreakModule.SQUARED_STONE.get()));
        });
    }

    // ---- 砌墙

    @Nullable
    private Task lay(SettlerEntity worker, ServerLevel level, BlockPos course) {
        for (boolean ashlar : new boolean[] {true, false}) {
            Predicate<ItemStack> stone = ashlar ? SQUARED : BRICKS;
            Block block = ashlar ? SettlerModule.ASHLAR.get() : Blocks.BRICKS;
            if (worker.carried(stone) > 0) {
                return new Task(course, 20, () -> {
                    if (level.getBlockState(course).canBeReplaced() && !worker.takeCarried(stone).isEmpty()) {
                        level.setBlock(course, block.defaultBlockState(), 3);
                    }
                });
            }
            Task fetch = fetch(worker, level, stone, 16);
            if (fetch != null) return fetch;
        }
        return null;
    }

    /** 给墙上的一块砖勾缝；水边的砖只有水硬砂浆才凝得住。 */
    @Nullable
    private Task point(SettlerEntity worker, ServerLevel level, BlockPos joint) {
        Predicate<ItemStack> mortar = MortaredBlock.wet(level, joint) ? HYDRAULIC : MORTAR;
        if (worker.carried(mortar) == 0) return fetch(worker, level, mortar, 16);
        return new Task(joint, 20, () -> {
            for (Direction side : Direction.values()) {
                if (Hands.click(worker, level, joint, side, mortar, false)) return;
            }
        });
    }

    // ---- 取石

    @Nullable
    private Task quarry(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos layered = Work.nearest(level, station, RADIUS, 2, worker.blockPosition(),
                (pos, state) -> pos.getY() >= station.getY() - 1 && !pos.equals(station.below()) && RockBreak.isLayered(state)
                        && RockBreak.isNaturalRock(state) && RockWork.exposed(level, pos));
        if (layered != null) return split(worker, level, layered);
        // Rock without a grain: only what stands above the ground, so that he does not quarry the floor from under his feet.
        boolean kit = available(worker, level, new Need(RockWork.IRON_WEDGE, 1));
        BlockPos massive = !kit ? null : Work.nearest(level, station, RADIUS, 2, worker.blockPosition(),
                (pos, state) -> pos.getY() >= station.getY() && (level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole && hole.charge() == 0
                        || RockBreak.isNaturalRock(state) && !RockBreak.isOre(state)) && RockWork.exposed(level, pos));
        if (massive != null) {
            Task task = plugAndFeather(worker, level, massive);
            if (task != null) return task;
        }
        return deposit(worker, level, stack -> false);
    }

    /** 层状岩：敲出裂纹 → 木楔 → 水。 */
    @Nullable
    private Task split(SettlerEntity worker, ServerLevel level, BlockPos rock) {
        if (RockBreak.isWedged(level, rock)) {
            if (RockWork.waterAtHand(worker, level, rock)) return new Task(rock, 20, () -> RockWork.douse(worker, level, rock));
            Task pail = fetch(worker, level, RockWork.PAIL, 1);
            if (pail == null) report(worker, level, "message.trtr.mason_no_water");
            return pail;
        }
        if (RockBreak.damageAt(level, rock) < RockDamage.WEDGE_MIN_DAMAGE) {
            if (worker.carried(RockWork.HAMMER) == 0) {
                Task hammer = fetch(worker, level, RockWork.HAMMER, 1);
                if (hammer == null) report(worker, level, "message.trtr.mason_no_tools");
                return hammer;
            }
            double hardness = RockHardness.of(level.getBlockState(rock), level, rock);
            int strikes = RockDamage.actionsToBreak(RockBreak.damageAt(level, rock) + (RockDamage.BROKEN - RockDamage.WEDGE_MIN_DAMAGE),
                    RockDamage.HAMMER_STRIKE, hardness);
            return new Task(rock, Math.max(1, Math.min(strikes, RockWork.BLOWS)) * RockWork.BLOW_TICKS,
                    () -> RockWork.hammer(worker, level, rock, RockDamage.WEDGE_MIN_DAMAGE));
        }
        if (worker.carried(RockWork.WOODEN_WEDGE) == 0) {
            Task wedges = fetch(worker, level, RockWork.WOODEN_WEDGE, WEDGES);
            if (wedges == null) report(worker, level, "message.trtr.mason_no_tools");
            return wedges;
        }
        settled(worker);
        return new Task(rock, 40, () -> Hands.click(worker, level, rock, RockWork.WOODEN_WEDGE));
    }

    /** 没有层理的岩石：钢钎打眼，铁楔羽楔劈下石坯。缺钢钎返回 null。 */
    @Nullable
    private Task plugAndFeather(SettlerEntity worker, ServerLevel level, BlockPos rock) {
        boolean drilled = level.getBlockEntity(rock) instanceof DrillHoleBlockEntity;
        Need drill = new Need(RockWork.DRILL, drilled ? 0 : 1);
        Need wedge = new Need(RockWork.IRON_WEDGE, 1);
        if (!available(worker, level, drill, wedge)) return null;
        Task kit = equip(worker, level, TOOLS, drill, wedge);
        if (kit != null) return kit;
        settled(worker);
        if (!drilled) {
            Direction face = Direction.UP;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(rock.relative(side)).getCollisionShape(level, rock.relative(side)).isEmpty()) face = side;
            }
            Direction open = face;
            return new Task(rock, RockWork.DRILL_BLOWS * RockWork.DRILL_TICKS, () -> RockWork.drill(worker, level, rock, open));
        }
        return new Task(rock, 20, () -> {
            Hands.click(worker, level, rock, RockWork.IRON_WEDGE);
            RockWork.gather(worker, level, rock);
        });
    }
}
