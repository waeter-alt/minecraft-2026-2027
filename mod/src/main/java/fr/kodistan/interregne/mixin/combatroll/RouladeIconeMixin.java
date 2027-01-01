package fr.kodistan.interregne.mixin.combatroll;

import net.combat_roll.client.gui.HudRenderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No roll from a saddle, a ship or a seat: its icon goes too. */
@Mixin(value = HudRenderHelper.class, remap = false)
public abstract class RouladeIconeMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void interregne$aPied(final GuiGraphics graphics, final float delta, final CallbackInfo ci)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.isPassenger())
        {
            ci.cancel();
        }
    }
}
