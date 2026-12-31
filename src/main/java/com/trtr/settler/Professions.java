package com.trtr.settler;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 职业登记表。先登记的先匹配工位。 */
public final class Professions {
    private static final Map<String, Profession> ALL = new LinkedHashMap<>();

    public static final Profession GATHERER = register(new GathererJob());
    public static final Profession FARMER = register(new FarmerJob());
    public static final Profession WOODCUTTER = register(new WoodcutterJob());
    public static final Profession CHARCOAL_BURNER = register(new CharcoalBurnerJob());
    public static final Profession POTTER = register(new PotterJob());
    public static final Profession SMELTER = register(new SmelterJob());
    public static final Profession TANNER = register(new TannerJob());
    public static final Profession WEAVER = register(new WeaverJob());
    public static final Profession ORE_DRESSER = register(new OreDresserJob());
    public static final Profession LIME_BURNER = register(new LimeBurnerJob());
    public static final Profession GLASSMAKER = register(new GlassmakerJob());
    public static final Profession ASSAYER = register(new AssayerJob());
    public static final Profession STOKER = register(new StokerJob());
    public static final Profession MACHINIST = register(new MachinistJob());
    public static final Profession MINER = register(new MinerJob());
    public static final Profession MASON = register(new MasonJob());
    public static final Profession SMITH = register(new SmithJob());
    public static final Profession BOATMAN = register(new CarterJob("boatman", true));
    public static final Profession CARTER = register(new CarterJob("carter", false));
    public static final Profession CARPENTER = register(new CarpenterJob());
    public static final Profession HERDER = register(new HerderJob());
    public static final Profession STEWARD = register(new StewardJob());
    public static final Profession ELECTRICIAN = register(new ElectricianJob());
    public static final Profession WATCHMAN = register(new WatchmanJob());
    public static final Profession SCRIBE = register(new ScribeJob());
    /** 最后登记：别的职业认领的设备（石灰窑、玻璃窑、锅炉、电解槽……）轮不到他。 */
    public static final Profession CHEMIST = register(new ChemistJob());

    /** 扩展点：登记一个职业。id 重复时抛异常。 */
    public static synchronized <T extends Profession> T register(T profession) {
        if (ALL.putIfAbsent(profession.id(), profession) != null) {
            throw new IllegalStateException("Duplicate profession " + profession.id());
        }
        return profession;
    }

    @Nullable
    public static synchronized Profession get(String id) {
        return ALL.get(id);
    }

    public static synchronized Collection<Profession> all() {
        return java.util.List.copyOf(ALL.values());
    }

    /** 这个方块是哪个职业的工位。 */
    @Nullable
    public static Profession forWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        for (Profession profession : all()) {
            if (profession.isWorkstation(level, pos, state)) return profession;
        }
        return null;
    }

    static void bootstrap() {
        // Loading the class registers the built-in professions.
    }

    private Professions() {}
}
