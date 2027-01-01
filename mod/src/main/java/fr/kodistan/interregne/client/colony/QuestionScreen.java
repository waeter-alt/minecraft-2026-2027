package fr.kodistan.interregne.client.colony;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * One sentence and one button, like the founding window's refusal; Escape and ✕ close it without doing anything.
 */
public final class QuestionScreen extends ParchmentScreen
{
    private static final int WIDTH = 260;

    private final Component texte;
    private final String bouton;
    private final Runnable action;

    public QuestionScreen(final String titre, final String texte, final String bouton, final Runnable action)
    {
        super(Component.literal(titre), null);
        this.texte = Component.literal(texte);
        this.bouton = bouton;
        this.action = action;
    }

    @Override
    protected boolean showWallet()
    {
        return false;
    }

    @Override
    protected void init()
    {
        super.init();
        w = Math.min(width - 16, WIDTH);
        h = Math.min(height - 16, HEADER + 8 + font.split(texte, w - 24).size() * 10 + 10 + Ui.BUTTON_H + 10);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
    }

    /** {x, y, width}: the one button, centred at the bottom. */
    private int[] bouton()
    {
        final int bw = Math.min(w - 24, font.width(bouton) + 32);
        return new int[] {x0 + (w - bw) / 2, y0 + h - 10 - Ui.BUTTON_H, bw};
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        Ui.wrapped(graphics, font, texte, x0 + 12, y0 + HEADER + 8, w - 24, Palette.INK, 10);
        final int[] b = bouton();
        Ui.button(graphics, font, b[0], b[1], b[2], Ui.BUTTON_H, bouton, Ui.ButtonStyle.PRIMARY, true, Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H));
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        final int[] b = bouton();
        if (!Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H))
        {
            return false;
        }
        onClose();
        action.run();
        return true;
    }
}
