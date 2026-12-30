package fr.kodistan.interregne.client.carte;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * The ground of the kingdom map: the terrain in relief drawn by Diorama, as this player has explored it. Without it (no
 * Diorama, another dimension, its first frame in a world) the map keeps its parchment, seen straight from above.
 */
public final class Relief
{
    private static boolean enPanne;

    /**
     * How a ground is seen, in pixels.
     *
     * @param echelle pixels per block going east
     * @param sud     pixels down the screen per block going south
     * @param dessus  pixels down the screen per block going up (negative: up)
     */
    public record Vue(double echelle, double sud, double dessus)
    {
        /** Seen from straight above: height changes nothing. */
        public static Vue aPlat(final double echelle)
        {
            return new Vue(echelle, echelle, 0);
        }
    }

    private Relief()
    {
    }

    private static boolean possible()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        return !enPanne && ModList.get().isLoaded(DioramaFerme.DIORAMA) && minecraft.level != null && minecraft.level.dimension() == Level.OVERWORLD;
    }

    /**
     * Draws the ground in this rectangle, the block (x, y, z) in its middle, about {@code echelle} pixels per block.
     *
     * @return how it is seen; null when it drew nothing, the map then draws its parchment
     */
    @Nullable
    public static Vue dessiner(final GuiGraphics graphics, final int gauche, final int haut, final int largeur, final int hauteur, final double x, final double y,
      final double z, final double echelle)
    {
        if (!possible())
        {
            return null;
        }
        try
        {
            return VueDiorama.dessiner(graphics, gauche, haut, largeur, hauteur, x, y, z, echelle);
        }
        catch (final RuntimeException | LinkageError e)
        {
            enPanne = true;
            InterregneMod.LOGGER.error("[Carte] Diorama ne dessine plus, la carte reste à plat", e);
            return null;
        }
    }

    /** Gives back what the ground holds of the graphics card, the map being closed. */
    public static void fermer()
    {
        if (!enPanne && ModList.get().isLoaded(DioramaFerme.DIORAMA))
        {
            VueDiorama.fermer();
        }
    }
}
