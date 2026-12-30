package com.trtr;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.MalachiteOreBlock;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.geology.DepositLoader;
import com.trtr.geology.GeoOres;
import com.trtr.geology.GeologyData;
import com.trtr.geology.GeologyEvents;
import com.trtr.geology.GeologyModule;
import com.trtr.geology.GeologyWorld;
import com.trtr.geology.Prospecting;
import com.trtr.geology.SpawnCorrection;
import com.trtr.mining.RockHardness;
import com.trtr.process.Ores;
import com.trtr.process.geo.DepositGenerator;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.GeoSubstances;
import com.trtr.process.geo.Lithology;
import com.trtr.process.geo.OreType;
import com.trtr.process.geo.RockType;
import com.trtr.world.ChunkGeology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 地质与矿床的接线测试（docs/015）。形状、分带、品位的数值规则由 JUnit 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class GeologyGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);
    /** geology_box 模板：32×48×32。地面顶到 y=46，47 是地面以上第一格空气。 */
    private static final int BOX = 32;
    private static final int GROUND_TOP = 46;

    private static FakePlayer player(GameTestHelper helper, BlockPos relative) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "geology-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(relative));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
    }

    private static double mol(ItemStack stack, String substance) {
        return Compositions.of(stack).amountOf(GeoSubstances.get(substance));
    }

    /** 采掉一格，返回它掉出的物品。 */
    private static List<ItemStack> mine(GameTestHelper helper, FakePlayer player, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        helper.assertTrue(player.gameMode.destroyBlock(pos), "Block should break at " + relative);
        List<ItemEntity> entities = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
        List<ItemStack> stacks = entities.stream().map(entity -> entity.getItem().copy()).toList();
        entities.forEach(ItemEntity::discard);
        return stacks;
    }

    @GameTest(template = "empty")
    public static void rocksAreRegisteredWithTableHardnessAndDropThemselves(GameTestHelper helper) {
        int rocks = 0;
        for (RockType rock : RockType.values()) {
            if (!rock.isNewBlock()) continue;
            Block block = block(rock.block());
            helper.assertTrue(block != Blocks.AIR, rock + " must be registered");
            helper.setBlock(POS, block);
            BlockState state = helper.getBlockState(POS);
            double hardness = RockHardness.of(state, helper.getLevel(), helper.absolutePos(POS));
            helper.assertTrue(hardness == rock.hardness(), rock + " hardness " + hardness + " must be the table value " + rock.hardness());
            helper.assertTrue(state.is(TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("trtr", "rocks/" + rock.key()))),
                    rock + " must be in its trtr:rocks tag");
            helper.assertTrue(state.is(GeologyWorld.DEPOSIT_REPLACEABLE), rock + " must be replaceable by ore bodies");
            helper.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL), rock + " needs a tool tag");
            List<ItemStack> drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(POS), null);
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), rock + " must drop itself, got " + drops);
            rocks++;
        }
        helper.assertTrue(rocks == 12, "Twelve new rocks, got " + rocks);
        helper.assertTrue(BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse("trtr:limestone")).isEmpty()
                        == (GeologyWorld.of(helper.getLevel()).rockState(RockType.LIMESTONE) == null),
                "Limestone comes from the tag trtr:rocks/limestone and is absent exactly when nobody registered it");
        helper.assertTrue(Blocks.STONE.defaultBlockState().is(GeologyWorld.DEPOSIT_REPLACEABLE)
                && Blocks.GRANITE.defaultBlockState().is(GeologyWorld.DEPOSIT_REPLACEABLE)
                && !Blocks.DIRT.defaultBlockState().is(GeologyWorld.DEPOSIT_REPLACEABLE), "Host rocks are replaceable, soil is not");
        helper.setBlock(POS, GeologyModule.ORES.get(OreType.CASSITERITE_QUARTZ).get());
        helper.assertTrue(RockHardness.of(helper.getBlockState(POS), helper.getLevel(), helper.absolutePos(POS)) == 7.0, "Quartz vein is hard");
        helper.setBlock(POS, GeologyModule.FIRECLAY.get());
        helper.assertTrue(RockHardness.of(helper.getBlockState(POS), helper.getLevel(), helper.absolutePos(POS)) == 1.0, "Fireclay is soft");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void oreBlocksDropChunksCarryingTheGradeComposition(GameTestHelper helper) {
        FakePlayer player = player(helper, POS.offset(0, 0, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        int checked = 0;
        for (var entry : GeologyModule.ORES.entrySet()) {
            OreType type = entry.getKey();
            for (Ores.Grade grade : type.graded() ? Ores.Grade.values() : new Ores.Grade[] {Ores.Grade.MEDIUM}) {
                BlockState state = entry.getValue().get().defaultBlockState();
                if (type.graded()) {
                    state = state.setValue(MalachiteOreBlock.GRADE, MalachiteOreBlock.Grade.values()[grade.ordinal()]);
                }
                helper.setBlock(POS, state);
                helper.assertTrue(GeoOres.typeOf(helper.getBlockState(POS)) == type, "Block knows its assemblage");
                List<ItemStack> drops = mine(helper, player, POS);
                helper.assertTrue(drops.size() == 1 && drops.getFirst().is(GeologyModule.ORE_CHUNK.get()),
                        type + " must drop one ore chunk, got " + drops);
                Mixture expected = type.composition(grade);
                Mixture actual = Compositions.of(drops.getFirst());
                for (var component : expected.asMap().entrySet()) {
                    helper.assertTrue(Math.abs(actual.amountOf(component.getKey()) - component.getValue()) < 1e-3,
                            type + " " + grade + ": " + component.getKey().id() + " must be " + component.getValue());
                }
                var assay = Prospecting.assay(drops.getFirst()).orElseThrow();
                helper.assertTrue(assay.type() == type && assay.grade() == grade, "Hammer test reads " + type + " " + grade);
                checked++;
            }
        }
        helper.assertTrue(checked == 12 * 3 + 10, "All ore blocks and grades checked, got " + checked);
        ItemStack rich = GeoOres.chunk(OreType.GALENA, Ores.Grade.RICH);
        helper.assertTrue(Math.abs(mol(rich, "galena") - 11.2) < 1e-6 && Math.abs(mol(rich, "calcium_carbonate") - 4) < 1e-6,
                "Rich galena: 8 x 1.4 PbS, 6 x 2/3 calcite");
        helper.assertTrue(rich.getHoverName().toString().contains("item.trtr.ore_chunk.named")
                && rich.getHoverName().toString().contains("substance.trtr.galena"), "Named after its mineral: " + rich.getHoverName());
        helper.assertTrue(!ItemStack.isSameItemSameComponents(rich, GeoOres.chunk(OreType.GALENA, Ores.Grade.POOR))
                && ItemStack.isSameItemSameComponents(rich, GeoOres.chunk(OreType.GALENA, Ores.Grade.RICH)), "Same grade stacks, different grades do not");
        // 转石、煤层、默认成分
        helper.setBlock(POS, Blocks.STONE);
        helper.setBlock(POS.above(), GeologyModule.FLOATS.get(OreType.CASSITERITE_QUARTZ).get());
        List<ItemStack> floatDrop = mine(helper, player, POS.above());
        helper.assertTrue(floatDrop.size() == 1 && Math.abs(mol(floatDrop.getFirst(), "cassiterite") - 2) < 1e-6, "Float is a medium chunk");
        helper.setBlock(POS, GeologyModule.BITUMINOUS_COAL_SEAM.get());
        List<ItemStack> coal = mine(helper, player, POS);
        helper.assertTrue(coal.size() == 1 && coal.getFirst().is(Items.COAL) && coal.getFirst().getCount() == 2, "Bituminous seam yields vanilla coal");
        helper.setBlock(POS, GeologyModule.LIGNITE_SEAM.get());
        List<ItemStack> lignite = mine(helper, player, POS);
        helper.assertTrue(lignite.getFirst().is(GeologyModule.LIGNITE.get())
                && Compositions.of(lignite.getFirst()).amountOf(TRTRSubstances.CARBON) == 5, "Lignite carries its default composition");
        helper.assertTrue(Math.abs(mol(new ItemStack(Items.RAW_IRON), "hematite") - 9) < 1e-9, "Raw iron without a component is medium hematite ore");
        helper.assertTrue(Math.abs(mol(new ItemStack(GeologyModule.ROCKS.get(RockType.ROCK_SALT).get()), "sodium_chloride") - 28) < 1e-9, "Rock salt is salt");
        helper.assertTrue(Math.abs(Compositions.of(new ItemStack(Items.RAW_COPPER)).amountOf(TRTRSubstances.CHALCOCITE) - 4) < 1e-9,
                "Raw copper keeps its M2 composition");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hammerAssaysWhenSneakingAndCrushesGenericChunks(GameTestHelper helper) {
        FakePlayer player = player(helper, POS);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, GeoOres.chunk(OreType.CHALCOPYRITE, Ores.Grade.RICH));

        player.setShiftKeyDown(true);
        var assay = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        helper.assertTrue(assay.isCanceled(), "The hammer test takes over the click");
        helper.assertTrue(player.getOffhandItem().getCount() == 1 && hammer.getDamageValue() == 0, "Looking at a fracture consumes nothing");
        String message = GeologyEvents.assayMessage(player.getOffhandItem()).toString();
        helper.assertTrue(message.contains("message.trtr.assay") && message.contains("substance.trtr.chalcopyrite")
                && message.contains("grade.trtr.rich"), "Assay names mineral and grade: " + message);
        helper.assertTrue(GeologyEvents.assayMessage(new ItemStack(Items.RAW_COPPER)).toString().contains("substance.trtr.chalcocite"),
                "Vanilla raw copper reads as chalcocite");
        helper.assertTrue(Prospecting.assay(new ItemStack(Items.STICK)).isEmpty(), "A stick is not a sample");

        player.setShiftKeyDown(false);
        player.getCooldowns().removeCooldown(hammer.getItem());
        var crush = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        helper.assertTrue(crush.isCanceled(), "Crushing a generic chunk is handled by the geology module");
        ItemStack crushed = player.getInventory().items.stream().filter(s -> s.is(TRTRItems.CRUSHED_ORE.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!crushed.isEmpty() && Math.abs(mol(crushed, "chalcopyrite") - 8.4) < 1e-6, "Crushing keeps the composition");
        helper.assertTrue(player.getOffhandItem().isEmpty() && hammer.getDamageValue() == 1, "One chunk, one durability");

        // 孔雀石矿块不潜行时仍归 M2 的石锤处理
        player.setItemInHand(InteractionHand.OFF_HAND, MalachiteOreBlock.chunk(Ores.Grade.MEDIUM));
        player.getCooldowns().removeCooldown(hammer.getItem());
        var malachite = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        helper.assertFalse(malachite.isCanceled(), "Malachite chunks still go through the M2 hammer");
        helper.succeed();
    }

    private static void fillGround(GameTestHelper helper, Block soil) {
        ServerLevel level = helper.getLevel();
        BlockState stone = Blocks.STONE.defaultBlockState();
        for (int x = 0; x < BOX; x++) {
            for (int z = 0; z < BOX; z++) {
                for (int y = 0; y < GROUND_TOP; y++) {
                    level.setBlock(helper.absolutePos(new BlockPos(x, y, z)), stone, Block.UPDATE_CLIENTS);
                }
                level.setBlock(helper.absolutePos(new BlockPos(x, GROUND_TOP, z)), soil.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static DepositGenerator.Stats placeInBox(GameTestHelper helper, DepositInstance deposit) {
        BlockPos min = helper.absolutePos(BlockPos.ZERO);
        BlockPos max = helper.absolutePos(new BlockPos(BOX - 1, 0, BOX - 1));
        return ChunkGeology.placeDeposit(helper.getLevel(), deposit, Math.min(min.getX(), max.getX()), Math.min(min.getZ(), max.getZ()),
                Math.max(min.getX(), max.getX()), Math.max(min.getZ(), max.getZ()));
    }

    /** 在盒子中心放一处矿床；挑一个让矿体各带都落在盒子里的种子（确定性的）。 */
    private static DepositInstance centred(GameTestHelper helper, String typeId, String mustContain) {
        return centred(helper, typeId, mustContain, 0);
    }

    /** 盒子里按撒布规则该长指示植物的格数；只数矿体旁边的（正上方是露头的铁帽，长不了花）。 */
    private static int plantsDue(DepositInstance deposit, BlockPos centre) {
        var plant = deposit.type().plant();
        int due = 0;
        for (int dx = -BOX / 2 + 1; dx < BOX / 2 - 1; dx++) {
            for (int dz = -BOX / 2 + 1; dz < BOX / 2 - 1; dz++) {
                int x = centre.getX() + dx, z = centre.getZ() + dz;
                double distance = deposit.horizontalDistance(x, z);
                if (distance >= 1 && com.trtr.process.geo.GeoNoise.unit(deposit.seed() + 1002, x, z)
                        < DepositGenerator.indicatorChance(plant, distance, true)) due++;
            }
        }
        return due;
    }

    /** 同上，并且要求规则在盒子里至少给出 minPlants 株指示植物：测试坐标是随机的，不挑种子会偶尔一株都没有。 */
    private static DepositInstance centred(GameTestHelper helper, String typeId, String mustContain, int minPlants) {
        DepositType type = DepositLoader.type(typeId);
        helper.assertTrue(type != null, typeId + " must be loaded from data");
        BlockPos centre = helper.absolutePos(new BlockPos(BOX / 2, GROUND_TOP + 1, BOX / 2));
        for (long seed = 1; seed < 64; seed++) {
            DepositInstance deposit = DepositInstance.create(type, seed, centre.getX(), centre.getY(), centre.getZ());
            int found = 0;
            for (int dx = -BOX / 2; dx < BOX / 2; dx++) {
                for (int dz = -BOX / 2; dz < BOX / 2; dz++) {
                    for (int y = centre.getY() - GROUND_TOP; y < centre.getY(); y++) {
                        var sample = deposit.sample(centre.getX() + dx, y, centre.getZ() + dz, centre.getY());
                        if (sample != null && sample.block().equals(mustContain)) found++;
                    }
                }
            }
            if (found > 60 && (minPlants == 0 || plantsDue(deposit, centre) >= minPlants)) return deposit;
        }
        throw new IllegalStateException("no seed puts " + mustContain + " inside the test box");
    }

    @GameTest(template = "geology_box", timeoutTicks = 400, skyAccess = true)
    public static void copperVeinGeneratesZonedWithGradesFloatAndGradedDrops(GameTestHelper helper) {
        fillGround(helper, Blocks.DIRT);
        ServerLevel level = helper.getLevel();
        DepositInstance deposit = centred(helper, "trtr:copper_vein", "trtr:chalcopyrite_ore", 2);
        GeologyWorld.of(level).field().addForced(deposit); // 让"原版矿石按位置定品位"能查到这处矿床
        DepositGenerator.Stats stats = placeInBox(helper, deposit);
        helper.assertTrue(stats.ore() > 400, "A vein must put real ore into the world, got " + stats.ore());

        Map<Block, int[]> depth = new HashMap<>();
        Map<Ores.Grade, Integer> grades = new EnumMap<>(Ores.Grade.class);
        Map<Ores.Grade, BlockPos> copperOre = new EnumMap<>(Ores.Grade.class);
        int floats = 0, flowers = 0, stone = 0;
        for (int x = 0; x < BOX; x++) {
            for (int z = 0; z < BOX; z++) {
                for (int y = 0; y <= GROUND_TOP + 1; y++) {
                    BlockPos relative = new BlockPos(x, y, z);
                    BlockState state = helper.getBlockState(relative);
                    if (state.is(Blocks.STONE)) stone++;
                    if (state.is(Blocks.STONE) || state.is(Blocks.DIRT) || state.isAir()) continue;
                    if (state.is(TRTRBlocks.MALACHITE_FLOAT.get())) {
                        helper.assertTrue(y == GROUND_TOP + 1, "Float lies on the ground");
                        floats++;
                        continue;
                    }
                    if (state.is(GeologyModule.PLANTS.get("copper_flower").get())) {
                        helper.assertTrue(y == GROUND_TOP + 1 && deposit.horizontalDistance(helper.absolutePos(relative).getX(),
                                helper.absolutePos(relative).getZ()) <= 3, "The copper flower grows right above the vein");
                        flowers++;
                        continue;
                    }
                    int[] range = depth.computeIfAbsent(state.getBlock(), key -> new int[] {Integer.MAX_VALUE, -1});
                    int below = GROUND_TOP - y;
                    range[0] = Math.min(range[0], below);
                    range[1] = Math.max(range[1], below);
                    if (state.hasProperty(MalachiteOreBlock.GRADE)) {
                        grades.merge(state.getValue(MalachiteOreBlock.GRADE).ore(), 1, Integer::sum);
                    }
                    if (state.is(Blocks.COPPER_ORE)) {
                        BlockPos absolute = helper.absolutePos(relative);
                        copperOre.putIfAbsent(deposit.gradeFor(absolute.getX(), absolute.getY(), absolute.getZ(), "minecraft:copper_ore"), relative);
                    }
                }
            }
        }
        // 分带自上而下：铁帽 → 孔雀石 → 辉铜矿（原版铜矿石）→ 黄铜矿 + 黄铁矿
        int[] gossan = depth.get(GeologyModule.ORES.get(OreType.GOSSAN).get());
        int[] oxide = depth.get(TRTRBlocks.MALACHITE_ORE.get());
        int[] supergene = depth.get(Blocks.COPPER_ORE);
        int[] primary = depth.get(GeologyModule.ORES.get(OreType.CHALCOPYRITE).get());
        helper.assertTrue(gossan != null && oxide != null && supergene != null && primary != null, "All four zones present: " + depth.keySet());
        // 铁帽就是露头：穿过表土露在地面上（真实地形的表土有三四格厚，压在土下就看不见了，见 docs/031）
        helper.assertTrue(gossan[0] == 0 && gossan[1] <= 8, "Gossan caps the vein and shows through the soil: " + gossan[0] + ".." + gossan[1]);
        helper.assertTrue(oxide[0] >= 4 && oxide[1] <= 22, "Malachite zone 6-20: " + oxide[0] + ".." + oxide[1]);
        helper.assertTrue(supergene[0] >= 18 && supergene[1] <= 37, "Chalcocite zone 20-35: " + supergene[0] + ".." + supergene[1]);
        helper.assertTrue(primary[0] >= 33, "Chalcopyrite below 35: " + primary[0]);
        // 氧化带里含砷的地段是砷黝铜矿（docs/015；原来青铜模块的临时矿石特征已删）
        int[] arsenical = depth.get(com.trtr.bronze.BronzeModule.TENNANTITE_ORE.get());
        helper.assertTrue(arsenical == null || (arsenical[0] >= 4 && arsenical[1] <= 22), "Tennantite only in the oxide zone");
        helper.assertTrue(deposit.type().zones().get(1).ores().stream().anyMatch(ore -> ore.block().equals("trtr:tennantite_ore"))
                && deposit.type().zones().get(1).patch() == 7, "The oxide zone carries tennantite in stretches");
        helper.assertTrue(helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PLACED_FEATURE)
                .getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("trtr", "tennantite")).isEmpty(), "The interim tennantite feature is gone");
        helper.assertTrue(depth.size() <= 6 && stone > 20_000, "Only the vein's own blocks replace rock, the host stays: " + depth.keySet());
        helper.assertTrue(grades.size() == 3, "Poor, medium and rich ore all occur: " + grades);
        helper.assertTrue(grades.get(Ores.Grade.RICH) > 30 && grades.get(Ores.Grade.POOR) > 30, "Grade distribution " + grades);
        helper.assertTrue(floats >= 5, "Malachite float marks the vein at the surface, got " + floats);
        helper.assertTrue(flowers >= 1, "Indicator plants over the vein, got " + flowers);

        // 原版铜矿石没有品位状态：掉落的粗铜按位置带成分，富矿含 Cu2S 5.6
        FakePlayer player = player(helper, new BlockPos(BOX / 2, GROUND_TOP + 2, BOX / 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        helper.assertTrue(copperOre.containsKey(Ores.Grade.RICH), "The supergene zone has rich ore: " + copperOre.keySet());
        for (var entry : copperOre.entrySet()) {
            List<ItemStack> drops = mine(helper, player, entry.getValue());
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(Items.RAW_COPPER), "Chalcocite zone drops raw copper");
            double expected = OreType.CHALCOCITE.composition(entry.getKey()).amountOf(TRTRSubstances.CHALCOCITE);
            helper.assertTrue(Math.abs(Compositions.of(drops.getFirst()).amountOf(TRTRSubstances.CHALCOCITE) - expected) < 1e-6,
                    entry.getKey() + " chalcocite must carry " + expected + " mol Cu2S");
            helper.assertTrue((entry.getKey() == Ores.Grade.MEDIUM) == !drops.getFirst().has(TRTRComponents.COMPOSITION.get()),
                    "Medium ore stays a plain vanilla stack");
        }
        // 幂等：再放一遍什么也不多
        helper.assertTrue(placeInBox(helper, deposit).ore() == 0, "Placing a deposit twice changes nothing");
        helper.succeed();
    }

    @GameTest(template = "geology_box", timeoutTicks = 400, skyAccess = true)
    public static void coalSeamSitsOnFireclayAndSpawnOutcropReachesTheSurface(GameTestHelper helper) {
        fillGround(helper, Blocks.GRASS_BLOCK);
        DepositInstance outcrop = centred(helper, SpawnCorrection.OUTCROP_TYPE, SpawnCorrection.MALACHITE);
        placeInBox(helper, outcrop);
        int surfaceOre = 0, floats = 0;
        for (int x = 0; x < BOX; x++) {
            for (int z = 0; z < BOX; z++) {
                if (helper.getBlockState(new BlockPos(x, GROUND_TOP, z)).is(TRTRBlocks.MALACHITE_ORE.get())) surfaceOre++;
                if (helper.getBlockState(new BlockPos(x, GROUND_TOP + 1, z)).is(TRTRBlocks.MALACHITE_FLOAT.get())) floats++;
            }
        }
        helper.assertTrue(surfaceOre >= 20, "The guaranteed outcrop shows malachite at the very surface, got " + surfaceOre);
        helper.assertTrue(floats >= 5, "and is ringed by float, got " + floats);

        // 同一个盒子的深处放一层褐煤：煤下面是耐火黏土
        DepositType lignite = DepositLoader.type("trtr:lignite_seam");
        BlockPos anchor = helper.absolutePos(new BlockPos(BOX / 2, GROUND_TOP + 1, BOX / 2));
        DepositInstance seam = DepositInstance.create(lignite, 5, anchor.getX() + 10, anchor.getY(), anchor.getZ());
        DepositGenerator.Stats stats = placeInBox(helper, seam);
        helper.assertTrue(stats.ore() > 300 && stats.accessory() > 100, "Seam and seat earth placed: " + stats);
        int checked = 0;
        for (int x = 0; x < BOX; x++) {
            for (int z = 0; z < BOX; z++) {
                for (int y = 1; y < GROUND_TOP; y++) {
                    if (!helper.getBlockState(new BlockPos(x, y, z)).is(GeologyModule.LIGNITE_SEAM.get())) continue;
                    BlockState below = helper.getBlockState(new BlockPos(x, y - 1, z));
                    if (below.is(GeologyModule.LIGNITE_SEAM.get()) || below.is(TRTRBlocks.MALACHITE_ORE.get())) continue;
                    helper.assertTrue(below.is(GeologyModule.FIRECLAY.get()), "Fireclay under the coal at " + x + "," + y + "," + z + ", found " + below);
                    checked++;
                }
            }
        }
        helper.assertTrue(checked > 100, "Seat earth checked under " + checked + " columns");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void depositDataMatchesTheDesignTables(GameTestHelper helper) {
        Map<String, Double> frequency = Map.ofEntries(
                Map.entry("copper_vein", 1.5), Map.entry("sandstone_copper", 0.8), Map.entry("porphyry_copper", 0.15),
                Map.entry("greisen_tin", 0.5), Map.entry("bog_iron", 4.0), Map.entry("sedimentary_hematite", 0.8),
                Map.entry("banded_iron_formation", 0.2), Map.entry("skarn_magnetite", 0.4), Map.entry("siderite_bed", 1.0),
                Map.entry("mvt_lead_zinc", 0.8), Map.entry("hydrothermal_lead_vein", 0.5), Map.entry("silver_vein", 0.1),
                Map.entry("spawn_copper_outcrop", 0.0));
        frequency.forEach((name, expected) -> {
            DepositType type = DepositLoader.type("trtr:" + name);
            helper.assertTrue(type != null && type.frequency() == expected, name + " frequency must be " + expected);
        });
        // 31 类天然矿床，加上只由出生点校正放置的石灰岩露头（孔雀石露头原来就在 31 类里）
        helper.assertTrue(DepositLoader.types().size() == 32, "32 deposit types, got " + DepositLoader.types().size());
        helper.assertTrue(DepositLoader.types().stream().filter(type -> type.frequency() <= 0).map(DepositType::id).sorted().toList()
                .equals(List.of("trtr:spawn_copper_outcrop", "trtr:spawn_limestone_outcrop")), "Two types are placed only by the spawn correction");
        DepositType vein = DepositLoader.type("trtr:copper_vein");
        helper.assertTrue(vein.hosts().equals(List.of(RockType.ANDESITE, RockType.DIORITE)) && vein.zonesFromSurface()
                && vein.zones().size() == 4 && vein.zones().get(1).from() == 6 && vein.zones().get(1).to() == 20
                && vein.zones().get(3).to() == Double.POSITIVE_INFINITY && vein.shape().length().max() == 80
                && vein.floatStones().radius() == 30, "Copper vein as designed");
        DepositType skarn = DepositLoader.type("trtr:skarn_magnetite");
        helper.assertTrue(skarn.nearRocks().contains(RockType.LIMESTONE) && skarn.nearRadius() == 70
                && "magnetite".equals(skarn.placerMineral()), "Skarn sits on a granite-limestone contact");
        helper.assertTrue("#c:is_swamp".equals(DepositLoader.type("trtr:bog_iron").biomes())
                && DepositLoader.type("trtr:bog_iron").shape().followSurface(), "Bog iron is a swamp crust");
        helper.assertTrue(DepositLoader.type("trtr:greisen_tin").minOriginDistance() == 800
                && DepositLoader.type("trtr:greisen_tin").placerRange() == 200, "Tin is far and sheds placer for 200 blocks");
        // 数据里引用的每个方块都存在
        for (DepositType type : DepositLoader.types()) {
            java.util.List<String> blocks = new java.util.ArrayList<>(type.extraReplace());
            type.zones().forEach(zone -> zone.ores().forEach(ore -> blocks.add(ore.block())));
            type.accessories().forEach(accessory -> blocks.add(accessory.block()));
            if (type.floatStones() != null) blocks.add(type.floatStones().block());
            if (type.plant() != null) blocks.add(type.plant().block());
            for (String id : blocks) {
                helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse(id)), type.id() + " refers to missing block " + id);
            }
            if (type.placerMineral() != null) GeoSubstances.get(type.placerMineral());
        }
        // 世界生成的接线：特征、放置特征都在注册表里
        var features = helper.getLevel().registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        helper.assertTrue(features.containsKey(ResourceLocation.parse("trtr:geology")), "Placed feature trtr:geology is loaded");
        helper.assertTrue(!features.containsKey(ResourceLocation.parse("trtr:malachite_rich")), "Interim malachite features are gone");
        var plains = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        var generation = plains.value().getGenerationSettings().features();
        java.util.Set<String> ids = new java.util.HashSet<>();
        generation.forEach(step -> step.forEach(holder -> holder.unwrapKey().ifPresent(key -> ids.add(key.location().toString()))));
        helper.assertTrue(ids.contains("trtr:geology"), "The geology feature is in overworld biomes");
        helper.assertTrue(generation.get(generation.size() - 1).stream().anyMatch(holder -> holder.is(ResourceLocation.parse("trtr:geology"))),
                "and runs in the last decoration step");
        for (String vanilla : List.of("minecraft:ore_iron_upper", "minecraft:ore_copper", "minecraft:ore_coal_lower", "minecraft:ore_gold",
                "minecraft:ore_granite_upper")) {
            helper.assertTrue(!ids.contains(vanilla), vanilla + " must be removed from overworld biomes");
        }
        for (String kept : List.of("minecraft:ore_redstone", "minecraft:ore_lapis", "minecraft:ore_diamond")) {
            helper.assertTrue(ids.contains(kept), kept + " must keep generating: vanilla mechanics depend on it");
        }
        helper.assertTrue(ids.contains("minecraft:ore_dirt") && ids.contains("minecraft:ore_gravel"), "Dirt and gravel pockets stay");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void heavySandPointsUpstreamAndMagnetiteDeflectsTheCompass(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // 一处远离测试场地的锡矿，只登记在内存里
        DepositType tin = DepositLoader.type("trtr:greisen_tin");
        BlockPos far = new BlockPos(52_000, 0, -47_000); // 固定坐标：测试场地的位置每次运行都不同
        DepositInstance deposit = DepositInstance.create(tin, 9, far.getX(), 80, far.getZ());
        GeologyWorld.of(level).field().addForced(deposit);
        List<Prospecting.HeavyMineral> near = Prospecting.heavyMinerals(level, new BlockPos(far.getX() + 30, 70, far.getZ()));
        List<Prospecting.HeavyMineral> middle = Prospecting.heavyMinerals(level, new BlockPos(far.getX() + 140, 70, far.getZ()));
        List<Prospecting.HeavyMineral> above = Prospecting.heavyMinerals(level, new BlockPos(far.getX() + 30, 120, far.getZ()));
        List<Prospecting.HeavyMineral> away = Prospecting.heavyMinerals(level, new BlockPos(far.getX() + 400, 70, far.getZ()));
        helper.assertTrue(!near.isEmpty() && near.getFirst().mineral().equals("cassiterite")
                && near.getFirst().color() == Prospecting.SandColor.BLACK, "Black tin sand downstream of the lode: " + near);
        helper.assertTrue(near.getFirst().abundance() > 0.6 && !middle.isEmpty() && middle.getFirst().abundance() < near.getFirst().abundance(),
                "Abundance fades with distance: " + near + " then " + middle);
        helper.assertTrue(above.getFirst().abundance() < 0.5 * near.getFirst().abundance(), "Uphill of the lode there is little");
        helper.assertTrue(away.stream().noneMatch(mineral -> mineral.mineral().equals("cassiterite")), "Beyond 200 blocks nothing");
        helper.assertTrue(GeologyEvents.panMessage(near).toString().contains("message.trtr.pan_much")
                && GeologyEvents.panMessage(near).toString().contains("sand.trtr.black")
                && GeologyEvents.panMessage(away).toString().contains("message.trtr.pan_nothing"), "The pan reports what it finds");
        Mixture total = Mixture.empty(293);
        RandomSource random = RandomSource.create(4);
        for (int pan = 0; pan < 40; pan++) total = total.plusAll(Prospecting.panSample(level, new BlockPos(far.getX() + 30, 70, far.getZ()), random));
        helper.assertTrue(total.amountOf(GeoSubstances.get("cassiterite")) > 1, "Panning yields cassiterite near the lode");
        helper.assertTrue(Prospecting.panSample(level, new BlockPos(far.getX() + 400, 70, far.getZ()), random).isEmpty(), "and nothing far away");

        // 筛子对着水边沙砾：只看重砂，耗一点耐久
        helper.setBlock(POS, Blocks.GRAVEL);
        helper.setBlock(POS.above(), Blocks.WATER);
        FakePlayer player = player(helper, POS.offset(0, 0, 2));
        ItemStack sieve = new ItemStack(TRTRItems.SIEVE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, sieve);
        BlockPos gravel = helper.absolutePos(POS);
        var click = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, gravel,
                new BlockHitResult(Vec3.atCenterOf(gravel), Direction.UP, gravel, false)));
        helper.assertTrue(click.isCanceled() && sieve.getDamageValue() == 1, "Panning wet gravel is handled and wears the sieve");
        helper.setBlock(POS.above(), Blocks.AIR);
        helper.assertFalse(GeologyEvents.isWetGravel(level, gravel), "Dry gravel cannot be panned");
        helper.setBlock(POS, Blocks.AIR);

        // 磁铁矿 20 格内可感
        helper.setBlock(POS.above(), GeologyModule.ORES.get(OreType.MAGNETITE).get());
        BlockPos ore = helper.absolutePos(POS.above());
        helper.assertTrue(Prospecting.nearestMagnetite(level, ore.offset(12, 3, -9), Prospecting.MAGNET_RANGE).filter(ore::equals).isPresent(),
                "Magnetite within 20 blocks is found");
        helper.assertTrue(Prospecting.nearestMagnetite(level, ore.offset(21, 0, 0), Prospecting.MAGNET_RANGE).isEmpty(), "Beyond 20 blocks it is not");
        helper.setBlock(POS.above(), GeologyModule.ORES.get(OreType.BANDED_IRON).get());
        helper.assertTrue(Prospecting.nearestMagnetite(level, ore.offset(2, 0, 0), Prospecting.MAGNET_RANGE).isEmpty(), "Only magnetite ore deflects");
        helper.succeed();
    }

    @GameTest(template = "geology_box", skyAccess = true)
    public static void spawnCorrectionLaysClayUnderWaterAndSkipsFlatWorlds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // 一小段河：沙底、两格深的水
        for (int x = 4; x < 20; x++) {
            for (int z = 4; z < 14; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.SAND);
                boolean bank = x == 4 || x == 19 || z == 4 || z == 13;
                helper.setBlock(new BlockPos(x, 2, z), bank ? Blocks.DIRT : Blocks.WATER);
                helper.setBlock(new BlockPos(x, 3, z), bank ? Blocks.DIRT : Blocks.WATER);
            }
        }
        BlockPos water = helper.absolutePos(new BlockPos(11, 2, 8));
        int placed = SpawnCorrection.placeClay(level, water);
        helper.assertTrue(placed >= 20, "A clay bed is laid on the river floor, got " + placed);
        int clay = 0;
        for (int x = 4; x < 20; x++) {
            for (int z = 4; z < 14; z++) {
                if (helper.getBlockState(new BlockPos(x, 1, z)).is(Blocks.CLAY)) {
                    helper.assertTrue(helper.getBlockState(new BlockPos(x, 2, z)).is(Blocks.WATER), "Clay only under water");
                    clay++;
                }
            }
        }
        helper.assertTrue(clay == placed, "Every clay block replaced river floor");
        helper.assertTrue(SpawnCorrection.placeClay(level, water) == 0, "A river that already has clay is left alone");

        GeologyData data = GeologyData.get(level);
        SpawnCorrection.run(level);
        helper.assertTrue(!data.corrected() && data.outcrop() == null, "The flat test world is not touched by the spawn correction");
        GeologyData saved = new GeologyData();
        saved.addForced(new GeologyData.Forced(SpawnCorrection.OUTCROP_TYPE, 42L, 120, 71, -260));
        CompoundTag tag = saved.save(new CompoundTag(), level.registryAccess());
        helper.assertTrue(GeologyData.load(tag, level.registryAccess()).forced().equals(saved.forced()), "Guaranteed deposits survive a save");
        helper.succeed();
    }

    /**
     * 真实生成的检查。GameTest 的世界是超平坦，不跑装饰阶段，所以分两步：
     * 一、在远处的平坦区块里填石头和原版矿石，经注册表里的放置特征跑一遍，数换掉的方块；
     * 二、用主世界的噪声生成器现算几个从未生成过的区块的地形，交给同一段区块处理代码。
     */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void geologyFeatureReplacesStoneAndRealTerrainChunksGetRockAndOre(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GeologyWorld world = GeologyWorld.of(level);
        // 一、找一个岩石方块已登记的省（石灰岩省在没有石灰模块时保持石头）
        ChunkPos target = null;
        for (int step = 0; step < 400 && target == null; step++) {
            ChunkPos candidate = new ChunkPos(3000 + step * 9, -3000);
            Lithology.Column column = world.lithology().column(candidate.getMiddleBlockX(), candidate.getMiddleBlockZ());
            boolean resolved = true;
            for (int y = -60; y < -20; y++) resolved &= world.rockState(column.rockAt(y)) != null;
            if (resolved) target = candidate;
        }
        helper.assertTrue(target != null, "Some province near the probe line has registered rocks");
        LevelChunk chunk = level.getChunk(target.x, target.z);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int filled = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = -58; y < -30; y++) {
                    boolean vanillaOre = (x + y + z) % 37 == 0;
                    level.setBlock(cursor.set(target.getMinBlockX() + x, y, target.getMinBlockZ() + z),
                            (vanillaOre ? Blocks.COPPER_ORE : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
                    filled++;
                }
            }
        }
        DepositType lens = DepositLoader.type("trtr:graphite_schist");
        DepositInstance forced = null;
        for (long seed = 1; seed < 64 && forced == null; seed++) {
            DepositInstance candidate = DepositInstance.create(lens, seed, target.getMiddleBlockX(), -30, target.getMiddleBlockZ());
            int inside = 0;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = -58; y < -30; y++) {
                        if (candidate.sample(target.getMinBlockX() + x, y, target.getMinBlockZ() + z, -30) != null) inside++;
                    }
                }
            }
            if (inside > 150) forced = candidate;
        }
        helper.assertTrue(forced != null, "A graphite lens fits the stone slab");
        world.field().addForced(forced);
        // 红石、青金石、钻石、绿宝石保持原版生成（docs/015 原则 5）：排在它们之后的地质特征不能把它们清掉
        Block[] kept = {Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE,
                Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE_LAPIS_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DEEPSLATE_EMERALD_ORE};
        for (int index = 0; index < kept.length; index++) {
            level.setBlock(new BlockPos(target.getMinBlockX() + index, -59, target.getMinBlockZ()), kept[index].defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        PlacedFeature feature = level.registryAccess().registryOrThrow(Registries.PLACED_FEATURE)
                .getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, ResourceLocation.parse("trtr:geology")));
        helper.assertTrue(feature.place(level, level.getChunkSource().getGenerator(), RandomSource.create(1),
                new BlockPos(target.getMinBlockX(), level.getMinBuildHeight(), target.getMinBlockZ())), "The placed feature runs");
        int rock = 0, ore = 0, leftover = 0, other = 0;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = -58; y < -30; y++) {
                    BlockState state = chunk.getBlockState(cursor.set(target.getMinBlockX() + x, y, target.getMinBlockZ() + z));
                    if (state.is(Blocks.STONE) || state.is(Blocks.COPPER_ORE)) leftover++;
                    else if (state.is(GeologyModule.ORES.get(OreType.GRAPHITE).get())) ore++;
                    else if (state.is(GeologyWorld.DEPOSIT_REPLACEABLE)) rock++;
                    else other++;
                }
            }
        }
        helper.assertTrue(leftover == 0, "No vanilla stone or vein ore survives in a province with registered rock, left " + leftover);
        for (int index = 0; index < kept.length; index++) {
            helper.assertTrue(chunk.getBlockState(new BlockPos(target.getMinBlockX() + index, -59, target.getMinBlockZ())).is(kept[index]),
                    "The geology feature must leave " + kept[index] + " alone");
        }
        helper.assertTrue(ore > 100 && rock + ore + other == filled && rock > filled / 2,
                "Rock " + rock + " + graphite " + ore + " + other ore " + other + " must account for all " + filled);

        // 二、真实地形
        var registries = level.registryAccess();
        var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)),
                settings);
        // 主世界全部群系的特征排序能建立（没有顺序环），地质特征排在最后一个阶段，原版矿石不在任何阶段
        generator.validate();
        var steps = net.minecraft.world.level.biome.FeatureSorter.buildFeaturesPerStep(
                List.copyOf(generator.getBiomeSource().possibleBiomes()), biome -> biome.value().getGenerationSettings().features(), true);
        var placed = registries.registryOrThrow(Registries.PLACED_FEATURE);
        helper.assertTrue(steps.getLast().features().contains(feature), "trtr:geology is in the last step of the real overworld generator");
        for (var stepData : steps) {
            for (PlacedFeature entry : stepData.features()) {
                String id = String.valueOf(placed.getKey(entry));
                helper.assertTrue(!id.matches("minecraft:ore_(coal|iron|copper|gold|granite|diorite|andesite).*"),
                        "Vanilla ore feature still generates: " + id);
            }
        }
        long seed = 20241229L;
        RandomState randomState = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
        GeologyWorld real = GeologyWorld.detached(seed, generator, randomState, level);
        // 找一处天然的脉状铜矿，生成它中心周围的 2×2 个区块
        DepositType veinType = real.field().type("trtr:copper_vein");
        List<DepositInstance> veins = real.field().within(veinType, 0, 0, 4000);
        helper.assertTrue(!veins.isEmpty(), "A natural copper vein exists within 4000 blocks of the origin for seed " + seed);
        DepositInstance vein = veins.getFirst();
        helper.assertTrue(veinType.hosts().contains(real.lithology().rockAt(vein.x(), generator.getSeaLevel() - 8, vein.z())), "in its host rock");
        int totalRock = 0, totalOre = 0, totalSwept = 0, stoneLeft = 0, veinBlocks = 0, vanillaOre = 0;
        long processNanos = 0;
        ChunkPos centre = new ChunkPos(new BlockPos(vein.x(), 0, vein.z()));
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                ChunkPos pos = new ChunkPos(centre.x + dx, centre.z + dz);
                ProtoChunk proto = new ProtoChunk(pos, UpgradeData.EMPTY, level, registries.registryOrThrow(Registries.BIOME), null);
                // 噪声填充在工作线程里要回主线程查结构引用：不能干等，得让主线程继续处理任务
                var filling = generator.fillFromNoise(Blender.empty(), randomState, level.structureManager(), proto);
                long deadline = System.nanoTime() + 60_000_000_000L;
                while (!filling.isDone()) {
                    helper.assertTrue(System.nanoTime() < deadline, "Noise fill did not finish");
                    if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(200_000L);
                }
                ChunkAccess terrain = filling.join();
                Heightmap.primeHeightmaps(terrain, java.util.EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
                long started = System.nanoTime();
                ChunkGeology.Result result = ChunkGeology.process(real, null, terrain);
                processNanos += System.nanoTime() - started;
                totalRock += result.rock();
                totalSwept += result.sweptOre();
                totalOre += result.deposits().ore();
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = terrain.getMinBuildHeight(); y < terrain.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z); y++) {
                            BlockState state = terrain.getBlockState(cursor.set(pos.getMinBlockX() + x, y, pos.getMinBlockZ() + z));
                            if (state.is(Blocks.STONE)) stoneLeft++;
                            if (state.is(Blocks.RAW_COPPER_BLOCK) || state.is(Blocks.RAW_IRON_BLOCK) || state.is(Blocks.DEEPSLATE_IRON_ORE)) vanillaOre++;
                            if (state.is(GeologyModule.ORES.get(OreType.GOSSAN).get()) || state.is(TRTRBlocks.MALACHITE_ORE.get())
                                    || state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE)
                                    || state.is(GeologyModule.ORES.get(OreType.CHALCOPYRITE).get())
                                    || state.is(GeologyModule.ORES.get(OreType.PYRITE).get())) veinBlocks++;
                        }
                    }
                }
            }
        }
        // 性能：再生成一排相邻区块，看热身之后每个区块的耗时
        StringBuilder timings = new StringBuilder();
        for (int extra = 1; extra <= 12; extra++) {
            ProtoChunk proto = new ProtoChunk(new ChunkPos(centre.x + extra, centre.z), UpgradeData.EMPTY, level, registries.registryOrThrow(Registries.BIOME), null);
            var filling = generator.fillFromNoise(Blender.empty(), randomState, level.structureManager(), proto);
            while (!filling.isDone()) {
                if (!level.getChunkSource().pollTask()) java.util.concurrent.locks.LockSupport.parkNanos(200_000L);
            }
            ChunkGeology.Result result = ChunkGeology.process(real, null, filling.join());
            timings.append(result.rockNanos() / 100_000 / 10.0).append('+').append(result.depositNanos() / 100_000 / 10.0).append(' ');
        }
        com.mojang.logging.LogUtils.getLogger().info("TRTR geology timings (rock+deposit ms): {}", timings);
        com.mojang.logging.LogUtils.getLogger().info("TRTR geology real-terrain check: seed {} vein at {},{} -> rock {} ore {} swept {} stone left {}, {} ms per chunk",
                seed, vein.x(), vein.z(), totalRock, totalOre, totalSwept, stoneLeft, processNanos / 4 / 1_000_000);
        helper.assertTrue(totalRock > 40_000, "Four real chunks hold a lot of stone to convert, got " + totalRock);
        helper.assertTrue(vanillaOre == 0, "Noise-stage ore veins are swept away");
        helper.assertTrue(totalOre > 200 && veinBlocks >= totalOre * 0.9, "The vein is written into real terrain: " + totalOre + " placed, " + veinBlocks + " found");
        // 石灰岩省在缺少石灰模块时保留石头；其余岩性不应剩石头
        boolean limestoneHere = world.rockState(RockType.LIMESTONE) == null && stoneLeft > 0;
        helper.assertTrue(stoneLeft == 0 || limestoneHere, "Stone left only where the rock block is not registered: " + stoneLeft);
        helper.succeed();
    }

    /**
     * docs/033：copperVeinGeneratesZoned… 偶发失败的原因——测试落在一处天然铜矿床里时，原版铜矿石的品位被天然矿床抢先定了。
     * 这里专找这样的地方：在一处天然矿床的矿体里再放一处指定矿床，品位必须听指定的那处。
     */
    @GameTest(template = "empty")
    public static void forcedDepositDecidesTheGradeInsideANaturalOne(GameTestHelper helper) {
        GeologyWorld world = GeologyWorld.of(helper.getLevel());
        DepositType type = DepositLoader.type("trtr:copper_vein");
        String ore = "minecraft:copper_ore";
        int checked = 0;
        for (int gx = -6000; gx <= 6000 && checked < 3; gx += 96) {
            for (int gz = -6000; gz <= 6000 && checked < 3; gz += 96) {
                for (DepositInstance natural : world.field().intersecting(gx, gz, gx, gz)) {
                    if (natural.type() != type || world.field().forced().contains(natural)) continue;
                    // a block of the natural vein's chalcocite zone, and a forced vein that grades the same block differently
                    search:
                    for (int y = natural.surfaceY() - 20; y >= natural.surfaceY() - 36; y--) {
                        for (int dx = -3; dx <= 3; dx++) {
                            for (int dz = -3; dz <= 3; dz++) {
                                BlockPos pos = new BlockPos(natural.x() + dx, y, natural.z() + dz);
                                Ores.Grade there = natural.gradeFor(pos.getX(), pos.getY(), pos.getZ(), ore);
                                if (there == null) continue;
                                for (long seed = 1; seed < 200; seed++) {
                                    DepositInstance forced = DepositInstance.create(type, seed, natural.x(), natural.surfaceY(), natural.z());
                                    Ores.Grade wanted = forced.gradeFor(pos.getX(), pos.getY(), pos.getZ(), ore);
                                    if (wanted == null || wanted == there) continue;
                                    helper.assertTrue(world.gradeAt(pos, ore) == there, "Before: the natural vein grades its own ore");
                                    world.field().addForced(forced);
                                    Ores.Grade got = world.gradeAt(pos, ore);
                                    world.field().forced().remove(forced);
                                    helper.assertTrue(got == wanted, "The forced vein decides: wanted " + wanted + ", natural says " + there + ", got " + got);
                                    checked++;
                                    break search;
                                }
                            }
                        }
                    }
                }
            }
        }
        helper.assertTrue(checked > 0, "Found a natural copper vein to overlap");
        helper.succeed();
    }
}
