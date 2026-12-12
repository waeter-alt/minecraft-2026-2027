package fr.kodistan.interregne.client.ui;

import fr.kodistan.interregne.client.rarete.RareteTooltip;
import fr.kodistan.interregne.rarete.Rarete;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The parts of an article's sheet in a {@link CatalogScreen}: the pedestal with its rarity tag, the name in its
 * rarity's colour, the item's real tooltip (what the game itself says of it, on a dark plate so its colours read), and
 * the gap with what the player wears in that slot, read from the real attribute modifiers: no statistic is made up.
 */
public final class ItemSheet
{
    private static final int TIP_BG   = 0xF0100010;
    private static final int TIP_EDGE = 0xFF3A1C6E;
    private static final int GOOD     = 0xFF1F7A12;

    private ItemSheet()
    {
    }

    /**
     * The rarity tag and the stock above a raised plate holding the item, scale times its size; returns the y below.
     */
    public static int pedestal(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final ItemStack stack, final Rarete rarete,
      final String stock, final boolean stockBad, final int scale)
    {
        final int tagW = font.width(rarete.libelle()) + 8;
        final int tagFill = rarete.aCadre() ? 0xFF000000 | rarete.cadre() : Palette.PAPER_LIGHT;
        Ui.plate(graphics, x, y, x + tagW, y + 11, tagFill, rarete.aCadre() ? Palette.EDGE : Palette.RULE, tagFill);
        graphics.drawString(font, rarete.libelle(), x + 4, y + 2, rarete.aCadre() ? Palette.WHITE : Palette.INK, false);
        if (!stock.isEmpty() && tagW + 4 + font.width(stock) <= width)
        {
            graphics.drawString(font, stock, x + width - font.width(stock), y + 2, stockBad ? Palette.RED : Palette.MUTED, false);
        }
        final int boxY = y + 14;
        final int size = 16 * scale;
        final int boxH = size + 6;
        final int halo = rarete.aCadre() ? 0x40000000 | rarete.cadre() : 0x30000000 | (Palette.RULE & 0xFFFFFF);
        Ui.plate(graphics, x, boxY, x + width, boxY + boxH, Palette.PAPER_LIGHT, rarete.aCadre() ? 0xFF000000 | rarete.cadre() : Palette.RULE, Palette.PAPER_LIGHT);
        final int cx = x + width / 2;
        final int cy = boxY + boxH / 2;
        graphics.fill(cx - size / 2 - 2, cy - size / 2 + 2, cx + size / 2 + 2, cy + size / 2 - 2, halo);
        graphics.fill(cx - size / 2 + 2, cy - size / 2 - 2, cx + size / 2 - 2, cy + size / 2 + 2, halo);
        graphics.pose().pushPose();
        graphics.pose().translate(cx - size / 2F, cy - size / 2F, 0);
        graphics.pose().scale(scale, scale, 1);
        // One of it: the count over a magnified item only hides it, the sheet says how many
        final ItemStack one = stack.copyWithCount(1);
        graphics.renderItem(one, 0, 0);
        graphics.renderItemDecorations(font, one, 0, 0);
        graphics.pose().popPose();
        return boxY + boxH + 4;
    }

    /**
     * Text wrapped to the width, never cut; returns the y below.
     */
    public static int wrapped(final GuiGraphics graphics, final Font font, final Component text, final int x, final int y, final int width, final int color)
    {
        int ty = y;
        for (final FormattedCharSequence line : font.split(text, width))
        {
            graphics.drawString(font, line, x, ty, color, false);
            ty += 10;
        }
        return ty;
    }

    public static int wrappedHeight(final Font font, final Component text, final int width)
    {
        return font.split(text, width).size() * 10;
    }

    /**
     * What the game says of the item when hovered, without its name (the sheet shows it already) and without the rarity
     * line (the tag shows it already). « Abîmé » stays: it tells something the tag does not.
     */
    public static List<Component> realTooltip(final ItemStack stack, final Rarete rarete)
    {
        final Minecraft mc = Minecraft.getInstance();
        final List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(mc, stack));
        if (!lines.isEmpty())
        {
            lines.removeFirst();
        }
        final Component rarity = RareteTooltip.ligne(rarete);
        lines.removeIf(rarity::equals);
        // Blank lines at either end (vanilla's spacer before the attribute list): the dark plate has its own margins
        while (!lines.isEmpty() && lines.getFirst().getString().isBlank())
        {
            lines.removeFirst();
        }
        while (!lines.isEmpty() && lines.getLast().getString().isBlank())
        {
            lines.removeLast();
        }
        return lines;
    }

    /**
     * The tooltip lines on a dark plate, their own colours kept; returns the y below (y itself when there is none).
     */
    public static int tooltipBlock(final GuiGraphics graphics, final Font font, final int x, final int y, final int width, final List<Component> lines)
    {
        if (lines.isEmpty())
        {
            return y;
        }
        final List<FormattedCharSequence> split = new ArrayList<>();
        for (final Component line : lines)
        {
            if (line.getString().isBlank())
            {
                split.add(FormattedCharSequence.EMPTY);
                continue;
            }
            split.addAll(font.split(line, width - 8));
        }
        final int height = split.size() * 10 + 5;
        graphics.fill(x, y, x + width, y + height, TIP_BG);
        graphics.renderOutline(x, y, width, height, TIP_EDGE);
        int ty = y + 3;
        for (final FormattedCharSequence line : split)
        {
            graphics.drawString(font, line, x + 4, ty, 0xFFAAAAAA, true);
            ty += 10;
        }
        return y + height + 4;
    }

    public static int tooltipHeight(final Font font, final int width, final List<Component> lines)
    {
        if (lines.isEmpty())
        {
            return 0;
        }
        int count = 0;
        for (final Component line : lines)
        {
            count += line.getString().isBlank() ? 1 : font.split(line, width - 8).size();
        }
        return count * 10 + 9;
    }

    /**
     * The gap with what the player wears where the item goes (main hand for a weapon or a tool): one line per attribute
     * that changes, green when it is better, red when worse, read from the real modifiers of both items. Empty when the
     * item has none (food, blocks…). The first line names what it is compared with.
     */
    public static List<Component> delta(final ItemStack offer)
    {
        final Player player = Minecraft.getInstance().player;
        if (player == null || offer.isEmpty())
        {
            return List.of();
        }
        final EquipmentSlot slot = player.getEquipmentSlotForItem(offer);
        final Map<String, Sum> sums = new LinkedHashMap<>();
        offer.forEachModifier(slot, (attribute, modifier) -> add(sums, attribute, modifier, 1));
        if (sums.isEmpty())
        {
            return List.of();
        }
        final ItemStack worn = player.getItemBySlot(slot);
        if (!worn.isEmpty())
        {
            worn.forEachModifier(slot, (attribute, modifier) -> add(sums, attribute, modifier, -1));
        }
        final List<Component> lines = new ArrayList<>();
        lines.add(worn.isEmpty() ? Component.literal("Par rapport à : rien de porté").withColor(Palette.MUTED)
          : Component.literal("Par rapport à : ").append(worn.getHoverName()).withColor(Palette.MUTED));
        for (final Sum sum : sums.values())
        {
            if (Math.abs(sum.value) < 1e-6)
            {
                continue;
            }
            final ChatFormatting style = sum.attribute.value().getStyle(sum.value > 0);
            final int color = style == ChatFormatting.BLUE ? GOOD : style == ChatFormatting.RED ? Palette.RED : Palette.MUTED;
            final String figure = sum.operation == AttributeModifier.Operation.ADD_VALUE ? number(sum.value) : number(sum.value * 100) + " %";
            lines.add(Component.literal((sum.value > 0 ? "+" : "−") + figure + " ").append(Component.translatable(sum.attribute.value().getDescriptionId())).withColor(color));
        }
        if (lines.size() == 1)
        {
            lines.add(Component.literal("Aucun écart").withColor(Palette.MUTED));
        }
        return lines;
    }

    private static final class Sum
    {
        private final Holder<Attribute> attribute;
        private final AttributeModifier.Operation operation;
        private double value;

        private Sum(final Holder<Attribute> attribute, final AttributeModifier.Operation operation)
        {
            this.attribute = attribute;
            this.operation = operation;
        }
    }

    private static void add(final Map<String, Sum> sums, final Holder<Attribute> attribute, final AttributeModifier modifier, final int sign)
    {
        final String key = attribute.getRegisteredName() + "|" + modifier.operation().name();
        sums.computeIfAbsent(key, k -> new Sum(attribute, modifier.operation())).value += sign * modifier.amount();
    }

    private static String number(final double value)
    {
        final double abs = Math.abs(value);
        return abs == Math.rint(abs) ? String.valueOf((long) abs) : String.format(Locale.FRANCE, "%.1f", abs);
    }
}
