package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.mining.RockHardness;
import com.trtr.process.RockDamage;
import com.trtr.rockbreak.RockBreak;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 石匠（docs/021 职业表"采石场、凿台：取石、修石、砌筑标记好的墙"；docs/007 楔裂）。工位是一面采石旗。
 *
 * <ul>
 * <li><b>取石</b>：旗周围 {@value #RADIUS} 格内、不低于旗脚下的层状岩（标签 {@code trtr:layered_rock}），
 * 先用锤敲出裂纹（累积损伤到楔子吃得住的 {@code RockDamage.WEDGE_MIN_DAMAGE}），再打进木楔——
 * 每个楔子就是一次 {@code RockBreak.damage(…, WEDGE)}，和玩家浇水胀开木楔是同一个入口，木楔消耗掉。
 * 裂开掉出石坯。</li>
 * <li><b>修石</b>：石坯在旗边凿成方石，一坯一石（凿子配方的比例）。</li>
 * <li><b>砌墙</b>：手里有标好的图纸（{@link BlueprintItem}）时，照图纸自下而上把方石砌成料石墙，一块方石一格。
 * 只砌在自己聚落的范围里，只往空处砌，不拆任何东西。墙没砌完之前方石不交仓库。</li>
 * </ul>
 * "带徒弟"的凭据：主人背包里有过方石。
 */
public final class MasonJob extends Profession {
    public static final int RADIUS = 3;
    private static final int WEDGES = 4;
    private static final Predicate<ItemStack> WEDGE = stack -> stack.is(RockBreakModule.WOODEN_WEDGE.get());
    private static final Predicate<ItemStack> BLANK = stack -> stack.is(RockBreakModule.STONE_BLANK.get());
    private static final Predicate<ItemStack> SQUARED = stack -> stack.is(RockBreakModule.SQUARED_STONE.get());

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

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos course = nextCourse(worker, level);
        if (worker.carried(BLANK) > 0) {
            return new Task(station, 40, () -> {
                if (!worker.takeCarried(BLANK).isEmpty()) worker.carry(new ItemStack(RockBreakModule.SQUARED_STONE.get()));
            });
        }
        if (course != null && worker.carried(SQUARED) > 0) {
            return new Task(course, 20, () -> {
                if (level.getBlockState(course).canBeReplaced() && !worker.takeCarried(SQUARED).isEmpty()) {
                    level.setBlock(course, SettlerModule.ASHLAR.get().defaultBlockState(), 3);
                }
            });
        }
        if (course != null) {
            Task stone = fetch(worker, level, SQUARED, 16);
            if (stone != null) return stone;
        }
        Predicate<ItemStack> keep = WEDGE.or(course != null ? SQUARED : stack -> false);
        if (worker.carried(keep.negate()) > 0 && (course == null || worker.carriedCount() >= CARRY_LIMIT)) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
        // Quarrying: the nearest layered rock at or above the foot of the flag.
        BlockPos rock = Work.nearest(level, station, RADIUS, 2, worker.blockPosition(),
                (pos, state) -> pos.getY() >= station.getY() - 1 && RockBreak.isLayered(state) && RockBreak.isNaturalRock(state));
        if (rock == null) {
            return worker.carried(WEDGE.negate()) > 0 && course == null ? deposit(worker, level, WEDGE) : null;
        }
        if (RockBreak.damageAt(level, rock) < RockDamage.WEDGE_MIN_DAMAGE) {
            double hardness = RockHardness.of(level.getBlockState(rock), level, rock);
            int strikes = RockDamage.actionsToBreak(RockBreak.damageAt(level, rock) + (RockDamage.BROKEN - RockDamage.WEDGE_MIN_DAMAGE),
                    RockDamage.HAMMER_STRIKE, hardness);
            return new Task(rock, Math.max(10, strikes * 10), () -> {
                for (int strike = 0; strike < 4096 && RockBreak.damageAt(level, rock) < RockDamage.WEDGE_MIN_DAMAGE; strike++) {
                    if (RockBreak.damage(level, rock, RockDamage.HAMMER_STRIKE, RockBreak.Cause.HAMMER)) break;
                }
                collect(worker, level, rock);
            });
        }
        if (worker.carried(WEDGE) == 0) return fetch(worker, level, WEDGE, WEDGES);
        return new Task(rock, 40, () -> {
            if (!worker.takeCarried(WEDGE).isEmpty()) {
                RockBreak.damage(level, rock, RockDamage.WOODEN_WEDGE, RockBreak.Cause.WEDGE);
                collect(worker, level, rock);
            }
        });
    }

    private static void collect(SettlerEntity worker, ServerLevel level, BlockPos pos) {
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5))) {
            worker.carry(item.getItem().copy());
            item.discard();
        }
    }
}
