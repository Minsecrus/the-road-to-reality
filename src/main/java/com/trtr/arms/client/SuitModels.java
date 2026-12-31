package com.trtr.arms.client;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.arms.ArmsModule;
import com.trtr.arms.SuitItem;
import com.trtr.process.ArmsRules.Suit;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * 有自己轮廓的几套甲：青铜盔的马鬃脊，板甲的盔脊、肩甲、裙甲，钢盔的檐，插板背心的插袋、领子和弹匣袋，尼龙背心的肩片。
 * 都是在原版盔甲模型上添的盒子，贴图画在同一张 64×64 的下半（scripts/paint_arms_textures.py）；护腿照用原版的内层模型。
 */
final class SuitModels implements IClientItemExtensions {
    static final Suit[] SHAPED = {Suit.BRONZE, Suit.PLATE, Suit.COMPOSITE, Suit.NYLON};
    static final SuitModels INSTANCE = new SuitModels();

    private final Map<Suit, HumanoidModel<?>> models = new EnumMap<>(Suit.class);

    static ModelLayerLocation location(Suit suit) {
        return new ModelLayerLocation(ArmsModule.id("armour_" + suit.key()), "outer");
    }

    void bake(EntityModelSet set) {
        for (Suit suit : SHAPED) models.put(suit, new HumanoidModel<>(set.bakeLayer(location(suit))));
    }

    @Override
    public HumanoidModel<?> getHumanoidArmorModel(LivingEntity entity, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
        HumanoidModel<?> shaped = slot != EquipmentSlot.LEGS && stack.getItem() instanceof SuitItem item ? models.get(item.suit()) : null;
        return shaped == null ? original : shaped;
    }

    private static void box(PartDefinition root, String part, String name, int u, int v, boolean mirror, float grow, double x, double y, double z, int w, int h, int d) {
        root.getChild(part).addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).mirror(mirror)
                .addBox((float) x, (float) y, (float) z, w, h, d, new CubeDeformation(grow)), PartPose.ZERO);
    }

    static LayerDefinition layer(Suit suit) {
        MeshDefinition mesh = HumanoidArmorModel.createBodyLayer(new CubeDeformation(1.0F));
        PartDefinition root = mesh.getRoot();
        switch (suit) {
            case BRONZE -> box(root, "head", "crest", 0, 32, false, 0, -1, -12, -5, 2, 3, 10);
            case PLATE -> {
                box(root, "head", "comb", 0, 32, false, 0, -0.5, -10.5, -4, 1, 2, 8);
                box(root, "right_arm", "pauldron", 18, 32, false, 0.35F, -4.6, -3.4, -3, 6, 4, 6);
                box(root, "left_arm", "pauldron", 18, 32, true, 0.35F, -1.4, -3.4, -3, 6, 4, 6);
                box(root, "body", "tassets", 0, 44, false, 0.45F, -5, 10.2, -3, 10, 4, 6);
            }
            case COMPOSITE -> {
                box(root, "head", "brim", 0, 32, false, 0.2F, -5.5, -5.2, -5.7, 11, 1, 11);
                box(root, "body", "front_plate", 0, 45, false, 0, -3.5, 1.3, -3.9, 7, 8, 1);
                box(root, "body", "back_plate", 0, 45, false, 0, -3.5, 1.3, 2.9, 7, 8, 1);
                box(root, "body", "collar", 18, 45, false, 0.35F, -4.5, -1.5, -2.5, 9, 2, 5);
                box(root, "body", "pouches", 18, 54, false, 0, -4.5, 9.4, -4.6, 9, 3, 2);
            }
            default -> {
                box(root, "body", "collar", 18, 45, false, 0.35F, -4.5, -1.5, -2.5, 9, 2, 5);
                box(root, "right_arm", "shoulder", 18, 32, false, 0.45F, -2.9, -2.7, -2.5, 4, 2, 5);
                box(root, "left_arm", "shoulder", 18, 32, true, 0.45F, -1.1, -2.7, -2.5, 4, 2, 5);
            }
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    private SuitModels() {}
}
