package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.colony.ClientFondation;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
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
    /** A chunk not received yet, or a forbidden spot: no ground there at all. */
    static final int INUTILISABLE = Integer.MIN_VALUE;
    static final int EAU = INUTILISABLE + 1;
    static final int ARBRE = INUTILISABLE + 2;
    static final int RAYON = 144;
    private static final int PAS = 8;
    /** Half the side of the ground wanted. */
    private static final int DEMI = 16;
    private static final int DENIVELE = 3;
    /** Between two columns looked at: a tree's crown does not slip through (every 8 blocks, whole woods did). */
    private static final int MAILLE = 2;
    private static final int COTE = 2 * DEMI / MAILLE + 1;
    /** Of the ground wanted: a lone tree or two, a puddle. */
    private static final int ARBRES_MAX = COTE * COTE * 8 / 100;
    private static final int EAU_MAX = COTE * COTE * 2 / 100;
    /** What a block of the way through water, or under trees, counts more than one in the open. */
    private static final double COUT_EAU = 3;
    private static final double COUT_ARBRE = 1;
    /** The rules hold this far around the ground's centre too: the town hall may land nearer to the city than the arrow. */
    private static final int MARGE = 24;
    private static final long RELIRE_MS = 2000;
    /** Reached: no arrow any more until he walks this far away. */
    private static final int ARRIVE = 12;
    private static final int REPARTI = 150;

    interface Sol
    {
        /** The ground's height, or {@link #EAU}, {@link #ARBRE}, {@link #INUTILISABLE}. */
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
            final BlockPos vu = chercher(sol, ici.getX(), ici.getZ());
            // The one shown stays unless another is much closer: the arrow must not jump about while he walks
            if (vu == null || cible == null || !convient(sol, cible.getX(), cible.getZ()) || plat(vu, ici) < plat(cible, ici) / 2)
            {
                cible = vu;
            }
        }
        if (cible != null && plat(cible, ici) < ARRIVE)
        {
            atteint = cible;
            cible = null;
        }
        return cible;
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
        return !haut.getFluidState().isEmpty() ? EAU : haut.is(BlockTags.LEAVES) || haut.is(BlockTags.LOGS) ? ARBRE : y;
    }

    /** The suitable ground around (x, z) with the shortest and easiest way, its centre, or null. */
    @Nullable
    static BlockPos chercher(final Sol sol, final int x, final int z)
    {
        final Sol lu = lire(sol, x, z);
        BlockPos mieux = null;
        double court = Double.MAX_VALUE;
        for (int dx = -RAYON; dx <= RAYON; dx += PAS)
        {
            for (int dz = -RAYON; dz <= RAYON; dz += PAS)
            {
                final double d = Math.hypot(dx, dz);
                if (d > RAYON || d >= court || !convient(lu, x + dx, z + dz))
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
        final int bord = RAYON + DEMI;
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
        int bas = Integer.MAX_VALUE;
        int haut = Integer.MIN_VALUE;
        int arbres = 0;
        int eau = 0;
        for (int dx = -DEMI; dx <= DEMI; dx += MAILLE)
        {
            for (int dz = -DEMI; dz <= DEMI; dz += MAILLE)
            {
                final int y = sol.hauteur(x + dx, z + dz);
                if (y == INUTILISABLE || y == EAU && ++eau > EAU_MAX || y == ARBRE && ++arbres > ARBRES_MAX)
                {
                    return false;
                }
                if (y == EAU || y == ARBRE)
                {
                    continue;
                }
                bas = Math.min(bas, y);
                haut = Math.max(haut, y);
                if (haut - bas > DENIVELE)
                {
                    return false;
                }
            }
        }
        return sol.permis(x, z) && sol.permis(x - MARGE, z) && sol.permis(x + MARGE, z) && sol.permis(x, z - MARGE) && sol.permis(x, z + MARGE);
    }
}
