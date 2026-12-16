package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.ScrollGrid;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.ArenaKitChoicePayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.network.ArenaLeavePayload;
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
import net.minecraft.util.FormattedCharSequence;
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
 * <p>
 * At the counter, « Quitter l'arène » sits at the right of that line: the way out for a player who does not know
 * /arene quitter, under the same rule (grey with the seconds left while a recent hit forbids it).
 */
public final class ArenaKitScreen extends ParchmentScreen
{
    private static final int GAP = 4;
    private static final int MIN_CARD = 112;
    private static final int ITEM = 17;
    private static final int STAR = 9;
    private static final int LEAVE_H = 14;

    private ArenaKitsPayload state;
    private long receivedAt;
    private final boolean demo;
    private final ScrollGrid grid = new ScrollGrid(3, GAP);
    // Laid out each frame: the compact card (no class icon, tighter margins) when the full one would hide a row
    private boolean compact;
    private int cardH;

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

    /** -1 when the menu has no « Quitter l'arène », else the ticks before it may be pressed. */
    private int leaveLeft()
    {
        if (state.leaveTicks() < 0 || demo)
        {
            return state.leaveTicks();
        }
        return (int) Math.max(0, state.leaveTicks() - (Util.getMillis() - receivedAt) / 50);
    }

    // Literal, like the refusal shown in its tooltip (ArenaKitsPayload.leaveLocked), which the server sends in the chat too
    private static final String LEAVE = "Quitter l'arène";
    private static final String LEAVE_HINT = "Rends ton kit d'arène : ton inventaire t'est rendu et tu retournes d'où tu es venu.";

    private static String leaveLabel()
    {
        return LEAVE;
    }

    /** x, y, width of « Quitter l'arène » on the status line, null when the menu has none. */
    @Nullable
    private int[] leaveButton()
    {
        if (leaveLeft() < 0)
        {
            return null;
        }
        final int bw = Math.min(font.width(leaveLabel()) + 14, (w - 16) / 2);
        return new int[] {x0 + w - 8 - bw, y0 + HEADER + 2, bw};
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
        final int columns = Mth.clamp((width + GAP) / (MIN_CARD + GAP), 1, 4);
        grid.setColumns(columns);
        final int top = y0 + HEADER + 4 + statusLines() * 11 + 2;
        final int bottom = y0 + h - 6;
        final int cardW = (width - (columns - 1) * GAP) / columns;
        final int rows = (state.kits().size() + columns - 1) / columns;
        compact = false;
        cardH = tallestCard(cardW);
        if (rows * (cardH + GAP) - GAP > bottom - top)
        {
            compact = true;
            cardH = tallestCard(cardW);
        }
        grid.layout(x0 + 8, top, width, bottom, cardH);
        grid.clamp(state.kits().size());
    }

    private int nameWidth(final int cardW)
    {
        return compact ? cardW - 8 : cardW - 26;
    }

    /** The kit's name wrapped on as many lines as it needs: never cut. */
    private List<FormattedCharSequence> nameLines(final String name, final int cardW)
    {
        return font.split(Component.literal(name), Math.max(20, nameWidth(cardW)));
    }

    /** Where the row of items starts, from the card's top: under the icon, or under a name taller than it. */
    private int itemsTop(final int lines)
    {
        return compact ? 3 + lines * 9 + 1 : 4 + Math.max(18, lines * 9);
    }

    private int buttonTop(final int lines)
    {
        return itemsTop(lines) + ITEM;
    }

    private int pad()
    {
        return compact ? 3 : 4;
    }

    // A compact card's button is lower, so that three rows still fit at 854x480 with a two-line name
    private int buttonH()
    {
        return compact ? 14 : Ui.BUTTON_H;
    }

    // Every card at the height of the one with the longest name, so the grid stays a grid
    private int tallestCard(final int cardW)
    {
        int lines = 1;
        for (final ArenaKitsPayload.Kit kit : state.kits())
        {
            lines = Math.max(lines, nameLines(kit.name(), cardW).size());
        }
        return buttonTop(lines) + buttonH() + pad();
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
        final int[] leave = leaveButton();
        final int statusW = leave == null ? w - 16 : leave[0] - 6 - (x0 + 8);
        graphics.drawString(font, fit(status.getString(), statusW), x0 + 8, y, seconds <= 3 ? Palette.RED : Palette.INK, false);
        Runnable leaveHint = null;
        if (leave != null)
        {
            final int locked = leaveLeft();
            final boolean over = Ui.inside(mouseX, mouseY, leave[0], leave[1], leave[2], LEAVE_H);
            Ui.button(graphics, font, leave[0], leave[1], leave[2], LEAVE_H, fit(leaveLabel(), leave[2] - 6), Ui.ButtonStyle.DANGER, locked == 0, over);
            if (over)
            {
                final String hint = locked == 0 ? LEAVE_HINT
                  : ArenaKitsPayload.leaveLocked((locked + 19) / 20);
                leaveHint = () -> graphics.renderTooltip(font, font.split(Component.literal(hint), 200), mouseX, mouseY);
            }
        }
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
        else if (leaveHint != null)
        {
            leaveHint.run();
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
        final boolean hover = Ui.inside(mouseX, mouseY, x, y, width, cardH);
        Ui.card(graphics, x, y, width, cardH, equipped, hover, false);

        final List<FormattedCharSequence> name = nameLines(kit.name(), width);
        final int nameX = compact ? x + 4 : x + 23;
        int nameY = compact ? y + 3 : (name.size() == 1 ? y + 8 : y + 4);
        if (!compact)
        {
            graphics.renderItem(kit.icon(), x + 4, y + 4);
        }
        for (final FormattedCharSequence line : name)
        {
            graphics.drawString(font, line, nameX, nameY, Palette.INK, false);
            nameY += 9;
        }

        Runnable tooltip = null;
        final int fits = Math.min(kit.items().size(), (width - 8 + 1) / ITEM);
        final int iy = y + itemsTop(name.size());
        for (int i = 0; i < fits; i++)
        {
            final ItemStack stack = kit.items().get(i);
            final int ix = x + 4 + i * ITEM;
            graphics.renderItem(stack, ix, iy);
            graphics.renderItemDecorations(font, stack, ix, iy);
            if (Ui.inside(mouseX, mouseY, ix, iy, 16, 16))
            {
                tooltip = () -> graphics.renderTooltip(font, stack, mouseX, mouseY);
            }
        }

        final int bx = x + 4;
        final int by = y + cardH - pad() - buttonH();
        final int bw = width - 8;
        final String why = refusal(kit, equipped, owned);
        final boolean overButton = Ui.inside(mouseX, mouseY, bx, by, bw, buttonH());
        if (equipped)
        {
            Ui.button(graphics, font, bx, by, bw, buttonH(), fit(Component.translatable("interregne.arena.kits.equipped").getString(), bw - 6),
              Ui.ButtonStyle.PRIMARY, false, overButton);
        }
        else if (owned)
        {
            // Already paid for this session (or free): the button says so, a click takes it without paying
            final String label = kit.price() == 0 ? "interregne.arena.kits.free" : "interregne.arena.kits.owned";
            Ui.button(graphics, font, bx, by, bw, buttonH(), fit(Component.translatable(label).getString(), bw - 6),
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
        Ui.button(graphics, font, x, y, width, buttonH(), "", Ui.ButtonStyle.PRIMARY, enabled, hover);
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
        final int textY = y + (buttonH() - 8) / 2;
        if (!verb.isEmpty())
        {
            graphics.drawString(font, Component.literal(verb).withStyle(ChatFormatting.BOLD), cx, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
            cx += bold(verb) + 6;
        }
        Ui.influence(graphics, cx, y + (buttonH() - STAR) / 2, STAR);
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
        final int[] leave = leaveButton();
        if (leave != null && Ui.inside(mouseX, mouseY, leave[0], leave[1], leave[2], LEAVE_H))
        {
            if (leaveLeft() == 0)
            {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
                if (!demo)
                {
                    // The server says in the chat if it refuses after all (a hit in between); out, the screen has nothing left to show
                    PacketDistributor.sendToServer(new ArenaLeavePayload());
                    minecraft.setScreen(null);
                }
            }
            return true;
        }
        layoutGrid();
        final List<ArenaKitsPayload.Kit> kits = state.kits();
        final int index = grid.hit(mouseX, mouseY, kits.size());
        if (index < 0)
        {
            return false;
        }
        final ArenaKitsPayload.Kit kit = kits.get(index);
        final int bx = grid.x(index) + 4;
        final int by = grid.y(index) + cardH - pad() - buttonH();
        final boolean equipped = kit.id().equals(state.current());
        final boolean owned = state.owned().contains(kit.id()) || kit.price() == 0;
        if (!Ui.inside(mouseX, mouseY, bx, by, grid.cardWidth() - 8, buttonH()) || refusal(kit, equipped, owned) != null)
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
     * A menu with fake figures, nothing sent: the counter with enough Influence for most kits (« Quitter l'arène »
     * allowed), or a poor player (12 Influence, a long kit name, just hit: « Quitter l'arène » grey for 7 s), or the
     * respawn menu (no « Quitter l'arène »).
     */
    public static void openDemo(final ArenaKitsPayload.Context context, final boolean poor, @Nullable final Screen parent)
    {
        final List<ArenaKitsPayload.Kit> kits = new ArrayList<>();
        kits.add(demoKit("base", "Base", 0, "minecraft:iron_sword", "minecraft:iron_sword", "minecraft:bow", "minecraft:leather_chestplate"));
        kits.add(demoKit("mage_feu", "Mage de feu", 30, "wizards:staff_fire", "wizards:staff_fire", "spell_engine:spell_book", "wizards:fire_robe_chest"));
        kits.add(demoKit("mage_givre", "Mage de givre", 30, "wizards:staff_frost", "wizards:staff_frost", "spell_engine:spell_book", "wizards:frost_robe_chest"));
        kits.add(demoKit("paladin", "Paladin", 30, "paladins:iron_mace", "paladins:iron_mace", "paladins:iron_kite_shield",
          "paladins:paladin_armor_chest"));
        kits.add(demoKit("archere", "Archère", 30, "archers:composite_longbow", "archers:composite_longbow", "minecraft:iron_sword",
          "archers:archer_armor_chest"));
        kits.add(demoKit("voleur", "Voleur", 30, "rogues:iron_dagger", "rogues:iron_dagger", "rogues:iron_dagger", "rogues:rogue_armor_chest"));
        kits.add(demoKit("guerrier", "Guerrier", 30, "rogues:iron_double_axe", "rogues:iron_double_axe", "spell_engine:spell_book", "rogues:warrior_armor_chest"));
        kits.add(demoKit("elementaliste", poor ? "Élémentaliste des Abysses insondables" : "Élémentaliste", 60,
          "elemental_wizards_rpg:staff_aqua", "elemental_wizards_rpg:staff_aqua", "elemental_wizards_rpg:ocean_robe_chest",
          "jewelry:sapphire_ring", "jewelry:sapphire_necklace"));
        final boolean respawn = context == ArenaKitsPayload.Context.RESPAWN;
        final ArenaKitsPayload state = new ArenaKitsPayload(kits, poor ? List.of("base") : List.of("base", "mage_feu"), poor ? "base" : "mage_feu",
          poor ? 12 : 45, context, respawn ? 52 : 11 * 20, 0, respawn ? -1 : poor ? 7 * 20 : 0);
        Minecraft.getInstance().setScreen(new ArenaKitScreen(state, Util.getMillis(), parent, true));
    }

    private static ArenaKitsPayload.Kit demoKit(final String id, final String name, final int price, final String icon, final String... items)
    {
        final List<ItemStack> stacks = new ArrayList<>();
        for (final String item : items)
        {
            stacks.add(new ItemStack(item(item)));
        }
        return new ArenaKitsPayload.Kit(id, name, new ItemStack(item(icon)), price, stacks);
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
