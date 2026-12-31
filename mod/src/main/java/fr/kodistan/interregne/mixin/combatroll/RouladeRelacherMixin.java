package fr.kodistan.interregne.mixin.combatroll;

import fr.kodistan.interregne.client.touches.RouladeAuRelacher;
import net.combat_roll.client.Keybindings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@code tryRolling} comes from Combat Roll's own mixin (priority 449), merged before this one. */
@Mixin(value = Minecraft.class, remap = false)
public abstract class RouladeRelacherMixin
{
    @Shadow
    @Nullable
    public LocalPlayer player;

    @Redirect(method = "tryRolling", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 0))
    private boolean interregne$auRelacher(final KeyMapping roulade)
    {
        return RouladeAuRelacher.part(roulade, player.tickCount);
    }

    @Inject(method = "setWindowActive", at = @At("HEAD"))
    private void interregne$fenetrePerdue(final boolean active, final CallbackInfo ci)
    {
        if (!active)
        {
            RouladeAuRelacher.perdue(Keybindings.roll);
        }
    }
}
