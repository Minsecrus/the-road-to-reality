package com.trtr.world;

import com.mojang.serialization.Codec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * 岩性省与矿床的世界生成入口（docs/015 生成实现要点）。一个不带放置修饰的特征，由生物群系修改器
 * 加进全部主世界群系的最后一个装饰阶段，所以每个区块恰好执行一次，并且排在原版全部特征之后。
 * 只写自己这个区块，内容只取决于种子和坐标。
 */
public class GeologyFeature extends Feature<NoneFeatureConfiguration> {
    public GeologyFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        ChunkPos pos = new ChunkPos(context.origin());
        ChunkGeology.Result result = ChunkGeology.process(context.level(), context.level().getChunk(pos.x, pos.z));
        return result.rock() + result.deposits().ore() > 0;
    }
}
