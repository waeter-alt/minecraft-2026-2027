package fr.kodistan.interregne.client.blocks;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.BoardRefreshPayload;
import fr.kodistan.interregne.network.OpenBoardPayload;
import fr.kodistan.interregne.network.OpenBoardPayload.CarrierRow;
import fr.kodistan.interregne.network.OpenBoardPayload.ColonyRow;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Intendants' dashboard: the imperial treasury in the hero card, then three lists under tabs, the colonies ranked by their
 * own Influence, their regional banks, and (Intendants only) the Couronnes each online player carries. It asks the server
 * for a fresh picture every two seconds, so the figures move while it is open.
 */
public final class BoardScreen extends CounterScreen
{
    private static final int REFRESH_TICKS = 40;
    private static final int ROW = 26;
    private static final int INFLUENCE_INK = 0xFF6B3FA0;

    private OpenBoardPayload state;
    private int tab;
    private int ticks;

    private BoardScreen(final OpenBoardPayload state)
    {
        super("Tableau de bord des Intendants", 400, 250);
        this.state = state;
    }

    /**
     * Opens the dashboard, or refreshes it when it is already showing.
     */
    public static void open(final OpenBoardPayload state)
    {
        if (Minecraft.getInstance().screen instanceof BoardScreen screen && screen.state.board().equals(state.board()))
        {
            screen.state = state;
            return;
        }
        Minecraft.getInstance().setScreen(new BoardScreen(state));
    }

    @Override
    public void tick()
    {
        super.tick();
        if (++ticks % REFRESH_TICKS == 0)
        {
            PacketDistributor.sendToServer(new BoardRefreshPayload(state.board()));
        }
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        y = hero(graphics, x, y, width, null, "TRÉSOR IMPÉRIAL", couronnes(state.empireTreasury()),
          state.colonies().size() + (state.colonies().size() > 1 ? " colonies" : " colonie") + " · " + state.online() + " en ligne");
        final List<String> tabs = state.intendant() ? List.of("Colonies", "Banques", "Or porté") : List.of("Colonies", "Banques");
        segmented(graphics, mouseX, mouseY, x, y, tabs, Math.min(tab, tabs.size() - 1), index -> {
            tab = index;
            resetScroll();
        });
        return y + 22;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        return switch (tab)
        {
            case 0 -> colonies(graphics, x, y, width);
            case 1 -> banks(graphics, x, y, width);
            default -> carriers(graphics, x, y, width);
        };
    }

    private int empty(final GuiGraphics graphics, final int x, final int y, final String text)
    {
        graphics.drawString(font, text, x + 4, y + 6, Palette.MUTED, false);
        return y + 20;
    }

    /**
     * A row's card, and the right-hand column: a symbol and its figure, right-aligned. Returns the width the column took, so the
     * left side can fit itself in what remains.
     */
    private int figure(final GuiGraphics graphics, final int x, final int y, final int width, final boolean star, final String text, final int colour)
    {
        final int w = font.width(text);
        final int left = x + width - 6 - w;
        graphics.drawString(font, text, left, y, colour, false);
        if (star)
        {
            Ui.influence(graphics, left - 11, y - 1, 9);
        }
        else
        {
            Ui.coin(graphics, left - 11, y - 1, 9);
        }
        return w + 17;
    }

    /**
     * A name in bold when it fits, else in regular weight (narrower), cut only when even that is too wide.
     */
    private Component strong(final String text, final int room)
    {
        final Component bold = Component.literal(text).withStyle(ChatFormatting.BOLD);
        return font.width(bold) <= room ? bold : Component.literal(fit(text, room));
    }

    private int colonies(final GuiGraphics graphics, final int x, int y, final int width)
    {
        final List<ColonyRow> rows = state.colonies();
        if (rows.isEmpty())
        {
            return empty(graphics, x, y, "Aucune colonie n'est encore fondée.");
        }
        int rank = 1;
        for (final ColonyRow row : rows)
        {
            Ui.plate(graphics, x, y, x + width, y + ROW - 2, rank == 1 ? Palette.AMBER_SOFT : Palette.PAPER_LIGHT, Palette.RULE, rank == 1 ? Palette.AMBER_SOFT : Palette.PAPER_LIGHT);
            graphics.drawString(font, Component.literal(String.valueOf(rank)).withStyle(ChatFormatting.BOLD), x + 6, y + 8, rank == 1 ? Palette.AMBER_TEXT : Palette.MUTED, false);
            final int right = Math.max(figure(graphics, x, y + 5, width, true, Wallet.format(row.influence()), INFLUENCE_INK),
              figure(graphics, x, y + 15, width, false, Wallet.format(row.bank()), Palette.INK));
            final int room = width - 24 - right - 4;
            graphics.drawString(font, strong(row.name(), room), x + 20, y + 5, Palette.INK, false);
            final String detail = row.owner() + " · " + row.citizens() + " hab. · " + row.buildings() + " bât.";
            graphics.drawString(font, fit(detail, room), x + 20, y + 15, Palette.MUTED, false);
            y += ROW;
            rank++;
        }
        return y;
    }

    private int banks(final GuiGraphics graphics, final int x, int y, final int width)
    {
        final List<ColonyRow> rows = new ArrayList<>(state.colonies());
        if (rows.isEmpty())
        {
            return empty(graphics, x, y, "Aucune banque régionale n'est encore ouverte.");
        }
        rows.sort(Comparator.comparingLong(ColonyRow::bank).reversed());
        for (final ColonyRow row : rows)
        {
            Ui.plate(graphics, x, y, x + width, y + ROW - 2, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
            final String figures = Wallet.format(row.bank()) + " / " + Wallet.format(row.capacity());
            final int right = figure(graphics, x, y + 5, width, false, figures, Palette.INK);
            graphics.drawString(font, strong(row.name(), width - right - 14), x + 6, y + 5, Palette.INK, false);
            final int gx = x + 6;
            final int gw = width - 12;
            graphics.fill(gx, y + 17, gx + gw, y + 20, Palette.LEVEL_EMPTY);
            final long cap = row.capacity();
            final int filled = cap <= 0 ? 0 : (int) Math.min(gw, gw * row.bank() / cap);
            graphics.fill(gx, y + 17, gx + filled, y + 20, row.bank() >= cap ? Palette.AMBER : Palette.GREEN_LIGHT);
            y += ROW;
        }
        return y;
    }

    private int carriers(final GuiGraphics graphics, final int x, int y, final int width)
    {
        final List<CarrierRow> rows = state.carriers();
        if (rows.isEmpty())
        {
            return empty(graphics, x, y, "Personne n'est en ligne.");
        }
        for (final CarrierRow row : rows)
        {
            Ui.plate(graphics, x, y, x + width, y + ROW - 2, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
            final int right = figure(graphics, x, y + 8, width, false, Wallet.format(row.carried()), row.carried() > 0 ? Palette.INK : Palette.MUTED);
            final int room = width - right - 14;
            graphics.drawString(font, strong(row.player(), room), x + 6, y + 5, Palette.INK, false);
            graphics.drawString(font, fit(row.colony().isEmpty() ? "sans colonie" : row.colony(), room), x + 6, y + 15, Palette.MUTED, false);
            y += ROW;
        }
        return y;
    }
}
