package fr.kodistan.interregne.client.arena.match;

import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The clock beside the panel: the next event and when it comes, its notice blinking, then what is left of it. It counts
 * whatever the announcements show. Drawn by {@link PanneauObjectif}, in mock-up pixels.
 */
final class HorlogeEvenement
{
    private static final int CLIGNOTE = 0xFFFFD08A;

    private HorlogeEvenement()
    {
    }

    static int largeur(final Font font, final Objectifs.Evenement e)
    {
        return Math.round(Math.max(124, Math.max(Toile.largeur(font, titre(e), 2) + 20, 46 + Toile.largeur(font, temps(e), 3) + 12)));
    }

    static void dessiner(final GuiGraphics graphics, final Font font, final Objectifs.Evenement e, final int x, final int w, final int h, final long now)
    {
        final int bord = e.phase() == ArenaGimmickPayload.ACTIVE ? SuiviMatch.ORANGE
          : e.phase() == ArenaGimmickPayload.WARNING ? now / 250 % 2 == 0 ? SuiviMatch.ORANGE : CLIGNOTE : Toile.NEUTRE;
        final boolean repos = e.phase() == ArenaGimmickPayload.REST;
        Toile.plaque(graphics, x, 0, w, h, bord);
        IconesMatch.dessiner(graphics, e.id(), x + 12, 38, 2, repos ? SuiviMatch.ORANGE : bord);
        Toile.centre(graphics, font, titre(e), x + w / 2F, 13, 2, repos ? Toile.GRIS : bord);
        Toile.texte(graphics, font, temps(e), x + 46, 40, 3, Toile.BLANC);
    }

    private static Component titre(final Objectifs.Evenement e)
    {
        return e.phase() == ArenaGimmickPayload.ACTIVE ? EtatObjectif.texte("clock.ends") : SuiviMatch.nomEvenement(e.id());
    }

    private static Component temps(final Objectifs.Evenement e)
    {
        final int s = Objectifs.secondes(e.ticks());
        return e.phase() == ArenaGimmickPayload.REST ? Component.literal(minutes(s)) : EtatObjectif.texte("clock.seconds", s);
    }

    static String minutes(final int secondes)
    {
        return secondes / 60 + ":" + (secondes % 60 < 10 ? "0" : "") + secondes % 60;
    }
}
