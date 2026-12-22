package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.net.PauseSyncPayload;
import fr.kodistan.interregne.cite.shop.RecentSales;
import fr.kodistan.interregne.cite.shop.ShopStock;
import fr.kodistan.interregne.politics.Alliances;
import fr.kodistan.interregne.politics.Empire;
import fr.kodistan.interregne.politics.Wars;
import fr.kodistan.interregne.region.ImperialMarket;
import fr.kodistan.interregne.region.RegionData;
import fr.kodistan.interregne.war.AssaultRespawn;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The game pause of the Intendance (mod/docs/admin.md). While it is on, the counting handlers of the mod skip their
 * tick ({@link #active()}), and once a second every deadline saved in game time (and the tithe, in real time) slides by
 * the time that passed, so what is left of it stays the same for anyone who reads it. Not frozen: MineColonies' own
 * colony tick. The arena is closed for the time of the pause (portal shut, players sent home, kits refunded).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Pause extends SavedData
{
    private static final String NAME = "interregne_pause";
    public static final String REFUS = "Le jeu est en pause (Intendance).";
    private static final int SLIDE_EVERY = 20;

    /** Read by every guard: a field, so a guard costs nothing. */
    private static volatile boolean active;

    private boolean paused;
    private String by = "";
    private long sinceMillis;
    private long sinceGameTime;
    private long lastSlideMillis;
    private long lastSlideGameTime;
    private long totalPausedTicks;

    /** What the screen shows. */
    public record State(boolean paused, String by, long sinceMillis, long totalPausedTicks)
    {
    }

    public static Pause get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Pause::new, Pause::load, null), NAME);
    }

    /** Whether the game is paused now. */
    public static boolean active()
    {
        return active;
    }

    /** Same, for the call sites that hold a server (they read the same flag). */
    public static boolean active(final MinecraftServer server)
    {
        return active;
    }

    public static State state(final MinecraftServer server)
    {
        final Pause p = get(server);
        return new State(p.paused, p.by, p.sinceMillis, p.totalPausedTicks);
    }

    /**
     * Puts the pause on: assaults and marches first go home without a winner (a fight between living troops cannot
     * be frozen), and the assault respawns are forgotten.
     *
     * @return null when done, or why not
     */
    @org.jetbrains.annotations.Nullable
    public static String pause(final MinecraftServer server, final String who)
    {
        final Pause p = get(server);
        if (p.paused)
        {
            return "Le jeu est déjà en pause (par " + p.by + ").";
        }
        recallCampaigns(server);
        final long gameTime = server.overworld().getGameTime();
        final long now = System.currentTimeMillis();
        p.paused = true;
        p.by = who == null ? "" : who;
        p.sinceMillis = now;
        p.sinceGameTime = gameTime;
        p.lastSlideMillis = now;
        p.lastSlideGameTime = gameTime;
        p.setDirty();
        active = true;
        sync(server);
        fr.kodistan.interregne.arena.ArenaRuntime.apply(server);
        InterregneMod.LOGGER.info("[admin] pause par {}", who);
        return null;
    }

    /**
     * Ends the pause: a last slide, then the flag, then the clients.
     *
     * @return null when done, or why not
     */
    @org.jetbrains.annotations.Nullable
    public static String resume(final MinecraftServer server, final String who)
    {
        final Pause p = get(server);
        if (!p.paused)
        {
            return "Le jeu n'est pas en pause.";
        }
        p.slide(server);
        p.totalPausedTicks += Math.max(0, server.overworld().getGameTime() - p.sinceGameTime);
        p.paused = false;
        p.by = "";
        p.setDirty();
        active = false;
        sync(server);
        fr.kodistan.interregne.arena.ArenaRuntime.apply(server);
        InterregneMod.LOGGER.info("[admin] reprise par {}", who);
        return null;
    }

    /** The assaults and marches running, as the pause would call back: {assaults, marches}. */
    public static int[] campaigns()
    {
        return new int[] {WarAssaults.running().size(), WarMarches.count()};
    }

    private static void recallCampaigns(final MinecraftServer server)
    {
        final java.util.Set<Integer> towns = new java.util.HashSet<>();
        for (final IColony[] pair : WarAssaults.running())
        {
            towns.add(pair[0].getID());
            towns.add(pair[1].getID());
            WarAssaults.recall(pair[0], pair[1].getID());
        }
        WarMarches.recallAll(server);
        AssaultRespawn.forgetAll();
        if (!towns.isEmpty())
        {
            InterregneMod.LOGGER.info("[admin] pause : assauts rappelés sans vainqueur ({} villes)", towns.size());
        }
    }

    /** Moves every deadline by the time that passed since the last slide; never backward. */
    private void slide(final MinecraftServer server)
    {
        final long gameTime = server.overworld().getGameTime();
        final long now = System.currentTimeMillis();
        final long dt = PauseClock.elapsed(lastSlideGameTime, gameTime);
        final long dtMillis = PauseClock.elapsed(lastSlideMillis, now);
        lastSlideGameTime = Math.max(lastSlideGameTime, gameTime);
        lastSlideMillis = Math.max(lastSlideMillis, now);
        setDirty();
        if (dtMillis > 0)
        {
            Empire.get(server).slideTithe(dtMillis);
        }
        if (dt <= 0)
        {
            return;
        }
        Wars.get(server).slideGameTime(dt);
        Alliances.get(server).slideGameTime(dt);
        RegionData.get(server).slideGameTime(dt);
        ImperialMarket.get(server).slideGameTime(dt);
        ShopStock.get(server).slideGameTime(dt);
        RecentSales.slideGameTime(dt);
        for (final java.util.function.LongConsumer extra : EXTRA_SLIDES)
        {
            extra.accept(dt);
        }
    }

    private static final java.util.List<java.util.function.LongConsumer> EXTRA_SLIDES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** A deadline holder outside this list (another lot) slides with the others. */
    public static void addSlide(final java.util.function.LongConsumer slide)
    {
        EXTRA_SLIDES.add(slide);
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (!active || event.getServer().getTickCount() % SLIDE_EVERY != 0)
        {
            return;
        }
        get(event.getServer()).slide(event.getServer());
    }

    /**
     * A server stopped while paused: game time did not run while it was off, but the real clock did, so the tithe
     * slides by the time it was off.
     */
    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        final MinecraftServer server = event.getServer();
        final Pause p = get(server);
        active = p.paused;
        if (p.paused)
        {
            p.lastSlideGameTime = Math.min(p.lastSlideGameTime, server.overworld().getGameTime());
            p.slide(server);
            InterregneMod.LOGGER.info("[admin] le serveur démarre en pause (par {})", p.by);
            fr.kodistan.interregne.arena.ArenaRuntime.apply(server);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        active = false;
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            PacketDistributor.sendToPlayer(player, new PauseSyncPayload(active));
        }
    }

    private static void sync(final MinecraftServer server)
    {
        PacketDistributor.sendToAllPlayers(new PauseSyncPayload(active));
    }

    /** Test helper: what a save then a load would give. */
    public static Pause reload(final Pause p)
    {
        return load(p.save(new CompoundTag(), null), null);
    }

    public boolean pausedField()
    {
        return paused;
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        tag.putBoolean("paused", paused);
        tag.putString("by", by);
        tag.putLong("sinceMillis", sinceMillis);
        tag.putLong("sinceGameTime", sinceGameTime);
        tag.putLong("lastSlideMillis", lastSlideMillis);
        tag.putLong("lastSlideGameTime", lastSlideGameTime);
        tag.putLong("totalPausedTicks", totalPausedTicks);
        return tag;
    }

    private static Pause load(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Pause p = new Pause();
        p.paused = tag.getBoolean("paused");
        p.by = tag.getString("by");
        p.sinceMillis = tag.getLong("sinceMillis");
        p.sinceGameTime = tag.getLong("sinceGameTime");
        p.lastSlideMillis = tag.getLong("lastSlideMillis");
        p.lastSlideGameTime = tag.getLong("lastSlideGameTime");
        p.totalPausedTicks = tag.getLong("totalPausedTicks");
        return p;
    }
}
