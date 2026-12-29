package com.trtr.block;

import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.component.Compositions;
import com.trtr.process.Ores;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;

/** 孔雀石矿：品位写在方块状态上，掉落的矿块带对应成分（ADR-012）。 */
public class MalachiteOreBlock extends Block {
    public enum Grade implements StringRepresentable {
        POOR(Ores.Grade.POOR), MEDIUM(Ores.Grade.MEDIUM), RICH(Ores.Grade.RICH);

        private final Ores.Grade grade;

        Grade(Ores.Grade grade) {
            this.grade = grade;
        }

        public Ores.Grade ore() {
            return grade;
        }

        @Override
        public String getSerializedName() {
            return grade.key();
        }
    }

    public static final EnumProperty<Grade> GRADE = EnumProperty.create("grade", Grade.class);

    public MalachiteOreBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(GRADE, Grade.MEDIUM));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GRADE);
    }

    public static ItemStack chunk(Ores.Grade grade) {
        return Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Ores.malachite(grade));
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(chunk(state.getValue(GRADE).ore()));
    }
}
