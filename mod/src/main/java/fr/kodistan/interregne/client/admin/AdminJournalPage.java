package fr.kodistan.interregne.client.admin;

import fr.kodistan.interregne.admin.net.AdminJournalPayload;
import fr.kodistan.interregne.admin.net.AdminRequestPayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * « Journal »: what happened on the server, newest first, 40 lines a page, filtered by kind. Times are Paris time, like
 * the arena's calendar.
 */
final class AdminJournalPage extends AdminPage
{
    private static final List<String> FILTERS = List.of("Tout", "Influence", "Guerres", "Morts JcJ", "Admin");
    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE);

    private byte filter = AdminJournalPayload.FILTRE_TOUT;
    private int page;

    AdminJournalPage(final AdminScreen screen)
    {
        super(screen);
    }

    @Override
    void request()
    {
        ClientAdmin.request(AdminRequestPayload.JOURNAL, "", page, filter);
    }

    @Override
    int render(final GuiGraphics g, final int mx, final int my, final int x, int y, final int width)
    {
        final AdminJournalPayload p = ClientAdmin.journal;
        s.segmented(g, mx, my, x, y, FILTERS, filter, i -> {
            filter = (byte) i;
            page = 0;
            request();
        });
        y += AdminScreen.BH + 6;
        if (p == null)
        {
            return s.note(g, "…", x, y, width);
        }
        if (p.entries().isEmpty())
        {
            return s.note(g, "Rien d'écrit pour l'instant.", x, y, width) + 4;
        }

        final int pages = Math.max(1, (p.total() + AdminJournalPayload.PAR_PAGE - 1) / AdminJournalPayload.PAR_PAGE);
        y = pager(g, mx, my, x, y, width, pages);
        final int timeW = s.font().width("00:00") + 6;
        String day = null;
        for (final AdminJournalPayload.Entry entry : p.entries())
        {
            final ZonedDateTime at = Instant.ofEpochMilli(entry.epochMillis()).atZone(PARIS);
            final String thisDay = at.format(DAY);
            if (!thisDay.equals(day))
            {
                day = thisDay;
                final String label = Character.toUpperCase(thisDay.charAt(0)) + thisDay.substring(1) + " · jour " + entry.gameDay();
                g.drawString(s.font(), Component.literal(s.fitText(label, width)).withStyle(ChatFormatting.BOLD), x, y + 2, Palette.INK, false);
                g.fill(x, y + 12, x + width, y + 13, Palette.RULE);
                y += 16;
            }
            g.fill(x, y + 2, x + 3, y + 6, colour(entry.type()));
            g.drawString(s.font(), at.format(HOUR), x + 6, y, Palette.MUTED, false);
            y = Ui.wrapped(g, s.font(), Component.literal(entry.texte()), x + 6 + timeW, y, width - 6 - timeW, Palette.INK, 10) + 2;
        }
        return pager(g, mx, my, x, y + 4, width, pages);
    }

    /** « Plus récent · page 2 / 25 · Plus ancien ». */
    private int pager(final GuiGraphics g, final int mx, final int my, final int x, final int y, final int width, final int pages)
    {
        final AdminScreen.Flow flow = new AdminScreen.Flow(x, y, width);
        s.button(g, mx, my, flow.place(s.buttonW("Plus récent")), flow.y(), "Plus récent", Ui.ButtonStyle.SECONDARY, page > 0,
          "Tu es sur les plus récents.", () -> {
              page--;
              request();
          });
        final String where = "page " + (page + 1) + " / " + pages;
        final int ww = s.font().width(where) + 4;
        g.drawString(s.font(), where, flow.place(ww) + 2, flow.y() + 3, Palette.MUTED, false);
        s.button(g, mx, my, flow.place(s.buttonW("Plus ancien")), flow.y(), "Plus ancien", Ui.ButtonStyle.SECONDARY, page + 1 < pages,
          "Il n'y a rien de plus ancien.", () -> {
              page++;
              request();
          });
        return flow.bottom() + 6;
    }

    /** A small mark before each line, by kind: purple Influence, red war and deaths, green alliance, gold admin. */
    private static int colour(final byte type)
    {
        return switch (type)
        {
            case AdminJournalPayload.INFLUENCE -> 0xFF8A5CC9;
            case AdminJournalPayload.GUERRE_DECLAREE, AdminJournalPayload.GUERRE_FINIE, AdminJournalPayload.MORT_JCJ, AdminJournalPayload.MORT_ARENE -> Palette.RED;
            case AdminJournalPayload.ALLIANCE -> Palette.GREEN;
            default -> Palette.SELECTED;
        };
    }
}
