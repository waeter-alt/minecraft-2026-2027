package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.client.arena.ClientArena;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.spell_engine.client.gui.HudMessages;
import net.spell_engine.internals.casting.SpellCast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * In an arena, Spell Engine's messages leave the middle of the screen, where they were written over the objective's marker:
 * what the spell bar already shows (ready, recharging) is silent, the rest goes to the game's own message line.
 */
@Mixin(value = HudMessages.class, remap = false)
public abstract class MessagesSortsArenaMixin
{
    @Inject(method = "onCooldownsChanged", at = @At("HEAD"), cancellable = true)
    private void interregne$pret(final List<ResourceLocation> avant, final List<ResourceLocation> apres, final CallbackInfo ci)
    {
        if (ClientArena.inArena())
        {
            ci.cancel();
        }
    }

    @Inject(method = "castAttemptError", at = @At("HEAD"), cancellable = true)
    private void interregne$recharge(final SpellCast.Attempt essai, final CallbackInfo ci)
    {
        if (ClientArena.inArena() && essai.result() == SpellCast.Attempt.Result.ON_COOLDOWN)
        {
            ci.cancel();
        }
    }

    @Inject(method = "error(Ljava/lang/String;II)V", at = @At("HEAD"), cancellable = true)
    private void interregne$erreur(final String texte, final int duree, final int fondu, final CallbackInfo ci)
    {
        interregne$ligne(Component.literal(texte), ci);
    }

    @Inject(method = {"error(Lnet/minecraft/network/chat/Component;II)V", "info(Lnet/minecraft/network/chat/Component;II)V"}, at = @At("HEAD"),
      cancellable = true)
    private void interregne$message(final Component texte, final int duree, final int fondu, final CallbackInfo ci)
    {
        interregne$ligne(texte, ci);
    }

    private static void interregne$ligne(final Component texte, final CallbackInfo ci)
    {
        if (ClientArena.inArena())
        {
            Minecraft.getInstance().gui.setOverlayMessage(texte, false);
            ci.cancel();
        }
    }
}
