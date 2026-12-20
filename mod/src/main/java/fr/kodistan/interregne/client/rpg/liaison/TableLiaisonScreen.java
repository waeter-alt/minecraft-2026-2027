package fr.kodistan.interregne.client.rpg.liaison;

import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.hud.InterregneHud;
import fr.kodistan.interregne.client.ui.BankShare;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.economy.CitePurse;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.rpg.liaison.ArmesLiees;
import fr.kodistan.interregne.rpg.liaison.CoutLiaison;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.SpellDataComponents;
import net.spell_engine.api.spell.container.SpellChoice;
import net.spell_engine.api.spell.container.SpellContainer;
import net.spell_engine.api.spell.container.SpellContainerHelper;
import net.spell_engine.api.spell.registry.SpellRegistry;
import net.spell_engine.client.gui.CustomButton;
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
 * Our face of Spell Engine's Spell Binding Table (docs/rpg-liaison.md, « Écran »), a faithful adaptation of Spell
 * Engine's own screen: the block, its menu and its protocol stay Spell Engine's, and so do its stone frame and its
 * look (its own texture). What changes: the price in Couronnes in each rank's row, the weapon's slots, the purse.
 * <p>
 * Left, the weapon slot (the scroll slot is closed: its square shows the weapon's slots, gold when taken), the purse
 * above it. Right, the three dark rows of the original, one per rank of spells: the icons are the buttons, as in the
 * original, and the rank's price sits at the row's right end (green when the purse holds it, « have/cost » in red
 * when it does not). Empty rows stay drawn when no weapon is set: the frame fills when one is. More rows than three
 * page with the wheel or the original's small arrows. A bound spell is framed in gold; a click on it unbinds after a
 * confirmation.
 */
public final class TableLiaisonScreen extends AbstractContainerScreen<SpellBindingScreenHandler>
{
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("spell_engine", "textures/gui/spell_binding.png");

    private static final int FRAME_W = 176;
    /** The original's frame: the standard 166 plus 18 above for the title band and the first row. */
    private static final int FRAME_H = 184;
    private static final int BAND    = 18;

    private static final int ROWS_X   = 60;
    private static final int ROWS_Y   = -1;
    private static final int ROW_W    = 108;
    private static final int ROW_H    = 24;
    private static final int PAGE     = 3;
    private static final int ICON     = 16;
    /** At most three icons beside the price: a rank with more spells (staves of several schools) takes two rows. */
    private static final int PER_ROW  = 3;
    private static final int COIN     = 9;
    private static final float SMALL  = 0.75F;
    /** What is left to the price once a row's icons have their place. */
    private static final int TAG_MAX  = ROW_W - 4 - PER_ROW * (ICON + 2);

    /** The closed scroll slot's square, where the weapon's slots are shown. */
    private static final int PIPS_X = 34;
    private static final int PIPS_Y = 46;

    private static final int TEXT       = 0x404040;
    private static final int COLOR_GOOD = 0x36FF00;
    private static final int COLOR_BAD  = 0xFC5C5C;
    private static final int COLOR_OFF  = 0x8B8B8B;
    private static final int COLOR_SHARE = 0xFFE8D6B0;

    /** Spell Engine's own screen sends it on opening, so the server knows whether the player is in creative. */
    private static final int INIT_SYNC_ID = SpellBindingScreenHandler.INIT_SYNC_ID;

    private static final ItemStack GHOST_WAND = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("wizards:wand_novice")));

    private record Ligne(int index, ResourceLocation id, int tier, SpellBinding.State state)
    {
    }

    /** One drawn row: a rank and up to {@link #PER_ROW} of its spells. */
    private record Rangee(int tier, List<Ligne> lignes)
    {
    }

    static final Component TITRE = Component.literal("Table de Liaison");

    private final boolean uiShot;
    private int page;
    private Button up;
    private Button down;
    @Nullable
    private List<Component> tooltip;

    public TableLiaisonScreen(final SpellBindingScreenHandler menu, final Inventory inventory, final Component title)
    {
        this(menu, inventory, title, false);
    }

    private TableLiaisonScreen(final SpellBindingScreenHandler menu, final Inventory inventory, final Component title, final boolean uiShot)
    {
        super(menu, inventory, title);
        this.uiShot = uiShot;
        imageWidth = FRAME_W;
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
        // The menu's slots sit below the band: the whole frame is centred, band included
        leftPos = (width - FRAME_W) / 2;
        topPos = (height - FRAME_H) / 2 + BAND;
        titleLabelY = -10;
        up = addRenderableWidget(new CustomButton(leftPos + 156, topPos - 10, CustomButton.Type.SMALL_UP, button -> page--));
        down = addRenderableWidget(new CustomButton(leftPos + 156, topPos - 10 + 72 + 10 + 1, CustomButton.Type.SMALL_DOWN, button -> page++));
        up.visible = false;
        down.visible = false;
        if (!uiShot && minecraft != null && minecraft.gameMode != null)
        {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, INIT_SYNC_ID);
        }
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        tooltip = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (tooltip != null && (hoveredSlot == null || !hoveredSlot.hasItem()))
        {
            graphics.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(final GuiGraphics graphics, final float partialTick, final int mouseX, final int mouseY)
    {
        graphics.blit(TEXTURE, leftPos, topPos - BAND, 0, 0, FRAME_W, FRAME_H);
        // The closed scroll slot: its square is painted over, then holds the weapon's slots
        graphics.fill(leftPos + PIPS_X, topPos + PIPS_Y, leftPos + PIPS_X + 18, topPos + PIPS_Y + 18, 0xFFC6C6C6);
        final ItemStack weapon = menu.getSlot(0).getItem();
        renderGhost(graphics, mouseX, mouseY, weapon);
        renderPurse(graphics, mouseX, mouseY);
        if (weapon.isEmpty())
        {
            pages(0);
            return;
        }
        final SpellContainer container = SpellContainerHelper.containerFromItemStack(weapon);
        if (container != null && container.max_spell_count() > 0)
        {
            renderPips(graphics, mouseX, mouseY, weapon, container);
        }
        final SpellChoice choice = weapon.get(SpellDataComponents.SPELL_CHOICE);
        if (choice != null && !choice.isEmpty())
        {
            pages(0);
            Ui.wrapped(graphics, font, Component.literal("Clic droit en main : choisir son sort."), leftPos + ROWS_X + 4, topPos + ROWS_Y + 4, ROW_W - 8,
              COLOR_OFF, 9);
            return;
        }
        final List<Rangee> rows = rows(weapon);
        pages(rows.size());
        for (int i = page; i < rows.size() && i < page + PAGE; i++)
        {
            renderRow(graphics, mouseX, mouseY, rows.get(i), leftPos + ROWS_X, topPos + ROWS_Y + (i - page) * ROW_H, weapon);
        }
    }

    @Override
    protected void renderLabels(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
    }

    private void pages(final int rows)
    {
        page = Math.max(0, Math.min(page, rows - PAGE));
        final boolean paging = rows > PAGE;
        up.visible = paging;
        down.visible = paging;
        up.active = page > 0;
        down.active = page < rows - PAGE;
    }

    /**
     * The empty weapon slot shows a faded wand, as the original shows a faded book.
     */
    private void renderGhost(final GuiGraphics graphics, final int mouseX, final int mouseY, final ItemStack weapon)
    {
        if (!weapon.isEmpty() || GHOST_WAND.isEmpty())
        {
            return;
        }
        final int x = leftPos + menu.getSlot(0).x;
        final int y = topPos + menu.getSlot(0).y;
        graphics.renderFakeItem(GHOST_WAND, x, y);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        graphics.fill(x, y, x + 16, y + 16, 0xA08B8B8B);
        graphics.pose().popPose();
        if (Ui.inside(mouseX, mouseY, x, y, 16, 16))
        {
            tooltip = List.of(Component.literal("Baguette, bâton ou arme de mêlée").withStyle(ChatFormatting.GRAY));
        }
    }

    private boolean creativeFree()
    {
        return DevOverrides.purse == null && minecraft != null && minecraft.player != null && minecraft.player.isCreative();
    }

    private static CitePurse purse()
    {
        return InterregneHud.citePurse();
    }

    /**
     * What the player can pay with, coin and figure, in the free stone above the slots.
     */
    private void renderPurse(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int x = leftPos + 8;
        final int y = topPos + 26;
        final int room = ROWS_X - 8 - COIN - 2 - 2;
        final CitePurse bourse = purse();
        final long purse = bourse.total();
        String amount = Wallet.format(purse);
        if (font.width(amount) > room)
        {
            // The full figure stays in the tooltip; here a rich purse is counted in thousands or millions
            amount = purse >= 1_000_000 ? Wallet.format(purse / 1_000_000) + " M" : Wallet.format(purse / 1_000) + " k";
        }
        amount = Ui.fit(font, amount, room);
        Ui.coinTight(graphics, x, y, COIN);
        graphics.drawString(font, amount, x + COIN + 2, y + 1, TEXT, false);
        if (Ui.inside(mouseX, mouseY, x, y - 1, COIN + 2 + font.width(amount), 11))
        {
            tooltip = List.of(Component.literal("Pour payer : " + Wallet.format(purse)),
              Component.literal(Wallet.format(bourse.carried()) + " sur toi, " + Wallet.format(bourse.bank()) + " à la Banque impériale").withStyle(ChatFormatting.GRAY),
              Component.literal(creativeFree() ? "Créatif : liaisons gratuites" : "Le prix d'un sort dépend de son rang").withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * The weapon's slots for bound spells, 2 by 2 in the closed scroll slot's square: gold when taken.
     */
    private void renderPips(final GuiGraphics graphics, final int mouseX, final int mouseY, final ItemStack weapon, final SpellContainer container)
    {
        final int[] slots = slots(weapon, container);
        final int total = Math.min(4, slots[1]);
        final int x0 = leftPos + PIPS_X + 1;
        final int y0 = topPos + PIPS_Y + 1;
        for (int i = 0; i < total; i++)
        {
            final int x = x0 + (i % 2) * 9;
            final int y = y0 + (i / 2) * 9;
            final boolean full = i < slots[0];
            graphics.fill(x, y, x + 7, y + 7, 0xFF373737);
            graphics.fill(x + 1, y + 1, x + 7, y + 7, 0xFFFFFFFF);
            graphics.fill(x + 1, y + 1, x + 6, y + 6, full ? 0xFFE8B030 : 0xFF8B8B8B);
            if (full)
            {
                graphics.fill(x + 1, y + 1, x + 6, y + 2, 0xFFFFE070);
            }
        }
        if (total > 0 && Ui.inside(mouseX, mouseY, leftPos + PIPS_X, topPos + PIPS_Y, 18, 18))
        {
            tooltip = List.of(Component.literal("Emplacements : " + slots[0] + "/" + slots[1]),
              Component.literal("Le sort propre à l'arme ne compte pas").withStyle(ChatFormatting.GRAY));
        }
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
     * The offers the menu holds, by rank in ascending order, a rank with many spells cut into rows of {@link #PER_ROW}.
     */
    private List<Rangee> rows(final ItemStack weapon)
    {
        if (minecraft == null || minecraft.level == null || menu.getMode() != SpellBinding.Mode.SPELL)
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
        final List<Rangee> rows = new ArrayList<>();
        for (final Map.Entry<Integer, List<Ligne>> tier : byTier.entrySet())
        {
            final List<Ligne> lignes = tier.getValue();
            for (int from = 0; from < lignes.size(); from += PER_ROW)
            {
                rows.add(new Rangee(tier.getKey(), lignes.subList(from, Math.min(lignes.size(), from + PER_ROW))));
            }
        }
        return rows;
    }

    private boolean payable(final long price)
    {
        return creativeFree() || purse().canPay(price);
    }

    /** The price at a row's end; « have/cost » when it cannot be paid and there is room (otherwise {@link #owned} says the rest). */
    private String figure(final long price, final boolean offered)
    {
        if (offered && !payable(price))
        {
            final String both = Wallet.format(purse().total()) + "/" + Wallet.format(purse().shown(price));
            if (COIN + 2 + font.width(both) <= TAG_MAX)
            {
                return both;
            }
            return Wallet.format(purse().shown(price));
        }
        return Wallet.format(price);
    }

    /** The small line under a price out of reach whose « have/cost » is too long for the row; empty otherwise. */
    private String owned(final long price, final boolean offered)
    {
        if (!offered || payable(price) || figure(price, true).contains("/"))
        {
            return "";
        }
        final String full = "tu as " + Wallet.format(purse().total());
        return font.width(full) * SMALL <= TAG_MAX ? full : "tu as " + InterregneHud.compact(purse().total());
    }

    /** Whether the Imperial Bank completes this row's price. */
    private boolean share(final long price, final boolean offered)
    {
        return offered && !creativeFree() && BankShare.shown(purse(), price);
    }

    private int tagWidth(final long price, final boolean offered)
    {
        final int width = Math.max(COIN + 2 + font.width(figure(price, offered)), Math.round(font.width(owned(price, offered)) * SMALL));
        return share(price, offered) ? Math.max(width, BankShare.width(font, TAG_MAX, purse(), price)) : width;
    }

    private void renderRow(final GuiGraphics graphics, final int mouseX, final int mouseY, final Rangee row, final int x, final int y, final ItemStack weapon)
    {
        final long price = CoutLiaison.prix(row.tier);
        final boolean offered = row.lignes.stream().anyMatch(l -> l.state.state == SpellBinding.State.ApplyState.APPLICABLE);
        final boolean payable = payable(price);

        // The price, right end of the row: plain when nothing here can be bound, green when payable, have/cost in red
        final String figure = figure(price, offered);
        final int color = !offered ? COLOR_OFF : payable ? COLOR_GOOD : COLOR_BAD;
        final int tagW = tagWidth(price, offered);
        final int tagX = x + ROW_W - 4 - tagW;
        // The bank's part, or what the player has, sits under the price, which moves up to leave it room
        final boolean share = share(price, offered);
        final String owned = owned(price, offered);
        final int lift = share || !owned.isEmpty() ? 5 : 0;
        final int figureX = tagX + tagW - font.width(figure);
        Ui.coinTight(graphics, figureX - COIN - 2, y + (ROW_H - COIN) / 2 - lift, COIN);
        graphics.drawString(font, figure, figureX, y + (ROW_H - 8) / 2 - lift, color, true);
        if (share)
        {
            BankShare.draw(graphics, font, tagX, y + ROW_H / 2 + 2, tagW, purse(), price, COLOR_SHARE);
        }
        else if (!owned.isEmpty())
        {
            graphics.pose().pushPose();
            graphics.pose().translate(tagX + tagW - font.width(owned) * SMALL, y + ROW_H / 2 + 3, 0);
            graphics.pose().scale(SMALL, SMALL, 1);
            graphics.drawString(font, owned, 0, 0, color, false);
            graphics.pose().popPose();
        }

        // The icons, spread over what is left, as the original spreads them over the whole row
        final int n = row.lignes.size();
        final int room = tagX - 3 - (x + 2);
        final int spacing = Math.max(1, (room - n * ICON) / (n + 1));
        int ix = x + 2 + spacing;
        final int iy = y + 4;
        for (final Ligne ligne : row.lignes)
        {
            final boolean bound = ligne.state.state == SpellBinding.State.ApplyState.ALREADY_APPLIED;
            final boolean enabled = ligne.state.state == SpellBinding.State.ApplyState.APPLICABLE && payable;
            final boolean over = Ui.inside(mouseX, mouseY, ix, iy, ICON, ICON);
            if (over && (enabled || bound && menu.allowUnbinding()))
            {
                graphics.fill(ix - 1, iy - 1, ix + ICON + 1, iy + ICON + 1, 0x40FFFFFF);
            }
            RenderSystem.enableBlend();
            graphics.setColor(1F, 1F, 1F, enabled || bound ? 1F : 0.5F);
            graphics.blit(SpellRender.iconTexture(ligne.id), ix, iy, 0, 0, ICON, ICON, ICON, ICON);
            graphics.setColor(1F, 1F, 1F, 1F);
            if (bound)
            {
                graphics.blit(TEXTURE, ix - 4, iy - 4, 224, 0, 24, 24);
            }
            RenderSystem.disableBlend();
            if (over)
            {
                tooltip = tooltip(ligne, weapon, price);
            }
            ix += spacing + ICON;
        }
    }

    private List<Component> tooltip(final Ligne ligne, final ItemStack weapon, final long price)
    {
        final List<Component> lines = new ArrayList<>();
        switch (ligne.state.state)
        {
            case APPLICABLE ->
            {
                if (payable(price))
                {
                    lines.add(Component.literal(creativeFree() ? "Cliquer pour lier (créatif : gratuit)" : "Cliquer pour lier : " + Wallet.format(price) + " couronnes")
                      .withStyle(ChatFormatting.GREEN));
                    if (share(price, true))
                    {
                        lines.add(Component.literal("Dont " + Wallet.format(purse().fromBank(price)) + " de la Banque impériale, " + Wallet.format(purse().fee(price))
                          + " de frais en plus").withStyle(ChatFormatting.GRAY));
                    }
                }
                else
                {
                    lines.add(Component.literal(purse().refusal(price)).withStyle(ChatFormatting.RED));
                }
            }
            case ALREADY_APPLIED -> lines.add(Component.literal(menu.allowUnbinding() ? "Lié : cliquer pour délier" : "Lié").withStyle(ChatFormatting.GOLD));
            case NO_MORE_SLOT -> lines.add(Component.literal("Plus d'emplacement libre").withStyle(ChatFormatting.GRAY));
            case TIER_CONFLICT -> lines.add(Component.literal("Rang " + roman(ligne.tier) + " déjà pris sur cette arme").withStyle(ChatFormatting.GRAY));
            default ->
            {
            }
        }
        if (!lines.isEmpty())
        {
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

    private void click(final int index)
    {
        if (uiShot || minecraft == null || minecraft.gameMode == null)
        {
            return;
        }
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
    }

    /**
     * Unbinding is free and gives nothing back, and binding again costs the price again: asked once, as the original
     * asks.
     */
    private void confirmUnbind(final Ligne ligne)
    {
        if (minecraft == null)
        {
            return;
        }
        final Component name = Component.translatable(SpellTooltip.spellTranslationKey(ligne.id));
        minecraft.setScreen(new ConfirmScreen(yes -> {
            if (yes)
            {
                click(ligne.index);
            }
            minecraft.setScreen(this);
        }, Component.literal("Délier ").append(name).append(" ?"),
          Component.literal("Le relier coûtera de nouveau " + Wallet.format(CoutLiaison.prix(ligne.tier)) + " couronnes."),
          Component.literal("Délier").withStyle(ChatFormatting.RED), Component.literal("Annuler")));
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0 && !menu.getSlot(0).getItem().isEmpty())
        {
            final ItemStack weapon = menu.getSlot(0).getItem();
            final List<Rangee> rows = rows(weapon);
            for (int i = page; i < rows.size() && i < page + PAGE; i++)
            {
                final Ligne hit = hit(rows.get(i), leftPos + ROWS_X, topPos + ROWS_Y + (i - page) * ROW_H, mouseX, mouseY);
                if (hit == null)
                {
                    continue;
                }
                if (hit.state.state == SpellBinding.State.ApplyState.ALREADY_APPLIED)
                {
                    if (menu.allowUnbinding())
                    {
                        confirmUnbind(hit);
                    }
                }
                else if (hit.state.state == SpellBinding.State.ApplyState.APPLICABLE && payable(CoutLiaison.prix(hit.tier)))
                {
                    click(hit.index);
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * The spell under the mouse in this row, by the same layout as {@link #renderRow}.
     */
    @Nullable
    private Ligne hit(final Rangee row, final int x, final int y, final double mouseX, final double mouseY)
    {
        final long price = CoutLiaison.prix(row.tier);
        final boolean offered = row.lignes.stream().anyMatch(l -> l.state.state == SpellBinding.State.ApplyState.APPLICABLE);
        final int tagX = x + ROW_W - 4 - tagWidth(price, offered);
        final int n = row.lignes.size();
        final int spacing = Math.max(1, (tagX - 3 - (x + 2) - n * ICON) / (n + 1));
        int ix = x + 2 + spacing;
        for (final Ligne ligne : row.lignes)
        {
            if (Ui.inside(mouseX, mouseY, ix, y + 4, ICON, ICON))
            {
                return ligne;
            }
            ix += spacing + ICON;
        }
        return null;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        if (up.visible)
        {
            page -= (int) Math.signum(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected boolean hasClickedOutside(final double mouseX, final double mouseY, final int left, final int top, final int button)
    {
        // The frame runs from the band above the menu's top to its standard height below
        return !Ui.inside(mouseX, mouseY, leftPos, topPos - BAND, FRAME_W, FRAME_H);
    }
}
