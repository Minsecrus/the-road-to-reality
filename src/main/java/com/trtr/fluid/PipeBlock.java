package com.trtr.fluid;

import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 管道（docs/018「容器与管道」）：内径、材质；过多少水看落差、长短和粗细（{@link FluidTransport}）。木槽只能自流。六面都接，接着的面伸出一段。 */
public class PipeBlock extends ConnectedBlock {
    /** 外面包着毡。木槽敞着口，包不住。 */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty LAGGED =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("lagged");
    private final com.trtr.process.PipeFlow.Bore bore;
    private final Material material;
    private final boolean gravityOnly;

    /** millimetres 是内径。算作实心：流过来的水冲不掉它，不然池底管口下面的管子头一个被冲走。 */
    public PipeBlock(Properties properties, int millimetres, Material material, boolean gravityOnly) {
        super(properties.forceSolidOn(), gravityOnly ? box(3, 4, 3, 13, 10, 13) : box(5, 5, 5, 11, 11, 11),
                gravityOnly ? PipeBlock::troughArm : side -> arm(side, 3));
        this.bore = new com.trtr.process.PipeFlow.Bore(millimetres / 1000.0, smoothness(material));
        this.material = material;
        this.gravityOnly = gravityOnly;
        registerDefaultState(defaultBlockState().setValue(LAGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LAGGED);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        return gravityOnly ? super.useItemOn(stack, state, level, pos, player, hand, hit) : com.trtr.heat.SteamPipeBlock.wrap(stack, state, level, pos, player);
    }

    private static VoxelShape troughArm(Direction side) {
        return switch (side) {
            case DOWN -> box(5, 0, 5, 11, 4, 11);
            case UP -> box(3, 4, 3, 13, 10, 13); // open on top: nothing sticks out
            case NORTH -> box(3, 4, 0, 13, 10, 3);
            case SOUTH -> box(3, 4, 13, 13, 10, 16);
            case WEST -> box(0, 4, 3, 3, 10, 13);
            case EAST -> box(13, 4, 3, 16, 10, 13);
        };
    }

    public com.trtr.process.PipeFlow.Bore bore() {
        return bore;
    }

    /** 管壁有多光滑：Hazen–Williams 的 C，给水手册的通值，铸铁按用过几年结了垢的。 */
    private static double smoothness(Material material) {
        return switch (material) {
            case PVC, POLYETHYLENE, HDPE -> 150;
            case LEAD -> 130;
            case WOOD -> 120;
            case GLAZED -> 110;
            default -> 100;
        };
    }

    public Material material() {
        return material;
    }

    /**
     * 承得住多少格水头（docs/018 耐压，10 格折 1 atm）：陶管 1 atm、铅管 2 atm、铸铁管 5 atm。木槽敞口，没有压力。
     */
    public int maxHead() {
        return gravityOnly ? Integer.MAX_VALUE : switch (material) {
            case LEAD -> 20;
            case CAST_IRON -> 50;
            case PVC, POLYETHYLENE -> 40; // 硬 PVC 压力管按 PN4 一档折 4 atm
            case HDPE -> 100; // 低压聚乙烯压力管按 PN10 折 10 atm：装得下 PVC 管装不下的水头
            default -> 10;
        };
    }

    public boolean gravityOnly() {
        return gravityOnly;
    }

    /** 别的模块里实现了 {@link LiquidPort} 的设备：管、槽、阀朝它们伸出一段（只管外观，流动看方块实体）。 */
    public static final net.minecraft.tags.TagKey<Block> PORTS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "liquid_ports"));

    /** 液路上能接的邻居：管、槽、阀、容器、带液口的设备；泵只在它的进出口两面。 */
    static boolean carriesLiquid(BlockState neighbour, Direction side) {
        Block block = neighbour.getBlock();
        return block instanceof PumpBlock ? neighbour.getValue(PumpBlock.FACING).getAxis() == side.getAxis()
                : block instanceof InlineDevice.Housing housing ? housing.opens(neighbour, side.getOpposite())
                : block instanceof PipeBlock || block instanceof ValveBlock || block instanceof VesselBlock
                        || neighbour.is(PORTS);
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        return carriesLiquid(neighbour, side);
    }
}
