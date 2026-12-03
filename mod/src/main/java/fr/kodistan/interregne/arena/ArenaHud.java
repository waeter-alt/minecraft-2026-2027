package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;

/**
 * Sends an arena player's PvP HUD state (mod/docs/mode-pvp.md, 6.1): at the entry, at the respawn, after a kill, and
 * whenever a feature changes something it shows. One change, one packet: never every tick. Each feature fills its own
 * part of the state through a provider registered from its parts (ammunition, bonuses, bat, kit).
 */
public final class ArenaHud
{
    /** What the providers fill; turned into an {@link ArenaStatePayload}. */
    public static final class State
    {
        public String ammoItem = "";
        public int ammo;
        public int ammoCap;
        public boolean recharge;
        public int streak;
        public long influence;
        public final List<ArenaStatePayload.Bonus> bonuses = new ArrayList<>();
        public int batTicks;
        public int batTotalTicks;
        public String kit = "";

        ArenaStatePayload build()
        {
            return new ArenaStatePayload(ammoItem, ammo, ammoCap, recharge, streak, influence, bonuses, batTicks, batTotalTicks, kit);
        }
    }

    private static final List<BiConsumer<ServerPlayer, State>> PROVIDERS = new CopyOnWriteArrayList<>();

    static
    {
        PROVIDERS.add((player, state) -> state.influence = ArenaScoring.stats(player).influence());
    }

    private ArenaHud()
    {
    }

    public static void addProvider(final BiConsumer<ServerPlayer, State> provider)
    {
        PROVIDERS.add(provider);
    }

    /** The state as the providers see it now; a provider that throws is skipped, the others still fill theirs. */
    public static ArenaStatePayload state(final ServerPlayer player)
    {
        final State state = new State();
        for (final BiConsumer<ServerPlayer, State> provider : PROVIDERS)
        {
            try
            {
                provider.accept(player, state);
            }
            catch (final RuntimeException e)
            {
                InterregneMod.LOGGER.error("Arène : état du HUD de {} incomplet", player.getGameProfile().getName(), e);
            }
        }
        return state.build();
    }

    /** Sends the state to an arena player; nothing for a player out of the arena. */
    public static void push(final ServerPlayer player)
    {
        if (ArenaSessions.inGame(player))
        {
            PacketDistributor.sendToPlayer(player, state(player));
        }
    }
}
