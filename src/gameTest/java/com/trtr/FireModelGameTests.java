package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.bronze.AlloyLooks;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeLooks;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.TongsItem;
import com.trtr.forge.Workpieces;
import com.trtr.lime.LimeModule;
import com.trtr.lime.WareLooks;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 模型升级（docs/briefs/model_upgrade.md）带来的行为：放置朝向、轮廓随朝向转、敞口处的点击，以及按材质换贴图的取值。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class FireModelGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static FakePlayer facing(GameTestHelper helper, Direction look) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "model-test"));
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(POS.relative(look.getOpposite(), 2)));
        player.setPos(at.x, at.y, at.z);
        player.setYRot(look.toYRot());
        player.setXRot(0);
        return player;
    }

    /** What the block becomes when a player looking that way places it. */
    private static BlockState placed(GameTestHelper helper, Block block, Direction look) {
        BlockPos floor = helper.absolutePos(POS.below());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false);
        return block.getStateForPlacement(new BlockPlaceContext(facing(helper, look), InteractionHand.MAIN_HAND,
                new ItemStack(block), hit));
    }

    private static VoxelShape shape(BlockState state) {
        return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** The part of the outline above the given height, as one box. */
    private static AABB above(BlockState state, double height) {
        AABB found = null;
        for (AABB box : shape(state).toAabbs()) {
            if (box.maxY > height + 1e-6) found = found == null ? box : found.minmax(box);
        }
        return found;
    }

    /** The saved form of a state from before a property existed: only the properties given. */
    private static BlockState loaded(GameTestHelper helper, String id, String... properties) {
        CompoundTag tag = new CompoundTag(), values = new CompoundTag();
        for (int i = 0; i < properties.length; i += 2) values.putString(properties[i], properties[i + 1]);
        tag.putString("Name", id);
        tag.put("Properties", values);
        return NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), tag);
    }

    @GameTest(template = "empty")
    public static void newlyOrientedBlocksFollowThePlacer(GameTestHelper helper) {
        for (Direction look : Direction.Plane.HORIZONTAL) {
            helper.assertTrue(placed(helper, TRTRBlocks.DRYING_RACK.get(), look).getValue(DryingRackBlock.FACING) == look.getOpposite(),
                    "The rack turns its face to the player");
            helper.assertTrue(placed(helper, TRTRBlocks.FIREWOOD_STACK.get(), look).getValue(FirewoodStackBlock.AXIS) == look.getAxis(),
                    "The billets point at the player");
        }
        helper.assertTrue(loaded(helper, "trtr:drying_rack", "stage", "2") == TRTRBlocks.DRYING_RACK.get().defaultBlockState()
                .setValue(DryingRackBlock.STAGE, 2) , "A rack saved without a facing loads facing north");
        helper.assertTrue(loaded(helper, "trtr:firewood_stack", "lit", "true") == TRTRBlocks.FIREWOOD_STACK.get().defaultBlockState()
                .setValue(FirewoodStackBlock.LIT, true), "A stack saved without an axis loads and is still alight");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void outlinesTurnWithTheBlock(GameTestHelper helper) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            BlockState hearth = ForgeModule.FORGE_HEARTH.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            Vec3 back = above(hearth, 0.75).getCenter().subtract(0.5, 0, 0.5);
            Direction wall = Direction.getNearest(back.x, 0, back.z);
            helper.assertTrue(wall == facing.getOpposite(), "The fire back stands behind, got " + wall + " for " + facing);
            BlockState rack = TRTRBlocks.DRYING_RACK.get().defaultBlockState().setValue(DryingRackBlock.FACING, facing);
            AABB frame = shape(rack).bounds();
            helper.assertTrue((facing.getAxis() == Direction.Axis.Z) == frame.getXsize() > frame.getZsize(), "The rack is flat across its facing");
        }
        helper.assertTrue(!Block.isShapeFullBlock(shape(TRTRBlocks.KILN.get().defaultBlockState())), "The kiln draws in at the top");
        helper.assertTrue(shape(ForgeModule.QUENCH_OIL.get().defaultBlockState()).toAabbs().size() > 1, "The oil pot is hollow");
        helper.succeed();
    }

    /** Looking down at the lid or into the mouth means the mouth, looking at the bricks means the firebox. */
    @GameTest(template = "empty")
    public static void theFurnaceMouthTakesClicksOnTheRim(GameTestHelper helper) {
        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get());
        BlockPos at = helper.absolutePos(POS);
        FakePlayer player = facing(helper, Direction.SOUTH);
        Vec3 eye = Vec3.atLowerCornerOf(at).add(0.5, 1.6, -1);
        for (int i = 0; i < 2; i++) { // first against the edge of the lid, then with the mouth open
            BlockHitResult rim = helper.getLevel().clip(new ClipContext(eye, Vec3.atLowerCornerOf(at).add(0.5, 0.88 + 0.03, 0.5),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            helper.assertTrue(rim.getBlockPos().equals(at), "The ray must reach the furnace");
            helper.assertTrue(rim.getLocation().y > at.getY() + 14 / 16.0 - 1e-6, "and land on the lid or rim");
            BlockState state = helper.getBlockState(POS);
            state.useWithoutItem(helper.getLevel(), player, rim);
            helper.assertTrue(helper.getBlockState(POS).getValue(CrucibleFurnaceBlock.OPEN) != state.getValue(CrucibleFurnaceBlock.OPEN),
                    "An empty hand on the mouth works the lid");
        }
        BlockHitResult side = new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.2, -0.5), Direction.NORTH, at, false);
        ItemStack charcoal = new ItemStack(Items.CHARCOAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, charcoal);
        helper.getBlockState(POS).useItemOn(charcoal, helper.getLevel(), player, InteractionHand.MAIN_HAND, side);
        helper.assertTrue(((CrucibleFurnaceBlockEntity) helper.getBlockEntity(POS)).fuelCount() == 1, "The brick face still leads to the firebox");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spritesFollowTheMaterial(GameTestHelper helper) {
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(ForgeLooks.steel(bar) == 0, "Wrought iron looks like iron");
        Workpieces.setCarbon(bar, Profile.uniform(0.8));
        helper.assertTrue(ForgeLooks.steel(bar) == 1 && bar.getHoverName().equals(Workpieces.name(bar, bar.getDescriptionId())),
                "Steel looks like steel");
        Workpieces.setCarbon(bar, new Profile(1.2, 0.4, true));
        helper.assertTrue(ForgeLooks.steel(bar) == 0.5F, "Blister steel has its own look");

        long now = helper.getLevel().getGameTime();
        ItemStack tongs = new ItemStack(ForgeModule.IRON_TONGS.get());
        helper.assertTrue(ForgeLooks.holding(tongs, now) == 0, "Empty tongs");
        TongsItem.setHeld(tongs, bar);
        helper.assertTrue(ForgeLooks.holding(tongs, now) == 0.5F, "Tongs with a cold bar");
        Workpieces.setTemperature(bar, 1200, now);
        TongsItem.setHeld(tongs, bar);
        helper.assertTrue(ForgeLooks.holding(tongs, now) == 1, "Tongs with a glowing bar");

        ItemStack plain = new ItemStack(TRTRItems.COPPER_PICKAXE.get());
        helper.assertTrue(AlloyLooks.alloy(plain) == AlloyLooks.COPPER, "Copper");
        for (double[] sample : List.of(new double[] {0, AlloyLooks.COPPER}, new double[] {10, AlloyLooks.BRONZE},
                new double[] {18, AlloyLooks.WHITE_BRONZE})) {
            ItemStack tool = Compositions.with(TRTRItems.COPPER_PICKAXE.get(),
                    Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 100 - sample[0]).plus(TRTRSubstances.TIN, sample[0]));
            helper.assertTrue(AlloyLooks.alloy(tool) == (float) sample[1], "Tin " + sample[0] + "% gives " + AlloyLooks.alloy(tool));
        }

        ItemStack crock = new ItemStack(LimeModule.CROCK.get());
        helper.assertTrue(WareLooks.glaze(crock) == 0, "Bare crock");
        crock.set(LimeModule.GLAZE.get(), LimeRules.Glaze.SALT.key());
        helper.assertTrue(WareLooks.glaze(crock) == 0.75F, "Salt-glazed crock");
        helper.succeed();
    }
}
