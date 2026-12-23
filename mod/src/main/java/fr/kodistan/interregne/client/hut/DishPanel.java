package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The hover panel of a dish on the restaurant's menu: one line of icons per step (result ← ingredients) with the
 * building that makes it, then everything to bring.
 */
final class DishPanel
{
    private static final int PAD = 6;
    private static final int STEP_H = 31;
    /** The building line starts under the ingredients, clear of the result's icon and count. */
    private static final int PLACE_X = 21;

    private DishPanel()
    {
    }

    static void draw(final GuiGraphics graphics, final Font font, final int screenW, final int screenH, final int mouseX, final int mouseY,
      final ItemStack dish, final DishRecipes.Card card, final String footer)
    {
        final List<DishRecipes.Step> steps = card.steps();
        final boolean bring = steps.size() > 1;
        final Component title = dish.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.BOLD);
        final List<String> places = new ArrayList<>();
        final boolean hasFooter = footer != null && !footer.isEmpty();
        int inner = hasFooter ? Math.max(font.width(title), font.width(footer)) : font.width(title);
        for (final DishRecipes.Step step : steps)
        {
            final String place = place(step);
            places.add(place);
            inner = Math.max(inner, Math.max(19 + font.width("← ") + step.inputs().size() * 18, PLACE_X + 13 + font.width(place)));
        }
        if (steps.isEmpty())
        {
            inner = Math.max(inner, font.width("Aucun atelier : à fournir tel quel."));
        }
        final int leadW = font.width("À fournir") + 6;
        if (bring)
        {
            inner = Math.max(inner, leadW + Math.min(card.raw().size(), 8) * 18);
        }
        inner = Math.min(inner, screenW - 8 - PAD * 2);
        final int perRow = Math.max(1, (inner - leadW) / 18);
        final int rawRows = bring ? (card.raw().size() + perRow - 1) / perRow : 0;

        final int width = inner + PAD * 2;
        final int height = PAD * 2 + 12 + (steps.isEmpty() ? 11 : steps.size() * STEP_H) + (bring ? 4 + rawRows * 18 : 0) + (hasFooter ? 11 : 0);
        // Beside the pointer, on whichever side has room
        int x = mouseX + 12;
        if (x + width > screenW - 4)
        {
            x = mouseX - 12 - width;
        }
        x = Math.max(4, Math.min(x, screenW - 4 - width));
        final int y = Math.max(4, Math.min(mouseY - 12, screenH - 4 - height));

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 400);
        Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        final int left = x + PAD;
        int cy = y + PAD;
        graphics.drawString(font, font.width(title) <= inner ? title : Component.literal(Ui.fit(font, dish.getHoverName().getString(), inner)),
          left, cy, Palette.INK, false);
        cy += 12;
        if (steps.isEmpty())
        {
            graphics.drawString(font, "Aucun atelier : à fournir tel quel.", left, cy, Palette.MUTED, false);
            cy += 11;
        }
        for (int i = 0; i < steps.size(); i++)
        {
            final DishRecipes.Step step = steps.get(i);
            item(graphics, font, step.out(), left, cy);
            graphics.drawString(font, "←", left + 19, cy + 5, Palette.MUTED, false);
            int ix = left + 19 + font.width("← ");
            for (final ItemStack input : step.inputs())
            {
                item(graphics, font, input, ix, cy);
                ix += 18;
            }
            Icon.of(DishRecipes.hut(step.where())).draw(graphics, left + PLACE_X, cy + 18, 10);
            graphics.drawString(font, Ui.fit(font, places.get(i), inner - PLACE_X - 13), left + PLACE_X + 13, cy + 19, step.teach() ? Palette.MUTED : Palette.GREEN, false);
            cy += STEP_H;
        }
        if (bring)
        {
            graphics.fill(left, cy, left + inner, cy + 1, Palette.RULE);
            cy += 4;
            Ui.label(graphics, font, "À fournir", left, cy + 5);
            for (int i = 0; i < card.raw().size(); i++)
            {
                item(graphics, font, card.raw().get(i), left + leadW + (i % perRow) * 18, cy + (i / perRow) * 18);
            }
            cy += rawRows * 18;
        }
        if (hasFooter)
        {
            graphics.drawString(font, Ui.fit(font, footer, inner), left, cy + 2, Palette.MUTED, false);
        }
        graphics.pose().popPose();
    }

    private static void item(final GuiGraphics graphics, final Font font, final ItemStack stack, final int x, final int y)
    {
        Icon.of(stack).draw(graphics, x, y, 16);
        graphics.renderItemDecorations(font, stack, x, y);
    }

    private static String place(final DishRecipes.Step step)
    {
        final StringBuilder text = new StringBuilder(DishRecipes.hut(step.where()).getHoverName().getString());
        if (step.cooked())
        {
            text.append(" : cru, cuit ici");
        }
        if (step.level() > 0)
        {
            text.append(" niv. ").append(step.level());
        }
        if (step.teach())
        {
            text.append(" · à apprendre");
        }
        if (step.others() > 0)
        {
            text.append(" · +").append(step.others()).append(step.others() > 1 ? " recettes" : " recette");
        }
        return text.toString();
    }
}
