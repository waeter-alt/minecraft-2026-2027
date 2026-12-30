package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.core.colony.buildings.workerbuildings.BuildingTownHall;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The town's flag: a background colour and up to six patterns, the flag shown as it is drawn. In place of MineColonies'
 * banner picker, with its rule: some patterns come with the town hall's levels.
 */
public final class DrapeauScreen extends ModuleScreen
{
    private static final int MOTIFS_MAX = 6;
    /** The cloth on a banner's texture: its place, its size and the texture's. */
    private static final int U = 1, V = 1, CLOTH_W = 20, CLOTH_H = 40, SHEET = 64;
    private static final ResourceLocation TOILE = ResourceLocation.withDefaultNamespace("textures/entity/banner_base.png");
    private static final int FLAG_W = 45;
    private static final int FLAG_H = 90;
    private static final int CELL_W = 22;
    private static final int CELL_H = 38;

    /** What each level of the town hall opens, from level 1 (MineColonies' own rule). */
    private static final List<List<ResourceKey<BannerPattern>>> PAR_NIVEAU = List.of(
      List.of(BannerPatterns.BRICKS, BannerPatterns.FLOWER),
      List.of(BannerPatterns.SKULL, BannerPatterns.CREEPER),
      List.of(BannerPatterns.GLOBE, BannerPatterns.PIGLIN),
      List.of(BannerPatterns.MOJANG));

    private final BuildingTownHall.View townHall;
    private final List<BannerPatternLayers.Layer> couches;
    private final List<Holder<BannerPattern>> motifs = new ArrayList<>();
    /** The layer being drawn: 0 the background, up to the one after the last. */
    private int couche;
    private DyeColor couleur;

    private DrapeauScreen(final BuildingTownHall.View townHall, @Nullable final Screen parent)
    {
        super("Drapeau", townHall, parent, 400);
        this.townHall = townHall;
        final IColonyView colony = townHall.getColony();
        this.couches = new ArrayList<>(colony.getColonyFlag().layers());
        final var registre = colony.getWorld().registryAccess().registryOrThrow(Registries.BANNER_PATTERN);
        if (couches.isEmpty())
        {
            couches.add(new BannerPatternLayers.Layer(registre.getHolderOrThrow(BannerPatterns.BASE), DyeColor.WHITE));
        }
        this.couleur = couches.getFirst().color();
        final List<ResourceKey<BannerPattern>> fermes = new ArrayList<>();
        for (int niveau = Math.max(1, townHall.getBuildingLevel()); niveau <= PAR_NIVEAU.size(); niveau++)
        {
            fermes.addAll(PAR_NIVEAU.get(niveau - 1));
        }
        registre.holders().filter(motif -> !motif.is(BannerPatterns.BASE) && fermes.stream().noneMatch(motif::is)).forEach(motifs::add);
    }

    static void open(final BuildingTownHall.View townHall, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new DrapeauScreen(townHall, parent));
    }

    /** For UiShot: the n-th pattern on a new layer. */
    public static DrapeauScreen pourUiShot(final BuildingTownHall.View townHall, @Nullable final Screen parent, final int motif)
    {
        final DrapeauScreen screen = new DrapeauScreen(townHall, parent);
        screen.choisirCouche(screen.couches.size());
        screen.poser(screen.motifs.get(motif % screen.motifs.size()));
        return screen;
    }

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        // The flag on the left; the layers, the colours and the button that keeps it on the right
        graphics.renderOutline(x, y, FLAG_W + 2, FLAG_H + 2, Palette.EDGE);
        drapeau(graphics, x + 1, y + 1, FLAG_W, FLAG_H, couches);

        final int rx = x + FLAG_W + 12;
        final int rw = width - FLAG_W - 12;
        int cy = y;
        int cx = rx;
        for (int i = 0; i <= Math.min(couches.size(), MOTIFS_MAX); i++)
        {
            final int each = i;
            final String label = i == 0 ? "Fond" : i == couches.size() ? "+" : String.valueOf(i);
            final int cw = font.width(label) + 10;
            final boolean courante = i == couche;
            final boolean over = Ui.inside(mouseX, mouseY, cx, cy, cw, 14);
            Ui.plate(graphics, cx, cy, cx + cw, cy + 14, courante ? Palette.GREEN : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT, courante ? Palette.EDGE : Palette.RULE,
              courante ? Palette.GREEN_LIGHT : Palette.PAPER_LIGHT);
            graphics.drawString(font, label, cx + 5, cy + 3, courante ? Palette.GREEN_TEXT : Palette.INK, false);
            if (over && i == couches.size())
            {
                hint = "Ajouter un motif";
            }
            addHit(cx, cy, cw, 14, () -> choisirCouche(each));
            cx += cw + 2;
        }
        if (couche > 0 && couche < couches.size())
        {
            button(graphics, mouseX, mouseY, cx + 4, cy, "Retirer", Ui.ButtonStyle.SECONDARY, true, null, () -> {
                couches.remove(couche);
                choisirCouche(couche - 1);
            });
        }
        cy += 20;

        final DyeColor[] couleurs = DyeColor.values();
        final int parLigne = Math.max(8, Math.min(couleurs.length, rw / 18));
        for (int i = 0; i < couleurs.length; i++)
        {
            final DyeColor each = couleurs[i];
            final int sx = rx + i % parLigne * 18;
            final int sy = cy + i / parLigne * 18;
            final int rgb = 0xFF000000 | each.getTextureDiffuseColor();
            final boolean courante = each == couleur;
            final boolean over = Ui.inside(mouseX, mouseY, sx, sy, 16, 16);
            Ui.plate(graphics, sx, sy, sx + 16, sy + 16, rgb, courante ? Palette.SELECTED : Palette.EDGE, rgb);
            if (courante || over)
            {
                graphics.renderOutline(sx - 1, sy - 1, 18, 18, courante ? Palette.SELECTED : Palette.INK);
            }
            addHit(sx, sy, 16, 16, () -> teindre(each));
        }

        final String garder = "Garder ce drapeau";
        final int bw = buttonWidth(garder);
        final boolean change = !couches.equals(building.getColony().getColonyFlag().layers());
        button(graphics, mouseX, mouseY, rx + rw - bw, y + FLAG_H + 2 - 14, garder, Ui.ButtonStyle.PRIMARY, change, null, this::garder);
        return y + FLAG_H + 8;
    }

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        if (couche == 0)
        {
            // The background only takes a colour
            return y;
        }
        final Holder<BannerPattern> pose = couche < couches.size() ? couches.get(couche).pattern() : null;
        final int colonnes = Math.max(1, width / (CELL_W + 3));
        for (int i = 0; i < motifs.size(); i++)
        {
            final Holder<BannerPattern> motif = motifs.get(i);
            final int cx = x + i % colonnes * (CELL_W + 3);
            final int cy = y + i / colonnes * (CELL_H + 3);
            if (cy > y0 + h || cy + CELL_H < y0)
            {
                continue;
            }
            final boolean courant = pose != null && pose.equals(motif);
            final boolean over = Ui.inside(mouseX, mouseY, cx, cy, CELL_W, CELL_H);
            Ui.plate(graphics, cx, cy, cx + CELL_W, cy + CELL_H, courant ? Palette.GREEN_SOFT : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT,
              courant ? Palette.GREEN : Palette.RULE, courant ? Palette.GREEN_SOFT : Palette.PAPER_LIGHT);
            drapeau(graphics, cx + 3, cy + 3, CELL_W - 6, CELL_H - 6, List.of(new BannerPatternLayers.Layer(couches.getFirst().pattern(), DyeColor.GRAY),
              new BannerPatternLayers.Layer(motif, DyeColor.WHITE)));
            if (over)
            {
                hint = Component.translatable(motif.value().translationKey() + "." + couleur.getName()).getString();
            }
            addHit(cx, cy, CELL_W, CELL_H, () -> poser(motif));
        }
        return y + (motifs.size() + colonnes - 1) / colonnes * (CELL_H + 3);
    }

    /** The cloth and its layers, flat, each pattern in its colour. */
    private static void drapeau(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final List<BannerPatternLayers.Layer> couches)
    {
        graphics.blit(TOILE, x, y, width, height, U, V, CLOTH_W, CLOTH_H, SHEET, SHEET);
        RenderSystem.enableBlend();
        for (final BannerPatternLayers.Layer couche : couches)
        {
            final int rgb = couche.color().getTextureDiffuseColor();
            graphics.setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, 1F);
            graphics.blit(couche.pattern().value().assetId().withPath(path -> "textures/entity/banner/" + path + ".png"), x, y, width, height, U, V, CLOTH_W, CLOTH_H, SHEET, SHEET);
        }
        graphics.setColor(1F, 1F, 1F, 1F);
        RenderSystem.disableBlend();
    }

    private void choisirCouche(final int index)
    {
        couche = index;
        resetScroll();
        if (index < couches.size())
        {
            couleur = couches.get(index).color();
        }
        else if (couleur == couches.getFirst().color())
        {
            // A pattern in the background's colour would not show
            couleur = couleur == DyeColor.BLACK ? DyeColor.WHITE : DyeColor.BLACK;
        }
    }

    private void teindre(final DyeColor choisie)
    {
        couleur = choisie;
        if (couche < couches.size())
        {
            couches.set(couche, new BannerPatternLayers.Layer(couches.get(couche).pattern(), choisie));
        }
    }

    private void poser(final Holder<BannerPattern> motif)
    {
        final BannerPatternLayers.Layer posee = new BannerPatternLayers.Layer(motif, couleur);
        if (couche < couches.size())
        {
            couches.set(couche, posee);
        }
        else
        {
            couches.add(posee);
        }
    }

    private void garder()
    {
        final BannerPatternLayers.Builder drapeau = new BannerPatternLayers.Builder();
        couches.forEach(drapeau::add);
        townHall.getColony().setColonyFlag(drapeau.build());
        onClose();
    }
}
