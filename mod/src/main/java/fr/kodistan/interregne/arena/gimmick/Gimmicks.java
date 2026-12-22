package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.arena.ArenaLayout;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * The gimmicks by their type in the arena files ({@code "gimmick": {"type": …}}). Written once: each arena's task fills
 * its own class and never edits this table. The type of the Croissant de glace is {@code glace}.
 */
public final class Gimmicks
{
    private static final Map<String, ArenaGimmick> BY_TYPE = Map.of(
      "glace", CroissantGimmick.INSTANCE,
      "feu", FeuGimmick.INSTANCE,
      "jungle", JungleGimmick.INSTANCE,
      "piege", PiegeGimmick.INSTANCE,
      "portes", PortesGimmick.INSTANCE,
      "tenebres", TenebresGimmick.INSTANCE,
      "abysses", AbyssesGimmick.INSTANCE);

    private Gimmicks()
    {
    }

    @Nullable
    public static ArenaGimmick get(final String type)
    {
        return BY_TYPE.get(type);
    }

    /** The gimmick of an arena, null without one. */
    @Nullable
    public static ArenaGimmick of(final ArenaLayout layout)
    {
        return layout.gimmick() == null ? null : BY_TYPE.get(layout.gimmick().type());
    }

    /** At the reading of the arena file: a known type, and fields its gimmick accepts. */
    public static void validate(final ArenaLayout.Gimmick data)
    {
        final ArenaGimmick gimmick = BY_TYPE.get(data.type());
        if (gimmick == null)
        {
            throw new IllegalArgumentException("gimmick inconnu : " + data.type() + " (attendu : " + String.join(", ", BY_TYPE.keySet()) + ")");
        }
        gimmick.validate(data);
    }
}
