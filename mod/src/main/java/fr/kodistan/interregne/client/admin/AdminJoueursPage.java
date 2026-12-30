package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * « Joueurs »: one player chosen, and what the Intendance does to him (a jump to him or him brought over, his starter
 * kit again, out of his town or into the chosen one, his wait after leaving lifted); then those online first, then the
 * known members of the towns: their town, where they are, the gold they carry and their Imperial Bank account.
 */
final class AdminJoueursPage extends AdminPage
{
    private static final int ROW_H = 26;

    AdminJoueursPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminJoueursPayload p = ClientAdmin.joueurs;
        if (p == null)
        {
            return s.note(g, "…", x, y, width);
        }
        if (p.joueurs().isEmpty())
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Aucun joueur", "ni en ligne, ni membre d'une ville.");
            return y + 14 + 4;
        }
        final List<AdminJoueursPayload.JoueurRow> sorted = p.joueurs().stream().sorted((a, b) -> Boolean.compare(b.enLigne(), a.enLigne())).toList();
        y = actions(g, mx, my, x, y, width, sorted) + 8;
        final long online = p.joueurs().stream().filter(AdminJoueursPayload.JoueurRow::enLigne).count();
        y = s.section(g, x, y, width, "Tous les joueurs");
        y = s.note(g, online + " en ligne sur " + p.joueurs().size() + ". Les couronnes comptées sont celles de l'inventaire. Clique un joueur pour le choisir.",
          x, y, width) + 4;
        for (final AdminJoueursPayload.JoueurRow row : sorted)
        {
            row(g, mx, my, x, y, width, row);
            y += ROW_H + 3;
        }
        return y + 2;
    }

    /** The picker, then the actions on the player chosen. */
    private int actions(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width, final List<AdminJoueursPayload.JoueurRow> rows)
    {
        y = s.section(g, x, y, width, "Un joueur");
        final AdminJoueursPayload.JoueurRow chosen = ClientAdmin.joueurChoisi();
        if (chosen == null)
        {
            return y;
        }
        final List<String> names = rows.stream().map(r -> r.nom() + (r.enLigne() ? "" : " · hors ligne")).toList();
        int current = -1;
        for (int i = 0; i < rows.size(); i++)
        {
            if (rows.get(i).uuid().equals(chosen.uuid()))
            {
                current = i;
            }
        }
        y = s.picker(g, mx, my, x, y, width, "Joueur : ", "joueur", names, current, i -> ClientAdmin.joueur = rows.get(i).uuid());

        final String who = chosen.uuid().toString();
        final String name = chosen.nom();
        final boolean on = chosen.enLigne();
        final String offline = name + " n'est pas en ligne.";
        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        s.button(g, mx, my, flow.place(s.buttonW("Y aller")), flow.y(), "Y aller", Ui.ButtonStyle.SECONDARY, on,
          on ? "Te téléporte près de " + name + (chosen.lieu().startsWith("Arène") ? ", en créatif et invisible." : ".") : offline,
          () -> ClientAdmin.act(AdminAction.TP_JOUEUR, who, "", 0));
        s.button(g, mx, my, flow.place(s.buttonW("Faire venir")), flow.y(), "Faire venir", Ui.ButtonStyle.SECONDARY, on,
          on ? name + " arrive près de toi." : offline, () -> ClientAdmin.act(AdminAction.JOUEUR_FAIRE_VENIR, who, "", 0));
        s.confirm(g, mx, my, flow.place(s.confirmW("Équipement de départ", "Confirmer")), flow.y(), "kit-" + who, "Équipement de départ", "Confirmer",
          Ui.ButtonStyle.SECONDARY, on, on ? "Sceptre, outils en pierre, nourriture et torches, ajoutés à son inventaire." : offline,
          () -> ClientAdmin.act(AdminAction.JOUEUR_KIT, who, "", 0));
        if (!chosen.ville().isEmpty())
        {
            final String label = "Retirer de sa ville";
            s.confirm(g, mx, my, flow.place(s.confirmW(label, "Confirmer")), flow.y(), "retirer-" + who, label, "Confirmer", Ui.ButtonStyle.DANGER, true,
              "Quitte " + chosen.ville() + " tout de suite, sans préavis ni attente de 24 h. Refusé s'il en est le seul membre.",
              () -> ClientAdmin.act(AdminAction.JOUEUR_RETIRER, who, "", 0));
        }
        else
        {
            final AdminVillesPayload.VilleRow town = ClientAdmin.villeChoisie();
            final String full = town == null ? "" : "Ajouter à " + town.nom();
            final String label = town != null && s.confirmW(full, "Confirmer") <= width ? full : "Ajouter à la ville choisie";
            s.confirm(g, mx, my, flow.place(s.confirmW(label, "Confirmer")), flow.y(), "ajouter-" + who, label, "Confirmer", Ui.ButtonStyle.SECONDARY,
              town != null, town == null ? "Aucune ville sur ce serveur." : "Rejoint " + town.nom() + " comme par une invitation acceptée. La ville se choisit dans l'onglet Villes.",
              () -> ClientAdmin.act(AdminAction.JOUEUR_AJOUTER, String.valueOf(town.id()), who, 0));
        }
        if (chosen.attenteS() > 0)
        {
            final String label = "Lever l'attente · " + duree(chosen.attenteS());
            s.button(g, mx, my, flow.place(s.buttonW(label)), flow.y(), label, Ui.ButtonStyle.SECONDARY, true,
              name + " a quitté une ville : il peut tout de suite en fonder ou en rejoindre une.", () -> ClientAdmin.act(AdminAction.JOUEUR_ATTENTE, who, "", 0));
        }
        return flow.bottom();
    }

    private void row(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final AdminJoueursPayload.JoueurRow row)
    {
        final boolean chosen = row.uuid().equals(ClientAdmin.joueur);
        final int bw = s.buttonW("Y aller");
        final boolean overRow = s.over(mx, my, x, y, width - bw - 8, ROW_H);
        Ui.card(g, x, y, width, ROW_H, chosen, overRow && !chosen, !row.enLigne());
        s.addHit(x, y, width - bw - 8, ROW_H, () -> ClientAdmin.joueur = row.uuid());
        final int textW = width - bw - 16;
        if (row.enLigne())
        {
            s.button(g, mx, my, x + width - 5 - bw, y + (ROW_H - AdminScreen.BH) / 2, "Y aller", Ui.ButtonStyle.SECONDARY, true,
              "Te téléporte près de " + row.nom() + (row.lieu().startsWith("Arène") ? ", en créatif et invisible." : "."),
              () -> ClientAdmin.act(AdminAction.TP_JOUEUR, row.uuid().toString(), "", 0));
        }

        // Line 1: online dot, name, the Intendant's mark, his town
        g.fill(x + 6, y + 6, x + 10, y + 10, row.enLigne() ? Palette.GREEN_LIGHT : Palette.RULE);
        int cx = x + 14;
        final Component name = Component.literal(row.nom()).withStyle(ChatFormatting.BOLD);
        g.drawString(s.font(), name, cx, y + 4, Palette.INK, false);
        cx += s.font().width(name) + 4;
        if (row.intendant())
        {
            g.drawString(s.font(), "⚜", cx, y + 4, Palette.SELECTED, false);
            if (s.over(mx, my, cx - 1, y + 3, 9, 10))
            {
                s.hint = "Intendant";
            }
            cx += s.font().width("⚜") + 4;
        }
        final String town = row.ville().isEmpty() ? "sans ville" : row.ville();
        final String shownTown = s.fitText(town, x + 5 + textW - cx);
        g.drawString(s.font(), shownTown, cx, y + 4, Palette.MUTED, false);
        if (!shownTown.equals(town) && s.over(mx, my, cx, y + 3, s.font().width(shownTown), 10))
        {
            s.hint = town;
        }

        // Line 2: gold carried, bank account, where he is
        cx = x + 5;
        final int right = x + 5 + textW;
        if (row.enLigne() && row.orPorte() >= 0)
        {
            Ui.coinTight(g, cx, y + 14, 9);
            cx += 12;
            final String carried = Wallet.format(row.orPorte());
            g.drawString(s.font(), carried, cx, y + 15, Palette.INK, false);
            cx += s.font().width(carried) + 8;
        }
        final String bank = "banque " + Wallet.format(row.banque());
        if (cx + s.font().width(bank) <= right)
        {
            g.drawString(s.font(), bank, cx, y + 15, Palette.MUTED, false);
            cx += s.font().width(bank) + 8;
        }
        final String place = row.enLigne() ? row.lieu() : "hors ligne";
        if (!place.isEmpty() && cx + 20 <= right)
        {
            g.drawString(s.font(), s.fitText(place, right - cx), cx, y + 15, Palette.MUTED, false);
        }
    }
}
