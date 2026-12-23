package fr.kodistan.interregne.terrain;

import com.minecolonies.api.IMinecoloniesAPI;
import com.minecolonies.api.eventbus.events.colony.ColonyDeletedModEvent;
import fr.kodistan.interregne.InterregneMod;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Journal des colonnes façonnées (conception B, arbitrage 13 et 27) : par ville, pour chaque colonne touchée, le sol d'origine
 * et l'étendue des blocs posés. Écrit par l'outil de terraformation et par le remblai du sol automatique ; lu plus tard par la
 * guerre ({@link #estFaconne}). Une entrée par colonne, pas par bloc : trois Y de 9 bits ({@code y + 64}) dans un entier.
 */
public final class Faconnage extends SavedData
{
    public static final String NOM = "interregne_faconnage";

    private static final int DECALAGE_Y = 64;
    private static final int MASQUE = 0x1FF;

    private final Map<Integer, Long2IntOpenHashMap> villes = new HashMap<>();

    Faconnage()
    {
    }

    public static Faconnage get(final ServerLevel level)
    {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(new Factory<>(Faconnage::new, Faconnage::lire, null), NOM);
    }

    /**
     * Le sol d'avant le premier façonnage de la colonne, ou {@code solActuel} si elle n'a jamais été façonnée.
     */
    public int origine(final int ville, final int x, final int z, final int solActuel)
    {
        final int[] e = entree(ville, x, z);
        return e == null ? solActuel : e[0];
    }

    /**
     * {origine, bas, haut} de la colonne, ou null. {@code bas > haut} : colonne seulement creusée.
     */
    @Nullable
    public int[] entree(final int ville, final int x, final int z)
    {
        final Long2IntOpenHashMap table = villes.get(ville);
        if (table == null || !table.containsKey(cle(x, z)))
        {
            return null;
        }
        return deballer(table.get(cle(x, z)));
    }

    /** Remplace l'entrée de la colonne. */
    public void noter(final int ville, final int x, final int z, final int origine, final int bas, final int haut)
    {
        villes.computeIfAbsent(ville, v -> new Long2IntOpenHashMap()).put(cle(x, z), emballer(origine, bas, haut));
        setDirty();
    }

    /** Retire l'entrée de la colonne (une annulation rend une colonne jamais façonnée avant le geste). */
    public void effacer(final int ville, final int x, final int z)
    {
        final Long2IntOpenHashMap table = villes.get(ville);
        if (table != null && table.containsKey(cle(x, z)))
        {
            table.remove(cle(x, z));
            setDirty();
        }
    }

    /**
     * Vrai si ce bloc est dans une colonne façonnée, entre le sol d'origine (exclu) et le plus haut bloc posé : toute la
     * hauteur d'un remblai compte, même si un geste plus récent n'en a posé qu'une partie.
     */
    public boolean estFaconne(final BlockPos pos)
    {
        final long cle = cle(pos.getX(), pos.getZ());
        for (final Long2IntOpenHashMap table : villes.values())
        {
            if (table.containsKey(cle))
            {
                final int[] e = deballer(table.get(cle));
                if (e[2] >= e[1] && pos.getY() >= Math.min(e[0] + 1, e[1]) && pos.getY() <= e[2])
                {
                    return true;
                }
            }
        }
        return false;
    }

    public void oublier(final int ville)
    {
        if (villes.remove(ville) != null)
        {
            setDirty();
        }
    }

    int colonnes(final int ville)
    {
        final Long2IntOpenHashMap table = villes.get(ville);
        return table == null ? 0 : table.size();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final ListTag liste = new ListTag();
        villes.forEach((id, table) -> {
            final long[] cles = new long[table.size()];
            final int[] valeurs = new int[table.size()];
            int i = 0;
            for (final Long2IntMap.Entry e : table.long2IntEntrySet())
            {
                cles[i] = e.getLongKey();
                valeurs[i++] = e.getIntValue();
            }
            final CompoundTag ville = new CompoundTag();
            ville.putInt("id", id);
            ville.putLongArray("cles", cles);
            ville.putIntArray("valeurs", valeurs);
            liste.add(ville);
        });
        tag.put("villes", liste);
        return tag;
    }

    static Faconnage lire(final CompoundTag tag, final HolderLookup.Provider registries)
    {
        final Faconnage data = new Faconnage();
        for (final Tag t : tag.getList("villes", Tag.TAG_COMPOUND))
        {
            final CompoundTag ville = (CompoundTag) t;
            final long[] cles = ville.getLongArray("cles");
            final int[] valeurs = ville.getIntArray("valeurs");
            final Long2IntOpenHashMap table = new Long2IntOpenHashMap(cles.length);
            for (int i = 0; i < Math.min(cles.length, valeurs.length); i++)
            {
                table.put(cles[i], valeurs[i]);
            }
            data.villes.put(ville.getInt("id"), table);
        }
        return data;
    }

    private static long cle(final int x, final int z)
    {
        return (long) x << 32 | z & 0xFFFFFFFFL;
    }

    private static int emballer(final int origine, final int bas, final int haut)
    {
        return y9(origine) << 18 | y9(bas) << 9 | y9(haut);
    }

    private static int y9(final int y)
    {
        return Math.clamp(y + DECALAGE_Y, 0, MASQUE);
    }

    private static int[] deballer(final int v)
    {
        return new int[] {(v >> 18 & MASQUE) - DECALAGE_Y, (v >> 9 & MASQUE) - DECALAGE_Y, (v & MASQUE) - DECALAGE_Y};
    }

    /** Une ville supprimée oublie ses colonnes : abonnement au bus MineColonies, une seule fois (arbitrage 43). */
    @EventBusSubscriber(modid = InterregneMod.MODID)
    public static final class Abonnement
    {
        private static boolean abonne;

        private Abonnement()
        {
        }

        @SubscribeEvent
        public static void onServerStarting(final ServerStartingEvent event)
        {
            if (abonne)
            {
                return;
            }
            abonne = true;
            IMinecoloniesAPI.getInstance().getEventBus().subscribe(ColonyDeletedModEvent.class, e -> {
                if (e.getColony().getWorld() instanceof ServerLevel level)
                {
                    get(level).oublier(e.getColony().getID());
                }
            });
        }
    }
}
