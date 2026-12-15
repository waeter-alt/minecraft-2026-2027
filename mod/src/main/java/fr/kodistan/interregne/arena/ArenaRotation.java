package fr.kodistan.interregne.arena;

import org.jetbrains.annotations.Nullable;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * One arena a day (mod/docs/mode-pvp.md, 3.4): Monday opens the first arena of the list, Sunday the seventh, at Paris
 * time. An admin can force one arena or close them all until he goes back to the rotation.
 */
public final class ArenaRotation
{
    public static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    public enum Mode
    {
        AUTO,
        FORCED,
        CLOSED
    }

    /** What the admins asked: the rotation, one arena, or none. */
    public record Forcing(Mode mode, @Nullable String arena)
    {
        public static final Forcing AUTO = new Forcing(Mode.AUTO, null);
        public static final Forcing CLOSED = new Forcing(Mode.CLOSED, null);

        public static Forcing open(final String arena)
        {
            return new Forcing(Mode.FORCED, arena);
        }
    }

    private ArenaRotation()
    {
    }

    /**
     * The arena open on that day. An arena that is not openable (inactive, or without its four spawns) never opens:
     * the rotation skips the day rather than open another one.
     */
    public static Optional<String> open(final LocalDate day, final Forcing forcing, final List<String> rotation, final Predicate<String> openable)
    {
        final String arena = switch (forcing.mode())
        {
            case CLOSED -> null;
            case FORCED -> forcing.arena();
            case AUTO ->
            {
                final int index = day.getDayOfWeek().getValue() - 1;
                yield index < rotation.size() ? rotation.get(index) : null;
            }
        };
        return arena != null && openable.test(arena) ? Optional.of(arena) : Optional.empty();
    }

    public static LocalDate today(final Clock clock)
    {
        return LocalDate.now(clock.withZone(PARIS));
    }

    /** "croissant, feu,jungle" -> [croissant, feu, jungle]. */
    public static List<String> parse(final String csv)
    {
        final List<String> ids = new ArrayList<>();
        for (final String part : csv.split(","))
        {
            final String id = part.strip().toLowerCase(Locale.ROOT);
            if (!id.isEmpty())
            {
                ids.add(id);
            }
        }
        return List.copyOf(ids);
    }
}
