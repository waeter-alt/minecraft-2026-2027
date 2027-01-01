package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.client.rpg.barre.BarreSorts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.spell_engine.client.gui.HudConfigScreen;
import net.spell_engine.client.gui.HudRenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** {@link BarreSorts} in place of Spell Engine's bar, which only knows the spells already there; its settings screen keeps its sample. */
@Mixin(value = HudRenderHelper.SpellHotBarWidget.class, remap = false)
public abstract class BarreSortsRenduMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private static void interregne$notreBarre(final GuiGraphics g, final int width, final int height, final HudRenderHelper.SpellHotBarWidget.ViewModel sorts, final CallbackInfo ci)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && !(mc.screen instanceof HudConfigScreen))
        {
            BarreSorts.dessiner(g, width, height);
            ci.cancel();
        }
    }
}
