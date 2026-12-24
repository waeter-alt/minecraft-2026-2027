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
 * The nearest ground to found a town on: flat, dry, without trees, where the Empire's rules allow it (« Continue tout droit »
 * led into a forest, a river and a cave, G3). Only a suggestion: the player founds where he likes. It only knows the chunks
 * the client has. The search is pure: {@code TerrainLibreTest}.
 */
final class TerrainLibre
{
    /** Not a ground to build on: water, a tree, a chunk not loaded, a forbidden spot. */
    static final int INUTILISABLE = Integer.MIN_VALUE;
    static final int RAYON = 144;
    private static final int PAS = 8;
    /** Half the side of the ground wanted. */
    private static final int DEMI = 16;
    private static final int DENIVELE = 3;
    private static final long RELIRE_MS = 2000;
    /** Reached: no arrow any more until he walks this far away. */
    private static final int ARRIVE = 12;
    private static final int REPARTI = 150;

    interface Sol
    {
        int hauteur(int x, int z);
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
            final Sol sol = (x, z) -> hauteur(level, x, z);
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
        if (!level.hasChunk(x >> 4, z >> 4))
        {
            return INUTILISABLE;
        }
        final int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        final BlockState haut = level.getBlockState(new BlockPos(x, y - 1, z));
        return !haut.getFluidState().isEmpty() || haut.is(BlockTags.LEAVES) || haut.is(BlockTags.LOGS) || ClientFondation.refus(level, x, z) != null ? INUTILISABLE : y;
    }

    /** The nearest suitable ground around (x, z), its centre, or null. */
    @Nullable
    static BlockPos chercher(final Sol sol, final int x, final int z)
    {
        BlockPos mieux = null;
        long court = (long) RAYON * RAYON + 1;
        for (int dx = -RAYON; dx <= RAYON; dx += PAS)
        {
            for (int dz = -RAYON; dz <= RAYON; dz += PAS)
            {
                final long d = (long) dx * dx + (long) dz * dz;
                if (d < court && convient(sol, x + dx, z + dz))
                {
                    court = d;
                    mieux = new BlockPos(x + dx, sol.hauteur(x + dx, z + dz), z + dz);
                }
            }
        }
        return mieux;
    }

    static boolean convient(final Sol sol, final int x, final int z)
    {
        int bas = Integer.MAX_VALUE;
        int haut = Integer.MIN_VALUE;
        for (int dx = -DEMI; dx <= DEMI; dx += PAS)
        {
            for (int dz = -DEMI; dz <= DEMI; dz += PAS)
            {
                final int y = sol.hauteur(x + dx, z + dz);
                if (y == INUTILISABLE)
                {
                    return false;
                }
                bas = Math.min(bas, y);
                haut = Math.max(haut, y);
                if (haut - bas > DENIVELE)
                {
                    return false;
                }
            }
        }
        return true;
    }
}
