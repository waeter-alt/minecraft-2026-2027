package fr.kodistan.interregne.client.blocks;

import fr.kodistan.interregne.client.ClientFarmCrops;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Picking a crop, in two places: for a farm, right before its construction or upgrade starts (every crop allowed),
 * and for a scarecrow field (only the crops the colony's farms grow, shown first; the others greyed out, with why on
 * hover). A grid of tiles: nineteen crops would not fit as a list.
 */
public final class CropChoiceScreen extends PageScreen
{
    @Nullable
    private final OpenFarmCropPayload farm;
    @Nullable
    private final Consumer<ItemStack> sow;
    /**
     * Back to the field's window after a choice or a cancel.
     */
    @Nullable
    private final Runnable back;
    private boolean answered;

    private static final int TILE_H   = 22;
    private static final int TILE_MIN = 114;
    private static final int GAP      = 4;

    private CropChoiceScreen(final String title, @Nullable final OpenFarmCropPayload farm, @Nullable final Consumer<ItemStack> sow, @Nullable final Runnable back)
    {
        super(Component.literal(title), null, 380);
        this.farm = farm;
        this.sow = sow;
        this.back = back;
        this.preferredHeight = 250;
    }

    /**
     * The farm's crop, asked before its construction or upgrade.
     */
    public static void openForFarm(final OpenFarmCropPayload payload)
    {
        Minecraft.getInstance().setScreen(new CropChoiceScreen(payload.upgrade() ? "Amélioration de la ferme" : "Nouvelle ferme", payload, null, null));
    }

    /**
     * A scarecrow field's crop; the choice goes back to the field window.
     */
    public static void openForField(final Runnable back, final Consumer<ItemStack> sow)
    {
        Minecraft.getInstance().setScreen(new CropChoiceScreen("Semer ce champ", null, sow, back));
    }

    /**
     * The sections of the grid: for a farm, the plain crops then MineColonies' vegetables; for a field, the crops the
     * colony's farms grow, then the others (greyed out).
     */
    private List<Section> sections()
    {
        final List<Crop> first = new ArrayList<>();
        final List<Crop> rest = new ArrayList<>();
        for (final Crop crop : Crop.values())
        {
            final boolean inFirst = farm != null ? crop.ordinal() <= Crop.BETTERAVE.ordinal() : ClientFarmCrops.get().contains(crop.id());
            (inFirst ? first : rest).add(crop);
        }
        final List<Section> sections = new ArrayList<>();
        if (farm != null)
        {
            sections.add(new Section("Cultures de base", first));
            sections.add(new Section("Légumes de la colonie", rest));
        }
        else
        {
            if (!first.isEmpty())
            {
                sections.add(new Section("Cultures de tes fermes", first));
            }
            sections.add(new Section(first.isEmpty() ? "Il faut d'abord une ferme" : "Autres cultures", rest));
        }
        return sections;
    }

    private record Section(String title, List<Crop> crops)
    {
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final String line = farm != null ? "Que produira cette ferme ? Une ferme, une culture." : "Le champ renforce les fermes de sa culture.";
        graphics.drawString(font, Ui.fit(font, line, width - 4), x + 2, y + 3, Palette.MUTED, false);
        return y + 16;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        final Crop current = farm == null ? null : Crop.byId(farm.current());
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
                final boolean available = farm != null || ClientFarmCrops.get().contains(crop.id());
                final boolean over = Ui.inside(mouseX, mouseY, tx, y, tileW, TILE_H);
                Ui.card(graphics, tx, y, tileW, TILE_H, crop == current, available && over, !available);
                Icon.of(crop.produceStack()).draw(graphics, tx + 3, y + 3, 16);
                graphics.drawString(font, Ui.fit(font, crop.label(), tileW - 26), tx + 22, y + 7, available ? Palette.INK : Palette.MUTED, false);
                if (over)
                {
                    hint = crop == current ? crop.label() + " : culture actuelle"
                      : available ? crop.label() : "Il faut d'abord une ferme de " + crop.label().toLowerCase(Locale.FRENCH) + ".";
                }
                if (available)
                {
                    addHit(tx, y, tileW, TILE_H, () -> choose(crop));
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
        if (farm != null)
        {
            PacketDistributor.sendToServer(new FarmCropPayload(farm.hut(), crop.id()));
            minecraft.setScreen(null);
        }
        else if (sow != null && back != null)
        {
            sow.accept(crop.seedStack());
            back.run();
        }
    }

    @Override
    public void onClose()
    {
        if (back != null)
        {
            back.run();
            return;
        }
        super.onClose();
    }

    @Override
    public void removed()
    {
        super.removed();
        if (farm != null && !answered)
        {
            // Closing without choosing cancels the construction (nothing has been paid yet)
            answered = true;
            PacketDistributor.sendToServer(new FarmCropPayload(farm.hut(), ""));
        }
    }
}
