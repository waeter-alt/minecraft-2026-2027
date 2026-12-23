package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaRewards;
import fr.kodistan.interregne.client.arena.parts.AirdropRevealScreen;
import fr.kodistan.interregne.client.arena.parts.ItemBounds;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * UiShot captures of the reward wheel (retours 3, critère 16).
 * <ul>
 *   <li>{@code arene-roue}: the reveal frozen at six instants, from the start to the settled reward.</li>
 *   <li>{@code arene-roue-cases}: every reward of the crates, and a few vanilla items of each kind of rendering, in the
 *   wheel's cells on a key colour; {@code tools/controle_roue.py} measures their centring on the picture.</li>
 * </ul>
 */
public final class WheelShots
{
    private WheelShots()
    {
    }

    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if ("arene-roue".equals(spec))
        {
            instant(targets, "-1-depart", 0);
            instant(targets, "-2-elan", 6);
            instant(targets, "-3-tension", 15);
            instant(targets, "-4-verrou", 20.2);
            instant(targets, "-5-eclat", 22.5);
            instant(targets, "-6-recompense", 29);
            return true;
        }
        if (!"arene-roue-cases".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-roue-cases", 0, () -> Minecraft.getInstance().setScreen(new Cells())));
        return true;
    }

    private static void instant(final List<UiScenarios.Target> targets, final String suffix, final double ticks)
    {
        targets.add(new UiScenarios.Target("arene-roue" + suffix, 0, () -> Minecraft.getInstance().setScreen(
          AirdropRevealScreen.frozenAt(ArenaRewards.get("banniere"), List.of(ArenaRewards.get("batte"), ArenaRewards.get("banniere")), ticks))));
    }

    /** One cell for each item, drawn as the wheel draws them. */
    private static final class Cells extends Screen
    {
        private static final int KEY = 0xFFFF00FF;
        private static final int COLUMNS = 4;
        private static final int GAP = 10;

        private final List<ItemStack> items = new ArrayList<>();

        Cells()
        {
            super(Component.literal("arene-roue-cases"));
            ArenaRewards.ids().forEach(id -> items.add(ArenaRewards.get(id)));
            // Sprite, custom renderer, long flat model, block
            for (final var item : List.of(Items.IRON_SWORD, Items.SHIELD, Items.GOLDEN_APPLE, Items.STONE_STAIRS))
            {
                items.add(new ItemStack(item));
            }
        }

        @Override
        public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
            graphics.fill(0, 0, width, height, 0xFF202028);
            final int cell = AirdropRevealScreen.CELL;
            final int columns = Math.min(COLUMNS, items.size());
            final int rows = (items.size() + columns - 1) / columns;
            final int left = (width - columns * (cell + GAP) + GAP) / 2;
            final int top = (height - rows * (cell + GAP) + GAP) / 2;
            for (int i = 0; i < items.size(); i++)
            {
                final int x = left + i % columns * (cell + GAP);
                final int y = top + i / columns * (cell + GAP);
                graphics.fill(x, y, x + cell, y + cell, KEY);
                ItemBounds.draw(graphics, items.get(i), x + cell / 2F, y + cell / 2F, AirdropRevealScreen.ITEM_BOX);
            }
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }
    }
}
