package fr.kodistan.interregne.arena.giant;

import fr.kodistan.interregne.arena.ArenaBonuses;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.spell_engine.api.spell.event.SpellEvents;
import net.spell_engine.internals.casting.SpellCast;

/**
 * No spell for a giant nor for a victim laid down (docs/oneshot/arenes-geant-conception.md, 0.8 and 2.3): the kits'
 * spells go through Spell Engine, outside the vanilla events. Loaded only when Spell Engine is there
 * ({@link ArenaGiantParts}), so the mod never needs it.
 */
final class GiantSpells
{
    private GiantSpells()
    {
    }

    static void register()
    {
        SpellEvents.CASTING_ATTEMPT.PRE.register(args -> refused(args.caster()) ? SpellCast.Attempt.failOnCooldown(new SpellCast.Attempt.OnCooldownInfo()) : null);
    }

    /**
     * On the server, the giant and the lying victim; on a client, the giant only, read on the Rage's scale modifier (a
     * synced attribute), so the cast does not even start there.
     */
    private static boolean refused(final Player caster)
    {
        if (caster instanceof ServerPlayer player)
        {
            return ArenaGiant.isGiant(player) || ArenaStun.lying(player);
        }
        final AttributeInstance scale = caster.getAttribute(Attributes.SCALE);
        return scale != null && scale.getModifier(ArenaBonuses.RAGE_SIZE) != null;
    }
}
