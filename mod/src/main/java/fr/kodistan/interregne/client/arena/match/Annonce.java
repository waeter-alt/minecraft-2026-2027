package fr.kodistan.interregne.client.arena.match;

import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * One short message of the match screen.
 *
 * @param cle     what it is about: two messages with the same one, close together, are one (a kill and its shutdown);
 *                empty for a message on its own
 * @param rang    which title wins when two are made one
 * @param moi     this player did it: the Influence paid in the same moment is written on it
 * @param icone   an {@link IconesMatch} id, empty for none
 * @param couleur of the icon and the title, opaque
 * @param gain    Influence, 0 for none
 * @param duree   milliseconds on screen
 */
public record Annonce(Sorte sorte, String cle, int rang, boolean moi, String icone, int couleur, Component titre, @Nullable Component sous,
                      int gain, long duree)
{
    public enum Sorte
    {
        /** The arena's name at the entry: before everything else. */
        ARENE,
        EVENEMENT,
        ELIMINATION,
        CAPTURE,
        OBJECTIF,
        COFFRE,
        /** The bounty on this player: never thrown away. */
        PRIME_MOI,
        PRIME,
        MINUIT,
        /** A picked up item's name: only when the place is free. */
        OBJET
    }

    public static Annonce de(final Sorte sorte, final String icone, final int couleur, final Component titre, @Nullable final Component sous)
    {
        return new Annonce(sorte, "", 0, false, icone, 0xFF000000 | couleur, titre, sous, 0, duree(sorte));
    }

    static long duree(final Sorte sorte)
    {
        return switch (sorte)
        {
            case ARENE -> 3000;
            case EVENEMENT, ELIMINATION, OBJECTIF -> 2000;
            case CAPTURE, COFFRE -> 2600;
            case PRIME_MOI, PRIME, MINUIT -> 3200;
            case OBJET -> 1000;
        };
    }

    /**
     * A capture that pays says only that: the panel told what it gives until it was taken. One that pays nothing keeps it, the
     * panel said « aucun gain » in its place.
     */
    Annonce avecGain(final int plus)
    {
        return new Annonce(sorte, cle, rang, moi, icone, couleur, titre, sorte == Sorte.CAPTURE && gain + plus > 0 ? null : sous, gain + plus, duree);
    }

    /** With something to read under the title, a kill stays a little longer. */
    Annonce avecSous(final Component autre)
    {
        return new Annonce(sorte, cle, rang, moi, icone, couleur, titre, autre, gain, Math.max(duree, duree(Sorte.CAPTURE)));
    }

    /** Both as one: the title of the higher rank with what is under it, both gains. */
    Annonce avec(final Annonce autre)
    {
        final Annonce haute = autre.rang > rang ? autre : this;
        final Annonce basse = haute == this ? autre : this;
        return new Annonce(haute.sorte, cle, haute.rang, moi || autre.moi, haute.icone, haute.couleur, haute.titre,
          haute.sous != null ? haute.sous : basse.sous, gain + autre.gain, Math.max(duree, autre.duree));
    }
}
