package com.trtr.synthesis;

import com.trtr.process.MaterialCompatibility.Material;

/** 洗涤塔：铁壳的（碱洗、水洗）、炻器的（硝酸、盐酸）和铅衬的（氢氟酸、稀硫酸）。 */
public class ScrubberBlock extends SynthesisBlock {
    private final Material material;
    private final int capacityMb;

    public ScrubberBlock(Properties properties, Material material, int capacityMb) {
        super(properties, ScrubberBlockEntity::new);
        this.material = material;
        this.capacityMb = capacityMb;
    }

    public Material material() {
        return material;
    }

    public int capacityMb() {
        return capacityMb;
    }
}
