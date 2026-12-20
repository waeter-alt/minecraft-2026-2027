package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.jeux.ArcheryActionPayload;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.cite.jeux.ArcheryRange;
import fr.kodistan.interregne.cite.jeux.ArcheryStatePayload;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.BankShare;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.PriceButton;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The window of the shooting master (and of the master archer, who also sells the equipment). The paid game (the fee inside
 * its button) and the equipment shop stay fixed at the top, so the main action is never below the fold; under them, in two
 * columns when there is room (one below): on the left what the game is, the record and the player's best; on the right the
 * board of the best shooters, the player's own line on blue, and the record's bonus.
 */
public final class ArcheryScreen extends GameScreen
{
    private static final int[] RANK_COLORS = {0xFFC08A1E, 0xFF8E8778, 0xFF9A5B2B};
    private static final int ME_SOFT = 0xFFD5E2EE;
    private static final int ME_EDGE = 0xFF4F7396;
    private static final int TWO_COLUMNS = 300;
    private static final int ROW = 14;
    private static final int NAME_X = 23;

    private ArcheryStatePayload state;

    private ArcheryScreen(final ArcheryStatePayload state)
    {
        super(Component.literal(state.name()), null, 420);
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
        // The shooting master starts the games and sells nothing; the master archer (range busy) also has his shop
        mc.setScreen(new ArcheryScreen(new ArcheryStatePayload(-1, busy ? "Maître archer" : "Maître du tir", top, 276, 412, ArcheryGame.FEE, 20, busy, notice,
          !variant.equals("refus"), busy ? 18 : 0)));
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

        // The game, its fee inside the button, then the equipment beside it when the vendor sells some
        final int shopW = state.shopCount() > 0 ? Math.min((width - 4) * 45 / 100, font.width(shopLabel(true)) + 26) : 0;
        final int playW = shopW > 0 ? width - 4 - shopW : width;
        final CitePurse purse = InterregneHud.citePurse();
        final String why = state.busy() ? "Un tireur est déjà en piste : patiente." : null;
        priced(graphics, mouseX, mouseY, x, ty, playW, 22, state.busy() ? "En piste" : "Jouer", state.fee(), purse, !state.busy(), why,
          () -> PacketDistributor.sendToServer(new ArcheryActionPayload(state.entity(), ArcheryActionPayload.START)));
        if (shopW > 0)
        {
            shop(graphics, mouseX, mouseY, x + playW + 4, ty, shopW);
        }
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

    private String shopLabel(final boolean full)
    {
        return full ? "Équipement de tir (" + state.shopCount() + ")" : "Équipement (" + state.shopCount() + ")";
    }

    /**
     * The master archer's shop, as tall as the game's button.
     */
    private void shop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final String label = shopLabel(true);
        final String shown = font.width(label) + 22 <= width ? label : font.width(shopLabel(false)) + 22 <= width ? shopLabel(false) : Integer.toString(state.shopCount());
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, 22);
        Ui.button(graphics, font, x, y, width, 22, "", Ui.ButtonStyle.SECONDARY, true, over);
        final int contentW = 14 + font.width(shown);
        final int cx = x + (width - contentW) / 2;
        Icon.of(Items.BOW).draw(graphics, cx, y + 5, 12);
        graphics.drawString(font, shown, cx + 14, y + 7, Palette.INK, false);
        addHit(x, y, width, 22, () -> PacketDistributor.sendToServer(new ArcheryActionPayload(state.entity(), ArcheryActionPayload.SHOP)));
        if (over)
        {
            hint = "Arcs, flèches et matériel de tir à acheter.";
        }
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        if (width < TWO_COLUMNS)
        {
            int below = game(graphics, x, y, width);
            below = prime(graphics, x, below, width);
            return board(graphics, x, below + 4, width);
        }
        // The board takes what its longest name needs, up to half the width
        int need = 0;
        for (final ArcheryStatePayload.Row row : state.top())
        {
            need = Math.max(need, NAME_X + font.width(row.name()) + 4 + font.width(Component.literal(Integer.toString(row.score())).withStyle(ChatFormatting.BOLD)) + 8);
        }
        final int rightW = Math.max((width - 6) * 46 / 100, Math.min(need, (width - 6) / 2));
        final int leftW = width - 6 - rightW;
        final int rightX = x + leftW + 6;
        final int left = game(graphics, x, y, leftW);
        final int right = board(graphics, rightX, y, x + width - rightX) + 4;
        // The bonus goes under the shorter column, so the whole window fits without scrolling as often as it can
        return left <= right ? Math.max(prime(graphics, x, left, leftW), right) : Math.max(left, prime(graphics, rightX, right, x + width - rightX));
    }

    /**
     * The left column: what the game is and the chips. Returns the y below it.
     */
    private int game(final GuiGraphics graphics, final int x, final int y, final int width)
    {
        // What the game is, its figures read from the game itself; the target's icon only where the text keeps room
        final String text = "Arc et flèches prêtés pour la partie. " + (ArcheryGame.WARMUP / 20) + " s pour te préparer, puis " + Math.round(ArcheryGame.duree() / 20F)
                              + " s de tir. Rouge " + ArcheryRange.TargetKind.BASCULE.value() + ", bleue " + ArcheryRange.TargetKind.GLISSE.value() + ", or "
                              + ArcheryRange.TargetKind.GLISSE_BASCULE.value() + " ; chaque touche de la série ajoute un point, jusqu'à +" + ArcheryGame.STREAK_CAP
                              + ". Maj maintenue : abandonner.";
        final boolean icon = width >= 200;
        final int textX = x + (icon ? 36 : 5);
        final int textW = width - (icon ? 40 : 10);
        final Component title = Component.literal("Une minute, cinq cibles").withStyle(ChatFormatting.BOLD);
        final int titleLines = font.split(title, textW).size();
        final int lines = font.split(Component.literal(text), textW).size();
        final int introH = Math.max(icon ? 36 : 0, 6 + titleLines * 10 + 2 + lines * 10 + 4);
        Ui.plate(graphics, x, y, x + width, y + introH, Palette.AMBER_SOFT, Palette.RULE, Palette.PAPER_LIGHT);
        if (icon)
        {
            Ui.plate(graphics, x + 5, y + (introH - 26) / 2, x + 31, y + (introH - 26) / 2 + 26, Palette.PAPER_DARK, Palette.RULE, Palette.PAPER_DARK);
            Icon.of(Items.TARGET).draw(graphics, x + 8, y + (introH - 20) / 2, 20);
        }
        final int textY = Ui.wrapped(graphics, font, title, textX, y + 6, textW, Palette.INK, 10) + 2;
        Ui.wrapped(graphics, font, Component.literal(text), textX, textY, textW, Palette.MUTED, 10);
        int ty = y + introH + 4;

        // The record and the player's best, on two chips (the second below the first when the column is narrow)
        final String record = "Record " + state.record();
        final String full = "Ton meilleur " + state.mine();
        final int recordW = Ui.chip(graphics, font, x, ty, record, Ui.State.WAIT);
        final String mine = recordW + 4 + font.width(full) + 8 <= width ? full : "Toi " + state.mine();
        if (recordW + 4 + font.width(mine) + 8 <= width)
        {
            Ui.chip(graphics, font, x + recordW + 4, ty, mine, Ui.State.OK);
        }
        else
        {
            ty += 14;
            Ui.chip(graphics, font, x, ty, mine, Ui.State.OK);
        }
        return ty + 15;
    }

    /**
     * The bonus for beating the record. Returns the y below it.
     */
    private int prime(final GuiGraphics graphics, final int x, final int y, final int width)
    {
        final Component prime = Component.literal("Battre le record rapporte ")
          .append(Component.literal(Wallet.format(state.primePerPoint())).withStyle(ChatFormatting.BOLD))
          .append(" couronnes par point d'avance.");
        final int primeH = font.split(prime, width - 22).size() * 10 + 6;
        Ui.plate(graphics, x, y, x + width, y + primeH, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        Ui.coinTight(graphics, x + 4, y + (primeH - 10) / 2, 10);
        Ui.wrapped(graphics, font, prime, x + 18, y + 4, width - 22, Palette.INK, 10);
        return y + primeH + 4;
    }

    /**
     * The right column: the best shooters, medals for the first three, the player's own line on blue. Returns the y below it.
     */
    private int board(final GuiGraphics graphics, final int x, final int y, final int width)
    {
        final int height = state.top().isEmpty() ? 44 : 20 + state.top().size() * (ROW + 1) + 2;
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        graphics.drawString(font, Component.literal("Meilleurs tireurs").withStyle(ChatFormatting.BOLD), x + 5, y + 6, Palette.INK, false);
        int ry = y + 19;
        if (state.top().isEmpty())
        {
            Ui.wrapped(graphics, font, Component.literal("Personne n'a encore tiré : le tableau t'attend."), x + 5, ry + 2, width - 10, Palette.MUTED, 10);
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
