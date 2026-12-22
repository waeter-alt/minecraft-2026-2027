package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.rpg.classes.Mannequin;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Poses the class screen's puppet (arm showing the weapon, raised when chosen). Only a {@link Mannequin} is touched:
 * real players and mobs keep their vanilla animation. PlayerModel copies the sleeves after this, and the armour layer
 * copies these rotations, so the outfit follows the arms.
 */
@Mixin(value = HumanoidModel.class, remap = false)
public abstract class MannequinPoseMixin
{
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void interregne$poseMannequin(final LivingEntity entity, final float limbSwing, final float limbSwingAmount, final float ageInTicks,
      final float netHeadYaw, final float headPitch, final CallbackInfo ci)
    {
        if (entity instanceof Mannequin mannequin)
        {
            Mannequin.poser((HumanoidModel<?>) (Object) this, mannequin);
        }
    }
}
