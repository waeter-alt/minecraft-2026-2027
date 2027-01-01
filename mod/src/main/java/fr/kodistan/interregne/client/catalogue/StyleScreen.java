package fr.kodistan.interregne.client.catalogue;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.mojang.blaze3d.platform.NativeImage;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.ScrollGrid;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The style gallery: every style with its picture, in French; picking one goes back to the build catalogue in that style.
 * Escape or ✕ go back to the catalogue, not out of the build tool.
 * <p>
 * A player without a town who never chose sees it first, whatever opened the build tool ({@link #premierChoix}): « À quoi
 * ressemblera ta ville ? », nothing ticked nor selected until he clicks a picture; his choice is remembered for the world
 * ({@link ChoixStyle}) and the catalogue then opens in that style (conception 6.1, 8.1 and 8.3).
 */
public final class StyleScreen extends ParchmentScreen
{
    private static final int RIGHT_W = 170;
    private static final int GAP = 5;
    private static final int COLUMNS = 3;

    /**
     * Pictures already read, by pack name; null when a pack has none.
     */
    private static final Map<String, Picture> PICTURES = new HashMap<>();

    private record Picture(ResourceLocation texture, int width, int height)
    {
    }

    @Nullable
    private final CatalogueScreen catalogue;
    /** The first choice: what follows it (the catalogue, or the hut set by hand), null from the catalogue's Style button. */
    @Nullable
    private final Runnable apres;
    /** Another style for a town or a starting camp: the one it has now; null for the first choice and from the catalogue. */
    @Nullable
    private final String actuel;
    private final List<StructurePackMeta> packs;
    private final ScrollGrid grid = new ScrollGrid(COLUMNS, GAP);
    @Nullable
    private StructurePackMeta selected;

    StyleScreen(final CatalogueScreen catalogue)
    {
        this(Component.literal("Choisis le style de ta ville"), catalogue, null, null, catalogue);
    }

    private StyleScreen(final Component title, @Nullable final CatalogueScreen catalogue, @Nullable final Runnable apres, @Nullable final String actuel,
      @Nullable final Screen parent)
    {
        super(title, parent);
        this.catalogue = catalogue;
        this.apres = apres;
        this.actuel = actuel;
        StylePacks.ensureOfferedSelection();
        this.packs = styles();
        this.selected = premier() ? null : enPlace();
        markSeen();
    }

    /**
     * The gallery before anything else, for a player who has not chosen: once he picks, {@code apres} runs (the catalogue
     * opens in his style). Closing it goes back to the game: the next use of the wand opens it again.
     */
    public static StyleScreen premierChoix(final Runnable apres)
    {
        return new StyleScreen(Component.literal("À quoi ressemblera ta ville ?"), null, apres, null, null);
    }

    /**
     * Another style for what already has one (the town, the starting camp being placed): {@code apres} runs once he picked,
     * the closing goes back to {@code parent}.
     */
    public static StyleScreen changer(final String titre, final String actuel, @Nullable final Screen parent, final Runnable apres)
    {
        return new StyleScreen(Component.literal(titre), null, apres, actuel, parent);
    }

    /** The style ticked: the town's or the camp's, else the one selected; null before the first choice. */
    @Nullable
    private StructurePackMeta enPlace()
    {
        return premier() ? null : actuel == null ? StructurePacks.getSelectedPack()
                 : packs.stream().filter(pack -> pack.getName().equals(actuel)).findFirst().orElse(null);
    }

    private static List<StructurePackMeta> styles()
    {
        StylePacks.ensureOfferedSelection();
        return StructurePacks.getPackMetas().stream().filter(CatalogueIndex::isStyle).sorted(Comparator.comparing(StyleNames::name)).toList();
    }

    /** For UiShot: the gallery with a picture clicked (the n-th style). */
    public StyleScreen selectionnerPourUiShot(final int index)
    {
        selected = packs.isEmpty() ? null : packs.get(Math.min(index, packs.size() - 1));
        return this;
    }

    private boolean premier()
    {
        return apres != null && actuel == null;
    }

    @Override
    protected boolean showWallet()
    {
        return !premier();
    }

    private static final String SEEN_FILE = "interregne-style-vu";

    /**
     * Whether the player has ever opened the gallery: the Style button shows a « nouveau » dot until then. Kept in a marker
     * file of the game folder, so it survives restarts; any failure reads as « seen » rather than nagging forever.
     */
    static boolean seen()
    {
        try
        {
            return Files.exists(Minecraft.getInstance().gameDirectory.toPath().resolve(SEEN_FILE));
        }
        catch (final RuntimeException e)
        {
            return true;
        }
    }

    private static void markSeen()
    {
        try
        {
            final Path marker = Minecraft.getInstance().gameDirectory.toPath().resolve(SEEN_FILE);
            if (!Files.exists(marker))
            {
                Files.writeString(marker, "1");
            }
        }
        catch (final Exception e)
        {
            // Nothing to remember it with: the dot stays, harmless
        }
    }

    private int imageHeight()
    {
        return grid.cardWidth() * 9 / 16;
    }

    private int cardHeight()
    {
        return imageHeight() + 14;
    }

    private ScrollGrid grid()
    {
        final int width = w - RIGHT_W - 14;
        final int cardW = (width - (COLUMNS - 1) * GAP) / COLUMNS;
        grid.layout(x0 + 6, y0 + 25, width, y0 + h - 6, cardW * 9 / 16 + 14);
        return grid;
    }

    /** The line that says more styles wait below, {x, y, width, height}, while it is drawn. */
    @Nullable
    private int[] plusBas;

    /**
     * What the tutorial's bubble must keep off: the line saying that more styles wait below. Covered by the bubble of the
     * button, a player chose among the nine she saw and never scrolled (naif-2, 003).
     */
    public java.util.List<int[]> occupied()
    {
        return plusBas == null ? java.util.List.of() : java.util.List.of(plusBas);
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final ScrollGrid grid = grid();
        grid.clamp(packs.size());
        plusBas = null;
        // Nothing ticked before his first choice: the style Structurize drew is not his
        final StructurePackMeta current = enPlace();
        final int cardW = grid.cardWidth();
        fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.STYLE_CARDS, x0 + 6, y0 + 25,
          w - RIGHT_W - 14, y0 + h - 6 - (y0 + 25));
        for (int i = grid.first(); i < grid.end(packs.size()); i++)
        {
            final StructurePackMeta pack = packs.get(i);
            final int cx = grid.x(i);
            final int cy = grid.y(i);
            Ui.card(graphics, cx, cy, cardW, cardHeight(), pack == selected, Ui.inside(mouseX, mouseY, cx, cy, cardW, cardHeight()), false);
            drawPicture(graphics, pack, cx + 2, cy + 2, cardW - 4, imageHeight() - 2);
            cardName(graphics, StyleNames.name(pack) + (pack == current ? " ✔" : ""), cx + 4, cy + imageHeight() + 3, cardW - 6);
        }
        if (grid.end(packs.size()) < packs.size())
        {
            // More below: the last row fades out, as a page that goes on
            final int bottom = y0 + h - 6;
            // The fade, then a plain strip under the line: at scale 4 it was written across the names of the row below
            graphics.fillGradient(x0 + 6, bottom - 26, x0 + 6 + w - RIGHT_W - 14, bottom - 12, Palette.PAPER & 0x00FFFFFF, Palette.PAPER);
            graphics.fill(x0 + 6, bottom - 12, x0 + 6 + w - RIGHT_W - 14, bottom, Palette.PAPER);
            final String more = "▼ " + (packs.size() - grid.end(packs.size())) + " autres plus bas";
            graphics.drawString(font, more, x0 + 6 + (w - RIGHT_W - 14 - font.width(more)) / 2, bottom - 10, Palette.MUTED, false);
            plusBas = new int[] {x0 + 6 + (w - RIGHT_W - 14 - font.width(more)) / 2 - 2, bottom - 12, font.width(more) + 4, 12};
        }
        grid.renderScrollbar(graphics, packs.size(), 2);
        renderDetail(graphics, mouseX, mouseY, current);
    }

    /**
     * The style's name under its picture: in small letters on two lines when it does not fit, so that the three « Médiéval
     * en … » stay told apart at the biggest interface scales.
     */
    private void cardName(final GuiGraphics graphics, final String name, final int x, final int y, final int width)
    {
        if (font.width(name) <= width)
        {
            graphics.drawString(font, name, x, y, Palette.INK, false);
            return;
        }
        final float scale = 0.7f;
        final int scaled = (int) (width / scale);
        final java.util.List<net.minecraft.util.FormattedCharSequence> lines = font.split(net.minecraft.network.chat.Component.literal(name), scaled);
        graphics.pose().pushPose();
        graphics.pose().translate(x, y - 2, 0);
        graphics.pose().scale(scale, scale, 1);
        if (lines.size() <= 2)
        {
            for (int i = 0; i < lines.size(); i++)
            {
                graphics.drawString(font, lines.get(i), 0, i * 9, Palette.INK, false);
            }
        }
        else
        {
            graphics.drawString(font, lines.get(0), 0, 0, Palette.INK, false);
            final String rest = name.substring(Math.min(name.length(), font.plainSubstrByWidth(name, scaled).length())).trim();
            graphics.drawString(font, fit(rest, scaled), 0, 9, Palette.INK, false);
        }
        graphics.pose().popPose();
    }

    private void renderDetail(final GuiGraphics graphics, final int mouseX, final int mouseY, @Nullable final StructurePackMeta current)
    {
        final int left = detailPanel(graphics, RIGHT_W);
        final int x = left + 6;
        final int width = RIGHT_W - 14;
        if (selected == null)
        {
            final int buttonY = actionY();
            Ui.button(graphics, font, x, buttonY, width, Ui.BUTTON_H, "Choisis un style", Ui.ButtonStyle.PRIMARY, false, false);
            fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.STYLE_CHOOSE, x, buttonY, width, Ui.BUTTON_H);
            return;
        }
        int y = y0 + 26;
        final int pictureH = width * 9 / 16;
        drawPicture(graphics, selected, x, y, width, pictureH);
        graphics.renderOutline(x - 1, y - 1, width + 2, pictureH + 2, Palette.RULE);
        y += pictureH + 6;
        y = Ui.wrapped(graphics, font, Component.literal(StyleNames.name(selected)).withStyle(ChatFormatting.BOLD), x, y, width, Palette.INK, 10);
        final int buttonY = actionY();
        for (final FormattedCharSequence line : font.split(Component.literal(StyleNames.desc(selected)), width))
        {
            if (y > buttonY - 22)
            {
                break;
            }
            graphics.drawString(font, line, x, y, Palette.MUTED, false);
            y += 9;
        }

        final String label = selected == current ? "Garder ce style" : "Choisir ce style";
        Ui.button(graphics, font, x, buttonY, width, Ui.BUTTON_H, label, Ui.ButtonStyle.PRIMARY, true, Ui.inside(mouseX, mouseY, x, buttonY, width, Ui.BUTTON_H));
        fr.kodistan.interregne.client.tutorial.Anchors.mark(fr.kodistan.interregne.client.tutorial.Anchors.STYLE_CHOOSE, x, buttonY, width, Ui.BUTTON_H);
    }

    /**
     * The style's picture, cropped to fill the box without stretching.
     */
    static void drawPicture(final GuiGraphics graphics, final StructurePackMeta pack, final int x, final int y, final int width, final int height)
    {
        final Picture picture = picture(pack);
        if (picture == null)
        {
            graphics.fill(x, y, x + width, y + height, Palette.PAPER_DARK);
            graphics.drawCenteredString(Minecraft.getInstance().font, "?", x + width / 2, y + height / 2 - 4, Palette.MUTED);
            return;
        }
        final float boxRatio = (float) width / height;
        final float picRatio = (float) picture.width() / picture.height();
        int srcW = picture.width();
        int srcH = picture.height();
        if (picRatio > boxRatio)
        {
            srcW = Math.round(picture.height() * boxRatio);
        }
        else
        {
            srcH = Math.round(picture.width() / boxRatio);
        }
        final int u = (picture.width() - srcW) / 2;
        final int v = (picture.height() - srcH) / 2;
        graphics.blit(picture.texture(), x, y, width, height, u, v, srcW, srcH, picture.width(), picture.height());
    }

    @Nullable
    private static Picture picture(final StructurePackMeta pack)
    {
        if (PICTURES.containsKey(pack.getName()))
        {
            return PICTURES.get(pack.getName());
        }
        Picture picture = null;
        try
        {
            final String key = pack.getName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
            // Some pack pictures are a montage of several shots (Lost Mesa City): ours, if present, wins
            final var own = Minecraft.getInstance().getResourceManager()
              .getResource(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "textures/gui/style/" + key + ".png"));
            try (InputStream in = own.isPresent() ? own.get().open() : Files.newInputStream(pack.getPath().resolve(pack.getIconPath())))
            {
                final NativeImage image = NativeImage.read(in);
                final ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "style/" + key);
                picture = new Picture(texture, image.getWidth(), image.getHeight());
                Minecraft.getInstance().getTextureManager().register(texture, new DynamicTexture(image));
            }
        }
        catch (final Exception e)
        {
            // No picture: a plain box stands in
        }
        PICTURES.put(pack.getName(), picture);
        return picture;
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        final int hit = grid().hit(mouseX, mouseY, packs.size());
        if (hit >= 0)
        {
            selected = packs.get(hit);
            return true;
        }
        final int x = x0 + w - RIGHT_W + 6;
        if (selected != null && Ui.inside(mouseX, mouseY, x, actionY(), RIGHT_W - 14, Ui.BUTTON_H))
        {
            ChoixStyle.choisir(selected);
            if (apres != null)
            {
                apres.run();
                return true;
            }
            if (catalogue != null)
            {
                catalogue.reload();
            }
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        grid.scroll(scrollY);
        return true;
    }
}
