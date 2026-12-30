package com.trtr.geology;

import java.util.List;

import com.trtr.block.LooseStoneBlock;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 转石：矿体在地表的碎块（docs/015 地表迹象）。捡起来是一块中品位矿块。 */
public class OreFloatBlock extends LooseStoneBlock {
    private static final VoxelShape OUTLINE = box(2, 0, 2, 14, 4, 14);

    public static final int LODESTONE_ONE_IN = 4;
    private final OreType type;

    public OreFloatBlock(OreType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    /** 轮廓罩住石头，好点中；碰撞仍是散石那一层。 */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return super.getShape(state, level, pos, context);
    }

    public OreType oreType() {
        return type;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        ItemStack chunk = GeoOres.drop(type, Ores.Grade.MEDIUM);
        // 天然磁石（docs/019 磁选）：地表的磁铁矿转石里，四块有一块自己带磁
        if (type == OreType.MAGNETITE && params.getLevel().getRandom().nextInt(LODESTONE_ONE_IN) == 0) {
            var lodestone = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "hand_lodestone"));
            if (lodestone.isPresent()) return List.of(chunk, new ItemStack(lodestone.get()));
        }
        return List.of(chunk);
    }
}
