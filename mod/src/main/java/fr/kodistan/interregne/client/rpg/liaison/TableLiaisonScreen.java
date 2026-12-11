package fr.kodistan.interregne.client.rpg.liaison;

import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rpg.liaison.ArmesLiees;
import fr.kodistan.interregne.rpg.liaison.CoutLiaison;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellChoice;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.api.tags.SpellEngineItemTags;
import net.spell_engine.client.gui.SpellTooltip;
import net.spell_engine.client.util.SpellRender;
import net.spell_engine.spellbinding.SpellBinding;
import net.spell_engine.spellbinding.SpellBindingScreenHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Our face of Spell Engine's Spell Binding Table (docs/rpg-liaison.md, « Écran »): the block, its menu and its
 * protocol stay Spell Engine's; only the screen changes, to put the price in Couronnes inside a « Lier » button.
 * <p>
 * Left, the 176-pixel frame with the weapon slot, the scroll slot and the inventory, at the places the menu imposes.
 * Right (or below when the window is too narrow), the weapon's spells grouped by rank, each with its price button,
 * or a chip when it cannot be bound (« Lié », « Plus de place », « Rang déjà pris »). A click sends the same button
 * id as Spell Engine's own screen; the server checks the purse and takes the price.
 */
public final class TableLiaisonScreen extends AbstractContainerScreen<SpellBindingScreenHandler>
{
    private static final int FRAME_W   = 176;
    private static final int FRAME_H   = 166;
    private static final int GAP       = 4;
    private static final int MARGIN    = 4;
    private static final int PANEL_MIN = 150;
    private static final int PANEL_MAX = 200;
    /**
     * Below the frame: the one-row head (slots beside the name), one rank and one spell. It fits the smallest window the
     * automatic GUI scale gives (320x240) with the tight margins.
     */
    private static final int PANEL_MIN_H = 6 + 24 + 12 + 20 + 5;
    private static final int PANEL_MAX_H = 220;

    private static final int ROW_H      = 20;
    private static final int ROW_GAP    = 2;
    private static final int RANK_H     = 12;
    private static final int BUTTON_W   = 84;
    private static final int PRICE_ICON = 12;

    /** Spell Engine's own screen sends it on opening, so the server knows whether the player is in creative. */
    private static final int INIT_SYNC_ID = SpellBindingScreenHandler.INIT_SYNC_ID;

    private static final ResourceLocation PLACEHOLDER_SCROLL = ResourceLocation.fromNamespaceAndPath("spell_engine", "item/placeholder/scroll");
    private static final ItemStack GHOST_WAND = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("wizards:wand_novice")));

    private record Hit(int x, int y, int width, int height, Runnable action)
    {
    }

    private record Ligne(int index, ResourceLocation id, int tier, SpellBinding.State state)
    {
    }

    /** A rank title (ligne null) or a spell line, in the order of the list. */
    private record Entree(int tier, @Nullable Ligne ligne)
    {
        int height()
        {
            return ligne == null ? RANK_H : ROW_H + ROW_GAP;
        }
    }

    static final Component TITRE = Component.literal("Table de Liaison");

    private final boolean uiShot;
    private final List<Hit> hits = new ArrayList<>();
    private boolean stacked;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int scroll;
    /** The bound spell whose « Délier » was clicked once and waits for the confirmation; -1 when none. */
    private int armed = -1;
    @Nullable
    private String hint;
    @Nullable
    private List<Component> spellTooltip;

    public TableLiaisonScreen(final SpellBindingScreenHandler menu, final Inventory inventory, final Component title)
    {
        this(menu, inventory, title, false);
    }

    private TableLiaisonScreen(final SpellBindingScreenHandler menu, final Inventory inventory, final Component title, final boolean uiShot)
    {
        super(menu, inventory, title);
        this.uiShot = uiShot;
        imageWidth = FRAME_W;
        imageHeight = FRAME_H;
    }

    /**
     * UiShot: a menu built on the client with fake offers; nothing is ever sent to the server.
     */
    public static TableLiaisonScreen pourUiShot(final SpellBindingScreenHandler menu, final Inventory inventory)
    {
        return new TableLiaisonScreen(menu, inventory, TITRE, true);
    }

    @Override
    protected void init()
    {
        super.init();
        final int roomBeside = width - 2 * MARGIN - FRAME_W - GAP;
        stacked = roomBeside < PANEL_MIN;
        if (!stacked)
        {
            panelW = Math.min(PANEL_MAX, roomBeside);
            panelH = Math.max(FRAME_H, Math.min(height - 2 * MARGIN, PANEL_MAX_H));
            leftPos = (width - (FRAME_W + GAP + panelW)) / 2;
            panelX = leftPos + FRAME_W + GAP;
            panelY = (height - panelH) / 2;
            topPos = panelY + (panelH - FRAME_H) / 2;
        }
        else
        {
            int margin = MARGIN;
            int gap = GAP;
            if (height - 2 * margin - FRAME_H - gap < PANEL_MIN_H)
            {
                margin = 2;
                gap = 2;
            }
            panelW = Math.min(width - 2 * MARGIN, 260);
            panelH = Math.max(PANEL_MIN_H, Math.min(height - 2 * margin - FRAME_H - gap, PANEL_MAX_H));
            topPos = Math.max(margin, (height - (FRAME_H + gap + panelH)) / 2);
            leftPos = (width - FRAME_W) / 2;
            panelX = (width - panelW) / 2;
            panelY = topPos + FRAME_H + gap;
        }
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelX = 8;
        inventoryLabelY = imageHeight - 94;
        if (!uiShot && minecraft != null && minecraft.gameMode != null)
        {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, INIT_SYNC_ID);
        }
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        hits.clear();
        hint = null;
        spellTooltip = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (hoveredSlot == null || !hoveredSlot.hasItem())
        {
            if (hint != null)
            {
                graphics.renderTooltip(font, font.split(Component.literal(hint), 200), mouseX, mouseY);
            }
            else if (spellTooltip != null)
            {
                graphics.renderComponentTooltip(font, spellTooltip, mouseX, mouseY);
            }
        }
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        graphics.fill(0, 0, width, height, 0x88000000);
        renderBg(graphics, partialTick, mouseX, mouseY);
    }

    @Override
    protected void renderBg(final GuiGraphics graphics, final float partialTick, final int mouseX, final int mouseY)
    {
        Ui.plate(graphics, leftPos, topPos, leftPos + FRAME_W, topPos + FRAME_H, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        for (final Slot slot : menu.slots)
        {
            well(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
        }
        renderEmptySlots(graphics, mouseX, mouseY);
        renderPurse(graphics);
        renderPanel(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        graphics.drawString(font, title, titleLabelX, titleLabelY, Palette.INK, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, Palette.INK, false);
    }

    /**
     * A slot's sunken square, in the parchment's browns.
     */
    private static void well(final GuiGraphics graphics, final int x, final int y)
    {
        graphics.fill(x, y, x + 18, y + 18, 0xFFC9AE7C);
        graphics.fill(x, y, x + 17, y + 1, 0xFF6B4A2B);
        graphics.fill(x, y, x + 1, y + 17, 0xFF6B4A2B);
        graphics.fill(x + 1, y + 17, x + 18, y + 18, Palette.PAPER_LIGHT);
        graphics.fill(x + 17, y + 1, x + 18, y + 18, Palette.PAPER_LIGHT);
    }

    /**
     * What goes in the two table slots when they are empty: a faded wand and Spell Engine's scroll outline, with a
     * hint on hover.
     */
    private void renderEmptySlots(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final Slot weapon = menu.getSlot(0);
        final Slot scroll = menu.getSlot(1);
        if (!weapon.hasItem())
        {
            final int x = leftPos + weapon.x;
            final int y = topPos + weapon.y;
            if (!GHOST_WAND.isEmpty())
            {
                graphics.renderFakeItem(GHOST_WAND, x, y);
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 250);
                graphics.fill(x, y, x + 16, y + 16, 0xB0C9AE7C);
                graphics.pose().popPose();
            }
            if (Ui.inside(mouseX, mouseY, x, y, 16, 16))
            {
                hint = "Posez ici une baguette ou un bâton.";
            }
        }
        if (!scroll.hasItem())
        {
            final int x = leftPos + scroll.x;
            final int y = topPos + scroll.y;
            graphics.blit(x, y, 0, 16, 16, minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(PLACEHOLDER_SCROLL));
            if (Ui.inside(mouseX, mouseY, x, y, 16, 16))
            {
                hint = "Parchemin de sort, facultatif : il permet de lier le sort qu'il porte, et il est consommé.";
            }
        }
    }

    private boolean creativeFree()
    {
        return DevOverrides.purse == null && minecraft != null && minecraft.player != null && minecraft.player.isCreative();
    }

    private long purse()
    {
        if (DevOverrides.purse != null)
        {
            return DevOverrides.purse;
        }
        return minecraft == null || minecraft.player == null ? 0 : Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory()));
    }

    /**
     * The free space of the frame, right of the two slots: what the player carries, and how the table works.
     */
    private void renderPurse(final GuiGraphics graphics)
    {
        final int x = leftPos + 60;
        final int width = FRAME_W - 60 - 8;
        int y = topPos + 20;
        Ui.label(graphics, font, "BOURSE", x, y);
        y += 11;
        Ui.coinTight(graphics, x, y, 9);
        // A purse in the millions keeps its figure and drops the word, which the coin already says
        final String amount = Wallet.format(purse());
        final String full = amount + " couronnes";
        graphics.drawString(font, font.width(full) <= FRAME_W - 60 - 12 - 6 ? full : amount, x + 12, y + 1, Palette.INK, false);
        y += 14;
        final String how = creativeFree() ? "En créatif, les liaisons sont gratuites." : "Le prix d'un sort dépend de son rang.";
        Ui.wrapped(graphics, font, Component.literal(how), x, y, width, Palette.MUTED, 10);
    }

    private void renderPanel(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        Ui.plate(graphics, panelX, panelY, panelX + panelW, panelY + panelH, Palette.PAPER, Palette.EDGE, Palette.PAPER_LIGHT);
        final int x = panelX + 6;
        final int width = panelW - 12;
        int y = panelY + 6;
        final ItemStack weapon = menu.getSlot(0).getItem();
        if (weapon.isEmpty())
        {
            Ui.label(graphics, font, "SORTS", x, y);
            message(graphics, x, y + 14, width, "Posez une baguette ou un bâton dans l'emplacement de gauche. Chaque sort lié se paie en couronnes, selon son rang.");
            return;
        }
        if (menu.getMode() == SpellBinding.Mode.BOOK)
        {
            header(graphics, mouseX, mouseY, x, y, width, weapon, null);
            message(graphics, x, y + 24, width, "La table ne crée plus de livres de sorts. Posez une baguette ou un bâton pour y lier des sorts.");
            return;
        }
        final SpellContainer container = SpellContainerHelper.containerFromItemStack(weapon);
        y = header(graphics, mouseX, mouseY, x, y, width, weapon, container);
        final SpellChoice choice = weapon.get(SpellDataComponents.SPELL_CHOICE);
        if (choice != null && !choice.isEmpty())
        {
            message(graphics, x, y, width, "Choisissez d'abord le sort propre à ce bâton : prenez-le en main et faites un clic droit. Vous pourrez ensuite lier d'autres sorts ici.");
            return;
        }
        final boolean byScroll = menu.getSlot(1).getItem().is(SpellEngineItemTags.SPELL_BOOK_MERGEABLE);
        if (byScroll)
        {
            y += Ui.notice(graphics, font, x, y, width, "Parchemin posé : seuls ses sorts sont proposés, et lier le consomme.", Ui.State.WAIT) + 4;
        }
        final List<Entree> entries = entries(weapon);
        if (entries.isEmpty())
        {
            message(graphics, x, y, width, byScroll ? "Ce parchemin ne porte aucun sort que cette arme peut recevoir." : "Aucun sort à lier sur cette arme.");
            return;
        }
        renderList(graphics, mouseX, mouseY, x, y, width, panelY + panelH - 5, entries, weapon);
    }

    private void message(final GuiGraphics graphics, final int x, final int y, final int width, final String text)
    {
        Ui.wrapped(graphics, font, Component.literal(text), x, y, width, Palette.MUTED, 10);
    }

    /**
     * The weapon, its name and its slots for bound spells (the weapon's own spell does not count); returns the y
     * below the rule that closes it.
     */
    private int header(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final ItemStack weapon,
      @Nullable final SpellContainer container)
    {
        graphics.renderItem(weapon, x, y + 1);
        // Stacked, the panel is short and wide: the slots go on the name's row, right-aligned
        final boolean inline = stacked && container != null && container.max_spell_count() > 0;
        final int[] slots = container != null && container.max_spell_count() > 0 ? slots(weapon, container) : null;
        final String count = slots == null ? "" : slots[0] + "/" + slots[1] + (slots[1] > 1 ? " emplacements" : " emplacement");
        final int slotsW = slots == null ? 0 : slots[1] * 10 + 2 + font.width(count);
        final int nameW = inline ? width - 20 - slotsW - 6 : width - 20;
        final List<FormattedCharSequence> name = font.split(weapon.getHoverName(), nameW);
        if (name.size() == 1)
        {
            graphics.drawString(font, name.get(0), x + 20, y + 5, Palette.INK, false);
        }
        else
        {
            graphics.drawString(font, name.get(0), x + 20, y, Palette.INK, false);
            graphics.drawString(font, name.size() > 2 ? FormattedCharSequence.forward(Ui.fit(font, flat(name, 1), nameW), net.minecraft.network.chat.Style.EMPTY) : name.get(1),
              x + 20, y + 9, Palette.INK, false);
        }
        int below = y + 20;
        if (slots != null)
        {
            final int total = slots[1];
            final int used = slots[0];
            final int rowY = inline ? y + 4 : below;
            int px = inline ? x + width - slotsW : x;
            final int start = px;
            for (int i = 0; i < total; i++)
            {
                final boolean full = i < used;
                Ui.plate(graphics, px, rowY + 1, px + 8, rowY + 9, full ? Palette.SELECTED : Palette.PAPER_LIGHT, full ? Palette.EDGE : Palette.RULE,
                  full ? Palette.GOLD_TEXT : Palette.PAPER_LIGHT);
                px += 10;
            }
            graphics.drawString(font, count, px + 2, rowY + 1, Palette.MUTED, false);
            if (Ui.inside(mouseX, mouseY, start, rowY, px + 2 + font.width(count) - start, 10))
            {
                hint = "Sorts liés : " + used + " sur " + total + ". Le sort propre à l'arme ne compte pas. Déliez un sort pour libérer sa place.";
            }
            if (!inline)
            {
                below += 13;
            }
        }
        graphics.fill(x, below, x + width, below + 1, Palette.RULE);
        return below + 4;
    }

    private static String flat(final List<FormattedCharSequence> lines, final int from)
    {
        final StringBuilder text = new StringBuilder();
        for (int i = from; i < lines.size(); i++)
        {
            lines.get(i).accept((index, style, codePoint) -> {
                text.appendCodePoint(codePoint);
                return true;
            });
        }
        return text.toString();
    }

    /**
     * {used, total} bound-spell slots: for one of our weapons, its quality's slots (the native spell apart); for any
     * other bindable item, its whole container.
     */
    private static int[] slots(final ItemStack weapon, final SpellContainer container)
    {
        final int ids = container.spell_ids() == null ? 0 : container.spell_ids().size();
        final Optional<ArmesLiees.Arme> arme = ArmesLiees.arme(BuiltInRegistries.ITEM.getKey(weapon.getItem()));
        if (arme.isPresent())
        {
            final int total = arme.get().emplacements();
            final int free = Math.max(0, container.max_spell_count() - ids);
            return new int[] {Math.max(0, Math.min(total, total - free)), total};
        }
        return new int[] {Math.min(ids, container.max_spell_count()), container.max_spell_count()};
    }

    /**
     * The offers the menu holds, as rank titles and spell lines, ranks in ascending order.
     */
    private List<Entree> entries(final ItemStack weapon)
    {
        if (minecraft == null || minecraft.level == null)
        {
            return List.of();
        }
        final Map<Integer, List<Ligne>> byTier = new TreeMap<>();
        for (int i = 0; i < SpellBindingScreenHandler.MAXIMUM_SPELL_COUNT; i++)
        {
            final int raw = menu.spellId[i];
            if (raw < 0)
            {
                continue;
            }
            final Optional<Holder.Reference<Spell>> holder = SpellRegistry.from(minecraft.level).getHolder(raw);
            if (holder.isEmpty())
            {
                continue;
            }
            final ResourceLocation id = holder.get().key().location();
            final int tier = holder.get().value().tier;
            final SpellBinding.State state = SpellBinding.State.of(minecraft.level, id, weapon, menu.spellLevelCost[i], menu.spellLevelRequirement[i],
              menu.spellLapisCost[i]);
            byTier.computeIfAbsent(tier, k -> new ArrayList<>()).add(new Ligne(i, id, tier, state));
        }
        final List<Entree> entries = new ArrayList<>();
        for (final Map.Entry<Integer, List<Ligne>> tier : byTier.entrySet())
        {
            entries.add(new Entree(tier.getKey(), null));
            for (final Ligne ligne : tier.getValue())
            {
                entries.add(new Entree(tier.getKey(), ligne));
            }
        }
        return entries;
    }

    /**
     * The first entry from which everything left fits in this height.
     */
    private static int maxScroll(final List<Entree> entries, final int height)
    {
        int used = 0;
        for (int i = entries.size() - 1; i >= 0; i--)
        {
            used += entries.get(i).height();
            if (used > height)
            {
                return i + 1;
            }
        }
        return 0;
    }

    private void renderList(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top, final int width, final int bottom,
      final List<Entree> entries, final ItemStack weapon)
    {
        final int max = maxScroll(entries, bottom - top);
        scroll = Math.max(0, Math.min(scroll, max));
        final int rowW = max > 0 ? width - 5 : width;
        int y = top;
        int shown = 0;
        for (int i = scroll; i < entries.size(); i++)
        {
            final Entree entry = entries.get(i);
            if (y + entry.height() - (entry.ligne == null ? 0 : ROW_GAP) > bottom)
            {
                break;
            }
            if (entry.ligne == null)
            {
                Ui.label(graphics, font, "RANG " + roman(entry.tier), x + 1, y + 2);
            }
            else
            {
                row(graphics, mouseX, mouseY, x, y, rowW, entry.ligne, weapon);
            }
            y += entry.height();
            shown++;
        }
        if (max > 0)
        {
            // A thin track on the right edge: where the visible lines sit in the whole list
            final int trackX = x + width - 3;
            final int trackH = bottom - top;
            graphics.fill(trackX, top, trackX + 3, bottom, Palette.PAPER_DARK);
            final int thumbH = Math.max(8, trackH * shown / entries.size());
            final int thumbY = top + (trackH - thumbH) * scroll / max;
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, Palette.LEATHER_LIGHT);
        }
    }

    private void row(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final Ligne ligne,
      final ItemStack weapon)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, ROW_H);
        Ui.card(graphics, x, y, width, ROW_H, false, over, false);
        graphics.blit(SpellRender.iconTexture(ligne.id), x + 2, y + 2, 0, 0, 16, 16, 16, 16);

        final int controlX = x + width - BUTTON_W - 2;
        final int textX = x + 21;
        final int textW = controlX - textX - 4;
        final Component name = Component.translatable(SpellTooltip.spellTranslationKey(ligne.id));
        final List<FormattedCharSequence> lines = font.split(name, textW);
        if (lines.size() == 1)
        {
            graphics.drawString(font, lines.get(0), textX, y + 6, Palette.INK, false);
        }
        else
        {
            graphics.drawString(font, lines.get(0), textX, y + 2, Palette.INK, false);
            final FormattedCharSequence second = lines.size() > 2
              ? FormattedCharSequence.forward(Ui.fit(font, flat(lines, 1), textW), net.minecraft.network.chat.Style.EMPTY)
              : lines.get(1);
            graphics.drawString(font, second, textX, y + 11, Palette.INK, false);
        }

        final long price = CoutLiaison.prix(ligne.tier);
        final String hintBefore = hint;
        switch (ligne.state.state)
        {
            case APPLICABLE ->
            {
                final boolean free = creativeFree();
                final long purse = purse();
                final boolean payable = free || purse >= price;
                priceButton(graphics, mouseX, mouseY, controlX, y + 1, BUTTON_W, price, payable, free ? price : purse,
                  payable ? null : "Il vous manque " + Wallet.format(price - purse) + " couronnes pour lier ce sort.", () -> click(ligne.index));
            }
            case ALREADY_APPLIED -> bound(graphics, mouseX, mouseY, controlX, y, ligne, price);
            case NO_MORE_SLOT -> chipRight(graphics, mouseX, mouseY, controlX, y, "Plus de place",
              "Tous les emplacements de l'arme sont pris : déliez un sort pour faire de la place.");
            case TIER_CONFLICT -> chipRight(graphics, mouseX, mouseY, controlX, y, "Rang déjà pris",
              "Cette arme a déjà un sort de rang " + roman(ligne.tier) + " : déliez-le pour choisir celui-ci.");
            default ->
            {
            }
        }
        if (over && hint == hintBefore)
        {
            spellTooltip = tooltip(ligne, weapon, price);
        }
    }

    /**
     * « Lié », then a free « Délier » that asks once more before it acts (binding it again costs the price again).
     */
    private void bound(final GuiGraphics graphics, final int mouseX, final int mouseY, final int controlX, final int y, final Ligne ligne, final long price)
    {
        final boolean unbinding = menu.allowUnbinding();
        final boolean confirm = armed == ligne.index;
        final String label = confirm ? "Confirmer" : "Délier";
        final int buttonW = unbinding ? font.width(label) + 10 : 0;
        final int chipW = font.width("Lié") + 8;
        int cx = controlX + BUTTON_W - buttonW - (unbinding ? 3 : 0) - chipW;
        Ui.chip(graphics, font, cx, y + 4, "Lié", Ui.State.OK);
        if (!unbinding)
        {
            return;
        }
        cx += chipW + 3;
        final boolean overButton = Ui.inside(mouseX, mouseY, cx, y + 3, buttonW, 14);
        Ui.button(graphics, font, cx, y + 3, buttonW, 14, label, confirm ? Ui.ButtonStyle.DANGER : Ui.ButtonStyle.SECONDARY, true, overButton);
        hits.add(new Hit(cx, y + 3, buttonW, 14, () -> {
            if (armed == ligne.index)
            {
                armed = -1;
                click(ligne.index);
            }
            else
            {
                armed = ligne.index;
            }
        }));
        if (overButton)
        {
            hint = confirm
              ? "Cliquez encore pour délier ce sort. Le relier coûtera de nouveau " + Wallet.format(price) + " couronnes."
              : "Délier est gratuit et ne rembourse rien.";
        }
    }

    private void chipRight(final GuiGraphics graphics, final int mouseX, final int mouseY, final int controlX, final int y, final String text, final String why)
    {
        final int chipW = font.width(text) + 8;
        final int cx = controlX + BUTTON_W - chipW;
        Ui.chip(graphics, font, cx, y + 4, text, Ui.State.WAIT);
        if (Ui.inside(mouseX, mouseY, cx, y + 4, chipW, 11))
        {
            hint = why;
        }
    }

    /**
     * The price inside the button: « Lier », coin and figure, green when the purse holds it; grey otherwise, with what
     * the player has / what it costs in red (the word goes first when space runs out).
     */
    private void priceButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final long cost,
      final boolean enabled, final long have, @Nullable final String why, final Runnable action)
    {
        final int height = 18;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, width, height);
        if (enabled)
        {
            Ui.plate(graphics, x, y, x + width, y + height, over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
            hits.add(new Hit(x, y, width, height, action));
        }
        else
        {
            Ui.plate(graphics, x, y, x + width, y + height, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final boolean short_ = have < cost;
        String verb = "Lier";
        String figure = short_ ? Wallet.format(have) + "/" + Wallet.format(cost) : Wallet.format(cost);
        while ((verb.isEmpty() ? 0 : font.width(Component.literal(verb).withStyle(ChatFormatting.BOLD)) + 5) + PRICE_ICON + 3 + font.width(figure) > width - 8)
        {
            if (!verb.isEmpty())
            {
                verb = "";
            }
            else if (!figure.equals(Wallet.format(cost)))
            {
                figure = Wallet.format(cost);
            }
            else
            {
                break;
            }
        }
        final Component verbText = Component.literal(verb).withStyle(ChatFormatting.BOLD);
        final int total = (verb.isEmpty() ? 0 : font.width(verbText) + 5) + PRICE_ICON + 3 + font.width(figure);
        int cx = x + (width - total) / 2;
        final int textY = y + (height - 8) / 2;
        if (!verb.isEmpty())
        {
            graphics.drawString(font, verbText, cx, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
            cx += font.width(verbText) + 5;
        }
        Ui.coinTight(graphics, cx, y + (height - PRICE_ICON) / 2, PRICE_ICON);
        cx += PRICE_ICON + 3;
        graphics.drawString(font, figure, cx, textY, short_ ? Palette.RED : enabled ? Palette.GREEN_TEXT : Palette.INK, false);
        if (over && why != null)
        {
            hint = why;
        }
    }

    private List<Component> tooltip(final Ligne ligne, final ItemStack weapon, final long price)
    {
        final List<Component> lines = new ArrayList<>();
        final String state = switch (ligne.state.state)
        {
            case APPLICABLE -> "Rang " + roman(ligne.tier) + " : " + Wallet.format(price) + " couronnes";
            case ALREADY_APPLIED -> "Lié à cette arme";
            case NO_MORE_SLOT -> "Plus de place sur cette arme";
            case TIER_CONFLICT -> "Rang " + roman(ligne.tier) + " déjà pris sur cette arme";
            default -> "";
        };
        if (!state.isEmpty())
        {
            lines.add(Component.literal(state).withStyle(ligne.state.state == SpellBinding.State.ApplyState.APPLICABLE ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            lines.add(Component.literal(" "));
        }
        try
        {
            lines.addAll(SpellTooltip.spellEntry(ligne.id, minecraft.player, weapon, true, 0));
        }
        catch (final RuntimeException e)
        {
            lines.add(Component.translatable(SpellTooltip.spellTranslationKey(ligne.id)));
        }
        return lines;
    }

    private void click(final int index)
    {
        if (uiShot || minecraft == null || minecraft.gameMode == null)
        {
            return;
        }
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
    }

    static String roman(final int tier)
    {
        return switch (tier)
        {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            default -> String.valueOf(tier);
        };
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0)
        {
            for (final Hit hit : List.copyOf(hits))
            {
                if (Ui.inside(mouseX, mouseY, hit.x, hit.y, hit.width, hit.height))
                {
                    hit.action.run();
                    return true;
                }
            }
            if (armed >= 0 && Ui.inside(mouseX, mouseY, panelX, panelY, panelW, panelH))
            {
                armed = -1;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        if (Ui.inside(mouseX, mouseY, panelX, panelY, panelW, panelH))
        {
            scroll -= (int) Math.signum(scrollY);
            scroll = Math.max(0, scroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(final double mouseX, final double mouseY, final int left, final int top, final int button)
    {
        // The panel is part of the window: a click there must not drop the carried item into the world
        return super.hasClickedOutside(mouseX, mouseY, left, top, button) && !Ui.inside(mouseX, mouseY, panelX, panelY, panelW, panelH);
    }
}
