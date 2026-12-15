package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.arena.giant.GiantCamera;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.war.AssaultCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the build mode or the wall planner (both on the aerial camera) or the assault wait screen is open, the camera leaves
 * the player and hovers above the colony.
 */
@Mixin(Camera.class)
public abstract class CameraMixin
{
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void interregne$aerialView(final BlockGetter level, final Entity entity, final boolean detachedIn, final boolean mirror,
      final float partialTick, final CallbackInfo ci)
    {
        if (AerialCamera.active())
        {
            final Vec3 position = AerialCamera.position();
            setRotation(AerialCamera.yaw(), AerialCamera.pitch());
            setPosition(position.x, position.y, position.z);
            detached = true;
        }
        else if (AssaultCamera.active())
        {
            final Vec3 position = AssaultCamera.position();
            setRotation(AssaultCamera.yaw(), AssaultCamera.pitch());
            setPosition(position.x, position.y, position.z);
            detached = true;
        }
        else if (detached && GiantCamera.framed() && !GiantCamera.shoulderSurfing())
        {
            final Camera self = (Camera) (Object) this;
            final Vec3 position = GiantCamera.offset(level, entity, self.getPosition(), self.getUpVector(), self.getLeftVector());
            setPosition(position.x, position.y, position.z);
        }
    }
}
