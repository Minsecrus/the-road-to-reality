package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.trtr.block.Bellows;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.bloomery.FurnaceDoorBlock;
import com.trtr.component.FurnaceNbt;
import com.trtr.component.ShaftNbt;
import com.trtr.multiblock.Cell;
import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryTrial;
import com.trtr.process.Describing;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.ShaftFurnace;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.world.entity.player.Player;

/**
 * 块炼炉此刻的样子：界面画它，试算从它往下推。服务端从方块实体取，写成标签发给看着的人，客户端再读出来。
 *
 * @param furnace 炉缸，shaft 料柱：都是抄出来的一份
 * @param params  这一秒真正用的参数
 * @param bellows 每个风口外面的风箱在哪里，没接的是空
 * @param door    砌了炉门，doorOpen 是拆开着
 * @param lowK    手边的仪器读出的炉温，没有仪器是 0
 */
public record BloomeryState(FurnaceModel furnace, ShaftFurnace shaft, FurnaceParams params, int height, List<Optional<BlockPos>> bellows, boolean door, boolean doorOpen,
        int lowK, int highK) {
    public static final BloomeryState NONE = new BloomeryState(new FurnaceModel(), new ShaftFurnace(), FurnaceParams.builder().build(), 3, List.of(), false, false, 0, 0);

    public static BloomeryState of(BloomeryBlockEntity furnace, Player viewer) {
        List<Optional<BlockPos>> bellows = new ArrayList<>();
        for (BlockPos tuyere : furnace.tuyeres()) bellows.add(Optional.ofNullable(Bellows.against(furnace.getLevel(), tuyere)));
        BlockPos door = furnace.door();
        Describing.FireReading reading = com.trtr.knowledge.Senses.fire(viewer, furnace.temperature());
        boolean read = reading.kind() != Describing.FireKind.COLOUR;
        return new BloomeryState(furnace.furnace().copy(), furnace.shaft().copy(), furnace.stepParams(), furnace.height(), bellows, door != null,
                door != null && furnace.getLevel().getBlockState(door).getValue(FurnaceDoorBlock.OPEN), read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    // ---- 标签

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.put("furnace", FurnaceNbt.write(furnace));
        tag.put("shaft", ShaftNbt.write(shaft));
        // What a bloomery takes from its masonry; the rest of its numbers are the same for all of them.
        tag.putDouble("body", params.bodyJoulesPerK());
        tag.putDouble("rating", params.ratingK());
        tag.putInt("lining", params.lining().ordinal());
        tag.putInt("ambient", (int) Math.round(params.ambientK())); // whole kelvins: the passing day is not worth a packet every time
        tag.putDouble("damper", params.damper());
        tag.putInt("air", (int) Math.round(params.airK()));
        tag.putInt("height", height);
        tag.put("bellows", new LongArrayTag(bellows.stream().mapToLong(at -> at.map(BlockPos::asLong).orElse(Long.MIN_VALUE)).toArray()));
        tag.putBoolean("door", door);
        tag.putBoolean("door_open", doorOpen);
        tag.putInt("low", lowK);
        tag.putInt("high", highK);
        return tag;
    }

    public static BloomeryState read(CompoundTag tag) {
        if (tag.isEmpty()) return NONE;
        FurnaceModel furnace = new FurnaceModel();
        FurnaceNbt.read(tag.getCompound("furnace"), furnace);
        ShaftFurnace shaft = new ShaftFurnace();
        ShaftNbt.read(tag.getCompound("shaft"), shaft);
        FurnaceParams params = BloomeryRules.hearth(FurnaceParams.builder().body(tag.getDouble("body")).lining(tag.getDouble("rating"), Cell.Lining.values()[tag.getInt("lining")])
                .ambient(tag.getInt("ambient")).airAt(tag.getInt("air")).damper(tag.getDouble("damper"))).build();
        List<Optional<BlockPos>> bellows = new ArrayList<>();
        for (long at : tag.getLongArray("bellows")) bellows.add(at == Long.MIN_VALUE ? Optional.empty() : Optional.of(BlockPos.of(at)));
        return new BloomeryState(furnace, shaft, params, tag.getInt("height"), bellows, tag.getBoolean("door"), tag.getBoolean("door_open"), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 读出来的

    public double kelvin() {
        return furnace.temperature();
    }

    /** 接着风箱的有几个风口。 */
    public int blowers() {
        return (int) bellows.stream().filter(Optional::isPresent).count();
    }

    public BloomeryTrial.Plan trial() {
        return BloomeryTrial.plan(furnace, shaft, params, blowers(), height);
    }

    /** 再码上这几份料以后会怎样：拿着、指着的料还没放，先看得到。 */
    public BloomeryState with(com.trtr.chem.Mixture piece, double reducibility, int pieces) {
        ShaftFurnace more = shaft.copy();
        for (int i = 0; i < pieces; i++) more.charge(piece, height, reducibility);
        return new BloomeryState(furnace, more, params, height, bellows, door, doorOpen, lowK, highK);
    }
}
