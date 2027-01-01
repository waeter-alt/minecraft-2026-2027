package fr.kodistan.interregne.client.rpg.barre;

import fr.kodistan.interregne.rpg.RpgCompat;
import org.jetbrains.annotations.Nullable;

/** The place of the spell bar for the rest of the HUD, readable without Spell Engine installed. */
public final class BoiteSorts
{
    private BoiteSorts()
    {
    }

    /** {left, top, right, bottom} of the bar on screen now, key caps included; null when there is none. */
    @Nullable
    public static int[] lire()
    {
        return RpgCompat.spellEngine() ? BarreSorts.boite() : null;
    }
}
