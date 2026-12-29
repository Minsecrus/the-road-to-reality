package com.trtr.life;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** 掷出的石矛：命中伤害 6，落地后变回物品，掉一点耐久。 */
public final class ThrownSpear extends ThrowableItemProjectile {
    public static final float DAMAGE = 6.0F;

    public ThrownSpear(EntityType<? extends ThrownSpear> type, Level level) {
        super(type, level);
    }

    public ThrownSpear(Level level, LivingEntity thrower, ItemStack spear) {
        super(LifeModule.THROWN_SPEAR.get(), thrower, level);
        setItem(spear);
    }

    @Override
    protected Item getDefaultItem() {
        return LifeModule.FLINT_SPEAR.get();
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        result.getEntity().hurt(damageSources().thrown(this, getOwner()), DAMAGE);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide()) {
            ItemStack spear = getItem().copy();
            spear.setDamageValue(spear.getDamageValue() + 1);
            if (spear.getDamageValue() < spear.getMaxDamage()) {
                level().addFreshEntity(new ItemEntity(level(), getX(), getY(), getZ(), spear));
            }
            discard();
        }
    }
}
