package fr.kodistan.interregne.admin;

import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.function.LongFunction;

/**
 * The event journal's storage, pure so it is tested alone: at most {@link #MAX} entries, the oldest out first, and
 * entries of one group (the presence gains of a town) merged within an hour so they never flood it.
 */
public final class JournalRing
{
    public static final int MAX = 1000;
    /** How long a group entry keeps gathering: one real hour. */
    public static final long GROUP_MILLIS = 60L * 60 * 1000;
    /** How far back a group entry is looked for. */
    private static final int GROUP_LOOKBACK = 64;

    /**
     * One stored entry.
     *
     * @param groupe "" for a lone entry, else the key that merges entries (same key, less than an hour apart)
     */
    public record Stored(long epochMillis, int gameDay, byte type, int villeA, int villeB, long montant, String texte, String groupe)
    {
        public Stored
        {
            texte = texte == null ? "" : texte.length() > AdminJournalPayload.Entry.TEXTE_MAX ? texte.substring(0, AdminJournalPayload.Entry.TEXTE_MAX) : texte;
            groupe = groupe == null ? "" : groupe;
        }
    }

    /** Most recent first. */
    private final LinkedList<Stored> entries = new LinkedList<>();

    public int size()
    {
        return entries.size();
    }

    public void add(final Stored entry)
    {
        entries.addFirst(entry);
        while (entries.size() > MAX)
        {
            entries.removeLast();
        }
    }

    /**
     * Adds {@code amount} to the recent entry of this group, rewriting its text with {@code text(total)}, or starts one.
     */
    public void addGrouped(final Stored entry, final LongFunction<String> text)
    {
        if (!entry.groupe().isEmpty())
        {
            int looked = 0;
            for (final Iterator<Stored> it = entries.iterator(); it.hasNext() && looked < GROUP_LOOKBACK; looked++)
            {
                final Stored old = it.next();
                if (old.groupe().equals(entry.groupe()) && entry.epochMillis() - old.epochMillis() < GROUP_MILLIS)
                {
                    it.remove();
                    final long total = old.montant() + entry.montant();
                    entries.addFirst(new Stored(old.epochMillis(), old.gameDay(), old.type(), old.villeA(), old.villeB(), total, text.apply(total),
                      old.groupe()));
                    return;
                }
            }
        }
        add(new Stored(entry.epochMillis(), entry.gameDay(), entry.type(), entry.villeA(), entry.villeB(), entry.montant(),
          text.apply(entry.montant()), entry.groupe()));
    }

    /** Whether an entry type belongs to a filter of the screen. */
    public static boolean matches(final byte filtre, final byte type)
    {
        return switch (filtre)
        {
            case AdminJournalPayload.FILTRE_INFLUENCE -> type == AdminJournalPayload.INFLUENCE;
            case AdminJournalPayload.FILTRE_GUERRES -> type == AdminJournalPayload.GUERRE_DECLAREE || type == AdminJournalPayload.GUERRE_FINIE
                                                       || type == AdminJournalPayload.ALLIANCE;
            case AdminJournalPayload.FILTRE_MORTS -> type == AdminJournalPayload.MORT_JCJ || type == AdminJournalPayload.MORT_ARENE;
            case AdminJournalPayload.FILTRE_ADMIN -> type == AdminJournalPayload.ADMIN;
            default -> true;
        };
    }

    /** One page, 0 = the most recent, of the entries matching the filter. */
    public AdminJournalPayload page(final int page, final byte filtre)
    {
        final List<Stored> matching = entries.stream().filter(e -> matches(filtre, e.type())).toList();
        final int from = Math.max(0, page) * AdminJournalPayload.PAR_PAGE;
        final List<AdminJournalPayload.Entry> out = new ArrayList<>();
        for (int i = from; i < Math.min(matching.size(), from + AdminJournalPayload.PAR_PAGE); i++)
        {
            final Stored e = matching.get(i);
            out.add(new AdminJournalPayload.Entry(e.epochMillis(), e.gameDay(), e.type(), e.texte()));
        }
        return new AdminJournalPayload(Math.max(0, page), matching.size(), filtre, out);
    }

    public List<Stored> all()
    {
        return List.copyOf(entries);
    }

    public ListTag save()
    {
        final ListTag list = new ListTag();
        for (final Stored e : entries)
        {
            final CompoundTag t = new CompoundTag();
            t.putLong("t", e.epochMillis());
            t.putInt("d", e.gameDay());
            t.putByte("k", e.type());
            t.putInt("a", e.villeA());
            t.putInt("b", e.villeB());
            t.putLong("n", e.montant());
            t.putString("x", e.texte());
            if (!e.groupe().isEmpty())
            {
                t.putString("g", e.groupe());
            }
            list.add(t);
        }
        return list;
    }

    public static JournalRing load(final ListTag list)
    {
        final JournalRing ring = new JournalRing();
        for (final Tag tag : list)
        {
            final CompoundTag t = (CompoundTag) tag;
            ring.entries.addLast(new Stored(t.getLong("t"), t.getInt("d"), t.getByte("k"), t.getInt("a"), t.getInt("b"), t.getLong("n"), t.getString("x"),
              t.getString("g")));
        }
        while (ring.entries.size() > MAX)
        {
            ring.entries.removeLast();
        }
        return ring;
    }
}
