package fr.kodistan.interregne.client.arena.reapparition;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * How high the roofs of the rooms really are, read from the blocks the client has: the flags stand on them whatever the
 * build becomes. Read again every second, for an arena that is still being placed.
 */
public final class Toits
{
    private static final int RAYON = 5;
    private static final int AU_DESSUS = 8;
    private static final int TICKS = 20;

    @Nullable
    private static PlanArene plan;
    @Nullable
    private static ClientLevel monde;
    private static long luA;
    private static double[] mats = {};
    private static double[] cercles = {};

    private Toits()
    {
    }

    /** Height of the roof under the flag pole of this room. */
    public static double mat(final ClientLevel level, final PlanArene arene, final int salle)
    {
        lire(level, arene);
        return mats[salle];
    }

    /** Height of the highest block under the circle round the pole: leaves, a rim. */
    public static double cercle(final ClientLevel level, final PlanArene arene, final int salle)
    {
        lire(level, arene);
        return cercles[salle];
    }

    private static void lire(final ClientLevel level, final PlanArene arene)
    {
        final long maintenant = level.getGameTime();
        if (plan == arene && monde == level && Math.abs(maintenant - luA) < TICKS)
        {
            return;
        }
        plan = arene;
        monde = level;
        luA = maintenant;
        mats = new double[arene.salles().size()];
        cercles = new double[mats.length];
        for (int i = 0; i < mats.length; i++)
        {
            final PlanArene.Salle salle = arene.salles().get(i);
            final int x = (int) Math.floor(salle.mat().x);
            final int z = (int) Math.floor(salle.mat().z);
            final int toit = colonne(level, salle, x, z);
            mats[i] = toit == Integer.MIN_VALUE ? salle.mat().y : toit;
            double haut = mats[i];
            for (int dx = -RAYON; dx <= RAYON; dx++)
            {
                for (int dz = -RAYON; dz <= RAYON; dz++)
                {
                    if (dx * dx + dz * dz <= RAYON * RAYON)
                    {
                        haut = Math.max(haut, colonne(level, salle, x + dx, z + dz));
                    }
                }
            }
            // A tree or a wall beside the room does not lift the circle off its roof
            cercles[i] = Math.min(haut, mats[i] + 2);
        }
    }

    /** Top of the highest full block over the room in this column, {@code Integer.MIN_VALUE} when there is none or its chunk is missing. */
    private static int colonne(final ClientLevel level, final PlanArene.Salle salle, final int x, final int z)
    {
        if (!level.getChunkSource().hasChunk(x >> 4, z >> 4))
        {
            return Integer.MIN_VALUE;
        }
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = salle.zone().maxY() + AU_DESSUS; y > salle.zone().maxY(); y--)
        {
            final BlockState state = level.getBlockState(pos.set(x, y, z));
            // A beacon and the glass over it are what the flags replace
            if (!state.isAir() && !state.is(Blocks.BEACON) && !state.is(net.neoforged.neoforge.common.Tags.Blocks.GLASS_BLOCKS)
                  && !state.getShape(level, pos).isEmpty())
            {
                return y + 1;
            }
        }
        return Integer.MIN_VALUE;
    }
}
