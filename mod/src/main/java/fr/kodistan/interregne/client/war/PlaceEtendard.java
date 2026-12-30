package fr.kodistan.interregne.client.war;

import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Where the siege banner's marker goes on the screen with its name (« Ton étendard », « Étendard ennemi »), wider than the
 * flag and its distance: under them, or beside the flag where there is no room below, never cut by the edge nor over what is
 * already there. Every box is {@code {left, top, right, bottom}}. Pure: {@code PlaceEtendardTest}.
 */
final class PlaceEtendard
{
    private static final int HAUT = 10;
    /** Under the flag's centre: the distance, then the taking's gauge. */
    private static final int BAS = 20;
    private static final int BAS_NOM = 26;
    private static final int BAS_NOM_JAUGE = 31;
    private static final int BORD = 3;
    /** From the flag's centre to a name beside it. */
    private static final int ECART = 8;
    /** How much farther (pixels) a place must be before another shape is worth it: no jumping back and forth. */
    private static final double PREFERENCE = 6;
    private static final double CHANGER = 12;

    enum Forme
    {
        SOUS, A_GAUCHE, A_DROITE, SANS_NOM
    }

    /** The flag's centre, and the name's left edge. */
    record Place(Forme forme, int x, int y, int nomX, int[] boite, boolean libre) {}

    private PlaceEtendard()
    {
    }

    /**
     * @param px     where the flag would stand on a bare screen
     * @param nom    the name's width, 0 without one
     * @param metres the distance's width
     * @param jauge  whether the taking's gauge shows
     * @param avant  the shape used until now, or null
     * @param revoir whether to look for a better shape than {@code avant} while it still fits
     */
    static Place choisir(final int px, final int py, final int nom, final int metres, final boolean jauge, final int width, final int height,
      final List<int[]> zones, @Nullable final Forme avant, final boolean revoir)
    {
        if (nom <= 0)
        {
            return place(Forme.SANS_NOM, px, py, nom, metres, jauge, width, height, zones);
        }
        if (avant != null && !revoir)
        {
            final Place meme = place(avant, px, py, nom, metres, jauge, width, height, zones);
            if (meme.libre() || avant == Forme.SANS_NOM)
            {
                return meme;
            }
        }
        Place mieux = null;
        double court = Double.MAX_VALUE;
        for (final Forme forme : new Forme[] {Forme.SOUS, Forme.A_GAUCHE, Forme.A_DROITE})
        {
            final Place place = place(forme, px, py, nom, metres, jauge, width, height, zones);
            final double d = Math.hypot(place.x() - px, place.y() - py) + (forme == Forme.SOUS ? 0 : PREFERENCE) + (avant == null || avant == forme ? 0 : CHANGER);
            if (place.libre() && d < court)
            {
                court = d;
                mieux = place;
            }
        }
        // No room for the name anywhere: the flag alone, its colour still tells
        return mieux == null ? place(Forme.SANS_NOM, px, py, nom, metres, jauge, width, height, zones) : mieux;
    }

    private static Place place(final Forme forme, final int px, final int py, final int nom, final int metres, final boolean jauge, final int width,
      final int height, final List<int[]> zones)
    {
        final int demi = Math.max(5, metres / 2 + 1);
        final int[] autour;
        final int versNom;
        switch (forme)
        {
            case SOUS ->
            {
                // Centred under the flag, pushed inwards near an edge while the flag stays at it
                final int x = Mth.clamp(px, demi, width - demi);
                versNom = -Math.max(Math.min(nom / 2, x - BORD), nom + x - (width - BORD));
                autour = new int[] {Math.max(demi, 1 - versNom), HAUT, Math.max(demi, nom + versNom + 1), jauge ? BAS_NOM_JAUGE : BAS_NOM};
            }
            case A_GAUCHE ->
            {
                versNom = -ECART - nom;
                autour = new int[] {Math.max(demi, 1 - versNom), HAUT, demi, BAS};
            }
            case A_DROITE ->
            {
                versNom = ECART + 1;
                autour = new int[] {demi, HAUT, Math.max(demi, versNom + nom + 1), BAS};
            }
            default ->
            {
                versNom = 0;
                autour = new int[] {demi, HAUT, demi, BAS};
            }
        }
        final int[] at = ZonesReservees.place(Mth.clamp(px, autour[0], width - autour[2]), Mth.clamp(py, HAUT, height - autour[3]), autour, width, height, zones);
        final int[] boite = {at[0] - autour[0], at[1] - autour[1], at[0] + autour[2], at[1] + autour[3]};
        return new Place(forme, at[0], at[1], at[0] + versNom, boite, ZonesReservees.libre(boite, zones));
    }
}
