package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.jeux.ArcheryActionPayload;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.cite.jeux.ArcheryStatePayload;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.BankShare;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.PriceButton;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.CitePurse;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The window of the shooting master (the master archer beside him sells the equipment on his own shop window). The paid
 * game (the fee inside its button) stays fixed at the top, so the main action is never below the fold; under it the board
 * of the best shooters, the player's own line on blue. No rules, no record chips, no bonus (docs/ui-textes.md): the game
 * teaches itself, the board's first line is the record and the blue line is the player's best.
 */
public final class ArcheryScreen extends GameScreen
{
    private static final int[] RANK_COLORS = {0xFFC08A1E, 0xFF8E8778, 0xFF9A5B2B};
    private static final int ME_SOFT = 0xFFD5E2EE;
    private static final int ME_EDGE = 0xFF4F7396;
    private static final int ROW = 14;
    private static final int NAME_X = 23;

    private ArcheryStatePayload state;

    private ArcheryScreen(final ArcheryStatePayload state)
    {
        super(Component.literal(state.name()), null, 260);
        this.state = state;
    }

    public static void receive(final ArcheryStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ArcheryScreen open && open.state.entity() == payload.entity())
        {
            open.state = payload;
            return;
        }
        mc.setScreen(new ArcheryScreen(payload));
    }

    /**
     * UiShot (screen=tir): the window with a fake board, free or with a game under way, with a refusal or the news of a record.
     * The dev player stands fourth on it, so his own line shows.
     */
    public static void openForUiShot(final String variant)
    {
        final Minecraft mc = Minecraft.getInstance();
        final String me = mc.player == null ? "Luca" : mc.player.getGameProfile().getName();
        final List<ArcheryStatePayload.Row> top = List.of(new ArcheryStatePayload.Row("Aelith", 412), new ArcheryStatePayload.Row("Duncan", 388),
          new ArcheryStatePayload.Row("Ariuk", 301), new ArcheryStatePayload.Row(me, 276), new ArcheryStatePayload.Row("Maëlys-la-Preste", 240),
          new ArcheryStatePayload.Row("Thorn", 199), new ArcheryStatePayload.Row("Wren", 151));
        final boolean busy = variant.equals("occupe");
        final String notice = variant.equals("refus") ? "Libère deux cases de ton inventaire : le stand y prête un arc et des flèches." : variant.equals("lance") ? "Partie lancée : 25 couronnes payées." : "";
        mc.setScreen(new ArcheryScreen(new ArcheryStatePayload(-1, "Maître du tir", top, 276, 412, ArcheryGame.FEE, 20, busy, notice, !variant.equals("refus"))));
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ty = y;
        if (!state.notice().isEmpty())
        {
            ty += Ui.notice(graphics, font, x, ty, width, state.notice(), state.ok() ? Ui.State.OK : Ui.State.BAD) + 4;
        }

        // The game, its fee inside the button
        final int playW = width;
        final CitePurse purse = InterregneHud.citePurse();
        final String why = state.busy() ? "Un tireur est déjà en piste : patiente." : null;
        priced(graphics, mouseX, mouseY, x, ty, playW, 22, state.busy() ? "En piste" : "Jouer", state.fee(), purse, !state.busy(), null,
          () -> PacketDistributor.sendToServer(new ArcheryActionPayload(state.entity(), ArcheryActionPayload.START)));
        ty += 24;
        if (!state.busy() && BankShare.shown(purse, state.fee()))
        {
            BankShare.draw(graphics, font, x, ty, playW, purse, state.fee(), Palette.MUTED);
            ty += BankShare.H;
        }
        // What is missing in coins is already the red figure inside the button (and its hover); only a busy range needs a line
        if (state.busy())
        {
            ty = Ui.wrapped(graphics, font, Component.literal(why), x + 1, ty, width - 2, Palette.MUTED, 10) + 2;
        }
        return ty + 2;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        return board(graphics, x, y, width);
    }

    /**
     * The best shooters, medals for the first three, the player's own line on blue. Returns the y below it.
     */
    private int board(final GuiGraphics graphics, final int x, final int y, final int width)
    {
        final int height = state.top().isEmpty() ? 44 : 20 + state.top().size() * (ROW + 1) + 2;
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        graphics.drawString(font, Component.literal("Meilleurs tireurs").withStyle(ChatFormatting.BOLD), x + 5, y + 6, Palette.INK, false);
        int ry = y + 19;
        if (state.top().isEmpty())
        {
            Ui.wrapped(graphics, font, Component.literal("Personne n'a encore tiré."), x + 5, ry + 2, width - 10, Palette.MUTED, 10);
            return y + height;
        }
        final String me = minecraft == null || minecraft.player == null ? "" : minecraft.player.getGameProfile().getName();
        int rank = 1;
        for (final ArcheryStatePayload.Row row : state.top())
        {
            final boolean mineRow = row.name().equals(me);
            if (mineRow)
            {
                Ui.plate(graphics, x + 3, ry, x + width - 3, ry + ROW, ME_SOFT, ME_EDGE, ME_SOFT);
            }
            final boolean medal = rank <= 3;
            if (medal)
            {
                graphics.fill(x + 6, ry + 3, x + 15, ry + 11, RANK_COLORS[rank - 1]);
                graphics.drawCenteredString(font, Integer.toString(rank), x + 11, ry + 3, Palette.WHITE);
            }
            else
            {
                graphics.drawString(font, rank + ".", x + 6, ry + 3, Palette.MUTED, false);
            }
            final Component score = Component.literal(Integer.toString(row.score())).withStyle(ChatFormatting.BOLD);
            final int scoreW = font.width(score);
            final int nameX = x + NAME_X;
            graphics.drawString(font, Ui.fit(font, row.name(), x + width - 8 - scoreW - 4 - nameX), nameX, ry + 3, Palette.INK, false);
            graphics.drawString(font, score, x + width - 8 - scoreW, ry + 3, medal ? Palette.AMBER_TEXT : Palette.INK, false);
            ry += ROW + 1;
            rank++;
        }
        return y + height;
    }
}
