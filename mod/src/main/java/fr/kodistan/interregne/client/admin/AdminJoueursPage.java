package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminJoueursPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * « Joueurs »: those online first, then the known members of the towns: their town, where they are, the gold they
 * carry and their Imperial Bank account, and a jump to them.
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
        final long online = p.joueurs().stream().filter(AdminJoueursPayload.JoueurRow::enLigne).count();
        y = s.note(g, online + " en ligne sur " + p.joueurs().size() + ". L'or compté est celui de l'inventaire.", x, y, width) + 4;
        for (final AdminJoueursPayload.JoueurRow row : p.joueurs().stream()
          .sorted((a, b) -> Boolean.compare(b.enLigne(), a.enLigne())).toList())
        {
            row(g, mx, my, x, y, width, row);
            y += ROW_H + 3;
        }
        return y + 2;
    }

    private void row(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final AdminJoueursPayload.JoueurRow row)
    {
        Ui.card(g, x, y, width, ROW_H, false, false, !row.enLigne());
        final int bw = s.buttonW("Y aller");
        final int textW = width - bw - 16;
        if (row.enLigne())
        {
            s.button(g, mx, my, x + width - 5 - bw, y + (ROW_H - AdminScreen.BH) / 2, "Y aller", Ui.ButtonStyle.SECONDARY, true,
              "Te téléporte près de " + row.nom() + (row.lieu().startsWith("Arène") ? ", en spectateur." : "."),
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
