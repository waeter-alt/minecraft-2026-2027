package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.MessagerPayload;
import fr.kodistan.interregne.network.TutorialActionPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The rival's messenger: what is coming, and « Je suis prêt », which starts the assault. Grey without a soldier alive.
 */
public final class MessagerScreen extends ParchmentScreen
{
    private static final String PRET = "Je suis prêt";
    private static final String TARD = "Plus tard";
    private static final int LARGEUR = 260;
    private static final int HAUTEUR = 118;
    /** An empty line. */
    private static final int RESPIRATION = 10;
    private static final String SOLDAT = "Il te faut un soldat : recrute-le à l'académie.";

    private final MessagerPayload message;

    private MessagerScreen(final MessagerPayload message)
    {
        super(Component.literal("Messager de " + message.rivale()), null);
        this.message = message;
    }

    public static void ouvrir(final MessagerPayload message)
    {
        Minecraft.getInstance().setScreen(new MessagerScreen(message));
    }

    @Override
    protected void init()
    {
        super.init();
        w = Math.min(w, LARGEUR);
        h = Math.min(h, message.equipe() ? 28 + 10 * lignes(attaque()) + RESPIRATION + 10 * lignes(equipement())
                                             + (pret() ? 0 : 6 + 10 * lignes(Component.literal(SOLDAT))) + 8 + Ui.BUTTON_H + 10 : HAUTEUR);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
    }

    private int lignes(final Component texte)
    {
        return font.split(texte, w - 24).size();
    }

    private Component attaque()
    {
        return Component.literal(message.rivale() + " va attaquer ta ville. Défends ton hôtel de ville : s'il tombe, la bataille est perdue.");
    }

    /** What the messenger does, not what he says: in italics, apart from his words. */
    private static Component equipement()
    {
        return Component.literal("Il te remet une épée et une armure en fer.").withStyle(net.minecraft.ChatFormatting.ITALIC);
    }

    @Override
    protected boolean showWallet()
    {
        return false;
    }

    private boolean pret()
    {
        return message.soldats() > 0;
    }

    private int boutonW()
    {
        return (w - 28) / 2;
    }

    private int boutonY()
    {
        return y0 + h - Ui.BUTTON_H - 10;
    }

    @Override
    protected void renderContent(final GuiGraphics g, final int mouseX, final int mouseY)
    {
        int y = Ui.wrapped(g, font, attaque(), x0 + 12, y0 + 28, w - 24, Palette.INK, 10);
        if (message.equipe())
        {
            y = Ui.wrapped(g, font, equipement(), x0 + 12, y + RESPIRATION, w - 24, Palette.INK, 10);
        }
        if (!pret())
        {
            Ui.wrapped(g, font, Component.literal(SOLDAT), x0 + 12, y + 6, w - 24, Palette.RED, 10);
        }
        final int bw = boutonW();
        Ui.button(g, font, x0 + 10, boutonY(), bw, Ui.BUTTON_H, TARD, Ui.ButtonStyle.SECONDARY, true, Ui.inside(mouseX, mouseY, x0 + 10, boutonY(), bw, Ui.BUTTON_H));
        Ui.button(g, font, x0 + 18 + bw, boutonY(), bw, Ui.BUTTON_H, PRET, Ui.ButtonStyle.PRIMARY, pret(),
          Ui.inside(mouseX, mouseY, x0 + 18 + bw, boutonY(), bw, Ui.BUTTON_H));
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        final int bw = boutonW();
        if (Ui.inside(mouseX, mouseY, x0 + 10, boutonY(), bw, Ui.BUTTON_H))
        {
            onClose();
            return true;
        }
        if (pret() && Ui.inside(mouseX, mouseY, x0 + 18 + bw, boutonY(), bw, Ui.BUTTON_H))
        {
            PacketDistributor.sendToServer(TutorialActionPayload.of(TutorialActionPayload.Kind.PRET));
            onClose();
            return true;
        }
        return false;
    }
}
