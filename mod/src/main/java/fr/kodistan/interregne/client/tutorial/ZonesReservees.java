package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.colony.BuildingNames;
import fr.kodistan.interregne.client.hud.ColonyBanner;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.zone.PanneauZone;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The parts of the screen that already hold something to read: the one list every marker laid over the world keeps off (the
 * tutorial's arrow, the siege banner's, a vendor's name). Each had its own, and each forgot something (G9). Every box is
 * {@code {left, top, right, bottom}}; {@link #fixes} and {@link #place} are pure: {@code ZonesReserveesTest}.
 */
public final class ZonesReservees
{
    private static final int DEMI_BARRE = 91;
    private static final int PAS = 4;

    private ZonesReservees()
    {
    }

    /**
     * The hotbar with the hearts, armour and food rows, and the boss bars with their titles.
     *
     * @param sousBarres the first free row under the boss bars, 0 without any
     * @param titre the widest of their titles
     */
    static List<int[]> fixes(final int width, final int height, final int sousBarres, final int titre)
    {
        final List<int[]> out = new ArrayList<>();
        out.add(new int[] {width / 2 - DEMI_BARRE, height - 50, width / 2 + DEMI_BARRE, height});
        if (sousBarres > 0)
        {
            final int demi = Math.max(DEMI_BARRE, titre / 2 + 1);
            out.add(new int[] {width / 2 - demi, 0, width / 2 + demi, sousBarres});
        }
        return out;
    }

    /** What is really on screen now. */
    public static List<int[]> occupees(final Minecraft minecraft, final int width, final int height)
    {
        int titre = 0;
        for (final LerpingBossEvent each : ((BossHealthOverlayAccessor) minecraft.gui.getBossOverlay()).interregne$events().values())
        {
            titre = Math.max(titre, minecraft.font.width(each.getName()));
        }
        final List<int[]> out = fixes(width, height, titre == 0 ? 0 : Bandeaux.haut(minecraft), titre);
        out.addAll(CarteHud.boites());
        for (final InterregneHud.Compteur each : InterregneHud.Compteur.values())
        {
            final int[] zone = InterregneHud.zone(each);
            if (zone != null && zone[2] > 0)
            {
                out.add(new int[] {zone[0], zone[1], zone[0] + zone[2], zone[1] + zone[3]});
            }
        }
        for (final int[] each : new int[][] {InterregneHud.onglets(), Bandeaux.boitePetit(), Bandeaux.boiteGrand(), LimiteHud.boite(), GesteHud.boite(),
          PanneauZone.boite(), ColonyBanner.boite(), fr.kodistan.interregne.client.walls.HerseBandeau.boite(),
          InterregneHud.effets(minecraft, width)})
        {
            if (each != null)
            {
                out.add(each);
            }
        }
        return out;
    }

    /** The same, with the weapon's spell under the crosshair (Spell Engine, placed by env/config/spell_engine/hud_config.json), the names over the roofs and the action bar line, where the city's games write their timer and score. */
    public static List<int[]> toutes(final Minecraft minecraft, final int width, final int height)
    {
        final List<int[]> out = occupees(minecraft, width, height);
        out.addAll(BuildingNames.boites());
        out.add(new int[] {width / 2 - 160, height - 82, width / 2 + 160, height - 54});
        if (!net.spell_engine.client.input.SpellHotbar.INSTANCE.slots.isEmpty())
        {
            out.add(new int[] {width / 2 - 12, height - 105, width / 2 + 12, height - 73});
        }
        return out;
    }

    public static boolean libre(final int[] boite, final List<int[]> zones)
    {
        return PlaceFleche.libre(boite, zones);
    }

    /**
     * The point nearest to (x, y) where a marker reaching {@code autour} (left, up, right, down) of it covers no zone and stays
     * on screen; (x, y) itself when the whole screen is taken.
     */
    public static int[] place(final int x, final int y, final int[] autour, final int width, final int height, final List<int[]> zones)
    {
        if (libre(new int[] {x - autour[0], y - autour[1], x + autour[2], y + autour[3]}, zones))
        {
            return new int[] {x, y};
        }
        int[] mieux = {x, y};
        double court = Double.MAX_VALUE;
        for (int px = autour[0]; px <= width - autour[2]; px += PAS)
        {
            for (int py = autour[1]; py <= height - autour[3]; py += PAS)
            {
                final double d = Math.hypot(px - x, py - y);
                if (d < court && libre(new int[] {px - autour[0], py - autour[1], px + autour[2], py + autour[3]}, zones))
                {
                    court = d;
                    mieux = new int[] {px, py};
                }
            }
        }
        return mieux;
    }
}
