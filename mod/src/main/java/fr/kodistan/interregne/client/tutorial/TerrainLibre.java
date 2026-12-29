package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.colony.ClientFondation;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

/**
 * The nearest ground to found a town on: flat, dry, almost without trees, where the Empire's rules allow it, and reached
 * without crossing a lake or a forest if another is not much farther (« Continue tout droit » led into a forest, a river and
 * a cave, G3). Only a suggestion: the player founds where he likes. It only knows the chunks
 * the client has. The search is pure: {@code TerrainLibreTest}.
 */
final class TerrainLibre
{
    /** A chunk not received yet: nothing known. */
    static final int INUTILISABLE = Integer.MIN_VALUE;
    static final int EAU = INUTILISABLE + 1;
    static final int ARBRE = INUTILISABLE + 2;
    /** Not the ground nature left: planks, a quarry's stone, the inside of a structure of the world. */
    static final int BATI = INUTILISABLE + 3;
    static final int RAYON = 144;
    private static final int PAS = 8;
    /** Half the side of the ground wanted. */
    private static final int DEMI = 16;
    private static final int DENIVELE = 3;
    /** In hilly woods nothing within reach is flatter (verif3, 060-063): the town's ground is levelled when it is founded. */
    private static final int DENIVELE_LARGE = 5;
    /** Between two columns looked at: a tree's crown does not slip through (every 8 blocks, whole woods did). */
    private static final int MAILLE = 2;
    private static final int COTE = 2 * DEMI / MAILLE + 1;
    /** Of the ground wanted: a lone tree or two, a puddle. */
    private static final int ARBRES_MAX = COTE * COTE * 8 / 100;
    private static final int EAU_MAX = COTE * COTE * 2 / 100;
    private static final int BATI_MAX = EAU_MAX;
    /** How far out the ground around is looked at: higher than the ground wanted on most sides, it is a hollow. */
    private static final int BORD = DEMI + 8;
    /** What a block of the way through water, or under trees, counts more than one in the open. */
    private static final double COUT_EAU = 3;
    private static final double COUT_ARBRE = 1;
    /** The rules hold this far around the ground's centre too: the town hall may land nearer to the city than the arrow. */
    private static final int MARGE = 24;
    private static final long RELIRE_MS = 2000;
    /** Reached: no arrow any more until he walks this far away. */
    private static final int ARRIVE = 12;
    private static final int REPARTI = 150;
    /** The ground shown is given up this far from it: he went another way. */
    private static final int LACHE = 200;

    enum Avis
    {
        OUI, NON,
        /** Part of it is out of the loaded chunks. */
        INCONNU
    }

    interface Sol
    {
        /** The ground's height, or {@link #EAU}, {@link #ARBRE}, {@link #BATI}, {@link #INUTILISABLE}. */
        int hauteur(int x, int z);

        /** Whether the rules let a town be founded here. */
        default boolean permis(final int x, final int z)
        {
            return true;
        }
    }

    private static WeakReference<ClientLevel> monde = new WeakReference<>(null);
    @Nullable
    private static BlockPos cible;
    @Nullable
    private static BlockPos atteint;
    private static long lu;

    private TerrainLibre()
    {
    }

    @Nullable
    static BlockPos cible()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null)
        {
            return null;
        }
        if (monde.get() != level)
        {
            monde = new WeakReference<>(level);
            cible = null;
            atteint = null;
            lu = 0;
        }
        final BlockPos ici = minecraft.player.blockPosition();
        if (atteint != null)
        {
            if (plat(atteint, ici) < REPARTI)
            {
                return null;
            }
            atteint = null;
        }
        final long now = Util.getMillis();
        if (lu == 0 || now - lu >= RELIRE_MS)
        {
            lu = now;
            final Sol sol = new Sol()
            {
                @Override
                public int hauteur(final int x, final int z)
                {
                    return TerrainLibre.hauteur(level, x, z);
                }

                @Override
                public boolean permis(final int x, final int z)
                {
                    return ClientFondation.refus(level, x, z) == null;
                }
            };
            final Avis avis = cible == null ? Avis.NON : avis(sol, cible.getX(), cible.getZ(), DENIVELE_LARGE);
            if (aChanger(avis, cible == null ? 0 : plat(cible, ici)))
            {
                final BlockPos vu = chercher(sol, ici.getX(), ici.getZ());
                cible = vu != null || avis == Avis.NON ? vu : cible;
            }
        }
        if (cible != null && plat(cible, ici) < ARRIVE)
        {
            atteint = cible;
            cible = null;
        }
        return cible;
    }

    /** UiShot: he stands on the clear ground, the arrow is gone. */
    static void forcerArrive()
    {
        cible();
        cible = null;
        atteint = Minecraft.getInstance().player.blockPosition();
    }

    /**
     * The ground shown stays until it proves bad or is left far behind. Traded for a nearer one, it was given up for the clearing
     * he was crossing, « reached » at once: no arrow any more for 150 blocks (G3).
     */
    static boolean aChanger(final Avis avis, final double distance)
    {
        return avis == Avis.NON || distance > LACHE;
    }

    private static double plat(final BlockPos a, final BlockPos b)
    {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    private static int hauteur(final ClientLevel level, final int x, final int z)
    {
        if (!ClientTutorial.charge(level, x, z))
        {
            return INUTILISABLE;
        }
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        final BlockState haut = level.getBlockState(new BlockPos(x, y - 1, z));
        return !haut.getFluidState().isEmpty() ? EAU : haut.is(BlockTags.LEAVES) || haut.is(BlockTags.LOGS) ? ARBRE
                 : !naturel(haut) || ClientFondation.dansUneStructure(x, z) ? BATI : y;
    }

    private static boolean naturel(final BlockState haut)
    {
        return haut.is(BlockTags.DIRT) || haut.is(BlockTags.SAND) || haut.is(BlockTags.SNOW) || haut.is(BlockTags.TERRACOTTA) || haut.is(Blocks.GRAVEL) || haut.is(Blocks.CLAY);
    }

    /** The suitable ground around (x, z) with the shortest and easiest way, its centre, or null. */
    @Nullable
    static BlockPos chercher(final Sol sol, final int x, final int z)
    {
        final Sol lu = lire(sol, x, z);
        final BlockPos plat = chercher(lu, x, z, DENIVELE);
        return plat != null ? plat : chercher(lu, x, z, DENIVELE_LARGE);
    }

    @Nullable
    private static BlockPos chercher(final Sol lu, final int x, final int z, final int denivele)
    {
        BlockPos mieux = null;
        double court = Double.MAX_VALUE;
        for (int dx = -RAYON; dx <= RAYON; dx += PAS)
        {
            for (int dz = -RAYON; dz <= RAYON; dz += PAS)
            {
                final double d = Math.hypot(dx, dz);
                if (d > RAYON || d >= court || avis(lu, x + dx, z + dz, denivele) != Avis.OUI)
                {
                    continue;
                }
                final double cout = d + detour(lu, x, z, dx, dz, d);
                if (cout < court)
                {
                    court = cout;
                    mieux = new BlockPos(x + dx, sommet(lu, x + dx, z + dz), z + dz);
                }
            }
        }
        return mieux;
    }

    /** Every column of the search read once: the grounds looked at overlap a lot. */
    private static Sol lire(final Sol sol, final int x, final int z)
    {
        final int bord = RAYON + BORD;
        final int n = 2 * bord / MAILLE + 1;
        final int[] lu = new int[n * n];
        for (int i = 0; i < n; i++)
        {
            for (int j = 0; j < n; j++)
            {
                lu[i * n + j] = sol.hauteur(x - bord + i * MAILLE, z - bord + j * MAILLE);
            }
        }
        return new Sol()
        {
            @Override
            public int hauteur(final int ax, final int az)
            {
                return lu[(ax - x + bord) / MAILLE * n + (az - z + bord) / MAILLE];
            }

            @Override
            public boolean permis(final int ax, final int az)
            {
                return sol.permis(ax, az);
            }
        };
    }

    private static double detour(final Sol sol, final int x, final int z, final int dx, final int dz, final double d)
    {
        double out = 0;
        for (double t = 0; t < d; t += MAILLE)
        {
            final int y = sol.hauteur(x + (int) Math.round(dx * t / d), z + (int) Math.round(dz * t / d));
            out += y == EAU ? COUT_EAU * MAILLE : y == ARBRE ? COUT_ARBRE * MAILLE : 0;
        }
        return out;
    }

    private static int sommet(final Sol sol, final int x, final int z)
    {
        int haut = INUTILISABLE;
        for (int dx = -DEMI; dx <= DEMI; dx += MAILLE)
        {
            haut = Math.max(haut, sol.hauteur(x + dx, z));
        }
        return haut;
    }

    static boolean convient(final Sol sol, final int x, final int z)
    {
        return avis(sol, x, z, DENIVELE) == Avis.OUI;
    }

    static Avis avis(final Sol sol, final int x, final int z, final int denivele)
    {
        boolean inconnu = false;
        int bati = 0;
        int bas = Integer.MAX_VALUE;
        int haut = Integer.MIN_VALUE;
        int arbres = 0;
        int eau = 0;
        for (int dx = -DEMI; dx <= DEMI; dx += MAILLE)
        {
            for (int dz = -DEMI; dz <= DEMI; dz += MAILLE)
            {
                final int y = sol.hauteur(x + dx, z + dz);
                if (y == EAU && ++eau > EAU_MAX || y == ARBRE && ++arbres > ARBRES_MAX || y == BATI && ++bati > BATI_MAX)
                {
                    return Avis.NON;
                }
                inconnu |= y == INUTILISABLE;
                if (y <= BATI)
                {
                    continue;
                }
                bas = Math.min(bas, y);
                haut = Math.max(haut, y);
                if (haut - bas > denivele)
                {
                    return Avis.NON;
                }
            }
        }
        if (!sol.permis(x, z) || !sol.permis(x - MARGE, z) || !sol.permis(x + MARGE, z) || !sol.permis(x, z - MARGE) || !sol.permis(x, z + MARGE))
        {
            return Avis.NON;
        }
        return inconnu ? Avis.INCONNU : cuvette(sol, x, z, haut) ? Avis.NON : Avis.OUI;
    }

    /** Whether the ground just around stands higher on most sides: a quarry's bottom, a hole. */
    private static boolean cuvette(final Sol sol, final int x, final int z, final int haut)
    {
        int connus = 0;
        int parois = 0;
        for (int d = -BORD; d <= BORD; d += 2 * MAILLE)
        {
            for (final int y : new int[] {sol.hauteur(x + d, z - BORD), sol.hauteur(x + d, z + BORD), sol.hauteur(x - BORD, z + d), sol.hauteur(x + BORD, z + d)})
            {
                if (y > BATI)
                {
                    connus++;
                    parois += y > haut + DENIVELE ? 1 : 0;
                }
            }
        }
        return parois * 2 > connus;
    }
}
