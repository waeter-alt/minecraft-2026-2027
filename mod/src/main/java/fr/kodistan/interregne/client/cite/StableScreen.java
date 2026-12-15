package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.cite.services.Robes;
import fr.kodistan.interregne.cite.shop.ShopStatePayload;
import fr.kodistan.interregne.cite.sud.SudShops;
import fr.kodistan.interregne.client.ui.CatalogEntry;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Locale;

/**
 * The stable-master's shop: two shelves that never mix (horses, then everything else), and a horse's sheet that shows the
 * horse itself, turning slowly (or by a drag of the mouse), with its speed, jump and health against what a wild horse can
 * have. In the narrow layout the same preview and bars make a card above the buy button.
 * <p>
 * The preview is a client-side horse never added to the level. It wears the stables' coat through {@link RobeLayer} under
 * {@link #PREVIEW_ID}, an id the game never gives, and the coat is dropped on every change of horse and when the window
 * closes: on a dedicated server a client-made entity's own id could be a real horse's.
 */
public final class StableScreen extends ShopScreen
{
    /** Negative: entity ids come from a counter that starts at 1. */
    public static final int PREVIEW_ID = -5_745_438;

    /** What a wild horse can have, the ends of each bar. */
    private static final double SPEED_MIN  = 0.1125;
    private static final double SPEED_MAX  = 0.3375;
    private static final double JUMP_MIN   = 0.4;
    private static final double JUMP_MAX   = 1.0;
    private static final double HEALTH_MIN = 15;
    private static final double HEALTH_MAX = 30;
    /** The movement speed attribute to blocks per second, as the game counts it for a horse at full gallop. */
    private static final double BLOCKS_PER_SECOND = 42.16;

    private static final int ROW = 12;
    private static final int CARD_H = 44;
    private static final float START_ANGLE = 215F;
    private static final float DEGREES_PER_SECOND = 24F;
    private static final ResourceLocation HEART = ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation HEART_BACK = ResourceLocation.withDefaultNamespace("hud/heart/container");

    @Nullable
    private Horse preview;
    private int previewLine = -1;
    private float angle = START_ANGLE;
    private long lastFrame;
    private boolean still;
    private boolean dragging;
    /** The preview last drawn, for a drag that starts on it. */
    private int boxX;
    private int boxY;
    private int boxW;
    private int boxH;
    private int mouseX = Integer.MIN_VALUE;
    private int mouseY = Integer.MIN_VALUE;

    StableScreen(final ShopStatePayload state)
    {
        super(state);
    }

    /** UiShot: the horse stays at its first angle, the same at every size of the capture. */
    void holdStill()
    {
        still = true;
    }

    /** The catalogue's horse line of this article, or -1 for gear (the horses are the first lines, as the stables sell them). */
    private static int line(final CatalogEntry entry)
    {
        final int index = entry.actionId();
        return !entry.service() && index >= 0 && index < SudShops.HORSES.size() ? index : -1;
    }

    // ---------------------------------------------------------------- CatalogScreen

    @Override
    protected boolean tabAll()
    {
        return false;
    }

    @Override
    protected ItemStack tabIcon(final String category, final ItemStack first)
    {
        // Both shelves start with a saddle: the gear's tab shows a lead, so the rail of icons tells them apart
        return "Objets".equals(category) ? new ItemStack(Items.LEAD) : first;
    }

    @Override
    protected int pedestal(final GuiGraphics graphics, final int x, final int y, final int width, final CatalogEntry entry)
    {
        final int line = line(entry);
        if (line < 0)
        {
            return super.pedestal(graphics, x, y, width, entry);
        }
        final int height = Math.max(48, Math.min(70, Math.round(width * 0.6F)));
        drawPreview(graphics, x, y, width, height, line);
        return y + height + 4;
    }

    @Override
    protected int sheetExtra(final GuiGraphics graphics, final int x, final int y, final int width, final CatalogEntry entry)
    {
        final int line = line(entry);
        if (line < 0)
        {
            return y;
        }
        return stats(graphics, x, y + 1, width, SudShops.HORSES.get(line)) + 3;
    }

    @Override
    protected boolean sheetTooltip(final CatalogEntry entry)
    {
        // A horse is sold as a named saddle: that item's tooltip would only repeat the name
        return line(entry) < 0;
    }

    @Override
    protected int buyBarExtraHeight(final CatalogEntry entry, final int width)
    {
        return line(entry) < 0 ? 0 : CARD_H;
    }

    @Override
    protected void buyBarExtra(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final CatalogEntry entry)
    {
        final int line = line(entry);
        if (line < 0)
        {
            return;
        }
        final int previewW = Math.max(40, Math.min(64, width / 3));
        drawPreview(graphics, x, y + 1, previewW, height - 2, line);
        stats(graphics, x + previewW + 6, y + (height - 3 * ROW) / 2 + 1, width - previewW - 6, SudShops.HORSES.get(line));
    }

    // ---------------------------------------------------------------- preview

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        final long now = Util.getMillis();
        if (!still && !dragging && lastFrame != 0)
        {
            angle += (now - lastFrame) / 1000F * DEGREES_PER_SECOND;
        }
        lastFrame = now;
        boxW = 0;
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Nullable
    private Horse preview(final int line)
    {
        if (line == previewLine && preview != null)
        {
            return preview;
        }
        RobeLayer.forget(PREVIEW_ID);
        preview = null;
        previewLine = line;
        if (minecraft == null || minecraft.level == null)
        {
            return null;
        }
        final SudShops.HorseSpec spec = SudShops.HORSES.get(line);
        // equipSaddle only sets the saddled flag on the server: a horse of the client sets it itself
        final Horse horse = new Horse(EntityType.HORSE, minecraft.level)
        {
            {
                setFlag(4, true);
            }
        };
        horse.setId(PREVIEW_ID);
        horse.setVariant(spec.coat());
        if (SudShops.parade(spec))
        {
            horse.setBodyArmorItem(new ItemStack(Items.GOLDEN_HORSE_ARMOR));
        }
        if (line < Robes.COATS.size())
        {
            RobeLayer.receive(PREVIEW_ID, Robes.COATS.get(line));
        }
        preview = horse;
        return horse;
    }

    private void drawPreview(final GuiGraphics graphics, final int x, final int y, final int width, final int height, final int line)
    {
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_LIGHT, Palette.RULE, Palette.PAPER_LIGHT);
        boxX = x;
        boxY = y;
        boxW = width;
        boxH = height;
        final Horse horse = preview(line);
        if (horse == null)
        {
            graphics.renderItem(new ItemStack(Items.SADDLE), x + (width - 16) / 2, y + (height - 16) / 2);
            return;
        }
        // A horse from nose to tail is about 2.6 blocks long and, head up, 2.2 high
        final float scale = Math.min((width - 6) / 2.6F, (height - 4) / 2.2F);
        horse.yBodyRot = angle;
        horse.yBodyRotO = angle;
        horse.setYRot(angle);
        horse.yRotO = angle;
        horse.yHeadRot = angle;
        horse.yHeadRotO = angle;
        horse.setXRot(0);
        horse.xRotO = 0;
        // Seen a little from above
        final Quaternionf tilt = new Quaternionf().rotateX((float) Math.toRadians(-10));
        final Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        graphics.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
        graphics.pose().pushPose();
        // In front of the parchment, whose depth would otherwise cut the far half of the horse
        graphics.pose().translate(0, 0, 100);
        InventoryScreen.renderEntityInInventory(graphics, x + width / 2F, y + height / 2F, scale, new Vector3f(0, 0.95F, 0), pose, tilt, horse);
        graphics.pose().popPose();
        graphics.disableScissor();
        if (Ui.inside(mouseX, mouseY, x, y, width, height) && !dragging)
        {
            hint("Glissez pour faire tourner le cheval.");
        }
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0 && boxW > 0 && Ui.inside(mouseX, mouseY, boxX, boxY, boxW, boxH))
        {
            dragging = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY)
    {
        if (dragging)
        {
            angle -= (float) dragX * 2.5F;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void removed()
    {
        super.removed();
        RobeLayer.forget(PREVIEW_ID);
        preview = null;
        previewLine = -1;
    }

    // ---------------------------------------------------------------- stats

    /** Speed, jump and health: icon, a bar from the weakest wild horse to the strongest, the figure; returns the y below. */
    private int stats(final GuiGraphics graphics, final int x, final int y, final int width, final SudShops.HorseSpec spec)
    {
        final String speed = decimal(spec.speed() * BLOCKS_PER_SECOND) + " b/s";
        final String jump = decimal(jumpHeight(spec.jump())) + " b";
        final String health = hearts(spec.health());
        final int figureW = Math.max(font.width(speed), Math.max(font.width(jump), font.width(health)));
        int ry = y;
        ry = stat(graphics, x, ry, width, figureW, 0, (spec.speed() - SPEED_MIN) / (SPEED_MAX - SPEED_MIN), speed,
          "Vitesse : " + decimal(spec.speed() * BLOCKS_PER_SECOND) + " blocs par seconde au galop. Un cheval sauvage va de "
            + decimal(SPEED_MIN * BLOCKS_PER_SECOND) + " à " + decimal(SPEED_MAX * BLOCKS_PER_SECOND) + ".");
        ry = stat(graphics, x, ry, width, figureW, 1, (spec.jump() - JUMP_MIN) / (JUMP_MAX - JUMP_MIN), jump,
          "Saut : " + decimal(jumpHeight(spec.jump())) + " blocs de haut. Un cheval sauvage saute de " + decimal(jumpHeight(JUMP_MIN)) + " à "
            + decimal(jumpHeight(JUMP_MAX)) + ".");
        ry = stat(graphics, x, ry, width, figureW, 2, (spec.health() - HEALTH_MIN) / (HEALTH_MAX - HEALTH_MIN), health,
          "Santé : " + hearts(spec.health()) + " cœurs (" + (int) spec.health() + " points de vie). Un cheval sauvage en a de " + hearts(HEALTH_MIN) + " à "
            + hearts(HEALTH_MAX) + ".");
        return ry;
    }

    private int stat(final GuiGraphics graphics, final int x, final int y, final int width, final int figureW, final int kind, final double fraction,
      final String figure, final String tooltip)
    {
        switch (kind)
        {
            case 0 -> graphics.blit(x, y + 1, 0, 9, 9, minecraft.getMobEffectTextures().get(MobEffects.MOVEMENT_SPEED));
            case 1 -> graphics.blit(x, y + 1, 0, 9, 9, minecraft.getMobEffectTextures().get(MobEffects.JUMP));
            default -> {
                graphics.blitSprite(HEART_BACK, x, y + 1, 9, 9);
                graphics.blitSprite(HEART, x, y + 1, 9, 9);
            }
        }
        final int barX = x + 12;
        final int barW = Math.max(10, width - 12 - 4 - figureW);
        Ui.plate(graphics, barX, y + 3, barX + barW, y + 8, Palette.PAPER_DARK, Palette.RULE, Palette.PAPER_DARK);
        final int filled = (int) Math.round((barW - 2) * Math.max(0, Math.min(1, fraction)));
        if (filled > 0)
        {
            graphics.fill(barX + 1, y + 4, barX + 1 + filled, y + 7, Palette.GREEN_LIGHT);
        }
        graphics.drawString(font, figure, x + width - font.width(figure), y + 2, Palette.INK, false);
        if (Ui.inside(mouseX, mouseY, x, y, width, ROW - 1))
        {
            hint(tooltip);
        }
        return y + ROW;
    }

    /**
     * How high a horse of this jump strength clears, in blocks: the fit measured on vanilla horses (1.1 for the weakest wild
     * one, 5.3 for the strongest). Summing the upward speed tick by tick overshoots it by more than half a block.
     */
    static double jumpHeight(final double strength)
    {
        return -0.1817584952 * strength * strength * strength + 3.689713992 * strength * strength + 2.128599134 * strength - 0.343930367;
    }

    private static String decimal(final double value)
    {
        return String.format(Locale.FRANCE, "%.1f", value);
    }

    /** Health points as hearts: « 14 », « 7,5 ». */
    private static String hearts(final double health)
    {
        final double hearts = health / 2;
        return hearts == Math.rint(hearts) ? String.valueOf((int) hearts) : decimal(hearts);
    }
}
