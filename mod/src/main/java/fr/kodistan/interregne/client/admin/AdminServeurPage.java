package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminOpenPayload;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * « Serveur »: the game pause first, then an announcement shown as a banner on every screen (not in the chat), the test
 * player mode to found a second town as a newcomer would, and the city's arrival point.
 */
final class AdminServeurPage extends AdminPage
{
    AdminServeurPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminOpenPayload header = ClientAdmin.header;
        if (header == null)
        {
            return s.note(g, "…", x, y, width);
        }
        y = pause(g, mx, my, x, y, width, header);
        y = announce(g, mx, my, x, y + 6, width, header);
        y = tester(g, mx, my, x, y + 6, width, header);
        y = audience(g, mx, my, x, y + 6, width, header);

        y = s.section(g, x, y + 6, width, "Arrivée de la cité");
        s.button(g, mx, my, x, y, "Définir l'arrivée de la cité ici", Ui.ButtonStyle.SECONDARY, true,
          "L'endroit où tu te tiens devient l'arrivée du bouton « Cité » et des retours d'arène.", () -> ClientAdmin.act(AdminAction.ARRIVEE_CITE));
        y += AdminScreen.BH + 3;
        y = s.note(g, header.arriveeCite() ? "Une arrivée est réglée." : "Pas encore réglée : on arrive au point d'apparition du monde.", x, y, width) + 4;

        y = s.section(g, x, y + 6, width, "Tablette");
        s.button(g, mx, my, x, y, "Ranger la tablette", Ui.ButtonStyle.SECONDARY, true,
          "Elle quitte ton inventaire. /admin te la rend quand tu veux.", () -> ClientAdmin.act(AdminAction.RANGER_TABLETTE));
        y += AdminScreen.BH + 3;
        return s.note(g, "Elle ne se jette pas, ne se range dans aucun coffre et disparaît chez qui n'est pas opérateur.", x, y, width) + 4;
    }

    /** « Public assis »: the stands set by two corners, then everyone who is not an operator seated there until freed. */
    private int audience(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width, final AdminOpenPayload header)
    {
        y = s.section(g, x, y, width, "Public assis");
        if (header.assis() >= 0)
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Public assis",
              header.assis() + (header.assis() > 1 ? " joueurs assis" : " joueur assis") + ", qui ne peuvent pas se lever.");
            y += 14 + 5;
            s.button(g, mx, my, x, y, "Libérer le public", Ui.ButtonStyle.PRIMARY, true, "Chacun peut se lever et repartir.",
              () -> ClientAdmin.act(AdminAction.PUBLIC_LIBERER));
            y += AdminScreen.BH + 3;
        }
        else
        {
            final int seats = header.estrade();
            final String label = "Asseoir le public";
            final String armed = "Confirmer · téléporter tout le monde";
            s.confirm(g, mx, my, x, y, "public", label, armed, Ui.ButtonStyle.PRIMARY, seats > 0,
              seats > 0 ? "Tous les joueurs non opérateurs sont téléportés sur les sièges de l'estrade, sans pouvoir se lever d'eux-mêmes."
                        : "Règle d'abord les deux coins de l'estrade autour de ses sièges.",
              () -> ClientAdmin.act(AdminAction.PUBLIC_ASSIS));
            y += AdminScreen.BH + 3;
        }
        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        s.button(g, mx, my, flow.place(s.buttonW("Coin 1 ici")), flow.y(), "Coin 1 ici", Ui.ButtonStyle.SECONDARY, true,
          "Premier coin de l'estrade, là où tu te tiens. Recommence une estrade.", () -> ClientAdmin.act(AdminAction.ESTRADE_COIN, "", "", 0));
        s.button(g, mx, my, flow.place(s.buttonW("Coin 2 ici")), flow.y(), "Coin 2 ici", Ui.ButtonStyle.SECONDARY, true,
          "Coin opposé, en diagonale, en haut des gradins.", () -> ClientAdmin.act(AdminAction.ESTRADE_COIN, "", "", 1));
        y = flow.bottom() + 3;
        final int seats = header.estrade();
        return s.note(g, seats < 0 ? "Pas d'estrade. Sièges : bancs de la cité et escaliers posés à l'endroit, compris entre les deux coins."
                                   : "Estrade : " + seats + (seats > 1 ? " sièges" : " siège") + " (bancs et escaliers entre les deux coins).", x, y, width);
    }

    private int pause(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width, final AdminOpenPayload header)
    {
        y = s.section(g, x, y, width, "Pause du jeu");
        if (header.paused())
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Jeu en pause",
              header.pausedBy().isEmpty() ? "les échéances sont gelées." : "mis par " + header.pausedBy() + ", les échéances sont gelées.");
            y += 14 + 5;
            s.button(g, mx, my, x, y, "Reprendre le jeu", Ui.ButtonStyle.PRIMARY, true, "Les échéances repartent d'où elles étaient : rien ne saute.",
              () -> ClientAdmin.act(AdminAction.REPRISE));
            y += AdminScreen.BH + 3;
        }
        else
        {
            int assaults = 0;
            int marches = 0;
            final AdminGuerresPayload wars = ClientAdmin.guerres;
            if (wars != null)
            {
                for (final AdminGuerresPayload.GuerreRow war : wars.guerres())
                {
                    assaults += war.assaut() ? 1 : 0;
                    marches += war.marche() ? 1 : 0;
                }
            }
            if (assaults + marches > 0)
            {
                final String label = "Pause · " + recalled(assaults, marches);
                final String armed = "Confirmer · rappeler et geler";
                final String shown = s.confirmW(label, armed) <= width ? label : "Pause · rappels";
                s.confirm(g, mx, my, x, y, "pause", shown, armed, Ui.ButtonStyle.DANGER, true,
                  "Les assauts et marches en cours sont rappelés sans vainqueur avant la pause ; les guerres restent déclarées.",
                  () -> ClientAdmin.act(AdminAction.PAUSE));
            }
            else
            {
                s.button(g, mx, my, x, y, "Mettre le jeu en pause", Ui.ButtonStyle.PRIMARY, true, "Une plaque « Jeu en pause » s'affiche chez tous les joueurs. Attention : un arrêt du serveur finit quand même les chantiers en cours.",
                  () -> ClientAdmin.act(AdminAction.PAUSE));
            }
            y += AdminScreen.BH + 3;
        }
        return s.note(g, "Gèle la dîme, les préavis, les boucliers, la production et les chantiers, et ferme l'arène (joueurs renvoyés, kits remboursés). "
          + "La vie des habitants (faim, naissances) continue.", x, y, width);
    }

    private static String recalled(final int assaults, final int marches)
    {
        final StringBuilder text = new StringBuilder();
        if (assaults > 0)
        {
            text.append(assaults).append(assaults > 1 ? " assauts" : " assaut");
        }
        if (marches > 0)
        {
            text.append(text.isEmpty() ? "" : " et ").append(marches).append(marches > 1 ? " marches" : " marche");
        }
        return text.append(assaults + marches > 1 ? " rappelés" : assaults > 0 ? " rappelé" : " rappelée").toString();
    }

    private int announce(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width, final AdminOpenPayload header)
    {
        y = s.section(g, x, y, width, "Annonce à tous");
        s.place(g, s.annonceTitre, x, y, width, mx, my);
        y += 12 + 3;
        s.place(g, s.annonceTexte, x, y, width, mx, my);
        y += 12 + 5;

        final String title = clean(s.annonceTitre.getValue());
        final String text = clean(s.annonceTexte.getValue());
        if (!title.isEmpty())
        {
            y = preview(g, x, y, width, title, text) + 5;
        }
        final int players = header.online();
        final String label = "Envoyer à " + players + (players > 1 ? " joueurs" : " joueur");
        final String armed = "Confirmer · envoyer";
        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        s.confirm(g, mx, my, flow.place(s.confirmW(label, armed)), flow.y(), "annonce", label, armed, Ui.ButtonStyle.PRIMARY, !title.isEmpty(),
          title.isEmpty() ? "Écris d'abord un titre." : "Elle s'affiche en grand chez chaque joueur en ligne, dès qu'il ferme ses fenêtres.",
          () -> ClientAdmin.act(AdminAction.ANNONCE, title, text, 0));
        s.button(g, mx, my, flow.place(s.buttonW("Voir chez moi")), flow.y(), "Voir chez moi", Ui.ButtonStyle.SECONDARY, !title.isEmpty(),
          title.isEmpty() ? "Écris d'abord un titre." : "Te montre l'annonce, à toi seul, une fois cette fenêtre fermée.",
          () -> Bandeaux.montrer(title, text, true));
        return flow.bottom() + 3;
    }

    /** The announcement as the server will send it: one line, no colour codes. */
    private static String clean(final String raw)
    {
        return raw.replace('\n', ' ').replace('\r', ' ').replaceAll("§.?", "").strip();
    }

    /** A small likeness of the banner players will see: title in gold on leather, the text under it. */
    private int preview(final GuiGraphics g, final int x, final int y, final int width, final String title, final String text)
    {
        g.drawString(s.font(), "Aperçu", x, y, Palette.MUTED, false);
        final int top = y + 11;
        final int inner = width - 16;
        final java.util.List<net.minecraft.util.FormattedCharSequence> titleLines = s.font().split(Component.literal(title).withStyle(ChatFormatting.BOLD), inner);
        final java.util.List<net.minecraft.util.FormattedCharSequence> textLines = text.isEmpty() ? java.util.List.of() : s.font().split(Component.literal(text), inner);
        final int height = 6 + titleLines.size() * 10 + (textLines.isEmpty() ? 0 : 2 + textLines.size() * 10) + 5;
        Ui.plate(g, x, top, x + width, top + height, Palette.LEATHER, Palette.EDGE, Palette.LEATHER_LIGHT);
        int ty = top + 6;
        for (final net.minecraft.util.FormattedCharSequence line : titleLines)
        {
            g.drawString(s.font(), line, x + (width - s.font().width(line)) / 2, ty, Palette.GOLD_TEXT, false);
            ty += 10;
        }
        ty += 2;
        for (final net.minecraft.util.FormattedCharSequence line : textLines)
        {
            g.drawString(s.font(), line, x + (width - s.font().width(line)) / 2, ty, 0xFFF3E6C8, false);
            ty += 10;
        }
        return top + height;
    }

    private int tester(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width, final AdminOpenPayload header)
    {
        y = s.section(g, x, y, width, "Joueur de test");
        if (header.testeur())
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Mode joueur de test",
              header.passage() ? "tu peux fonder une deuxième ville, en survie." : "ta ville de test est fondée.");
            y += 14 + 5;
            s.button(g, mx, my, x, y, "Redevenir Intendant", Ui.ButtonStyle.PRIMARY, true,
              "Tu retrouves ton titre et ta ville d'origine. La ville de test reste ; supprime-la par MineColonies si besoin.",
              () -> ClientAdmin.act(AdminAction.REDEVENIR_INTENDANT));
            return y + AdminScreen.BH + 3;
        }
        final String label = "Devenir joueur de test";
        final String armed = "Confirmer · passer en survie";
        s.confirm(g, mx, my, x, y, "testeur", label, armed, Ui.ButtonStyle.SECONDARY, true,
          "Tu perds le titre d'Intendant et passes en survie ; tu peux fonder une 2e ville. Ta ville reste à toi.",
          () -> ClientAdmin.act(AdminAction.JOUEUR_TEST));
        y += AdminScreen.BH + 3;
        return s.note(g, "Pour tester la fondation d'une ville et le tuto comme un nouveau joueur.", x, y, width);
    }
}
