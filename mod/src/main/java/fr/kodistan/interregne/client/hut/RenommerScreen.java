package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ui.ParchmentField;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

/**
 * The ✎ of a building or of the town: its name, ready to type over; Enter keeps it. A building's name left empty takes back
 * the one of its trade.
 */
public final class RenommerScreen extends ParchmentScreen
{
    /** MineColonies cuts a building's name beyond this. */
    private static final int MAX_BATIMENT = 15;
    private static final int MAX_VILLE = 32;
    private static final int WIDTH = 240;
    private static final int FIELD_H = 16;

    private final int max;
    @Nullable
    private final String siVide;
    private final Consumer<String> garder;
    private String saisie;
    @Nullable
    private ParchmentField champ;

    private RenommerScreen(final String titre, final String nom, final int max, @Nullable final String siVide, final Consumer<String> garder, @Nullable final Screen parent)
    {
        super(Component.literal(titre), parent);
        this.saisie = nom;
        this.max = max;
        this.siVide = siVide;
        this.garder = garder;
    }

    public static void batiment(final IBuildingView building, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new RenommerScreen("Renommer le bâtiment", Component.translatable(building.getCustomName()).getString(), MAX_BATIMENT,
          "Reprendre le nom d'origine", nom -> {
              building.setCustomName(nom);
              building.openGui(false);
          }, parent));
    }

    public static void ville(final IColonyView colony, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new RenommerScreen("Renommer la ville", colony.getName(), MAX_VILLE, null, nom -> {
            colony.setName(nom);
            if (colony.getTownHall() != null)
            {
                colony.getTownHall().openGui(false);
            }
        }, parent));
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
        h = HEADER + 8 + FIELD_H + 10 + Ui.BUTTON_H + 10;
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        if (champ != null)
        {
            saisie = champ.getValue();
        }
        champ = new ParchmentField(font, x0 + 12, y0 + HEADER + 8, w - 24, FIELD_H, Component.empty());
        champ.setMaxLength(max);
        champ.setValue(saisie);
        champ.moveCursorToEnd(false);
        champ.setHighlightPos(0);
        addWidget(champ);
        setInitialFocus(champ);
    }

    private String nom()
    {
        return champ == null ? saisie.strip() : champ.getValue().strip();
    }

    private String bouton()
    {
        return !nom().isEmpty() ? "Renommer" : siVide == null ? "Écris un nom" : siVide;
    }

    private boolean pret()
    {
        return !nom().isEmpty() || siVide != null;
    }

    private int[] place()
    {
        final int bw = Math.min(w - 24, font.width(bouton()) + 32);
        return new int[] {x0 + (w - bw) / 2, y0 + h - 10 - Ui.BUTTON_H, bw};
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        if (champ != null)
        {
            champ.render(graphics, mouseX, mouseY, 0);
        }
        final int[] b = place();
        Ui.button(graphics, font, b[0], b[1], b[2], Ui.BUTTON_H, bouton(), Ui.ButtonStyle.PRIMARY, pret(),
          pret() && Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H));
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        final int[] b = place();
        if (!Ui.inside(mouseX, mouseY, b[0], b[1], b[2], Ui.BUTTON_H))
        {
            return false;
        }
        valider();
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
        {
            valider();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void valider()
    {
        if (pret())
        {
            garder.accept(nom());
        }
    }
}
