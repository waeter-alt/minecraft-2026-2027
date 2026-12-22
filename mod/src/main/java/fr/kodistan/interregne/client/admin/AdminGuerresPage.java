package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminGuerresPayload;
import fr.kodistan.interregne.admin.net.AdminVillesPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * « Guerres »: every war with its notice or its assault running, ended by the Intendance with or without a winner (two
 * clicks: troops and marches are called back first), then the shields, set or taken away town by town.
 */
final class AdminGuerresPage extends AdminPage
{
    AdminGuerresPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminGuerresPayload p = ClientAdmin.guerres;
        if (p == null)
        {
            return s.note(g, "…", x, y, width);
        }
        if (p.guerres().isEmpty())
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.OK, "Aucune guerre", "rien à arbitrer.");
            y += 14 + 8;
        }
        for (final AdminGuerresPayload.GuerreRow war : p.guerres())
        {
            y = warCard(g, mx, my, x, y, width, war);
        }
        return shields(g, mx, my, x, y + 4, width, p);
    }

    private int warCard(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final AdminGuerresPayload.GuerreRow war)
    {
        final int inner = width - 10;
        final Component both = Component.literal(war.nomA() + " ⚔ " + war.nomB()).withStyle(ChatFormatting.BOLD);
        final boolean oneLine = s.font().width(both) <= inner;

        // Measure the buttons first: the card grows to hold them
        final String[] labels = {"Sans vainqueur", "L'attaquant gagne", "Le défenseur gagne"};
        final String armed = "Confirmer · fin";
        final AdminScreen.Flow probe = new AdminScreen.Flow(x + 5, 0, inner);
        for (final String label : labels)
        {
            probe.place(s.confirmW(label, armed));
        }
        final int namesH = oneLine ? 10 : 20;
        final int height = 4 + namesH + 2 + 11 + 5 + probe.bottom() + 5;
        Ui.card(g, x, y, width, height, false, false, false);

        int ty = y + 4;
        if (oneLine)
        {
            g.drawString(s.font(), both, x + 5, ty, Palette.INK, false);
            ty += 10;
        }
        else
        {
            g.drawString(s.font(), Component.literal(Ui.fitBold(s.font(), war.nomA(), inner)).withStyle(ChatFormatting.BOLD), x + 5, ty, Palette.INK, false);
            g.drawString(s.font(), Component.literal(Ui.fitBold(s.font(), "⚔ " + war.nomB(), inner)).withStyle(ChatFormatting.BOLD), x + 5, ty + 10, Palette.INK, false);
            ty += 20;
        }
        ty += 2;

        // State chips: notice or open, then the assault and the march
        int cx = x + 5;
        if (!war.ouverte())
        {
            cx += Ui.chip(g, s.font(), cx, ty, "Préavis · " + duree(ClientAdmin.left(war.preavisS(), ClientAdmin.guerresAt)), Ui.State.WAIT) + 3;
        }
        else
        {
            cx += Ui.chip(g, s.font(), cx, ty, "Ouverte", Ui.State.BAD) + 3;
        }
        if (war.assaut())
        {
            final String assault = "Assaut · " + chrono(ClientAdmin.left(war.chronoS(), ClientAdmin.guerresAt)) + " · capture " + war.capture() + " %";
            if (cx + s.font().width(assault) + 8 <= x + width - 5)
            {
                cx += Ui.chip(g, s.font(), cx, ty, assault, Ui.State.BAD) + 3;
            }
            else
            {
                cx += Ui.chip(g, s.font(), cx, ty, "Assaut · " + war.capture() + " %", Ui.State.BAD) + 3;
            }
        }
        if (war.marche() && cx + s.font().width("Marche") + 8 <= x + width - 5)
        {
            Ui.chip(g, s.font(), cx, ty, "Marche", Ui.State.WAIT);
        }
        ty += 11 + 5;

        final String key = "guerre-" + war.a() + "-" + war.b();
        final String a = String.valueOf(war.a());
        final String b = String.valueOf(war.b());
        final String[] whys = {
          "Les troupes et les marches rentrent, la guerre est close sans Influence ni bouclier. Annoncé à tous.",
          war.nomA() + " gagne : bouclier pour le perdant et Influence au gagnant, comme une vraie victoire.",
          war.nomB() + " gagne : bouclier pour le perdant et Influence au gagnant, comme une vraie victoire."};
        final AdminScreen.Flow flow = new AdminScreen.Flow(x + 5, ty, inner);
        for (int i = 0; i < labels.length; i++)
        {
            final int issue = i;
            s.confirm(g, mx, my, flow.place(s.confirmW(labels[i], armed)), flow.y(), key + "-" + i, labels[i], armed, Ui.ButtonStyle.DANGER, true, whys[i],
              () -> ClientAdmin.act(AdminAction.GUERRE_FIN, a, b, issue));
        }
        return y + height + AdminScreen.GAP;
    }

    private static final int[] SHIELDS = {30 * 60, 2 * 3600, 24 * 3600};
    private static final String[] SHIELD_LABELS = {"30 min", "2 h", "24 h"};

    private int shields(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width, final AdminGuerresPayload p)
    {
        y = s.section(g, x, y, width, "Boucliers");
        y = s.villePicker(g, mx, my, x, y, width, () -> {
        });
        final AdminVillesPayload.VilleRow ville = ClientAdmin.villeChoisie();
        if (ville != null)
        {
            final String lead = "Poser un bouclier :";
            final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
            final int leadW = s.font().width(lead) + 2;
            g.drawString(s.font(), lead, flow.place(leadW), y + 3, Palette.MUTED, false);
            final String target = String.valueOf(ville.id());
            for (int i = 0; i < SHIELDS.length; i++)
            {
                final int seconds = SHIELDS[i];
                s.button(g, mx, my, flow.place(s.buttonW(SHIELD_LABELS[i])), flow.y(), SHIELD_LABELS[i], Ui.ButtonStyle.SECONDARY, true,
                  "Protège " + ville.nom() + " pendant " + SHIELD_LABELS[i] + (ville.bouclierS() > 0 ? ", à la place de son bouclier actuel." : "."),
                  () -> ClientAdmin.act(AdminAction.BOUCLIER_POSER, target, "", seconds));
            }
            y = flow.bottom() + 3;
        }
        y = s.note(g, "Un bouclier empêche seulement les nouvelles déclarations de guerre contre la ville, pas une guerre déjà en cours.", x, y, width) + 6;

        if (p.boucliers().isEmpty())
        {
            return s.note(g, "Aucune ville n'a de bouclier.", x, y, width) + 4;
        }
        for (final AdminGuerresPayload.BouclierRow row : p.boucliers())
        {
            final String left = duree(ClientAdmin.left(row.secondes(), ClientAdmin.guerresAt));
            final int bw = s.confirmW("Retirer", "Confirmer");
            final int textW = width - bw - 8;
            final int leftW = s.font().width(left);
            g.drawString(s.font(), s.fitText(row.nom(), textW - leftW - 8), x, y + 3, Palette.INK, false);
            g.drawString(s.font(), left, x + textW - leftW, y + 3, Palette.MUTED, false);
            final String target = String.valueOf(row.ville());
            s.confirm(g, mx, my, x + width - bw, y, "bouclier-" + row.ville(), "Retirer", "Confirmer", Ui.ButtonStyle.DANGER, true,
              "Retire le bouclier : on peut de nouveau déclarer la guerre à cette ville.", () -> ClientAdmin.act(AdminAction.BOUCLIER_RETIRER, target, "", 0));
            y += AdminScreen.BH + 3;
        }
        return y + 4;
    }
}
