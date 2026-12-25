package fr.kodistan.interregne.client.blocks;

import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.PageScreen;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.network.FarmCropPayload;
import fr.kodistan.interregne.network.OpenFarmCropPayload;
import fr.kodistan.interregne.production.Farms.Crop;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Picking a farm's crop, right before its construction or upgrade starts (every crop allowed). A grid of tiles:
 * nineteen crops would not fit as a list.
 */
public final class CropChoiceScreen extends PageScreen
{
    private final OpenFarmCropPayload farm;
    private boolean answered;
    /** Top of the scrolling body this frame: the tutorial's target only counts when it shows below it. */
    private int bodyTop;

    private static final int TILE_H   = 22;
    private static final int TILE_MIN = 114;
    private static final int GAP      = 4;

    private CropChoiceScreen(final String title, final OpenFarmCropPayload farm)
    {
        super(Component.literal(title), null, 380);
        this.farm = farm;
        this.preferredHeight = 250;
    }

    /**
     * The farm's crop, asked before its construction or upgrade.
     */
    public static void openForFarm(final OpenFarmCropPayload payload)
    {
        Minecraft.getInstance().setScreen(new CropChoiceScreen(payload.upgrade() ? "Amélioration de la ferme" : "Nouvelle ferme", payload));
    }

    /**
     * The sections of the grid: the plain crops, then MineColonies' vegetables.
     */
    private List<Section> sections()
    {
        final List<Crop> first = new ArrayList<>();
        final List<Crop> rest = new ArrayList<>();
        for (final Crop crop : Crop.values())
        {
            (crop.ordinal() <= Crop.BETTERAVE.ordinal() ? first : rest).add(crop);
        }
        return List.of(new Section("Cultures de base", first), new Section("Légumes de la ville", rest));
    }

    private record Section(String title, List<Crop> crops)
    {
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final String line = "Que produira cette ferme ? Une ferme, une culture.";
        graphics.drawString(font, Ui.fit(font, line, width - 4), x + 2, y + 3, Palette.MUTED, false);
        bodyTop = y + 16;
        return bodyTop;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final Crop current = Crop.byId(farm.current());
        final int columns = Math.max(1, Math.min(4, (width + GAP) / (TILE_MIN + GAP)));
        final int tileW = (width - (columns - 1) * GAP) / columns;
        for (final Section section : sections())
        {
            graphics.drawString(font, Component.literal(section.title()).withStyle(ChatFormatting.BOLD), x + 2, y + 2, Palette.INK, false);
            y += 13;
            int column = 0;
            for (final Crop crop : section.crops())
            {
                final int tx = x + column * (tileW + GAP);
                final boolean over = Ui.inside(mouseX, mouseY, tx, y, tileW, TILE_H);
                Ui.card(graphics, tx, y, tileW, TILE_H, crop == current, over, false);
                Icon.of(crop.produceStack()).draw(graphics, tx + 3, y + 3, 16);
                graphics.drawString(font, Ui.fit(font, crop.label(), tileW - 26), tx + 22, y + 7, Palette.INK, false);
                if (over)
                {
                    hint = crop == current ? crop.label() + " : culture actuelle" : crop.label();
                }
                addHit(tx, y, tileW, TILE_H, () -> choose(crop));
                if (crop.ordinal() == 0)
                {
                    Anchors.mark(Anchors.FARM_CROP, tx, y, tileW, TILE_H, bodyTop, y0 + h - 5);
                }
                if (++column == columns)
                {
                    column = 0;
                    y += TILE_H + GAP;
                }
            }
            if (column != 0)
            {
                y += TILE_H + GAP;
            }
            y += 4;
        }
        return y;
    }

    private void choose(final Crop crop)
    {
        answered = true;
        PacketDistributor.sendToServer(new FarmCropPayload(farm.hut(), crop.id()));
        // Chosen over the build mode's view: back to the farm going up
        fr.kodistan.interregne.client.build.BuildMode.fermerFenetre();
    }

    @Override
    public void removed()
    {
        super.removed();
        if (!answered)
        {
            // Closing without choosing cancels the construction (nothing has been paid yet)
            answered = true;
            PacketDistributor.sendToServer(new FarmCropPayload(farm.hut(), ""));
        }
    }
}
