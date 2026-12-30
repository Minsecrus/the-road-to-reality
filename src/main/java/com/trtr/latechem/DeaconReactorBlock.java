package com.trtr.latechem;

import java.util.function.Supplier;

import com.trtr.block.Looks;
import com.trtr.chemworks.FacingDeviceBlock;
import com.trtr.process.Deacon;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 迪肯炉的外形：砖座里横着一根铁甑，两头和顶上是气管法兰，正面是装料门。装没装氯化铜、床热没热看得见。 */
public class DeaconReactorBlock extends FacingDeviceBlock implements Looks.Source {
    private static final VoxelShape NORTH = Shapes.or(Block.box(0, 0, 2, 16, 2, 16), Block.box(1, 2, 3, 15, 8, 15),
            Block.box(0, 4, 4, 16, 12, 12), Block.box(1, 8, 4, 15, 13, 12), Block.box(4, 5, 1, 16, 11, 4), Block.box(4, 13, 4, 12, 16, 12));

    public DeaconReactorBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties.lightLevel(state -> state.getValue(Looks.FITTED) && state.getValue(Looks.HOT) ? 9 : 0), type, NORTH);
        registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false).setValue(Looks.HOT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FITTED, Looks.HOT);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof DeaconReactorBlockEntity reactor
                ? state.setValue(Looks.FITTED, reactor.catalystMol() > 0).setValue(Looks.HOT, reactor.temperature() >= Deacon.MIN_K) : state;
    }
}
