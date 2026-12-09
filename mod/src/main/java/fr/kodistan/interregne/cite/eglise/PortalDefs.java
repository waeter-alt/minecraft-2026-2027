package fr.kodistan.interregne.cite.eglise;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The ten portals of the portal hall: seven arenas then three dungeons, in a fixed order. A portal block carries its
 * place in this list as a block-state property, so the order never changes: a new portal goes at the end.
 */
public final class PortalDefs
{
    public static final int ARENAS   = 7;
    public static final int DUNGEONS = 3;
    public static final int COUNT    = ARENAS + DUNGEONS;

    /**
     * @param index the position in the list, also the {@code portail} property of the portal block;
     * @param id    the key in cite_portails.json (arene_1…arene_7, donjon_1…donjon_3);
     * @param name  the name shown until the config gives one.
     */
    public record Def(int index, String id, boolean dungeon, String name)
    {
    }

    private static final List<Def> ALL;

    static
    {
        final List<Def> all = new ArrayList<>();
        for (int i = 0; i < ARENAS; i++)
        {
            all.add(new Def(i, "arene_" + (i + 1), false, "Arène " + (i + 1)));
        }
        for (int i = 0; i < DUNGEONS; i++)
        {
            all.add(new Def(ARENAS + i, "donjon_" + (i + 1), true, "Donjon " + (i + 1)));
        }
        ALL = List.copyOf(all);
    }

    private PortalDefs()
    {
    }

    public static List<Def> all()
    {
        return ALL;
    }

    @Nullable
    public static Def byIndex(final int index)
    {
        return index >= 0 && index < ALL.size() ? ALL.get(index) : null;
    }

    @Nullable
    public static Def byId(final String id)
    {
        for (final Def def : ALL)
        {
            if (def.id().equals(id))
            {
                return def;
            }
        }
        return null;
    }
}
