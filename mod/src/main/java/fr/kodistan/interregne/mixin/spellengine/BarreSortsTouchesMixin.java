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
 * Spell bar keys (docs/rpg-liaison.md, « Barre de sorts »): the weapon's own spell stays on right click, the bound
 * spells go to keys 1, 2, 3 and 4. Spell Engine gives the right click the first key of its list instead of adding it,
 * so the bound spells started at key 2; one extra copy of the first key in front is the one the right click takes.
 * When the held item has its own use (shield, food…), the right click is not taken and the list stays as it is.
 */
@Mixin(value = SpellHotbar.class, remap = false)
public abstract class BarreSortsTouchesMixin
{
    @Redirect(method = "update", at = @At(value = "INVOKE", target = "Lnet/spell_engine/client/input/Keybindings$Wrapped;all()Ljava/util/List;"))
    private List<WrappedKeybinding> interregne$touchesUnAQuatre()
    {
        final List<WrappedKeybinding> all = Keybindings.Wrapped.all();
        final Minecraft mc = Minecraft.getInstance();
        if (all.isEmpty() || !SpellEngineClient.config.spellHotbarUseKey || mc.player == null || SpellHotbar.expectedUseStack(mc.player) != null)
        {
            return all;
        }
        final List<WrappedKeybinding> shifted = new ArrayList<>(all.size() + 1);
        shifted.add(all.get(0));
        shifted.addAll(all);
        return shifted;
    }
}
