package com.trtr.grid;

import com.trtr.process.PowerLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/**
 * 一档线的一头，只有画线和量距离要的那几样：在哪里、什么支架、朝哪边、几层瓷瓶。服务端和客户端用同一套几何。
 *
 * @param turn 横担的朝向，每格 45°，从 +X 转向 +Z；瓷套管是它伸出的方向（Direction 的序号）
 */
public record LineEnd(BlockPos pos, SupportKind kind, int turn, int layers) {
    /** 拉着的一根线：两头挂在哪里。 */
    public record Strand(Vec3 from, Vec3 to) {
        public double span() {
            return from.distanceTo(to);
        }

        public Vec3 at(double part, int heat, int ice) {
            return from.lerp(to, part).subtract(0, PowerLines.sag(span(), part, heat, ice), 0);
        }
    }

    public Vec3 centre() {
        return Vec3.atCenterOf(pos);
    }

    private Vec3 arm() {
        double angle = turn * Math.PI / 4;
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    /** 从方块底面中心算，沿横担 along、向上 up 个像素。 */
    private Vec3 pixel(double along, double up) {
        return Vec3.atBottomCenterOf(pos).add(arm().scale(along / 16)).add(0, up / 16, 0);
    }

    /** 第 index 根线挂在哪里。模型在 generate_x_lines_data.py 里，尺寸要一致。 */
    private Vec3 grip(int index, Vec3 toward) {
        return switch (kind) {
            case POLE -> pixel(index == 0 ? -15 : 15, 7.5 + 3 * layers);
            case TOWER -> index == 2 ? pixel(13, 26 - 2 * layers) : pixel(index == 0 ? -21 : 21, 3 - 2 * layers);
            case BUSHING -> {
                Direction out = Direction.from3DDataValue(turn);
                Vec3 tip = centre().add(Vec3.atLowerCornerOf(out.getNormal()).scale((-4.5 + 1.4 * layers) / 16));
                Vec3 gap = toward.subtract(tip);
                yield tip.add(new Vec3(gap.z, 0, -gap.x).normalize().scale((index - 1) * 0.12));
            }
        };
    }

    /** 避雷线架在杆顶、塔尖。 */
    private Vec3 peak() {
        return pixel(0, kind == SupportKind.TOWER ? 32 : 27);
    }

    /** 两头之间的几根线。两边的横担朝向相反时换一下左右，线不打叉。 */
    public static Strand[] strands(LineEnd a, LineEnd b) {
        int wires = Math.min(a.kind.wires, b.kind.wires);
        Vec3[] from = new Vec3[wires], to = new Vec3[wires];
        for (int i = 0; i < wires; i++) {
            from[i] = a.grip(i, b.centre());
            to[i] = b.grip(i, a.centre());
        }
        boolean crossed = from[0].distanceTo(to[0]) + from[1].distanceTo(to[1]) > from[0].distanceTo(to[1]) + from[1].distanceTo(to[0]) + 1e-6;
        Strand[] strands = new Strand[wires];
        for (int i = 0; i < wires; i++) strands[i] = new Strand(from[i], to[crossed && i < 2 ? 1 - i : i]);
        return strands;
    }

    public static Strand earthWire(LineEnd a, LineEnd b) {
        return new Strand(a.peak(), b.peak());
    }

    /** 横担该朝哪边：和线垂直；两档线拐弯时平分夹角。 */
    public static int turnFor(Vec3 first, Vec3 second) {
        Vec3 along = second == null ? first : first.normalize().subtract(second.normalize());
        if (along.horizontalDistanceSqr() < 1e-6) along = first;
        double arm = Math.atan2(along.z, along.x) + Math.PI / 2;
        return Math.floorMod((int) Math.round(arm / (Math.PI / 4)), 4);
    }

    public CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("pos", pos.asLong());
        tag.putByte("kind", (byte) kind.ordinal());
        tag.putByte("turn", (byte) turn);
        tag.putByte("layers", (byte) layers);
        return tag;
    }

    public static LineEnd read(CompoundTag tag) {
        return new LineEnd(BlockPos.of(tag.getLong("pos")), SupportKind.values()[Math.floorMod(tag.getByte("kind"), SupportKind.values().length)],
                tag.getByte("turn"), tag.getByte("layers"));
    }
}
