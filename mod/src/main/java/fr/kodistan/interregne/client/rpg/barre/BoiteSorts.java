package fr.kodistan.interregne.client.rpg.barre;

import fr.kodistan.interregne.rpg.RpgCompat;
import org.jetbrains.annotations.Nullable;

/** The place of the spell bar for the rest of the HUD, readable without Spell Engine installed. */
public final class BoiteSorts
{
    /**
     * How high over the screen's bottom the bar stands in an arena at the least: just over the icon of the spell being cast,
     * which Spell Engine draws between the hearts and the food (castbar in hud_config.json, its top at 52).
     */
    private static final int ARENE_MIN = 53;
    /** Between the bar and the highest row of hearts, armour, food or air. */
    private static final int ECART = 4;

    private BoiteSorts()
    {
    }

    /** {left, top, right, bottom} of the bar on screen now, key caps included; null when there is none. */
    @Nullable
    public static int[] lire()
    {
        return RpgCompat.spellEngine() ? BarreSorts.boite() : null;
    }

    /** The top of the bar, or of the item's name and the message written over it now; only with a bar ({@link #lire}). */
    public static int haut()
    {
        return BarreSorts.haut();
    }

    /**
     * The bottom of the bar in an arena, over the screen's bottom.
     *
     * @param rangees what Minecraft's rows take, as {@code Gui.leftHeight} counts them: where the next row would start, 10
     *                over the top one's own
     */
    static int basArene(final int rangees)
    {
        return Math.max(ARENE_MIN, rangees - 10 + ECART);
    }
}
