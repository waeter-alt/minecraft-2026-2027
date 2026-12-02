package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Which arena is open right now. Every second the rotation is asked which arena should be; when it changes, the
 * open one closes and the new one is placed again (if {@code arena.autoImport}), then opens. Placing on every opening
 * also repairs what the traps of the day before broke.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaRuntime
{
    @Nullable
    private static String open;
    /** The arena whose import runs before it opens. */
    @Nullable
    private static String opening;
    /**
     * An arena whose import failed is not tried again every second; a command (/arene ouvrir, auto, importer…) retries.
     * Only holds while the rotation still wants it: its next turn in the rotation tries again.
     */
    @Nullable
    private static String failed;
    private static boolean started;
    /** Imports started by the server itself at startup: none in the GameTest server. */
    private static int startupImports;

    private ArenaRuntime()
    {
    }

    /** The day the arena was last looked at (see {@link #dayChanged}). */
    @Nullable
    private static LocalDate day;

    /** The open arena, or null: none today, or being placed. */
    @Nullable
    public static String open()
    {
        return open;
    }

    public static int startupImports()
    {
        return startupImports;
    }

    /** Whether the rotation may open this arena on this server. */
    public static boolean openable(final MinecraftServer server, final String id)
    {
        final ArenaDefinition arena = Arenas.get(id);
        return arena != null && arena.openable() && ArenaImporter.level(server, arena) != null;
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        open = null;
        opening = null;
        failed = null;
        startupImports = 0;
        started = true;
        update(event.getServer(), true);
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        started = false;
        open = null;
        opening = null;
        ArenaImporter.stopAll();
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (!started)
        {
            return;
        }
        ArenaImporter.tick();
        if (event.getServer().getTickCount() % 20 == 0)
        {
            update(event.getServer(), false);
        }
    }

    /** Applies a forcing at once rather than at the next second. */
    public static void apply(final MinecraftServer server)
    {
        failed = null;
        update(server, false);
    }

    /**
     * Places an arena again now. The open arena closes for the time of the import, then reopens.
     */
    public static ArenaImporter.Job reimport(final MinecraftServer server, final ArenaDefinition arena,
      final Consumer<ArenaImporter.Result> done)
    {
        final boolean wasOpen = arena.id().equals(open);
        if (wasOpen)
        {
            close(server);
            opening = arena.id();
        }
        return ArenaImporter.start(server, arena, result -> {
            final boolean stillOpening = wasOpen && arena.id().equals(opening);
            if (stillOpening)
            {
                opening = null;
            }
            // Opened here rather than through update(): this runs inside the importer's tick, where starting an
            // import again would modify the jobs being iterated
            if (result.success() && reopens(arena.id(), stillOpening, failed))
            {
                failed = null;
                open = arena.id();
                InterregneMod.LOGGER.info("Arène ouverte : {}", arena.name());
            }
            done.accept(result);
        });
    }

    /**
     * Whether a successful re-placing opens the arena: it was open before, or the rotation wants it and only its
     * automatic placing had failed.
     */
    static boolean reopens(final String arena, final boolean stillOpening, @Nullable final String failed)
    {
        return stillOpening || arena.equals(failed);
    }

    /** The failure still to honour once the rotation wants {@code target}: none as soon as it wants another arena. */
    @Nullable
    static String failedFor(@Nullable final String failed, @Nullable final String target)
    {
        return Objects.equals(failed, target) ? failed : null;
    }

    /** Whether the day changed since the last look: the arena of the new day opens with a clean score, even when it is the same arena. */
    static boolean dayChanged(@Nullable final LocalDate known, final LocalDate today)
    {
        return !today.equals(known);
    }

    private static void update(final MinecraftServer server, final boolean startup)
    {
        final LocalDate today = ArenaRotation.today(Clock.systemUTC());
        if (dayChanged(day, today))
        {
            day = today;
            ArenaScoring.newOpening();
        }
        final Optional<String> wanted = ArenaRotation.open(today, ArenaState.get(server).forcing(),
          ArenaRotation.parse(Config.ARENA_ROTATION.get()), id -> openable(server, id));
        final String target = wanted.orElse(null);
        failed = failedFor(failed, target);
        if (Objects.equals(target, open) || (target != null && (target.equals(opening) || target.equals(failed))))
        {
            return;
        }
        if (open != null)
        {
            close(server);
        }
        opening = null;
        if (target == null)
        {
            return;
        }
        final ArenaDefinition arena = Arenas.get(target);
        if (!ArenaImporter.autoImport())
        {
            open = target;
            InterregneMod.LOGGER.info("Arène ouverte : {} (pose automatique coupée)", arena.name());
            return;
        }
        if (startup)
        {
            startupImports++;
        }
        opening = target;
        ArenaImporter.start(server, arena, result -> {
            if (target.equals(opening))
            {
                opening = null;
                if (result.success())
                {
                    open = target;
                    InterregneMod.LOGGER.info("Arène ouverte : {}", arena.name());
                }
                else
                {
                    failed = target;
                }
            }
        });
    }

    private static void close(final MinecraftServer server)
    {
        // Everyone inside goes home at once; the 60 s warning before the change of day waits for question 8 of the design
        InterregneMod.LOGGER.info("Arène fermée : {}", open);
        final String closing = open;
        open = null;
        ArenaSessions.closeArena(server, closing);
        ArenaScoring.newOpening();
    }
}
