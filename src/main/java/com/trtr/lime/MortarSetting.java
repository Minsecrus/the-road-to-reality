package com.trtr.lime;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.integration.ProgressLinks;
import com.trtr.knowledge.Milestones;
import com.trtr.multiblock.MasonryTags;
import com.trtr.process.LimeRules;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * 灰缝什么时候干（docs/023 惰性求值）：勾缝时记下到点的时刻，挂在区块上，只记还没干的。
 * 玩家走开、区块卸载都照样干。到点的砖在 {@link #set} 里当场就算硬化；方块状态由计划刻换掉，
 * 区块卸载期间到点的由随机刻补上。
 */
public final class MortarSetting {
    /** 泡在水里：吸不到空气里的 CO2，不干；水退了从头算。 */
    private static final long WET = Long.MAX_VALUE;
    /** 生灰砂浆：不会干，到时候爆裂（{@link MortaredBlock#tick}）。 */
    private static final long RAW = -1;

    /** 一块砖的灰缝：到点的时刻，谁勾的（他走开了也算他的）。 */
    private record Joint(long pos, long due, Optional<UUID> mason) {
        static final Codec<Joint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("pos").forGetter(Joint::pos),
                Codec.LONG.fieldOf("due").forGetter(Joint::due),
                UUIDUtil.CODEC.optionalFieldOf("mason").forGetter(Joint::mason)).apply(instance, Joint::new));
    }

    /** 一个区块里还没干的灰缝。 */
    public static final class Joints {
        static final Codec<Joints> CODEC = Joint.CODEC.listOf().xmap(Joints::new, joints -> List.copyOf(joints.open.values()));

        private final Long2ObjectOpenHashMap<Joint> open = new Long2ObjectOpenHashMap<>();

        Joints() {}

        private Joints(List<Joint> joints) {
            for (Joint joint : joints) open.put(joint.pos(), joint);
        }
    }

    static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    private static final Supplier<AttachmentType<Joints>> JOINTS = ATTACHMENTS.register("mortar_joints",
            () -> AttachmentType.builder(() -> new Joints()).serialize(Joints.CODEC, joints -> !joints.open.isEmpty()).build());

    @Nullable
    private static Joint joint(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(JOINTS) ? chunk.getData(JOINTS).open.get(pos.asLong()) : null;
    }

    private static void put(Level level, BlockPos pos, long due, Optional<UUID> mason) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(JOINTS).open.put(pos.asLong(), new Joint(pos.asLong(), due, mason));
        chunk.setUnsaved(true);
    }

    /** 砖不在了，或者已经干了。 */
    static void forget(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (chunk.hasData(JOINTS) && chunk.getData(JOINTS).open.remove(pos.asLong()) != null) chunk.setUnsaved(true);
    }

    /** 刚勾好一条石灰砂浆的缝，从 since 这一刻算起。 */
    public static void lay(ServerLevel level, BlockPos pos, @Nullable Player mason, long since) {
        begin(level, pos, Optional.ofNullable(mason).map(Player::getUUID), since);
    }

    /** 刚勾好一条生灰砂浆的缝：delay 刻以后爆裂。 */
    static void layRaw(ServerLevel level, BlockPos pos, int delay) {
        put(level, pos, RAW, Optional.empty());
        level.scheduleTick(pos, level.getBlockState(pos).getBlock(), delay);
    }

    static boolean raw(Level level, BlockPos pos) {
        Joint joint = joint(level, pos);
        return joint != null && joint.due() == RAW;
    }

    private static void begin(ServerLevel level, BlockPos pos, Optional<UUID> mason, long since) {
        boolean wet = MortaredBlock.wet(level, pos);
        put(level, pos, wet ? WET : since + LimeRules.MORTAR_CURE_TICKS, mason);
        if (!wet) wake(level, pos, since + LimeRules.MORTAR_CURE_TICKS);
    }

    private static void wake(ServerLevel level, BlockPos pos, long due) {
        level.scheduleTick(pos, level.getBlockState(pos).getBlock(), (int) Math.max(1, due - level.getGameTime()));
    }

    /** 这块砖的灰缝此刻干了没有。只看，不改方块：炉子扫描时问的就是这个。 */
    public static boolean set(Level level, BlockPos pos, BlockState state) {
        if (state.getValue(MasonryTags.CURED)) return true;
        Joint joint = joint(level, pos);
        return joint != null && joint.due() != RAW && level.getGameTime() >= joint.due();
    }

    /** 到点了就把方块换成硬化的。没有记录的（旧存档、命令放的）从现在算起。now 一般就是当前时刻。 */
    public static void settle(ServerLevel level, BlockPos pos, BlockState state, long now) {
        if (state.getValue(MasonryTags.CURED)) return;
        Joint joint = joint(level, pos);
        if (joint == null) {
            begin(level, pos, Optional.empty(), now);
        } else if (joint.due() == RAW || joint.due() == WET) {
            return;
        } else if (now < joint.due()) {
            wake(level, pos, joint.due()); // 泡过水，重新算过：早先排下的那一刻来早了
        } else {
            level.setBlock(pos, state.setValue(MasonryTags.CURED, true), 3);
            forget(level, pos);
            ProgressLinks.near(level, pos, "iron/mortar");
            ServerPlayer mason = joint.mason().map(level.getServer().getPlayerList()::getPlayer).orElse(null);
            if (mason != null) Milestones.award(mason, "iron/mortar");
        }
    }

    /** 旁边的方块变了：水来了就停，水退了从头算。 */
    static void neighbourChanged(ServerLevel level, BlockPos pos) {
        Joint joint = joint(level, pos);
        if (joint == null || joint.due() == RAW) return;
        boolean wet = MortaredBlock.wet(level, pos);
        if (wet != (joint.due() == WET)) begin(level, pos, joint.mason(), level.getGameTime());
    }

    private MortarSetting() {}
}
