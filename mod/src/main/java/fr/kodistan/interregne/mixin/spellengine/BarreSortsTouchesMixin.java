package fr.kodistan.interregne.mixin.spellengine;

import net.minecraft.client.Minecraft;
import net.spell_engine.client.SpellEngineClient;
import net.spell_engine.client.input.Keybindings;
import net.spell_engine.client.input.SpellHotbar;
import net.spell_engine.client.input.WrappedKeybinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/**
 * Spell bar keys (docs/rpg-liaison.md, « Touches de la barre de sorts »): the weapon's own spell, first of the list, is on
 * right click and the bound spells on the four spell keys, always the same ones.
 * <ul>
 * <li>Spell Engine gives the right click the first key of its list instead of adding it: one extra key in front is the one
 * the right click takes.</li>
 * <li>A shield in the other hand keeps the right click: the weapon's spell takes the fifth key, so the bound ones do not
 * slide by one.</li>
 * <li>A spell without a key never falls back on a hotbar digit, whatever the player's {@code spell_hotbar_N_defer} says: the
 * digits choose the held item.</li>
 * </ul>
 */
@Mixin(value = SpellHotbar.class, remap = false)
public abstract class BarreSortsTouchesMixin
{
    /** Place of the fifth spell key in Spell Engine's list. */
    private static final int CINQUIEME = 4;

    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/spell_engine/client/input/Keybindings$Wrapped;all()Ljava/util/List;"))
    private List<WrappedKeybinding> interregne$touchesDesSorts()
    {
        final List<WrappedKeybinding> touches = new ArrayList<>();
        for (final WrappedKeybinding touche : Keybindings.Wrapped.all())
        {
            touches.add(new WrappedKeybinding(touche.original, null));
        }
        final Minecraft mc = Minecraft.getInstance();
        if (touches.size() <= CINQUIEME || mc.player == null)
        {
            return touches;
        }
        final SpellHotbar.ItemUseExpectation usage = SpellHotbar.expectedUseStack(mc.player);
        if (usage == null)
        {
            if (SpellEngineClient.config.spellHotbarUseKey)
            {
                touches.add(0, touches.get(0));
            }
        }
        else if (!usage.isMainHand())
        {
            touches.add(0, touches.remove(CINQUIEME));
        }
        return touches;
    }
}
