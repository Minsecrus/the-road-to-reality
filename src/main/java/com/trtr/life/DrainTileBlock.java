package com.trtr.life;

import net.minecraft.world.level.block.Block;

/**
 * 排水暗管：一截截对接、不抹缝的陶管，四周填碎石，埋在田底下一格。水从缝里渗进来，顺着管子走到沟里、河里
 * （1840 年代英格兰的做法，机器压的陶管一便宜，整郡的湿地就都埋上了）。埋好以后照样在上头种地。走到哪里看 {@link Drains}。
 */
public final class DrainTileBlock extends Block {
    public DrainTileBlock(Properties properties) {
        super(properties);
    }
}
