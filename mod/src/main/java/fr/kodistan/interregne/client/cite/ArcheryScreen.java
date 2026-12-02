package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.jeux.ArcheryActionPayload;
import fr.kodistan.interregne.cite.jeux.ArcheryStatePayload;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The master archer's window: the paid game first (the fee inside its button), then what the game is, the best score and
 * the record's bonus, the equipment shop, and the board of the ten best shooters.
 */
public final class ArcheryScreen extends GameScreen
{
    private static final int[] RANK_COLORS = {0xFFC08A1E, 0xFF8E8778, 0xFF9A5B2B};

    private ArcheryStatePayload state;

    private ArcheryScreen(final ArcheryStatePayload state)
    {
        super(Component.literal(state.name()), null, 280);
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
     */
    public static void openForUiShot(final String variant)
    {
        final List<ArcheryStatePayload.Row> top = List.of(new ArcheryStatePayload.Row("Aelith", 412), new ArcheryStatePayload.Row("Duncan", 388),
          new ArcheryStatePayload.Row("Ariuk", 301), new ArcheryStatePayload.Row("Luca", 276), new ArcheryStatePayload.Row("Maëlys-la-Preste", 240),
          new ArcheryStatePayload.Row("Thorn", 199), new ArcheryStatePayload.Row("Wren", 151));
        final boolean busy = variant.equals("occupe");
        final String notice = variant.equals("refus") ? "Placez-vous sur le pas de tir." : variant.equals("lance") ? "Partie lancée : 25 couronnes payées." : "";
        Minecraft.getInstance().setScreen(new ArcheryScreen(new ArcheryStatePayload(-1, "Maître archer", top, 276, 412, 25, 20, busy, notice, !variant.equals("refus"))));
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
            Ui.chip(graphics, font, x, ty, Ui.fit(font, state.notice(), width - 8), state.ok() ? Ui.State.OK : Ui.State.BAD);
            ty += 15;
        }
        final String why = state.busy() ? "Un tireur est déjà en piste : patientez." : null;
        priceButton(graphics, mouseX, mouseY, x, ty, width, state.busy() ? "En piste" : "Jouer", state.fee(), purse(), !state.busy(), why,
          () -> PacketDistributor.sendToServer(new ArcheryActionPayload(state.entity(), ArcheryActionPayload.START)));
        return ty + 24;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ry = y;
        ry = Ui.wrapped(graphics, font, Component.literal("60 secondes, 4 cibles qui glissent à 30 blocs. Placez-vous sur le pas de tir, visez le centre : "
                                                           + "de 3 à 10 points par flèche, et une série de touches ajoute des points."), x + 2, ry, width - 4, Palette.INK, 10) + 4;

        // The record and the player's best, on two chips
        int cx = x + 2;
        cx += Ui.chip(graphics, font, cx, ry, "Record " + state.record(), Ui.State.WAIT) + 4;
        Ui.chip(graphics, font, cx, ry, "Votre meilleur " + state.mine(), Ui.State.OK);
        ry += 15;
        // The bonus, with the coin
        Ui.coinTight(graphics, x + 2, ry - 1, 10);
        graphics.drawString(font, Ui.fit(font, "Record battu : " + Wallet.format(state.primePerPoint()) + " par point d'avance", width - 18), x + 15, ry + 1, Palette.MUTED, false);
        ry += 15;

        button(graphics, mouseX, mouseY, x + 2, ry, "Équipement", Ui.ButtonStyle.SECONDARY, true, "Arcs et flèches du maître archer.",
          () -> PacketDistributor.sendToServer(new ArcheryActionPayload(state.entity(), ArcheryActionPayload.SHOP)));
        ry += 20;

        ry = Ui.separator(graphics, x, ry - 4, width) + 1;
        graphics.drawString(font, Component.literal("Meilleurs tireurs").withStyle(ChatFormatting.BOLD), x + 2, ry, Palette.INK, false);
        ry += 13;
        if (state.top().isEmpty())
        {
            graphics.drawString(font, "Personne n'a encore tiré : le tableau vous attend.", x + 2, ry, Palette.MUTED, false);
            return ry + 14;
        }
        int rank = 1;
        for (final ArcheryStatePayload.Row row : state.top())
        {
            final boolean medal = rank <= 3;
            Ui.card(graphics, x, ry, width, 14, false, false, false);
            final int badge = medal ? RANK_COLORS[rank - 1] : Palette.LEVEL_EMPTY_EDGE;
            graphics.fill(x + 3, ry + 3, x + 12, ry + 11, badge);
            graphics.drawCenteredString(font, Integer.toString(rank), x + 7, ry + 3, medal ? Palette.WHITE : Palette.INK);
            final String score = Integer.toString(row.score());
            final int scoreW = font.width(score);
            graphics.drawString(font, Ui.fit(font, row.name(), width - 22 - scoreW - 8), x + 16, ry + 3, Palette.INK, false);
            graphics.drawString(font, score, x + width - 4 - scoreW, ry + 3, medal ? Palette.AMBER_TEXT : Palette.MUTED, false);
            ry += 15;
            rank++;
        }
        return ry + 2;
    }
}
