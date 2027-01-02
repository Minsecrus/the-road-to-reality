package com.trtr.town;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.settler.Profession;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 营造匠（docs/021 职业表）：守着工程牌，照测绘图一块一块地砌。料从仓库领，缺的那样先放下，砌砌得了的。镇上别处塌了、烧了，
 * 先放下新工程去修：打得上水、睡得了觉、遮得住雨的在前（{@link Stakes#ofBlock}）。
 *
 * <p>挡在图上的土石他挖开，别人放的东西一概不动，写在牌子上等主人来。够不着的高处要搭脚手架，仓库里得有。
 */
public final class BuilderJob extends Profession {
    /** 一回领这么多块。 */
    private static final int LOAD = 32;
    /** 站在地上够得着这么高；再高要脚手架，一格一件，用完还回去。 */
    private static final int ARM = 4;
    private static final int LAY_TICKS = 20, DIG_TICKS = 40;
    private static final Predicate<ItemStack> SCAFFOLD = stack -> stack.is(Items.SCAFFOLDING);

    BuilderJob() {
        super("builder");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(TownModule.WORKS_BOARD.get());
    }

    /** 照图放砖，不用主人先会。 */
    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return true;
    }

    @Override
    public int pause() {
        return 40;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof WorksBoardBlockEntity own)) return null;
        List<WorksBoardBlockEntity> boards = new ArrayList<>(WorksBoardBlockEntity.of(level, worker.settlement()));
        boards.removeIf(board -> board != own && !board.damaged());
        boards.sort(Comparator.comparing((WorksBoardBlockEntity board) -> !board.damaged()).thenComparing(board -> board.damaged() ? board.worst() : Stakes.Weight.LATER)
                .thenComparing(board -> board != own));
        boolean waits = false;
        for (WorksBoardBlockEntity board : boards) {
            for (WorksBoardBlockEntity.Gap gap : board.gaps()) {
                BlockState there = level.getBlockState(gap.at());
                if (Drawing.matches(there, gap.want()) || Drawing.follows(gap.want())) continue;
                if (!there.canBeReplaced()) {
                    if (!Drawing.natural(there)) continue; // somebody's: the owner has to clear it
                    Task dig = dig(worker, level, board, gap.at(), there);
                    if (dig != null) return dig;
                    waits = true;
                    continue;
                }
                if (!gap.want().canSurvive(level, gap.at())) continue; // what it stands on comes first
                Task lay = lay(worker, level, board, gap);
                if (lay != null) return lay;
                waits = true;
            }
        }
        if (waits) report(worker, level, "message.trtr.builder_no_material");
        else settled(worker);
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }

    /** 站在哪儿干：够得着的就在跟前，够不着的在它正下方，还要备着脚手架。 */
    private record Footing(BlockPos at, int scaffolds) {}

    private static Footing footing(ServerLevel level, BlockPos cell) {
        int[] grounds = new int[4];
        for (int side = 0; side < 4; side++) {
            BlockPos near = cell.relative(net.minecraft.core.Direction.from2DDataValue(side), 2);
            // Down from the cell itself, not from the sky: he may be at work under a roof.
            BlockPos.MutableBlockPos foot = near.mutable();
            while (foot.getY() > level.getMinBuildHeight() && level.getBlockState(foot.below()).getCollisionShape(level, foot.below()).isEmpty()) foot.move(net.minecraft.core.Direction.DOWN);
            grounds[side] = Math.min(cell.getY(), foot.getY());
        }
        // The second lowest: a wall has open ground on two sides of it, and one deep hole nearby is no matter.
        java.util.Arrays.sort(grounds);
        int ground = grounds[1];
        int high = cell.getY() - ground;
        return high <= ARM ? new Footing(cell, 0) : new Footing(new BlockPos(cell.getX(), ground + ARM - 1, cell.getZ()), high - ARM);
    }

    private Task lay(SettlerEntity worker, ServerLevel level, WorksBoardBlockEntity board, WorksBoardBlockEntity.Gap gap) {
        ItemStack cost = Drawing.cost(gap.want());
        Predicate<ItemStack> material = stack -> stack.is(cost.getItem());
        Footing footing = footing(level, gap.at());
        Need scaffold = new Need(SCAFFOLD, footing.scaffolds()), one = new Need(material, cost.getCount());
        if (!available(worker, level, one, scaffold)) return null;
        if (!one.met(worker) || !scaffold.met(worker)) {
            long cells = board.gaps().stream().filter(each -> each.want().is(gap.want().getBlock()) && !Drawing.follows(each.want())).count();
            Need load = new Need(material, (int) Math.min(LOAD, cells * cost.getCount()));
            return equip(worker, level, material.or(SCAFFOLD), available(worker, level, load, scaffold) ? load : one, scaffold);
        }
        settled(worker);
        return new Task(footing.at(), LAY_TICKS, () -> {
            if (!level.getBlockState(gap.at()).canBeReplaced() || !gap.want().canSurvive(level, gap.at())) return;
            ItemStack used = worker.takeCarried(material, cost.getCount());
            if (used.getCount() < cost.getCount()) {
                worker.carry(used);
                return;
            }
            put(level, worker, gap.at(), gap.want(), used);
        });
    }

    /** 照图上的样子放下去，机器带着它自己的成分、零件，门和床连同另一半。 */
    private static void put(ServerLevel level, SettlerEntity worker, BlockPos at, BlockState want, ItemStack used) {
        BlockState state = Block.updateFromNeighbourShapes(want, level, at);
        level.setBlock(at, state.isAir() ? want : state, Block.UPDATE_ALL);
        BlockItem.updateCustomBlockEntityTag(level, null, at, used);
        BlockEntity entity = level.getBlockEntity(at);
        if (entity != null) {
            entity.applyComponentsFromItemStack(used);
            entity.setChanged();
        }
        want.getBlock().setPlacedBy(level, at, level.getBlockState(at), worker, used);
        var sound = want.getSoundType(level, at, worker);
        level.playSound(null, at, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
    }

    private Task dig(SettlerEntity worker, ServerLevel level, WorksBoardBlockEntity board, BlockPos at, BlockState ground) {
        Predicate<ItemStack> tool = stack -> stack.is(ground.requiresCorrectToolForDrops() ? ItemTags.PICKAXES : ItemTags.SHOVELS);
        Footing footing = footing(level, at);
        if (!available(worker, level, new Need(tool, 1))) return null;
        if (worker.carried(tool) == 0) return equip(worker, level, tool, new Need(tool, 1));
        return new Task(footing.at(), DIG_TICKS, () -> {
            BlockState now = level.getBlockState(at);
            if (!Drawing.natural(now) || now.getDestroySpeed(level, at) < 0) return;
            ItemStack held = worker.findCarried(tool);
            List<ItemStack> spoil = Block.getDrops(now, level, at, level.getBlockEntity(at), worker, held);
            level.destroyBlock(at, false, worker);
            held.hurtAndBreak(1, level, worker, broken -> {});
            spoil.forEach(worker::carry);
        });
    }
}
