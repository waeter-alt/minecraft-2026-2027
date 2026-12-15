package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaCooldowns;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLoadout;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaSounds;
import fr.kodistan.interregne.arena.ArenaStreakRewards;
import fr.kodistan.interregne.arena.ArenaTargets;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.List;

/**
 * The Frenzy (mod/docs/arenes-gameplay.md, 5, item 9), the common event of every arena, run by {@link ArenaEvents}'
 * clock so that it never overlaps the arena's own: announced with the raid horn, then for {@code frenzySeconds} full
 * ammunition all the time and no cooldowns for every fighter, and the crystal pedestals all full at once (the bonus
 * pedestals do not move: the big bonuses keep their 3 minutes without announcement).
 */
public final class ArenaFrenzy
{
    public static final String ID = "frenesie";
    public static final SoundEvent HORN = ArenaSounds.of("arene.frenesie");
    public static final SoundEvent WARNING_HORN = ArenaSounds.of("arene.frenesie.preavis");
    /** How often the ammunition and cooldowns are topped up during the Frenzy. */
    static final int REFILL_TICKS = 5;

    private ArenaFrenzy()
    {
    }

    /** From {@code ArenaCommonParts}: its timings read from the config at each opening only. */
    public static void register()
    {
        ArenaEvents.addCommonEvent(ID, ArenaFrenzy::spec, ArenaFrenzy::onPhase);
        ArenaRuntime.addTimer(ArenaFrenzy::tick);
    }

    static ArenaEventClock.Spec spec()
    {
        return ArenaEventClock.Spec.around(ID, Config.ARENA_FRENZY_MINUTES.get() * 60, Config.ARENA_EVENT_JITTER.get(),
          Config.ARENA_EVENT_WARNING_SECONDS.get(), Config.ARENA_FRENZY_SECONDS.get());
    }

    /** Each phase: the horn at the warning, everything full at the start. Public for the GameTests. */
    public static void onPhase(final ServerLevel level, final ArenaDefinition arena, final ArenaEventClock.Phase phase)
    {
        switch (phase)
        {
            case WARNING ->
            {
                for (final ServerPlayer player : ArenaSessions.playersIn(level.getServer(), arena.id()))
                {
                    player.playNotifySound(WARNING_HORN, SoundSource.MASTER, 1F, 1F);
                }
            }
            case ACTIVE ->
            {
                final int crystals = ArenaPickups.refillCrystals(level, arena);
                final List<ServerPlayer> fighters = ArenaTargets.fighters(level, arena);
                for (final ServerPlayer player : fighters)
                {
                    full(player);
                    level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1, player.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
                    player.playNotifySound(HORN, SoundSource.MASTER, 0.6F, 1F);
                }
                InterregneMod.LOGGER.info("Arène {} : Frénésie, {} socle(s) de cristal rechargé(s), {} combattant(s)", arena.id(), crystals,
                  fighters.size());
            }
            case END ->
            {
            }
        }
    }

    private static void tick(final ServerLevel level, final ArenaDefinition arena, final List<ServerPlayer> players)
    {
        if (level.getGameTime() % REFILL_TICKS != 0 || !ArenaEvents.active(ID))
        {
            return;
        }
        refillAll(level, arena);
    }

    /** One top-up of every fighter: full ammunition, no cooldowns. Public for the GameTests. */
    public static void refillAll(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ServerPlayer player : ArenaTargets.fighters(level, arena))
        {
            full(player);
        }
    }

    /** Full ammunition, and no cooldown at all whatever the kit (an archer's pearl, a mage's spells). */
    private static void full(final ServerPlayer player)
    {
        ArenaStreakRewards.refill(player);
        // A melee kit's cooldowns are already cleared by the refill
        if (!ArenaLoadout.current(player).recharge())
        {
            ArenaCooldowns.reduce(player, 1.0);
        }
    }
}
