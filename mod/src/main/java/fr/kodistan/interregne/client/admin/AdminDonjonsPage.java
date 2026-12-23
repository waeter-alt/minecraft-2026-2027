package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminDonjonsPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * « Donjons »: the three church portals to the dungeons: where each leads, who waits in its queue and who is inside.
 * The mod holds no dungeon instance, so a stuck run is undone the honest way: empty the queue, bring the players back.
 */
final class AdminDonjonsPage extends AdminPage
{
    AdminDonjonsPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminDonjonsPayload p = ClientAdmin.donjons;
        if (p == null)
        {
            return s.note(g, "…", x, y, width);
        }
        for (final AdminDonjonsPayload.DonjonRow row : p.donjons())
        {
            y = card(g, mx, my, x, y, width, row);
        }
        return s.note(g, "Le contenu d'un donjon (monstres, coffres) appartient à son propre monde : il ne se remet pas à zéro d'ici.", x, y + 2, width) + 4;
    }

    private int card(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final AdminDonjonsPayload.DonjonRow row)
    {
        final int inner = width - 10;
        final boolean set = !row.destination().isEmpty();
        final List<String> lines = new ArrayList<>();
        lines.add(set ? "Mène à " + row.destination() : "Destination non réglée");
        if (row.file().isEmpty())
        {
            lines.add("File : personne");
        }
        else
        {
            final StringBuilder queue = new StringBuilder("File : ");
            for (int i = 0; i < row.file().size(); i++)
            {
                final AdminDonjonsPayload.FileRow f = row.file().get(i);
                queue.append(i == 0 ? "" : ", ").append(f.nom()).append(" (").append(chrono(f.attenteS() + (net.minecraft.Util.getMillis() - ClientAdmin.donjonsAt) / 1000)).append(")");
            }
            lines.add(queue.toString());
        }
        if (row.dediee())
        {
            lines.add(row.dedans().isEmpty() ? "Dedans : personne" : "Dedans : " + String.join(", ", row.dedans()));
        }
        int textH = 0;
        for (final String line : lines)
        {
            textH += s.noteHeight(line, inner);
        }
        final String empty = "Vider la file";
        final String back = "Ramener à la cité";
        final String armed = "Confirmer";
        final AdminScreen.Flow probe = new AdminScreen.Flow(x + 5, 0, inner);
        probe.place(s.confirmW(empty, armed));
        probe.place(s.confirmW(back, armed));
        final int height = 4 + 11 + textH + 4 + probe.bottom() + 5;
        Ui.card(g, x, y, width, height, false, false, !set);
        g.drawString(s.font(), Component.literal(Ui.fitBold(s.font(), row.nom(), inner)).withStyle(ChatFormatting.BOLD), x + 5, y + 4, Palette.INK, false);
        int ty = y + 15;
        for (final String line : lines)
        {
            ty = Ui.wrapped(g, s.font(), Component.literal(line), x + 5, ty, inner, line == lines.get(0) && !set ? Palette.RED : Palette.MUTED, 10);
        }
        ty += 4;
        final AdminScreen.Flow flow = new AdminScreen.Flow(x + 5, ty, inner);
        final String id = row.defId();
        final int waiting = row.file().size();
        s.confirm(g, mx, my, flow.place(s.confirmW(empty, armed)), flow.y(), "vider-" + id, empty, armed, Ui.ButtonStyle.DANGER, waiting > 0,
          waiting == 0 ? "La file est vide." : (waiting == 1 ? "Retire le joueur" : "Retire les " + waiting + " joueurs") + " de la file, avec un message.",
          () -> ClientAdmin.act(AdminAction.DONJON_VIDER_FILE, id, "", 0));
        final int in = row.dedans().size();
        s.confirm(g, mx, my, flow.place(s.confirmW(back, armed)), flow.y(), "ramener-" + id, back, armed, Ui.ButtonStyle.DANGER, row.dediee() && in > 0,
          !row.dediee() ? "Ce donjon n'a pas de monde à lui : impossible de savoir qui est dedans."
                        : in == 0 ? "Personne dedans." : (in == 1 ? "Téléporte le joueur" : "Téléporte les " + in + " joueurs") + " à l'arrivée de la cité. Un combat en cours est perdu, pas les objets.",
          () -> ClientAdmin.act(AdminAction.DONJON_RAMENER, id, "", 0));
        return y + height + AdminScreen.GAP;
    }
}
