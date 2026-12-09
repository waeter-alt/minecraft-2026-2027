package fr.kodistan.interregne.client.blocks;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.PriceButton;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Couronnes;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.BankActionPayload;
import fr.kodistan.interregne.network.OpenBankPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * A bank counter, in two columns when there is room (one below). On the left the balance, then depositing everything carried,
 * the one thing most visits are for; on the right withdrawing: seven quick amounts, each saying what it takes from the
 * account with the fee, then a typed amount.
 */
public final class BankScreen extends CounterScreen
{
    private static final long[] WITHDRAWALS = {100, 500, 1_000, 5_000, 10_000, 25_000, -1};
    private static final int TWO_COLUMNS = 300;
    private static final int CELL_H = 22;
    private static final int GAP = 3;
    private static final String FEE_NOTE = "Les frais s'ajoutent au montant : vous recevez exactement ce que vous choisissez.";

    private OpenBankPayload account;
    /** Where the scrolling body starts and ends, so the amount field hides when scrolled out of it. */
    private int bodyTop;

    private BankScreen(final OpenBankPayload account)
    {
        super("Banque impériale", 440, 260);
        this.account = account;
    }

    /**
     * Opens the window, or refreshes it when it already shows this counter.
     */
    public static void open(final OpenBankPayload account)
    {
        if (Minecraft.getInstance().screen instanceof BankScreen screen && screen.account.counter().equals(account.counter()))
        {
            screen.account = account;
            return;
        }
        Minecraft.getInstance().setScreen(new BankScreen(account));
    }

    @Override
    protected void init()
    {
        super.init();
        amountField();
    }

    private void send(final int action, final long amount)
    {
        PacketDistributor.sendToServer(new BankActionPayload(account.counter(), action, amount));
    }

    /**
     * The fee on top of a withdrawal, rounded as the bank rounds it.
     */
    private long fee(final long amount)
    {
        return Math.round(amount * account.feeRate());
    }

    /**
     * The most that can be withdrawn, the fee on top: the balance over (1 + rate), brought down until it fits once rounded.
     */
    private long all()
    {
        long amount = (long) Math.floor(account.balance() / (1 + account.feeRate()));
        while (amount > 0 && amount + fee(amount) > account.balance())
        {
            amount--;
        }
        return Math.max(0, amount);
    }

    @Nullable
    private String cannot(final long amount)
    {
        if (amount <= 0)
        {
            return "Votre compte est vide.";
        }
        return amount + fee(amount) > account.balance() ? "Il faut " + couronnes(amount + fee(amount)) + " sur votre compte, frais compris." : null;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        bodyTop = y;
        return y;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final boolean two = width >= TWO_COLUMNS;
        final int colW = two ? (width - 6) / 2 : width;
        final int left = deposit(graphics, mouseX, mouseY, x, y, colW);
        final int right = withdraw(graphics, mouseX, mouseY, two ? x + width - colW : x, two ? y : left + 2, colW);
        return Math.max(left, right);
    }

    /**
     * The balance, then the deposit card. Returns the y below them.
     */
    private int deposit(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        int ty = hero(graphics, x, y, width, new ItemStack(Couronnes.LINGOT.get()), "SOLDE DU COMPTE", Wallet.format(account.balance()),
          "couronnes en sûreté, même si vous tombez");
        final long purse = purse();
        final Component carried = Component.literal("Sur vous : ").append(Component.literal(Wallet.format(purse)).withStyle(ChatFormatting.BOLD))
                                           .append(purse > 1 ? " couronnes" : " couronne");
        final Component free = Component.literal("Le dépôt est gratuit.");
        final int lines = font.split(carried, width - 12).size() + font.split(free, width - 12).size();
        final int height = 18 + lines * 10 + 4 + PriceButton.H + 6;
        Ui.plate(graphics, x, ty, x + width, ty + height, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        graphics.drawString(font, Component.literal("Déposer").withStyle(ChatFormatting.BOLD), x + 6, ty + 6, Palette.INK, false);
        int ly = Ui.wrapped(graphics, font, carried, x + 6, ty + 18, width - 12, Palette.MUTED, 10);
        ly = Ui.wrapped(graphics, font, free, x + 6, ly, width - 12, Palette.MUTED, 10) + 4;
        if (purse > 0)
        {
            priced(graphics, mouseX, mouseY, x + 6, ly, width - 12, PriceButton.H, "Tout déposer", purse, purse, true, false,
              "Gratuit : tout l'or que vous portez passe sur votre compte.", () -> send(BankActionPayload.DEPOSIT, 0));
        }
        else
        {
            Ui.button(graphics, font, x + 6, ly, width - 12, PriceButton.H, "Rien à déposer", Ui.ButtonStyle.PRIMARY, false, false);
            if (Ui.inside(mouseX, mouseY, x + 6, ly, width - 12, PriceButton.H))
            {
                hint = "Vous ne portez aucune couronne.";
            }
        }
        return ty + height + 4;
    }

    /**
     * The withdrawal card: the fee chip, the seven amounts, the note on the fee, the typed amount. Returns the y below it.
     */
    private int withdraw(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final int inner = width - 12;
        final int cols = (inner - 2 * GAP) / 3 >= 72 ? 3 : 2;
        final int cellW = (inner - (cols - 1) * GAP) / cols;
        final int rows = (WITHDRAWALS.length + cols - 1) / cols;
        final String rate = "+ " + String.format(Locale.FRANCE, "%.1f", account.feeRate() * 100).replace(",0", "") + " % de frais";
        final int titleW = font.width(Component.literal("Retirer").withStyle(ChatFormatting.BOLD));
        final boolean chipBeside = titleW + 6 + font.width(rate) + 8 <= inner;
        final int gridTop = chipBeside ? 19 : 31;
        final int noteLines = font.split(Component.literal(FEE_NOTE), inner).size();
        final long typed = typed();
        final int height = gridTop + rows * (CELL_H + GAP) + 1 + noteLines * 10 + 4 + 15 + (typed > 0 ? 9 : 0) + 4;
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        graphics.drawString(font, Component.literal("Retirer").withStyle(ChatFormatting.BOLD), x + 6, y + 6, Palette.INK, false);
        if (chipBeside)
        {
            Ui.chip(graphics, font, x + 6 + titleW + 6, y + 4, rate, Ui.State.WAIT);
        }
        else
        {
            Ui.chip(graphics, font, x + 6, y + 17, rate, Ui.State.WAIT);
        }

        for (int i = 0; i < WITHDRAWALS.length; i++)
        {
            final boolean everything = WITHDRAWALS[i] < 0;
            final long amount = everything ? all() : WITHDRAWALS[i];
            final int cx = x + 6 + (i % cols) * (cellW + GAP);
            final int cy = y + gridTop + (i / cols) * (CELL_H + GAP);
            amountCell(graphics, mouseX, mouseY, cx, cy, cellW, everything ? "Tout" : Wallet.format(amount), amount);
        }
        int ty = y + gridTop + rows * (CELL_H + GAP) + 1;
        ty = Ui.wrapped(graphics, font, Component.literal(FEE_NOTE), x + 6, ty, inner, Palette.MUTED, 10) + 4;

        // The typed amount, kept under the grid
        if (search != null)
        {
            search.setX(x + 6);
            search.setY(ty + 1);
            search.visible = ty + 1 >= bodyTop && ty + 13 <= y0 + h - 5;
            final String reason = typed == 0 ? "Tapez un montant." : cannot(typed);
            button(graphics, mouseX, mouseY, x + 6 + 80, ty, "Retirer", Ui.ButtonStyle.PRIMARY, reason == null, reason, () -> {
                send(BankActionPayload.WITHDRAW, typed);
                search.setValue("");
            });
            if (typed > 0)
            {
                final String result = reason != null ? reason : fee(typed) > 0
                  ? "débite " + Wallet.format(typed + fee(typed)) + " (" + Wallet.format(fee(typed)) + " de frais)" : "sans frais";
                small(graphics, fit(result, Math.round(inner / 0.75F)), x + 6, ty + 16, reason != null ? Palette.RED : Palette.MUTED);
            }
        }
        return y + height;
    }

    /**
     * One quick amount: the coin and the figure, and below in small what it takes from the account, or why it cannot.
     */
    private void amountCell(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final String label, final long amount)
    {
        final String reason = cannot(amount);
        final boolean ok = reason == null;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, CELL_H);
        Ui.button(graphics, font, x, y, width, CELL_H, "", Ui.ButtonStyle.SECONDARY, ok, over);
        final int labelW = 11 + font.width(label);
        final int lx = x + (width - labelW) / 2;
        Ui.coinTight(graphics, lx, y + 3, 8);
        graphics.drawString(font, Component.literal(label).withStyle(ChatFormatting.BOLD), lx + 11, y + 3, ok ? Palette.INK : Palette.MUTED, false);
        final String below = ok ? "débite " + Wallet.format(amount + fee(amount)) : "solde insuffisant";
        final int belowW = Math.round(font.width(below) * 0.75F);
        small(graphics, below, x + (width - belowW) / 2, y + 13, ok ? Palette.MUTED : Palette.RED);
        if (ok)
        {
            addHit(x, y, width, CELL_H, () -> send(BankActionPayload.WITHDRAW, amount));
        }
        if (over)
        {
            hint = ok ? "Vous recevez " + couronnes(amount) + (fee(amount) > 0 ? ", " + Wallet.format(fee(amount)) + " de frais en plus." : ", sans frais.") : reason;
        }
    }

    private void small(final GuiGraphics graphics, final String text, final int x, final int y, final int color)
    {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(0.75F, 0.75F, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }
}
