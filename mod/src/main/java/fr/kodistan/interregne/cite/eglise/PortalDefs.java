package fr.kodistan.interregne.cite.eglise;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The five portals of the portal hall: the arena of the day, then four dungeons. A portal block carries its index as
 * a block-state property, saved in every world already generated, so an index never changes meaning: the arena keeps
 * index 0 (the old arena 1), the dungeons 7 to 10. Indexes 1 to 6 were the six other arenas, withdrawn on 2026-12-08:
 * a block of an old world that still carries one is an inert portal until the hall is generated again.
 */
public final class PortalDefs
{
    /** The seven arenas of the week, one a day: what the group board lets players name. The portal leads to the open one. */
    public static final int ARENA_DAYS = 7;
    public static final int DUNGEONS   = 4;
    /** The highest index the block property carries. */
    public static final int PROPERTY_MAX = 10;
    /** How many values the block property carries (0…{@link #PROPERTY_MAX}), retired ones included. */
    public static final int COUNT = PROPERTY_MAX + 1;

    public static final String ARENA = "arene";

    /**
     * @param index the {@code portail} property of the portal block;
     * @param id    the key in cite_portails.json (arene, donjon_1…donjon_4);
     * @param name  the name shown until the config gives one.
     */
    public record Def(int index, String id, boolean dungeon, String name)
    {
    }

    private static final List<Def> ALL = List.of(
      new Def(0, ARENA, false, "Arène du jour"),
      new Def(7, "donjon_1", true, "Donjon 1"),
      new Def(8, "donjon_2", true, "Donjon 2"),
      new Def(9, "donjon_3", true, "Donjon 3"),
      new Def(10, "donjon_4", true, "Donjon 4"));

    private static final Set<Integer> RETIRED_LOGGED = ConcurrentHashMap.newKeySet();

    private PortalDefs()
    {
    }

    public static List<Def> all()
    {
        return ALL;
    }

    /**
     * Whether this index belonged to a withdrawn arena portal.
     */
    public static boolean retired(final int index)
    {
        return index >= 1 && index <= 6;
    }

    @Nullable
    public static Def byIndex(final int index)
    {
        for (final Def def : ALL)
        {
            if (def.index() == index)
            {
                return def;
            }
        }
        if (retired(index) && RETIRED_LOGGED.add(index))
        {
            LogUtils.getLogger().warn("Cité : un bloc de portail porte encore l'index {}, retiré le 2026-12-08 : il reste inerte jusqu'à la régénération de la salle des portails", index);
        }
        return null;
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
