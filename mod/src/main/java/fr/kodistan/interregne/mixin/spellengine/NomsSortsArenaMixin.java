package fr.kodistan.interregne.mixin.spellengine;

import fr.kodistan.interregne.arena.build.ArenaBuildNoms;
import net.minecraft.resources.ResourceLocation;
import net.spell_engine.client.gui.SpellTooltip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The arena's copies of the skill tree's bonuses have no name of their own: « spell.interregne.arene/… » showed on screen. */
@Mixin(value = SpellTooltip.class, remap = false)
public abstract class NomsSortsArenaMixin
{
    @ModifyVariable(method = "spellKeyPrefix", at = @At("HEAD"), argsOnly = true)
    private static ResourceLocation interregne$original(final ResourceLocation sort)
    {
        return ArenaBuildNoms.origine(sort);
    }
}
