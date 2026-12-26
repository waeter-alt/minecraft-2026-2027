package fr.kodistan.interregne.client.ui;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;

/**
 * The guard against the second half of a double click (G13): what a click has just put under the cursor (« Renvoyer » where
 * « Embaucher » was, « Améliorer » where « Ouvrir » was) takes no click until the cursor moves, or a second has gone.
 */
public final class Repit
{
    private static final long DUREE_MS = 1000;
    /** Window pixels: a hand that clicks trembles a little. */
    private static final double BOUGE = 4;

    private long depuis = -DUREE_MS;
    private double x;
    private double y;

    /** Something new has just come under the cursor. */
    public void armer()
    {
        depuis = Util.getMillis();
        x = Minecraft.getInstance().mouseHandler.xpos();
        y = Minecraft.getInstance().mouseHandler.ypos();
    }

    /** Whether a click now must be ignored. */
    public boolean retient()
    {
        return retient(Util.getMillis() - depuis, Minecraft.getInstance().mouseHandler.xpos() - x, Minecraft.getInstance().mouseHandler.ypos() - y);
    }

    static boolean retient(final long ecoule, final double dx, final double dy)
    {
        return ecoule < DUREE_MS && Math.abs(dx) + Math.abs(dy) < BOUGE;
    }
}
