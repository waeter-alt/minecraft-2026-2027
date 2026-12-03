package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.ScrollGrid;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.ArenaKitChoicePayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The kit menu (mod/docs/mode-pvp.md, 4.2), opened by the counter clerk or by the respawn screen's button: a card per
 * kit, its class icon, name and main items, and its button with the price inside (purple Influence star and figure;
 * green when payable, grey with « have/cost » in red otherwise). The time left to choose shows at the top: the respawn
 * countdown, or the counter window. The server decides everything and answers with the menu's new content.
 */
public final class ArenaKitScreen extends ParchmentScreen
{
    private static final int GAP = 4;
    private static final int MIN_CARD = 112;
    private static final int CARD_H = 61;
    private static final int ITEM = 17;
    private static final int STAR = 9;

    private ArenaKitsPayload state;
    private long receivedAt;
    private final boolean demo;
    private final ScrollGrid grid = new ScrollGrid(3, GAP);

    ArenaKitScreen(final ArenaKitsPayload state, final long receivedAt, @Nullable final Screen parent, final boolean demo)
    {
        super(Component.translatable("interregne.arena.kits.title"), parent);
        this.state = state;
        this.receivedAt = receivedAt;
        this.demo = demo;
    }

    public ArenaKitsPayload.Context context()
    {
        return state.context();
    }

    /** The menu as the server sent it ({@code receivedAt}: when it arrived, for the countdown). */
    public static void open(final ArenaKitsPayload state, final long receivedAt, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new ArenaKitScreen(state, receivedAt, parent, false));
    }

    /** The server's answer to a choice, or a fresh content: same screen, new figures. */
    public static void refresh(final ArenaKitScreen screen, final ArenaKitsPayload state)
    {
        screen.state = state;
        screen.receivedAt = Util.getMillis();
    }

    // The demo's countdowns stand still, so that a capture reads the same from one frame to the next
    private int ticksLeft()
    {
        if (demo)
        {
            return state.windowTicks();
        }
        return (int) Math.max(0, state.windowTicks() - (Util.getMillis() - receivedAt) / 50);
    }

    private int cooldownLeft()
    {
        if (demo)
        {
            return state.cooldownTicks();
        }
        return (int) Math.max(0, state.cooldownTicks() - (Util.getMillis() - receivedAt) / 50);
    }

    @Override
    protected boolean showWallet()
    {
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Layout

    private int statusLines()
    {
        return state.context() == ArenaKitsPayload.Context.VENDOR && cooldownLeft() > 0 ? 2 : 1;
    }

    private void layoutGrid()
    {
        final int width = w - 16 - 4;
        grid.setColumns(Mth.clamp((width + GAP) / (MIN_CARD + GAP), 1, 4));
        grid.layout(x0 + 8, y0 + HEADER + 4 + statusLines() * 11 + 2, width, y0 + h - 6, CARD_H);
        grid.clamp(state.kits().size());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Drawing

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        drawBalance(graphics);
        int y = y0 + HEADER + 4;
        final int seconds = (ticksLeft() + 19) / 20;
        final Component status = state.context() == ArenaKitsPayload.Context.RESPAWN
          ? Component.translatable("interregne.arena.kits.respawn_in", seconds)
          : Component.translatable("interregne.arena.kits.window", seconds);
        graphics.drawString(font, fit(status.getString(), w - 16), x0 + 8, y, seconds <= 3 ? Palette.RED : Palette.INK, false);
        if (statusLines() == 2)
        {
            y += 11;
            final String cooldown = Component.translatable("interregne.arena.kits.cooldown", (cooldownLeft() + 19) / 20).getString();
            graphics.drawString(font, fit(cooldown, w - 16), x0 + 8, y, Palette.RED, false);
        }

        layoutGrid();
        final List<ArenaKitsPayload.Kit> kits = state.kits();
        Runnable tooltip = null;
        for (int i = grid.first(); i < grid.end(kits.size()); i++)
        {
            final Runnable hint = drawCard(graphics, kits.get(i), grid.x(i), grid.y(i), grid.cardWidth(), mouseX, mouseY);
            if (hint != null)
            {
                tooltip = hint;
            }
        }
        grid.renderScrollbar(graphics, kits.size(), 2);
        if (tooltip != null)
        {
            tooltip.run();
        }
    }

    /** « ★ 45 » at the right of the header: the Influence the kits are paid with. */
    private void drawBalance(final GuiGraphics graphics)
    {
        final String balance = Wallet.format(state.balance());
        final int right = x0 + w - 19;
        final int left = right - STAR - 2 - font.width(balance);
        Ui.influence(graphics, left, y0 + 6, STAR);
        graphics.drawString(font, balance, left + STAR + 2, y0 + 7, Palette.INK, false);
    }

    /** @return the tooltip to draw over everything, null when none */
    @Nullable
    private Runnable drawCard(final GuiGraphics graphics, final ArenaKitsPayload.Kit kit, final int x, final int y, final int width, final int mouseX,
      final int mouseY)
    {
        final boolean equipped = kit.id().equals(state.current());
        final boolean owned = state.owned().contains(kit.id()) || kit.price() == 0;
        final boolean hover = Ui.inside(mouseX, mouseY, x, y, width, CARD_H);
        Ui.card(graphics, x, y, width, CARD_H, equipped, hover, false);

        graphics.renderItem(kit.icon(), x + 4, y + 4);
        final String[] name = twoLines(kit.name(), width - 26);
        if (name[1].isEmpty())
        {
            graphics.drawString(font, name[0], x + 23, y + 8, Palette.INK, false);
        }
        else
        {
            graphics.drawString(font, name[0], x + 23, y + 4, Palette.INK, false);
            graphics.drawString(font, name[1], x + 23, y + 13, Palette.INK, false);
        }

        Runnable tooltip = null;
        final int fits = Math.min(kit.items().size(), (width - 8 + 1) / ITEM);
        for (int i = 0; i < fits; i++)
        {
            final ItemStack stack = kit.items().get(i);
            final int ix = x + 4 + i * ITEM;
            final int iy = y + 22;
            graphics.renderItem(stack, ix, iy);
            graphics.renderItemDecorations(font, stack, ix, iy);
            if (Ui.inside(mouseX, mouseY, ix, iy, 16, 16))
            {
                tooltip = () -> graphics.renderTooltip(font, stack, mouseX, mouseY);
            }
        }

        final int bx = x + 4;
        final int by = y + CARD_H - 4 - Ui.BUTTON_H;
        final int bw = width - 8;
        final String why = refusal(kit, equipped, owned);
        final boolean overButton = Ui.inside(mouseX, mouseY, bx, by, bw, Ui.BUTTON_H);
        if (equipped)
        {
            Ui.button(graphics, font, bx, by, bw, Ui.BUTTON_H, fit(Component.translatable("interregne.arena.kits.equipped").getString(), bw - 6),
              Ui.ButtonStyle.PRIMARY, false, overButton);
        }
        else if (owned)
        {
            // Already paid for this session (or free): the button says so, a click takes it without paying
            final String label = kit.price() == 0 ? "interregne.arena.kits.free" : "interregne.arena.kits.owned";
            Ui.button(graphics, font, bx, by, bw, Ui.BUTTON_H, fit(Component.translatable(label).getString(), bw - 6),
              Ui.ButtonStyle.PRIMARY, why == null, overButton);
        }
        else
        {
            priceButton(graphics, bx, by, bw, kit.price(), why == null, overButton);
        }
        if (overButton && why != null && !equipped)
        {
            tooltip = () -> graphics.renderTooltip(font, font.split(Component.literal(why), 200), mouseX, mouseY);
        }
        return tooltip;
    }

    /** The kit's name on one or two lines cut at a word, the second shortened with « … » when still too long. */
    private String[] twoLines(final String text, final int max)
    {
        if (font.width(text) <= max)
        {
            return new String[] {text, ""};
        }
        final String[] words = text.split(" ");
        String first = words[0];
        int i = 1;
        while (i < words.length && font.width(first + " " + words[i]) <= max)
        {
            first += " " + words[i++];
        }
        if (font.width(first) > max)
        {
            return new String[] {fit(text, max), ""};
        }
        return new String[] {first, fit(String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length)), max)};
    }

    /** Why the card's button does nothing now, null when it can be pressed. */
    @Nullable
    private String refusal(final ArenaKitsPayload.Kit kit, final boolean equipped, final boolean owned)
    {
        if (equipped)
        {
            return "";
        }
        if (ticksLeft() <= 0)
        {
            return Component.translatable(state.context() == ArenaKitsPayload.Context.RESPAWN ? "interregne.arena.kit.refused.alive"
              : "interregne.arena.kit.refused.window").getString();
        }
        if (state.context() == ArenaKitsPayload.Context.VENDOR && cooldownLeft() > 0)
        {
            return Component.translatable("interregne.arena.kit.refused.cooldown", (cooldownLeft() + 19) / 20).getString();
        }
        if (!owned && state.balance() < kit.price())
        {
            return Component.translatable("interregne.arena.kit.refused.influence", Wallet.format(state.balance()), Wallet.format(kit.price())).getString();
        }
        return null;
    }

    /**
     * « Acheter ★ 30 », green when payable; grey with « 12/30 » in red when not. Shrinks to fit: the balance goes first,
     * then the verb; the figure always stays.
     */
    private void priceButton(final GuiGraphics graphics, final int x, final int y, final int width, final int price, final boolean enabled,
      final boolean hover)
    {
        final boolean payable = state.balance() >= price;
        final String verb0 = Component.translatable("interregne.arena.kits.buy").getString();
        Ui.button(graphics, font, x, y, width, Ui.BUTTON_H, "", Ui.ButtonStyle.PRIMARY, enabled, hover);
        String verb = verb0;
        String figure = payable ? Wallet.format(price) : Wallet.format(state.balance()) + "/" + Wallet.format(price);
        while (bold(verb) + (verb.isEmpty() ? 0 : 6) + STAR + 2 + bold(figure) > width - 8)
        {
            if (!payable && figure.contains("/"))
            {
                figure = Wallet.format(price);
            }
            else if (!verb.isEmpty())
            {
                verb = "";
            }
            else
            {
                break;
            }
        }
        final int total = (verb.isEmpty() ? 0 : bold(verb) + 6) + STAR + 2 + bold(figure);
        int cx = x + (width - total) / 2;
        final int textY = y + (Ui.BUTTON_H - 8) / 2;
        if (!verb.isEmpty())
        {
            graphics.drawString(font, Component.literal(verb).withStyle(ChatFormatting.BOLD), cx, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
            cx += bold(verb) + 6;
        }
        Ui.influence(graphics, cx, y + (Ui.BUTTON_H - STAR) / 2, STAR);
        cx += STAR + 2;
        graphics.drawString(font, Component.literal(figure).withStyle(ChatFormatting.BOLD), cx, textY,
          payable ? (enabled ? Palette.GREEN_TEXT : Palette.INK) : Palette.RED, false);
    }

    private int bold(final String text)
    {
        return font.width(Component.literal(text).withStyle(ChatFormatting.BOLD));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Input

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        layoutGrid();
        final List<ArenaKitsPayload.Kit> kits = state.kits();
        final int index = grid.hit(mouseX, mouseY, kits.size());
        if (index < 0)
        {
            return false;
        }
        final ArenaKitsPayload.Kit kit = kits.get(index);
        final int bx = grid.x(index) + 4;
        final int by = grid.y(index) + CARD_H - 4 - Ui.BUTTON_H;
        final boolean equipped = kit.id().equals(state.current());
        final boolean owned = state.owned().contains(kit.id()) || kit.price() == 0;
        if (!Ui.inside(mouseX, mouseY, bx, by, grid.cardWidth() - 8, Ui.BUTTON_H) || refusal(kit, equipped, owned) != null)
        {
            return true;
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
        if (!demo)
        {
            PacketDistributor.sendToServer(new ArenaKitChoicePayload(kit.id(), state.context()));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        grid.scroll(scrollY);
        return true;
    }

    @Override
    public void tick()
    {
        super.tick();
        if (demo)
        {
            return;
        }
        // Back alive: the respawn closed the death screens; the counter window over: nothing left to choose
        if (state.context() == ArenaKitsPayload.Context.RESPAWN ? !ArenaDeathCamera.active() : ticksLeft() <= 0)
        {
            minecraft.setScreen(null);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // UiShot

    /**
     * A menu with fake figures, nothing sent: the counter with enough Influence for most kits, or a poor player
     * (12 Influence, a long kit name), or the respawn menu.
     */
    public static void openDemo(final ArenaKitsPayload.Context context, final boolean poor, @Nullable final Screen parent)
    {
        final List<ArenaKitsPayload.Kit> kits = new ArrayList<>();
        kits.add(demoKit("base", "Base", 0, false, "minecraft:iron_sword", "minecraft:iron_sword", "minecraft:bow", "minecraft:leather_chestplate",
          "minecraft:bread", "minecraft:arrow"));
        kits.add(demoKit("mage_feu", "Mage de feu", 30, false, "wizards:staff_fire", "wizards:staff_fire", "spell_engine:spell_book", "wizards:fire_robe_chest",
          "minecraft:bread", "runes:fire_stone"));
        kits.add(demoKit("mage_givre", "Mage de givre", 30, false, "wizards:staff_frost", "wizards:staff_frost", "spell_engine:spell_book", "wizards:frost_robe_chest",
          "minecraft:bread", "runes:frost_stone"));
        kits.add(demoKit("paladin", "Paladin", 30, false, "paladins:iron_mace", "paladins:iron_mace", "paladins:iron_kite_shield",
          "paladins:paladin_armor_chest", "runes:healing_stone"));
        kits.add(demoKit("archere", "Archère", 30, false, "archers:composite_longbow", "archers:composite_longbow", "minecraft:iron_sword",
          "archers:archer_armor_chest", "minecraft:arrow"));
        kits.add(demoKit("voleur", "Voleur", 30, true, "rogues:iron_dagger", "rogues:iron_dagger", "rogues:iron_dagger", "rogues:rogue_armor_chest",
          "minecraft:bread"));
        kits.add(demoKit("guerrier", "Guerrier", 30, true, "rogues:iron_double_axe", "rogues:iron_double_axe", "spell_engine:spell_book", "rogues:warrior_armor_chest",
          "minecraft:bread"));
        kits.add(demoKit("elementaliste", poor ? "Élémentaliste des Abysses insondables" : "Élémentaliste", 60, false,
          "elemental_wizards_rpg:staff_aqua", "elemental_wizards_rpg:staff_aqua", "elemental_wizards_rpg:ocean_robe_chest",
          "jewelry:sapphire_ring", "jewelry:sapphire_necklace", "mrpg_lib:aqua_stone"));
        final boolean respawn = context == ArenaKitsPayload.Context.RESPAWN;
        final ArenaKitsPayload state = new ArenaKitsPayload(kits, poor ? List.of("base") : List.of("base", "mage_feu"), poor ? "base" : "mage_feu",
          poor ? 12 : 45, context, respawn ? 52 : 11 * 20, 0);
        Minecraft.getInstance().setScreen(new ArenaKitScreen(state, Util.getMillis(), parent, true));
    }

    private static ArenaKitsPayload.Kit demoKit(final String id, final String name, final int price, final boolean recharge, final String icon,
      final String... items)
    {
        final List<ItemStack> stacks = new ArrayList<>();
        for (final String item : items)
        {
            final ItemStack stack = new ItemStack(item(item));
            if (item.endsWith("_stone") || item.endsWith("arrow"))
            {
                stack.setCount(20);
            }
            else if (item.endsWith("bread"))
            {
                stack.setCount(4);
            }
            stacks.add(stack);
        }
        return new ArenaKitsPayload.Kit(id, name, new ItemStack(item(icon)), price, stacks, recharge);
    }

    /** The RPG items when their mods are there, a vanilla stand-in otherwise. */
    private static Item item(final String id)
    {
        final Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        return item == Items.AIR ? Items.BARRIER : item;
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }
}
