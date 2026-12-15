package fr.kodistan.interregne.mixin.client;

import fr.kodistan.interregne.client.arena.ClientArena;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * In an arena, the players of one's own colony have an outline, seen through walls by that colony only: the vanilla
 * glowing effect would show them to everyone. The outline's color is the colony's (PlayerTeamColorMixin).
 */
@Mixin(Minecraft.class)
public abstract class MinecraftGlowMixin
{
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void interregne$arenaColonyOutline(final Entity entity, final CallbackInfoReturnable<Boolean> cir)
    {
        if (ClientArena.glows(entity))
        {
            cir.setReturnValue(true);
        }
    }
}
