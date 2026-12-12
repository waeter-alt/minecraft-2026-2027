package fr.kodistan.interregne.cite.build;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Striped awnings made of two models per colour: {@code auvent_raye_<c>} slopes down from the wall, then
 * {@code auvent_raye_<c>_droit} carries on flat, with a scalloped valance on its front edge. An awning is one sloped row
 * against the wall and flat rows in front of it; a stall standing alone has a sloped row on each side and flat rows between.
 * Each block faces where the awning goes: away from the wall, toward the street.
 */
public final class Auvent
{
    private Auvent()
    {
    }

    /** The sloped awning of colour {@code couleur} (rouge, bleu, vert, orange, turquoise, jaune). */
    public static Mat incline(final String couleur)
    {
        return Mat.kit("auvent_raye_" + couleur, laine(couleur));
    }

    /** The flat awning of colour {@code couleur}. */
    public static Mat droit(final String couleur)
    {
        return Mat.kit("auvent_raye_" + couleur + "_droit", laine(couleur));
    }

    /**
     * An awning against a wall, {@code profondeur} rows deep: one sloped row at {@code rang}, then flat rows toward
     * {@code out}. The row runs from {@code debut} to {@code fin} along the wall: along x for a wall facing north or south,
     * along z for one facing east or west; {@code rang} is the row's coordinate on the other axis. A depth of 1 cannot
     * combine the two models: it lays a single flat row, and says so in the log rather than stopping the city mid-build.
     */
    public static void pose(final Canvas c, final int debut, final int fin, final int y, final int rang, final Direction out, final String couleur,
      final int profondeur)
    {
        if (profondeur < 2)
        {
            InterregneMod.LOGGER.warn("Cité : auvent {} de profondeur {} à ({}, {}, {}) : un seul rang droit, sans pente", couleur, profondeur, debut, y, rang);
            rangee(c, debut, fin, y, rang, out, droit(couleur), out);
            return;
        }
        final int step = out.getAxis() == Direction.Axis.X ? out.getStepX() : out.getStepZ();
        rangee(c, debut, fin, y, rang, out, incline(couleur), out);
        for (int k = 1; k < profondeur; k++)
        {
            rangee(c, debut, fin, y, rang + k * step, out, droit(couleur), out);
        }
    }

    /**
     * A stall's awning over the box {@code (x0, z0)}–{@code (x1, z1)}, ridge along {@code faitage}: a sloped row on each
     * long side, facing out, and flat rows between (facing the first side). Less than 2 rows across: a single flat row,
     * logged as in {@link #pose}.
     */
    public static void etal(final Canvas c, final int x0, final int z0, final int x1, final int z1, final int y, final Direction.Axis faitage,
      final String couleur)
    {
        final boolean alongX = faitage == Direction.Axis.X;
        final int a0 = alongX ? Math.min(x0, x1) : Math.min(z0, z1);
        final int a1 = alongX ? Math.max(x0, x1) : Math.max(z0, z1);
        final int r0 = alongX ? Math.min(z0, z1) : Math.min(x0, x1);
        final int r1 = alongX ? Math.max(z0, z1) : Math.max(x0, x1);
        final Direction low = alongX ? Direction.NORTH : Direction.WEST;
        final Direction high = low.getOpposite();
        if (r1 == r0)
        {
            InterregneMod.LOGGER.warn("Cité : étal {} d'un seul rang à ({}, {}, {}) : un rang droit, sans pente", couleur, x0, y, z0);
            rangee(c, a0, a1, y, r0, high, droit(couleur), high);
            return;
        }
        rangee(c, a0, a1, y, r0, low, incline(couleur), low);
        rangee(c, a0, a1, y, r1, high, incline(couleur), high);
        for (int r = r0 + 1; r < r1; r++)
        {
            rangee(c, a0, a1, y, r, low, droit(couleur), low);
        }
    }

    /** A row of one model from {@code debut} to {@code fin} along the wall whose outside is {@code axisOf}. */
    private static void rangee(final Canvas c, final int debut, final int fin, final int y, final int rang, final Direction axisOf, final Mat mat,
      final Direction facing)
    {
        for (int a = Math.min(debut, fin); a <= Math.max(debut, fin); a++)
        {
            if (axisOf.getAxis() == Direction.Axis.Z)
            {
                c.set(a, y, rang, mat.facing(facing));
            }
            else
            {
                c.set(rang, y, a, mat.facing(facing));
            }
        }
    }

    private static Block laine(final String couleur)
    {
        return switch (couleur)
        {
            case "rouge" -> Blocks.RED_WOOL;
            case "bleu" -> Blocks.BLUE_WOOL;
            case "vert" -> Blocks.GREEN_WOOL;
            case "orange" -> Blocks.ORANGE_WOOL;
            case "turquoise" -> Blocks.CYAN_WOOL;
            case "jaune" -> Blocks.YELLOW_WOOL;
            default -> {
                InterregneMod.LOGGER.warn("Cité : couleur d'auvent inconnue {}", couleur);
                yield Blocks.WHITE_WOOL;
            }
        };
    }
}
