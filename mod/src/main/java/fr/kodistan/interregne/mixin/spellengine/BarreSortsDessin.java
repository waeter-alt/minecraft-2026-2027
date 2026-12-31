package fr.kodistan.interregne.mixin.spellengine;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.spell_engine.client.gui.Drawable;
import net.spell_engine.client.gui.HudRenderHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Spell Engine's own key caps and cooldown shade, for our spell bar. */
@Mixin(value = HudRenderHelper.SpellHotBarWidget.class, remap = false)
public interface BarreSortsDessin
{
    @Invoker("drawKeybinding")
    static void interregne$touche(final GuiGraphics g, final Font font, final HudRenderHelper.SpellHotBarWidget.KeyBindingViewModel touche, final int x, final int y,
      final Drawable.Anchor horizontal, final Drawable.Anchor vertical)
    {
        throw new AssertionError();
    }

    @Invoker("renderCooldown")
    static void interregne$recharge(final GuiGraphics g, final float reste, final int x, final int y)
    {
        throw new AssertionError();
    }
}
