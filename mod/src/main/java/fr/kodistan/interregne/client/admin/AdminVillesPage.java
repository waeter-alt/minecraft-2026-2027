package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.politics.membres.Regles;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * « Villes »: every town at a glance, three lines each: town hall level and name, Influence and treasury, then
 * members, inhabitants, war or shield and building sites. A click chooses the town for the other pages. Above them, the
 * chosen town's player places, one more or one fewer per press.
 */
final class AdminVillesPage extends AdminPage
{
    private static final int ROW_H = 38;

    AdminVillesPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminVillesPayload p = ClientAdmin.villes;
        if (p == null)
        {
            return s.note(g, "…", x, y, width);
        }
        if (p.villes().isEmpty())
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Aucune ville", "personne n'a encore fondé de ville sur ce serveur.");
            return y + 14 + 4;
        }
        y = places(g, mx, my, x, y, width) + 8;
        y = s.note(g, p.villes().size() + (p.villes().size() > 1 ? " villes" : " ville")
          + ". Clique une ville pour la choisir dans les onglets Tests et Guerres.", x, y, width) + 4;
        for (final AdminVillesPayload.VilleRow row : p.villes())
        {
            row(g, mx, my, x, y, width, row);
            y += ROW_H + 3;
        }
        return y + 2;
    }

    /** The town picker, then « Places de joueurs   [−] 2 / 3 [+] » for the town chosen. */
    private int places(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        y = s.villePicker(g, mx, my, x, y, width, () -> {
        });
        final AdminVillesPayload.VilleRow row = ClientAdmin.villeChoisie();
        if (row == null)
        {
            return y;
        }
        final String figure = row.membres() + " / " + row.places();
        final int figureW = s.font().width(figure);
        final int controlsW = s.buttonW("−") + 6 + figureW + 6 + s.buttonW("+");
        final String label = s.fitText("Places de joueurs", width - controlsW - 8);
        g.drawString(s.font(), label, x, y + 3, Palette.MUTED, false);
        int bx = x + width - controlsW;
        final String id = String.valueOf(row.id());
        bx += s.button(g, mx, my, bx, y, "−", Ui.ButtonStyle.SECONDARY, row.places() > Regles.PLACES_MIN, row.places() > Regles.PLACES_MIN ? null : "Minimum atteint",
          () -> ClientAdmin.act(AdminAction.PLACES, id, "", -1)) + 6;
        g.drawString(s.font(), figure, bx, y + 3, row.membres() > row.places() ? Palette.RED : Palette.INK, false);
        bx += figureW + 6;
        s.button(g, mx, my, bx, y, "+", Ui.ButtonStyle.SECONDARY, row.places() < Regles.PLACES_MAX, row.places() < Regles.PLACES_MAX ? null : "Maximum atteint",
          () -> ClientAdmin.act(AdminAction.PLACES, id, "", 1));
        y += AdminScreen.BH + 3;

        // The town hall's level, one click
        final int levelsW = s.segmentedW(LEVELS);
        g.drawString(s.font(), s.fitText("Hôtel de ville", width - levelsW - 8), x, y + 3, Palette.MUTED, false);
        s.segmented(g, mx, my, x + width - levelsW, y, LEVELS, row.thLevel() - 1, i -> ClientAdmin.act(AdminAction.NIVEAU_HDV, id, "", i + 1));
        if (s.over(mx, my, x + width - levelsW, y, levelsW, AdminScreen.BH))
        {
            s.hint = "Débloque ce que ce niveau débloque. Le bâtiment garde son apparence.";
        }
        y += AdminScreen.BH + 3;

        // Citizens: how many, and those who slow the town down
        int cx = x;
        final String people = row.citoyens() + (row.citoyens() > 1 ? " habitants" : " habitant");
        g.drawString(s.font(), people, cx, y + 3, Palette.INK, false);
        cx += s.font().width(people) + 8;
        if (row.malades() > 0)
        {
            cx += Ui.chip(g, s.font(), cx, y + 1, row.malades() + (row.malades() > 1 ? " malades" : " malade"), Ui.State.BAD) + 3;
        }
        if (row.affames() > 0 && cx + s.font().width(row.affames() + " affamés") + 8 <= x + width)
        {
            Ui.chip(g, s.font(), cx, y + 1, row.affames() + (row.affames() > 1 ? " affamés" : " affamé"), Ui.State.WAIT);
        }
        y += AdminScreen.BH + 3;

        // Members, each taken out in two clicks
        final boolean alone = row.gens().size() < 2;
        for (final AdminVillesPayload.Membre m : row.gens())
        {
            final int bw = s.confirmW("Retirer", "Confirmer");
            final boolean owner = m.nom().equals(row.owner());
            final String mark = owner ? "  propriétaire" : "";
            final int textW = width - bw - 8;
            final String shown = s.fitText(m.nom(), textW - s.font().width(mark));
            g.drawString(s.font(), shown, x + 6, y + 3, Palette.INK, false);
            if (owner && s.font().width(shown) + s.font().width(mark) + 6 <= textW)
            {
                g.drawString(s.font(), mark, x + 6 + s.font().width(shown), y + 3, Palette.MUTED, false);
            }
            final String who = m.uuid().toString();
            s.confirm(g, mx, my, x + width - bw, y, "membre-" + who, "Retirer", "Confirmer", Ui.ButtonStyle.DANGER, !alone,
              alone ? "Seul membre : la ville serait abandonnée." : "Quitte la ville tout de suite, sans préavis ni attente de 24 h.",
              () -> ClientAdmin.act(AdminAction.JOUEUR_RETIRER, who, "", 0));
            y += AdminScreen.BH + 2;
        }
        return s.note(g, "Pour ajouter un joueur : onglet Joueurs.", x, y + 1, width);
    }

    private static final java.util.List<String> LEVELS = java.util.List.of("1", "2", "3", "4", "5");

    private void row(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final AdminVillesPayload.VilleRow row)
    {
        final boolean chosen = row.id() == ClientAdmin.ville;
        final int bw = s.buttonW("Y aller");
        final boolean overRow = s.over(mx, my, x, y, width - bw - 8, ROW_H);
        Ui.card(g, x, y, width, ROW_H, chosen, overRow && !chosen, false);
        fr.kodistan.interregne.client.dev.PlayDriver.seen("choisir " + row.nom(), x, y, width - bw - 8, ROW_H, !chosen);
        s.addHit(x, y, width - bw - 8, ROW_H, () -> {
            ClientAdmin.ville = row.id();
            s.tests.request();
        });
        final String go = "Y aller";
        s.button(g, mx, my, x + width - 5 - bw, y + (ROW_H - AdminScreen.BH) / 2, go, Ui.ButtonStyle.SECONDARY, true, "Vers l'hôtel de ville de " + row.nom() + ".",
          () -> ClientAdmin.act(AdminAction.TP_VILLE, String.valueOf(row.id()), "", 0));
        final int textW = width - bw - 16;

        // Line 1: level and name, the owner after it when there is room
        final int badge = Ui.levelBadge(g, s.font(), x + 5, y + 3, row.thLevel() == 0 ? "—" : "Niv. " + row.thLevel(), row.thLevel());
        final int nameX = x + 5 + badge + 4;
        final int nameRoom = x + 5 + textW - nameX;
        final String name = Ui.fitBold(s.font(), row.nom(), nameRoom);
        g.drawString(s.font(), Component.literal(name).withStyle(ChatFormatting.BOLD), nameX, y + 5, Palette.INK, false);
        final int nameW = s.font().width(Component.literal(name).withStyle(ChatFormatting.BOLD));
        final String owner = "· " + row.owner();
        if (nameW + 4 + s.font().width(owner) <= nameRoom)
        {
            g.drawString(s.font(), owner, nameX + nameW + 4, y + 5, Palette.MUTED, false);
        }
        if (overRow)
        {
            s.hint = (chosen ? "" : "Clic : choisir ") + row.nom() + " (" + row.owner() + ")" + (chosen ? ", la ville choisie." : ".");
        }

        // Line 2: Influence and treasury, with their icons
        int cx = x + 5;
        Ui.influence(g, cx, y + 15, 9);
        cx += 12;
        final String influence = Wallet.format(row.influence());
        g.drawString(s.font(), influence, cx, y + 16, Palette.INK, false);
        cx += s.font().width(influence) + 10;
        Ui.coinTight(g, cx, y + 15, 9);
        cx += 12;
        final String treasury = Wallet.format(row.tresor()) + " / " + Wallet.format(row.capacite());
        g.drawString(s.font(), s.fitText(treasury, x + 5 + textW - cx), cx, y + 16, Palette.INK, false);

        // Line 3: people, then what threatens or shelters the town, then its sites
        final StringBuilder people = new StringBuilder();
        people.append(row.membres()).append(row.membres() > 1 ? " membres" : " membre").append(" · ").append(row.citoyens()).append(" hab.");
        if (row.chantiers() > 0)
        {
            people.append(" · ").append(row.chantiers()).append(row.chantiers() > 1 ? " chantiers" : " chantier");
        }
        String state = null;
        Ui.State tone = Ui.State.OK;
        if (row.enGuerre())
        {
            state = "En guerre";
            tone = Ui.State.BAD;
        }
        else if (row.bouclierS() > 0)
        {
            state = "Bouclier " + duree(row.bouclierS());
            tone = Ui.State.WAIT;
        }
        final int stateW = state == null ? 0 : s.font().width(state) + 8 + 4;
        g.drawString(s.font(), s.fitText(people.toString(), textW - stateW), x + 5, y + 27, Palette.MUTED, false);
        if (state != null)
        {
            Ui.chip(g, s.font(), x + 5 + textW - stateW + 4, y + 25, state, tone);
        }
    }
}
