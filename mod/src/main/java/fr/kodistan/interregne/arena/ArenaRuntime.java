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
    /** An arena whose import failed is not tried again every second; a command (/arene ouvrir, auto…) retries. */
    @Nullable
    private static String failed;
    private static boolean started;
    /** Imports started by the server itself at startup: none in the GameTest server. */
    private static int startupImports;

    private ArenaRuntime()
    {
    }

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
            close();
            opening = arena.id();
        }
        return ArenaImporter.start(server, arena, result -> {
            if (wasOpen && arena.id().equals(opening))
            {
                opening = null;
                if (result.success())
                {
                    open = arena.id();
                }
            }
            done.accept(result);
        });
    }

    private static void update(final MinecraftServer server, final boolean startup)
    {
        final Optional<String> wanted = ArenaRotation.open(ArenaRotation.today(Clock.systemUTC()), ArenaState.get(server).forcing(),
          ArenaRotation.parse(Config.ARENA_ROTATION.get()), id -> openable(server, id));
        final String target = wanted.orElse(null);
        if (Objects.equals(target, open) || (target != null && (target.equals(opening) || target.equals(failed))))
        {
            return;
        }
        if (open != null)
        {
            close();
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

    private static void close()
    {
        // Lot 1 has no players inside yet: the 60 s warning and the clean exit of everyone come with the sessions (T2)
        InterregneMod.LOGGER.info("Arène fermée : {}", open);
        open = null;
    }
}
