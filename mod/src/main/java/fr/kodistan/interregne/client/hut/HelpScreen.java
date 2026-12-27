package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * A building's help, in three short paragraphs of ours ({@link CatalogueIndex#aide}): what it is for, what it needs, what
 * its next level brings. Replaces MineColonies' info window, whose texts describe buildings that no longer work that way.
 */
public final class HelpScreen extends ModuleScreen
{
    /** The help shown for every building during a capture (UiShot); null in play. */
    @Nullable
    private static CatalogueIndex.Aide preview;

    private HelpScreen(final IBuildingView building, @Nullable final Screen parent)
    {
        super("Aide", building, parent, 340);
        navCurrent = "Aide";
    }

    public static void open(final IBuildingView building, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new HelpScreen(building, parent));
    }

    public static void preview(@Nullable final CatalogueIndex.Aide aide)
    {
        preview = aide;
    }

    /**
     * The building's help, or null when it has none: no « Aide » entry then.
     */
    @Nullable
    static CatalogueIndex.Aide aide(final IBuildingView building)
    {
        return preview != null ? preview : CatalogueIndex.aide(building.getBuildingType().getRegistryName().getPath());
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        return y;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final CatalogueIndex.Aide aide = aide(building);
        if (aide == null)
        {
            return y;
        }
        y = paragraph(graphics, "À quoi ça sert", aide.role(), x, y, width);
        y = paragraph(graphics, "Ce qu'il lui faut", aide.besoin(), x, y, width);
        return niveauSuivant(building.getBuildingLevel(), building.getBuildingMaxLevel()) ? paragraph(graphics, "Au niveau suivant", aide.niveau(), x, y, width) : y;
    }

    /**
     * Whether « Au niveau suivant » has something to say: not at the top level, nor during the first building site, whose next
     * level is the first one and not the gain the text describes.
     */
    static boolean niveauSuivant(final int niveau, final int max)
    {
        return niveau >= 1 && niveau < max;
    }

    private int paragraph(final GuiGraphics graphics, final String title, final String text, final int x, final int y, final int width)
    {
        graphics.drawString(font, Component.literal(title).withStyle(ChatFormatting.BOLD), x + 2, y, Palette.INK, false);
        return Ui.wrapped(graphics, font, Component.literal(text), x + 2, y + 12, width - 4, Palette.MUTED, 10) + 8;
    }
}
