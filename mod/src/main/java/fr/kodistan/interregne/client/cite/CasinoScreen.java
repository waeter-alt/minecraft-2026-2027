package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.jeux.CasinoActionPayload;
import fr.kodistan.interregne.cite.jeux.CasinoService;
import fr.kodistan.interregne.cite.jeux.CasinoStatePayload;
import fr.kodistan.interregne.cite.jeux.Roulette;
import fr.kodistan.interregne.cite.jeux.Slots;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * The croupier's window: the slot machine and the roulette, each played with a stake chosen on four chips and one
 * button whose price is the stake. The server settles the spin at once; this window plays it back (the reels stop one
 * after the other, the ball goes round) and shows the result when it comes to rest. Nothing here decides anything.
 */
public final class CasinoScreen extends GameScreen
{
    private static final ItemStack[] SYMBOLS = {new ItemStack(Items.SWEET_BERRIES), new ItemStack(Items.APPLE), new ItemStack(Items.BELL), new ItemStack(Items.IRON_SWORD),
      new ItemStack(Items.GOLDEN_HELMET), new ItemStack(Items.DIAMOND)};

    /** Milliseconds before each reel stops, and before the ball does. */
    private static final long[] REEL_STOPS = {800, 1250, 1700};
    private static final long BALL_STOP = 2200;
    private static final int  RED_FELT   = 0xFFB83A2C;
    private static final int  BLACK_FELT = 0xFF2A2A30;
    private static final int  GREEN_FELT = 0xFF2C7A46;

    private CasinoStatePayload open;
    private CasinoStatePayload last;
    private long   spinStart = Long.MIN_VALUE;
    private int    tab;
    private int    stake = 1;
    private int    bet;
    private int    pick = 17;
    private final boolean fake;

    private CasinoScreen(final CasinoStatePayload open, final boolean fake)
    {
        super(Component.literal(open.name()), null, 300);
        this.open = open;
        this.fake = fake;
    }

    public static void receive(final CasinoStatePayload payload)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CasinoScreen screen && screen.open.entity() == payload.entity())
        {
            if (payload.game() == 0)
            {
                screen.open = payload;
            }
            else
            {
                screen.last = payload;
                screen.spinStart = System.currentTimeMillis();
            }
            return;
        }
        mc.setScreen(new CasinoScreen(payload, false));
    }

    /**
     * UiShot (screen=casino): the window on its slot machine or roulette tab, at rest, in the middle of a spin or after a win.
     */
    public static void openForUiShot(final String variant)
    {
        final List<ItemStack> prizes = List.of(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.TRIDENT), new ItemStack(Items.SHIELD), new ItemStack(Items.BOW),
          new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.TOTEM_OF_UNDYING), new ItemStack(Items.ELYTRA),
          new ItemStack(Items.HEART_OF_THE_SEA), new ItemStack(Items.NETHER_STAR), new ItemStack(Items.BEACON), new ItemStack(Items.DRAGON_EGG));
        final CasinoStatePayload open = new CasinoStatePayload(-1, "Croupier", 0, new int[0], -1, 0, 0, "", true, ItemStack.EMPTY, prizes);
        final CasinoScreen screen = new CasinoScreen(open, true);
        switch (variant)
        {
            case "roulette" ->
            {
                screen.tab = 1;
                screen.bet = Roulette.Bet.ROUGE.ordinal();
            }
            case "roulette-plein" ->
            {
                screen.tab = 1;
                screen.bet = Roulette.Bet.PLEIN.ordinal();
                screen.pick = 17;
                screen.last = new CasinoStatePayload(-1, "Croupier", CasinoService.ROULETTE, new int[0], 17, 25, 900, "Gagné : +875 Couronnes.", true, ItemStack.EMPTY, List.of());
            }
            case "gain" -> screen.last = new CasinoStatePayload(-1, "Croupier", CasinoService.SLOTS, new int[] {2, 2, 2}, -1, 25, 1500, "Gagné : +1 475 Couronnes.", true,
              ItemStack.EMPTY, List.of());
            case "gros-lot" -> screen.last = new CasinoStatePayload(-1, "Croupier", CasinoService.SLOTS, new int[] {5, 5, 5}, -1, 100, 2500, "GROS LOT ! Diamant et 2 500 Couronnes.", true,
              new ItemStack(Items.DIAMOND_SWORD), List.of());
            case "perdu" -> screen.last = new CasinoStatePayload(-1, "Croupier", CasinoService.SLOTS, new int[] {0, 3, 1}, -1, 5, 0, "Perdu : -5 Couronnes.", true, ItemStack.EMPTY,
              List.of());
            case "refus" -> screen.last = new CasinoStatePayload(-1, "Croupier", 0, new int[0], -1, 0, 0, "Il vous manque 500 Couronnes.", false, ItemStack.EMPTY, List.of());
            default ->
            {
            }
        }
        Minecraft.getInstance().setScreen(screen);
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    private long elapsed()
    {
        return fake ? Long.MAX_VALUE / 4 : System.currentTimeMillis() - spinStart;
    }

    private boolean playing()
    {
        return last != null && last.ok() && last.game() != 0 && elapsed() < (last.game() == CasinoService.SLOTS ? REEL_STOPS[2] : BALL_STOP) + 150;
    }

    private void spin()
    {
        PacketDistributor.sendToServer(new CasinoActionPayload(open.entity(), tab == 0 ? CasinoService.SLOTS : CasinoService.ROULETTE, stake, bet, pick));
    }

    // --- top: tabs, stakes, the spin button ------------------------------------------------------------------------

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ty = y;
        segmented(graphics, mouseX, mouseY, x, ty, List.of("Machine à sous", "Roulette"), tab, i -> {
            tab = i;
            resetScroll();
        });
        ty += 18;
        if (last != null && !last.notice().isEmpty() && (!last.ok() || !playing()))
        {
            final boolean win = last.ok() && last.payout() >= last.stake() && last.payout() > 0;
            Ui.chip(graphics, font, x, ty, Ui.fit(font, last.notice(), width - 8), !last.ok() ? Ui.State.BAD : win ? Ui.State.OK : Ui.State.WAIT);
        }
        else
        {
            graphics.drawString(font, playing() ? "…" : tab == 0 ? "Alignez trois symboles." : "Choisissez un pari, puis lancez la bille.", x + 2, ty + 2, Palette.MUTED, false);
        }
        ty += 15;

        // The four stakes
        final long purse = purse();
        final int cell = (width - 3 * 3) / 4;
        for (int i = 0; i < CasinoService.STAKES.length; i++)
        {
            final int cx = x + i * (cell + 3);
            final boolean on = i == stake;
            final boolean over = Ui.inside(mouseX, mouseY, cx, ty, cell, 15);
            Ui.card(graphics, cx, ty, cell, 15, on, over, false);
            final String figure = Wallet.format(CasinoService.STAKES[i]);
            final int total = 10 + 3 + font.width(figure);
            final int ix = cx + Math.max(2, (cell - total) / 2);
            Ui.coinTight(graphics, ix, ty + 2, 10);
            graphics.drawString(font, figure, ix + 13, ty + 4, purse < CasinoService.STAKES[i] ? Palette.RED : on ? Palette.INK : Palette.MUTED, false);
            final int index = i;
            addHit(cx, ty, cell, 15, () -> stake = index);
        }
        ty += 19;

        final String why = playing() ? "La partie se joue encore." : tab == 1 && bet == Roulette.Bet.PLEIN.ordinal() ? "Numéro " + pick + " : gain 36 fois la mise." : null;
        priceButton(graphics, mouseX, mouseY, x, ty, width, tab == 0 ? "Tourner" : "Lancer", CasinoService.STAKES[stake], purse, !playing(), why, this::spin);
        return ty + 24;
    }

    // --- body: the machine or the wheel, the bets, the prizes -------------------------------------------------------

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ry = tab == 0 ? slots(graphics, mouseX, mouseY, x, y, width) : roulette(graphics, mouseX, mouseY, x, y, width);
        ry = Ui.separator(graphics, x, ry - 2, width) + 1;
        return prizes(graphics, mouseY, x, ry, width);
    }

    private int slots(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final int reel = Math.min(40, (width - 24) / 3);
        final int boxW = reel * 3 + 16;
        final int bx = x + (width - boxW) / 2;
        final int boxH = reel + 14;
        Ui.plate(graphics, bx, y, bx + boxW, y + boxH, Palette.LEATHER, Palette.EDGE, Palette.LEATHER_LIGHT);
        final long t = elapsed();
        final boolean won = last != null && last.ok() && last.game() == CasinoService.SLOTS && last.payout() > 0 && !playing();
        final boolean jackpot = won && !last.jackpot().isEmpty();
        for (int i = 0; i < 3; i++)
        {
            final int rx = bx + 8 + i * reel;
            final int ry = y + 7;
            final boolean spinning = last != null && last.game() == CasinoService.SLOTS && last.ok() && t < REEL_STOPS[i];
            graphics.fill(rx + 1, ry, rx + reel - 1, ry + reel, Palette.PAPER_LIGHT);
            graphics.renderOutline(rx + 1, ry, reel - 2, reel, won ? (jackpot && (t / 150) % 2 == 0 ? Palette.WHITE : Palette.SELECTED) : Palette.EDGE);
            final int symbol;
            if (last == null || last.game() != CasinoService.SLOTS || !last.ok())
            {
                symbol = new int[] {2, 4, 5}[i];
            }
            else if (spinning)
            {
                symbol = (int) ((t / 80 + i * 2) % SYMBOLS.length);
            }
            else
            {
                symbol = last.reels()[i];
            }
            final float scale = (reel - 6) / 16f;
            graphics.pose().pushPose();
            graphics.pose().translate(rx + 3, ry + 3 + (spinning ? (float) Math.sin(t / 40.0 + i) * 1.5f : 0), 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.renderItem(SYMBOLS[symbol], 0, 0);
            graphics.pose().popPose();
        }
        // The jackpot's item, flashing beside the machine
        int ry = y + boxH + 5;
        if (jackpot)
        {
            graphics.renderItem(last.jackpot(), x + 2, ry);
            addSlot(x + 2, ry, 16, last.jackpot(), mouseY);
            graphics.drawString(font, Component.literal(Ui.fitBold(font, "Gros lot : " + last.jackpot().getHoverName().getString(), width - 26)).withStyle(ChatFormatting.BOLD),
              x + 22, ry + 4, Palette.AMBER_TEXT, false);
            ry += 22;
        }
        // The pay table: three of a kind pays a multiple of the stake
        graphics.drawString(font, "Gains (fois la mise)", x + 2, ry, Palette.MUTED, false);
        ry += 12;
        final int cols = width >= 220 ? 3 : 2;
        final int cw = width / cols;
        for (int i = 0; i < Slots.Symbol.values().length; i++)
        {
            final Slots.Symbol s = Slots.Symbol.values()[i];
            final int cx = x + (i % cols) * cw;
            final int cy = ry + (i / cols) * 15;
            graphics.pose().pushPose();
            graphics.pose().translate(cx + 2, cy, 0);
            graphics.pose().scale(0.75f, 0.75f, 1);
            graphics.renderItem(SYMBOLS[i], 0, 0);
            graphics.pose().popPose();
            graphics.drawString(font, "× 3 = ×" + s.triple(), cx + 16, cy + 3, i == Slots.Symbol.GEMME.ordinal() ? Palette.AMBER_TEXT : Palette.INK, false);
            if (i == Slots.Symbol.GEMME.ordinal())
            {
                graphics.drawString(font, "+ gros lot", cx + 16 + font.width("× 3 = ×" + s.triple()) + 4, cy + 3, Palette.AMBER_TEXT, false);
            }
        }
        ry += ((Slots.Symbol.values().length + cols - 1) / cols) * 15;
        graphics.drawString(font, Ui.fit(font, "Deux cerises : ×" + Slots.TWO_CHERRIES, width - 4), x + 2, ry, Palette.INK, false);
        return ry + 14;
    }

    private int roulette(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        // The ball's pocket: a plate with the number, going round while the ball does
        final long t = elapsed();
        final boolean rolling = last != null && last.game() == CasinoService.ROULETTE && last.ok() && t < BALL_STOP;
        final int number = last == null || last.game() != CasinoService.ROULETTE || !last.ok() ? 0 : rolling ? (int) ((t / 70) % Roulette.POCKETS) : last.number();
        final int plateW = 54;
        final int px = x + 2;
        final int color = number == 0 ? GREEN_FELT : Roulette.red(number) ? RED_FELT : BLACK_FELT;
        Ui.plate(graphics, px, y, px + plateW, y + 34, color, Palette.EDGE, color);
        graphics.drawCenteredString(font, Component.literal(Integer.toString(number)).withStyle(ChatFormatting.BOLD), px + plateW / 2, y + 13, Palette.WHITE);
        // Beside it, what the choice is and pays
        final Roulette.Bet chosen = Roulette.Bet.of(bet);
        final String choice = chosen == Roulette.Bet.PLEIN ? "Numéro " + pick : chosen.label();
        graphics.drawString(font, Component.literal("Pari").withStyle(ChatFormatting.BOLD), px + plateW + 8, y + 4, Palette.INK, false);
        graphics.drawString(font, Ui.fit(font, choice, width - plateW - 14), px + plateW + 8, y + 15, Palette.INK, false);
        graphics.drawString(font, Ui.fit(font, "Gain ×" + chosen.multiplier(), width - plateW - 14), px + plateW + 8, y + 25, Palette.MUTED, false);
        int ry = y + 40;

        // Even-money bets and dozens: six and three cards
        final Roulette.Bet[] simple = {Roulette.Bet.ROUGE, Roulette.Bet.NOIR, Roulette.Bet.PAIR, Roulette.Bet.IMPAIR, Roulette.Bet.MANQUE, Roulette.Bet.PASSE,
          Roulette.Bet.DOUZAINE_1, Roulette.Bet.DOUZAINE_2, Roulette.Bet.DOUZAINE_3};
        final int cols = width >= 200 ? 3 : 2;
        final int cw = (width - (cols - 1) * 3) / cols;
        for (int i = 0; i < simple.length; i++)
        {
            final int cx = x + (i % cols) * (cw + 3);
            final int cy = ry + (i / cols) * 17;
            final Roulette.Bet b = simple[i];
            final boolean on = bet == b.ordinal();
            final boolean over = Ui.inside(mouseX, mouseY, cx, cy, cw, 15);
            Ui.card(graphics, cx, cy, cw, 15, on, over, false);
            if (b == Roulette.Bet.ROUGE || b == Roulette.Bet.NOIR)
            {
                graphics.fill(cx + 4, cy + 4, cx + 11, cy + 11, b == Roulette.Bet.ROUGE ? RED_FELT : BLACK_FELT);
            }
            final int labelX = cx + (b == Roulette.Bet.ROUGE || b == Roulette.Bet.NOIR ? 15 : 5);
            graphics.drawString(font, Ui.fit(font, b.label() + " ×" + b.multiplier(), cx + cw - labelX - 2), labelX, cy + 4, on ? Palette.INK : Palette.MUTED, false);
            addHit(cx, cy, cw, 15, () -> bet = b.ordinal());
        }
        ry += ((simple.length + cols - 1) / cols) * 17 + 3;

        // The single numbers: zero, then 1 to 36 in columns of three, as on the felt
        graphics.drawString(font, "Numéro plein ×" + Roulette.Bet.PLEIN.multiplier(), x + 2, ry, Palette.MUTED, false);
        ry += 11;
        final int zero = 16;
        final int numCols = Math.min(12, Math.max(6, (width - zero - 4) / 15));
        final int numW = (width - zero - 3) / numCols;
        final int rows = (36 + numCols - 1) / numCols;
        final boolean zeroOn = bet == Roulette.Bet.PLEIN.ordinal() && pick == 0;
        Ui.plate(graphics, x, ry, x + zero, ry + rows * 13 - 1, GREEN_FELT, zeroOn ? Palette.SELECTED : Palette.EDGE, GREEN_FELT);
        graphics.drawCenteredString(font, "0", x + zero / 2, ry + rows * 13 / 2 - 5, Palette.WHITE);
        addHit(x, ry, zero, rows * 13 - 1, () -> {
            bet = Roulette.Bet.PLEIN.ordinal();
            pick = 0;
        });
        for (int n = 1; n <= 36; n++)
        {
            // Numbers run 1,2,3… along the rows: three per column on the real felt, here as many columns as fit
            final int col = (n - 1) % numCols;
            final int row = (n - 1) / numCols;
            final int cx = x + zero + 3 + col * numW;
            final int cy = ry + row * 13;
            final boolean on = bet == Roulette.Bet.PLEIN.ordinal() && pick == n;
            final int fill = Roulette.red(n) ? RED_FELT : BLACK_FELT;
            graphics.fill(cx, cy, cx + numW - 1, cy + 12, fill);
            if (on || Ui.inside(mouseX, mouseY, cx, cy, numW - 1, 12))
            {
                graphics.renderOutline(cx, cy, numW - 1, 12, on ? Palette.SELECTED : Palette.GOLD_TEXT);
            }
            graphics.drawCenteredString(font, Integer.toString(n), cx + (numW - 1) / 2, cy + 2, Palette.WHITE);
            final int number2 = n;
            addHit(cx, cy, numW - 1, 12, () -> {
                bet = Roulette.Bet.PLEIN.ordinal();
                pick = number2;
            });
        }
        return ry + rows * 13 + 6;
    }

    private int prizes(final GuiGraphics graphics, final int mouseY, final int x, final int y, final int width)
    {
        int ry = y;
        graphics.drawString(font, Component.literal("Gros lot : trois gemmes").withStyle(ChatFormatting.BOLD), x + 2, ry, Palette.AMBER_TEXT, false);
        ry += 12;
        final List<ItemStack> prizes = open.prizes();
        if (prizes.isEmpty())
        {
            graphics.drawString(font, Ui.fit(font, "Un objet unique des mods RPG Series.", width - 4), x + 2, ry, Palette.MUTED, false);
            return ry + 12;
        }
        final int perRow = Math.max(1, (width - 4) / 18);
        for (int i = 0; i < prizes.size() && i < perRow * 3; i++)
        {
            final int ix = x + 2 + (i % perRow) * 18;
            final int iy = ry + (i / perRow) * 18;
            graphics.renderItem(prizes.get(i), ix, iy);
            addSlot(ix, iy, 16, prizes.get(i), mouseY);
        }
        ry += Math.min(3, (prizes.size() + perRow - 1) / perRow) * 18;
        graphics.drawString(font, Ui.fit(font, "Un objet unique des mods RPG Series, tiré au sort.", width - 4), x + 2, ry + 2, Palette.MUTED, false);
        return ry + 14;
    }
}
