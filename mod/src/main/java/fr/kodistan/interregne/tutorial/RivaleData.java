package fr.kodistan.interregne.tutorial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Saved state of the tutorial's rival towns ({@link Rivale}), one per player town, keyed by the player town's id (overworld).
 * Everything the driver needs to pick up after a restart: the assault itself lives in memory only (war.WarAssaults).
 */
public final class RivaleData extends SavedData
{
    private static final String NAME = "interregne_tuto_rivale";

    /** Not built yet. */
    public static final int A_BATIR = 0;
    /** Built; its troops attack the player's town until one assault is repelled. */
    public static final int DEFENSE = 1;
    /** Assault repelled: the player's turn. */
    public static final int VENGEANCE = 2;
    /** Its town hall taken: the town is deleted and falls ({@link Effondrement}). */
    public static final int DETRUITE = 3;

    public static final class Entree
    {
        public final int ville;
        public int rivale = -1;
        public BlockPos centre = BlockPos.ZERO;
        public String nom = "";
        public int phase = A_BATIR;
        /** Its ground is flat: its buildings may rise. */
        public boolean nivele;
        /** Its buildings and its wall stand: the player's assault may begin. */
        public boolean batie;
        /** Game time of the next step (assault, deletion…), 0 for at once. */
        public long prochain;
        /** « Je suis prêt » said to the messenger: the assault starts at the next pass. */
        public boolean pret;
        /** Its last assault left damage that the driver still has to put right, for free. */
        public boolean aRelever;
        /** The messenger standing in the town, and where. */
        @Nullable
        public java.util.UUID messager;
        public BlockPos messagerPos = BlockPos.ZERO;
        /** Times the rival took the player's town hall: each one makes its next attack smaller. */
        public int defaites;
        /** What the player's attacks have already taken from it ({@link Butin}): a second one gives no more. */
        public int couronnesPrises;
        public int caissesPrises;
        /** Chunks forced around the rival (x, z pairs), to forget when it is gone. */
        public final List<long[]> forces = new ArrayList<>();

        Entree(final int ville)
        {
            this.ville = ville;
        }
    }

    private final Map<Integer, Entree> entrees = new LinkedHashMap<>();

    public static RivaleData get(final MinecraftServer server)
    {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(RivaleData::new, RivaleData::load, null), NAME);
    }

    public Entree entree(final int ville)
    {
        return entrees.computeIfAbsent(ville, Entree::new);
    }

    @Nullable
    public Entree entreeSiPresente(final int ville)
    {
        return entrees.get(ville);
    }

    /** The entry whose rival is this town, or null. */
    @Nullable
    public Entree deRivale(final int rivale)
    {
        for (final Entree entree : entrees.values())
        {
            if (entree.rivale == rivale && entree.phase != DETRUITE)
            {
                return entree;
            }
        }
        return null;
    }

    public List<Entree> toutes()
    {
        return List.copyOf(entrees.values());
    }

    public void oublier(final int ville)
    {
        if (entrees.remove(ville) != null)
        {
            setDirty();
        }
    }

    public void changer()
    {
        setDirty();
    }

    @Override
    public CompoundTag save(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final ListTag list = new ListTag();
        for (final Entree e : entrees.values())
        {
            final CompoundTag t = new CompoundTag();
            t.putInt("ville", e.ville);
            t.putInt("rivale", e.rivale);
            t.putLong("centre", e.centre.asLong());
            t.putString("nom", e.nom);
            t.putInt("phase", e.phase);
            t.putBoolean("nivele", e.nivele);
            t.putBoolean("batie", e.batie);
            t.putLong("prochain", e.prochain);
            t.putInt("defaites", e.defaites);
            t.putInt("couronnesPrises", e.couronnesPrises);
            t.putInt("caissesPrises", e.caissesPrises);
            t.putBoolean("pret", e.pret);
            t.putBoolean("aRelever", e.aRelever);
            if (e.messager != null)
            {
                t.putUUID("messager", e.messager);
                t.putLong("messagerPos", e.messagerPos.asLong());
            }
            final long[] flat = new long[e.forces.size() * 2];
            for (int i = 0; i < e.forces.size(); i++)
            {
                flat[2 * i] = e.forces.get(i)[0];
                flat[2 * i + 1] = e.forces.get(i)[1];
            }
            t.putLongArray("forces", flat);
            list.add(t);
        }
        tag.put("entrees", list);
        return tag;
    }

    public static RivaleData load(final CompoundTag tag, final HolderLookup.Provider provider)
    {
        final RivaleData data = new RivaleData();
        final ListTag list = tag.getList("entrees", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
        {
            final CompoundTag t = list.getCompound(i);
            final Entree e = new Entree(t.getInt("ville"));
            e.rivale = t.getInt("rivale");
            e.centre = BlockPos.of(t.getLong("centre"));
            e.nom = t.getString("nom");
            e.phase = t.getInt("phase");
            // A rival standing before these two were kept is whole
            e.nivele = t.getBoolean("nivele") || !t.contains("nivele") && e.phase != A_BATIR;
            e.batie = t.getBoolean("batie") || !t.contains("batie") && e.phase != A_BATIR;
            e.prochain = t.getLong("prochain");
            e.defaites = t.getInt("defaites");
            e.couronnesPrises = t.getInt("couronnesPrises");
            e.caissesPrises = t.getInt("caissesPrises");
            e.pret = t.getBoolean("pret");
            e.aRelever = t.getBoolean("aRelever");
            if (t.hasUUID("messager"))
            {
                e.messager = t.getUUID("messager");
                e.messagerPos = BlockPos.of(t.getLong("messagerPos"));
            }
            final long[] flat = t.getLongArray("forces");
            for (int j = 0; j + 1 < flat.length; j += 2)
            {
                e.forces.add(new long[] {flat[j], flat[j + 1]});
            }
            data.entrees.put(e.ville, e);
        }
        return data;
    }
}
