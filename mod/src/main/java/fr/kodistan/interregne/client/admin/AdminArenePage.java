package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.AdminAction;
import fr.kodistan.interregne.admin.net.AdminArenePayload;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * « Arène »: where the church portal leads, which arena is open (by the calendar or forced), and the open arena's
 * events set off by hand. Opening another arena or closing it sends its players back: two clicks when there are some.
 */
final class AdminArenePage extends AdminPage
{
    AdminArenePage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminArenePayload a = ClientAdmin.arene;
        if (a == null)
        {
            return s.note(g, "…", x, y, width);
        }
        final AdminArenePayload.ArenaRow open = row(a, a.ouverte());
        final int inside = open == null ? 0 : open.joueurs();

        // Where the portal leads, first: it is what players see
        final String mode = switch (a.mode())
        {
            case AdminArenePayload.MODE_FORCEE -> "forcée";
            case AdminArenePayload.MODE_FERMEE -> "fermée à la main";
            default -> "selon le calendrier";
        };
        if (!a.portailBranche())
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Portail non branché",
              "le portail de l'église ne mène encore à aucune arène.");
        }
        else if (a.statut() == AdminArenePayload.STATUT_POSE)
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.WAIT, "Arène en cours de pose", "le portail l'ouvrira dès qu'elle est prête.");
        }
        else if (a.statut() == AdminArenePayload.STATUT_ECHEC)
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.BAD, "Échec de la pose", "choisis une autre arène ou reviens au calendrier.");
        }
        else if (open == null)
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.BAD, "Arène fermée", "le portail de l'église ne mène nulle part (" + mode + ").");
        }
        else
        {
            y += Ui.banner(g, s.font(), x, y, width, Ui.State.OK, "Portail : " + open.nom(),
              mode + " · " + (inside == 0 ? "personne dedans" : inside + (inside > 1 ? " joueurs dedans" : " joueur dedans")));
        }
        y += 14 + 5;

        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        final String close = inside > 0 ? "Fermer · " + inside + (inside > 1 ? " renvoyés" : " renvoyé") : "Fermer";
        final String closeArmed = inside > 0 ? "Confirmer · renvoyer " + inside : "Confirmer · fermer";
        s.confirm(g, mx, my, flow.place(s.confirmW(close, closeArmed)), flow.y(), "arene-fermer", close, closeArmed, Ui.ButtonStyle.DANGER, open != null,
          open == null ? "Aucune arène ouverte." : "Ferme l'arène : ses joueurs reviennent sans préavis, inventaires rendus.",
          () -> ClientAdmin.act(AdminAction.ARENE_FERMER));
        s.button(g, mx, my, flow.place(s.buttonW("Revenir au calendrier")), flow.y(), "Revenir au calendrier", Ui.ButtonStyle.SECONDARY,
          a.mode() != AdminArenePayload.MODE_AUTO, a.mode() == AdminArenePayload.MODE_AUTO ? "L'arène suit déjà le calendrier." : "L'arène du jour redevient celle du calendrier.",
          () -> ClientAdmin.act(AdminAction.ARENE_AUTO));
        y = flow.bottom() + 3;
        y = s.note(g, "Un choix fait ici reste valable les jours suivants, jusqu'au retour au calendrier.", x, y, width) + 6;

        // Every arena, one card each
        y = s.section(g, x, y, width, "Arènes");
        if (a.arenes().isEmpty())
        {
            y = s.note(g, "Aucune arène n'est installée sur ce serveur.", x, y, width) + 4;
        }
        final int columns = width >= 420 ? 3 : 2;
        final int cardW = (width - (columns - 1) * AdminScreen.GAP) / columns;
        final int cardH = 46;
        for (int i = 0; i < a.arenes().size(); i++)
        {
            final AdminArenePayload.ArenaRow row = a.arenes().get(i);
            final int cx = x + (i % columns) * (cardW + AdminScreen.GAP);
            final int cy = y + (i / columns) * (cardH + AdminScreen.GAP);
            arenaCard(g, mx, my, cx, cy, cardW, cardH, row, open, inside);
        }
        y += (a.arenes().size() + columns - 1) / columns * (cardH + AdminScreen.GAP) + 4;

        // The open arena's events
        if (open != null && !a.evenements().isEmpty())
        {
            y = s.section(g, x, y, width, "Événements : " + open.nom());
            for (final AdminArenePayload.EventRow event : a.evenements())
            {
                y = eventRow(g, mx, my, x, y, width, event);
            }
            y = s.note(g, "Les minuteries d'une arène n'avancent que si quelqu'un y joue : sans joueur, l'événement reste figé.", x, y + 2, width);
        }
        return y + 4;
    }

    static final String ENTRER = "En créatif, invisible pour les autres. Ton inventaire t'attend à la sortie.";

    private void arenaCard(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final int height,
      final AdminArenePayload.ArenaRow row, final AdminArenePayload.ArenaRow open, final int inside)
    {
        final boolean isOpen = open != null && open.id().equals(row.id());
        Ui.card(g, x, y, width, height, isOpen, false, !row.ouvrable());
        g.drawString(s.font(), Component.literal(Ui.fitBold(s.font(), row.nom(), width - 10)).withStyle(ChatFormatting.BOLD), x + 5, y + 4, Palette.INK, false);
        final String state = isOpen ? "Ouverte" : row.ouvrable() ? "Prête" : "Pas prête";
        final int chipW = Ui.chip(g, s.font(), x + 5, y + 15, state, isOpen ? Ui.State.OK : row.ouvrable() ? Ui.State.WAIT : Ui.State.BAD);
        if (row.joueurs() > 0)
        {
            g.drawString(s.font(), s.fitText(row.joueurs() + (row.joueurs() > 1 ? " joueurs" : " joueur"), width - chipW - 14), x + 5 + chipW + 4, y + 17, Palette.MUTED, false);
        }
        final int by = y + height - AdminScreen.BH - 4;
        final String id = row.id();
        final boolean here = ClientArena.incognito() && ClientArena.arena() != null && ClientArena.arena().arena().equals(id);
        final String visit = here ? "Sortir" : "Entrer";
        final String visitHint = here ? "Tu retrouves ta place, ton mode et ton inventaire." : ENTRER;
        final Runnable go = () -> ClientAdmin.act(here ? AdminAction.ARENE_SORTIR : AdminAction.TP_ARENE, here ? "" : id, "", 0);
        // Seven cards, the same two buttons each: named by arena for the PlayDriver (the first one on the card is Ouvrir, or Entrer when open)
        fr.kodistan.interregne.client.dev.PlayDriver.seen((isOpen ? "entrer " : "ouvrir ") + id, x + 5, by, s.buttonW(isOpen ? visit : "Ouvrir"), AdminScreen.BH,
          isOpen || row.ouvrable());
        if (isOpen)
        {
            s.button(g, mx, my, x + 5, by, visit, Ui.ButtonStyle.SECONDARY, true, visitHint, go);
            return;
        }
        final String why = !row.ouvrable() ? "Cette arène n'est pas prête : elle ne peut pas ouvrir."
                                           : "Le portail de l'église mènera ici." + (inside > 0 ? " L'arène ouverte ferme : ses joueurs reviennent." : "");
        final int bw;
        if (inside > 0)
        {
            bw = s.confirm(g, mx, my, x + 5, by, "arene-" + id, "Ouvrir", "Confirmer", Ui.ButtonStyle.PRIMARY, row.ouvrable(), why,
              () -> ClientAdmin.act(AdminAction.ARENE_OUVRIR, id, "", 0));
        }
        else
        {
            bw = s.button(g, mx, my, x + 5, by, "Ouvrir", Ui.ButtonStyle.PRIMARY, row.ouvrable(), why, () -> ClientAdmin.act(AdminAction.ARENE_OUVRIR, id, "", 0));
        }
        if (5 + bw + AdminScreen.GAP + s.buttonW(visit) + 5 <= width)
        {
            s.button(g, mx, my, x + 5 + bw + AdminScreen.GAP, by, visit, Ui.ButtonStyle.SECONDARY, true, visitHint, go);
        }
    }

    private static final String[] PHASES = {"WARNING", "ACTIVE", "END"};
    private static final String[] PHASE_LABELS = {"Préavis", "Actif", "Fin"};

    private int eventRow(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final AdminArenePayload.EventRow event)
    {
        int current = -1;
        for (int i = 0; i < PHASES.length; i++)
        {
            if (PHASES[i].equals(event.phase()))
            {
                current = i;
            }
        }
        final java.util.List<String> labels = java.util.List.of(PHASE_LABELS);
        final int segW = s.segmentedW(labels);
        final String name = event.nom().isEmpty() ? event.id() : event.nom();
        final boolean stacked = s.font().width(name) + 8 + segW > width;
        if (stacked)
        {
            g.drawString(s.font(), s.fitText(name, width), x, y + 1, Palette.INK, false);
            s.segmented(g, mx, my, x, y + 11, labels, current, i -> ClientAdmin.act(AdminAction.ARENE_EVENEMENT, event.id(), PHASES[i], 0));
            return y + 11 + AdminScreen.BH + 5;
        }
        g.drawString(s.font(), name, x, y + 3, Palette.INK, false);
        s.segmented(g, mx, my, x + width - segW, y, labels, current, i -> ClientAdmin.act(AdminAction.ARENE_EVENEMENT, event.id(), PHASES[i], 0));
        return y + AdminScreen.BH + 4;
    }

    private static AdminArenePayload.ArenaRow row(final AdminArenePayload a, final String id)
    {
        if (id.isEmpty())
        {
            return null;
        }
        for (final AdminArenePayload.ArenaRow row : a.arenes())
        {
            if (row.id().equals(id))
            {
                return row;
            }
        }
        return null;
    }
}
