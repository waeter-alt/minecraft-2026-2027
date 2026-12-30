package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.production.ArtisanNetwork;
import fr.kodistan.interregne.production.RecipeLevels;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A crafter's recipes as a grid of icons by hut level, like the Joaillier's shop: every recipe of its trade, those its
 * level does not reach yet greyed with a padlock. A click shows what the recipe takes and makes, with the button that
 * switches it on or off (Shift-click switches it at once). The crafter knows them all from the start
 * ({@code production/ArtisanRecipes}): nobody teaches it anything. The server sends the state ({@code ArtisanNetwork}).
 */
public final class ArtisanRecipesScreen extends ModuleScreen
{
    private static final int CELL = 24;
    private static final int PLATE = 22;

    private static final String MENU_FULL = "Menu du restaurant complet : retire un plat d'abord.";
    private static final String MENU_KEPT = "Le menu garde sa dernière place à ce que cuit le restaurant : ajoute ce plat depuis le restaurant.";

    /**
     * A recipe as the server sent it; {@code waiting}: a dish that is on but finds no room on the restaurant's menu,
     * {@code held}: one the menu keeps its last place from. {@code other}: a kitchen's recipe that is no dish;
     * {@code missing}: what neither the warehouse nor this kitchen holds for it.
     */
    private record Entry(String key, int level, RecipeLevels.State state, boolean custom, List<ItemStack> outputs, List<List<ItemStack>> variants,
                         String needs, boolean waiting, boolean held, boolean other, List<ItemStack> missing)
    {
        ItemStack icon()
        {
            return outputs.isEmpty() ? ItemStack.EMPTY : outputs.get(0);
        }

        String name()
        {
            return icon().isEmpty() ? key : icon().getHoverName().getString();
        }
    }

    /** Fake state for the next window, never asked of the server (UiShot). */
    @Nullable
    private static CompoundTag preview;

    private final String moduleId;
    private final boolean previewing;
    @Nullable
    private List<Entry> entries;
    private int level;
    @Nullable
    private String selected;
    /** The dish the tutorial's arrow points at, chosen by the server; empty for none. */
    private String target = "";
    /** Where the scrolled grid starts on screen this frame. */
    private int gridTop;

    private ArtisanRecipesScreen(final IBuildingView building, final String moduleId, @Nullable final Screen parent)
    {
        // The name of its entry in the left column: a hut may have two (« Recettes » and « Cuisson »)
        super(Component.translatable("com.minecolonies.coremod.gui.workerhuts.recipe." + moduleId).getString(), building, parent, 420);
        this.moduleId = moduleId;
        this.previewing = preview != null;
        if (preview != null)
        {
            accept(preview);
        }
    }

    public static void open(final IBuildingView building, final String moduleId, @Nullable final Screen parent)
    {
        Minecraft.getInstance().setScreen(new ArtisanRecipesScreen(building, moduleId, parent));
    }

    /**
     * The next window shows this state (as {@code ArtisanNetwork.state} writes it) and asks the server nothing (UiShot);
     * null to stop.
     */
    public static void preview(@Nullable final CompoundTag state)
    {
        preview = state;
    }

    /**
     * The server's answer: shown if the window it is for is open.
     */
    public static void receive(final CompoundTag state)
    {
        if (state.contains("bloque"))
        {
            if (Minecraft.getInstance().screen instanceof HutScreen hutte)
            {
                hutte.platBloque(state);
            }
            return;
        }
        if (Minecraft.getInstance().screen instanceof ArtisanRecipesScreen open && !open.previewing
              && open.building.getColony().getID() == state.getInt("colony") && open.building.getPosition().asLong() == state.getLong("pos")
              && open.moduleId.equals(state.getString("module")))
        {
            open.accept(state);
        }
    }

    @Override
    protected void init()
    {
        super.init();
        if (!previewing && entries == null)
        {
            send(ArtisanNetwork.Action.OPEN, "");
        }
    }

    private void send(final int action, final String key)
    {
        PacketDistributor.sendToServer(new ArtisanNetwork.Action(building.getColony().getID(), building.getPosition(), moduleId, action, key));
    }

    private void accept(final CompoundTag state)
    {
        final HolderLookup.Provider registries = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.registryAccess();
        if (registries == null)
        {
            return;
        }
        level = state.getInt("level");
        final boolean kitchen = state.getBoolean("cuisine");
        final List<Entry> parsed = new ArrayList<>();
        for (final Tag raw : state.getList("entries", Tag.TAG_COMPOUND))
        {
            final CompoundTag tag = (CompoundTag) raw;
            final List<List<ItemStack>> variants = new ArrayList<>();
            for (final Tag variant : tag.getList("v", Tag.TAG_LIST))
            {
                variants.add(stacks((ListTag) variant, registries));
            }
            final RecipeLevels.State[] states = RecipeLevels.State.values();
            parsed.add(new Entry(tag.getString("k"), tag.getInt("l"), states[Math.max(0, Math.min(states.length - 1, tag.getInt("s")))], tag.getBoolean("c"),
              stacks(tag.getList("o", Tag.TAG_COMPOUND), registries), variants, tag.getString("n"), tag.getBoolean("a"), tag.getBoolean("r"),
              kitchen && !tag.getBoolean("p"), stacks(tag.getList("m", Tag.TAG_COMPOUND), registries)));
        }
        // The server sorts by English names: by the player's language here
        parsed.sort(java.util.Comparator.comparing(Entry::other).thenComparingInt(Entry::level).thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        entries = parsed;
        target = state.getString("vise");
        if (previewing)
        {
            // UiShot: the card that says the menu is full, when there is one
            parsed.stream().filter(Entry::waiting).findFirst().ifPresent(entry -> selected = entry.key());
        }
        // The dish the tutorial proposes is on the card already: its arrow goes to the button, not over the grid
        final var suivi = fr.kodistan.interregne.client.tutorial.ClientTutorial.suivi();
        final boolean propose = previewing || suivi != null && suivi.id().equals(fr.kodistan.interregne.tutorial.Parcours.CUISINE);
        if (selected == null && propose && parsed.stream().anyMatch(entry -> entry.key().equals(target)))
        {
            selected = target;
        }
        if (selected == null && !parsed.isEmpty())
        {
            // One that is on, first the one that lacks something: of two dishes of the same name, the other read as his, cut
            selected = parsed.stream().filter(entry -> entry.state() == RecipeLevels.State.ON)
              .min(java.util.Comparator.comparing(entry -> entry.missing().isEmpty())).orElse(parsed.get(0)).key();
        }
    }

    private static List<ItemStack> stacks(final ListTag list, final HolderLookup.Provider registries)
    {
        final List<ItemStack> stacks = new ArrayList<>();
        for (final Tag tag : list)
        {
            final ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) tag);
            if (!stack.isEmpty())
            {
                stacks.add(stack);
            }
        }
        return stacks;
    }

    @Nullable
    private Entry selectedEntry()
    {
        if (entries == null)
        {
            return null;
        }
        for (final Entry entry : entries)
        {
            if (entry.key().equals(selected))
            {
                return entry;
            }
        }
        return null;
    }

    private void toggle(final Entry entry)
    {
        if (entry.state() == RecipeLevels.State.ON || entry.state() == RecipeLevels.State.OFF)
        {
            if (previewing)
            {
                return;
            }
            send(entry.state() == RecipeLevels.State.ON ? ArtisanNetwork.Action.OFF : ArtisanNetwork.Action.ON, entry.key());
        }
    }

    // --- The fixed top: summary, then the selected recipe ---

    @Override
    protected int renderTop(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        if (entries == null)
        {
            y += Ui.banner(graphics, font, x, y, width, Ui.State.WAIT, "Chargement…", "");
            return y + 20;
        }
        gridTop = summary(graphics, mouseX, mouseY, x, y, width);
        return gridTop;
    }

    private int summary(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        int on = 0;
        int known = 0;
        for (final Entry entry : entries)
        {
            on += entry.state() == RecipeLevels.State.ON ? 1 : 0;
            known += entry.state() != RecipeLevels.State.LOCKED ? 1 : 0;
        }
        final String title = on + " en marche sur " + known;
        y += Ui.banner(graphics, font, x, y, width, on == 0 ? Ui.State.WAIT : Ui.State.OK, title, "");
        y += 18;
        final Entry entry = selectedEntry();
        if (entry == null)
        {
            return y;
        }
        return detail(graphics, mouseX, mouseY, x, y, width, entry) + 4;
    }

    /**
     * The selected recipe: its result and the button that switches it, then what it takes → what it makes, then what it needs.
     */
    private int detail(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final Entry entry)
    {
        // Laid out once to know its height, then drawn over its card
        final int height = detailHeight(entry, width);
        Ui.card(graphics, x, y, width, height, false, false, false);
        int ry = y + 4;

        // Result and button
        final String action = switch (entry.state())
        {
            case ON -> "Couper";
            case OFF -> "Activer";
            default -> null;
        };
        int right = x + width - 4;
        if (action != null)
        {
            final int bw = buttonWidth(action);
            right -= bw;
            button(graphics, mouseX, mouseY, right, ry + 1, action, entry.state() == RecipeLevels.State.OFF ? Ui.ButtonStyle.PRIMARY : Ui.ButtonStyle.SECONDARY,
              !previewing, null, () -> toggle(entry));
            // Another dish than the one proposed does as well
            if (!target.isEmpty() && entry.state() == RecipeLevels.State.OFF && !entry.other())
            {
                Anchors.mark(Anchors.CUISINE_ACTIVER, right, ry + 1, bw, 14);
            }
            right -= 4;
        }
        else
        {
            final String why = entry.state() == RecipeLevels.State.LOCKED ? "Niveau " + entry.level() + " requis" : "Recherche requise";
            final int cw = font.width(why) + 8 + (entry.state() == RecipeLevels.State.LOCKED ? Ui.LOCK_W + 3 : 0);
            right -= cw;
            Ui.chip(graphics, font, right, ry + 2, (entry.state() == RecipeLevels.State.LOCKED ? "   " : "") + why, Palette.PAPER_DARK, Palette.INK, false, false);
            if (entry.state() == RecipeLevels.State.LOCKED)
            {
                Ui.lock(graphics, right + 4, ry + 3, Palette.INK);
            }
            right -= 4;
        }
        final ItemStack icon = entry.icon();
        graphics.renderItem(icon, x + 4, ry);
        addSlot(x + 4, ry, 16, icon, mouseY);
        final String state = switch (entry.state())
        {
            case ON -> "en marche";
            case OFF -> "coupée";
            case LOCKED -> "verrouillée";
            case WAITING -> "en attente";
        };
        final int nameX = x + 24;
        graphics.drawString(font, Component.literal(Ui.fitBold(font, entry.name(), right - nameX)).withStyle(ChatFormatting.BOLD), nameX, ry, Palette.INK, false);
        graphics.drawString(font, Ui.fit(font, state, right - nameX), nameX, ry + 9, entry.state() == RecipeLevels.State.ON ? Palette.GREEN : Palette.MUTED, false);
        ry += 20;

        // Takes → makes, wrapping like words
        final List<ItemStack> takes = entry.variants().isEmpty() ? List.of()
                                        : entry.variants().get((int) (Util.getMillis() / 1500 % entry.variants().size()));
        int ix = x + 4;
        final int max = x + width - 4;
        for (final ItemStack stack : takes)
        {
            if (ix + 18 > max)
            {
                ix = x + 4;
                ry += 18;
            }
            stack(graphics, stack, ix, ry, mouseY);
            ix += 18;
        }
        final String arrow = "→";
        if (ix + 4 + font.width(arrow) + 18 > max)
        {
            ix = x + 4;
            ry += 18;
        }
        else
        {
            ix += 4;
        }
        graphics.drawString(font, arrow, ix, ry + 4, Palette.MUTED, false);
        ix += font.width(arrow) + 4;
        for (final ItemStack stack : entry.outputs())
        {
            if (ix + 18 > max)
            {
                ix = x + 4;
                ry += 18;
            }
            stack(graphics, stack, ix, ry, mouseY);
            ix += 18;
        }
        ry += 18;
        for (final String line : notes(entry))
        {
            final int color = line.equals(MENU_FULL) ? Palette.RED : Palette.MUTED;
            for (final var part : font.split(Component.literal(line), width - 8))
            {
                graphics.drawString(font, part, x + 4, ry, color, false);
                ry += 10;
            }
        }
        return y + height;
    }

    private void stack(final GuiGraphics graphics, final ItemStack stack, final int ix, final int iy, final int mouseY)
    {
        graphics.renderItem(stack, ix, iy);
        graphics.renderItemDecorations(font, stack, ix, iy);
        addSlot(ix, iy, 16, stack, mouseY);
    }

    private List<String> notes(final Entry entry)
    {
        final List<String> notes = new ArrayList<>();
        if (entry.waiting())
        {
            notes.add(MENU_FULL);
        }
        if (entry.held())
        {
            notes.add(MENU_KEPT);
        }
        if (!entry.missing().isEmpty())
        {
            notes.add("Il manque : " + entry.missing().stream().map(s -> s.getCount() + " " + s.getHoverName().getString())
              .collect(java.util.stream.Collectors.joining(", ")) + ".");
        }
        if (!entry.needs().isEmpty())
        {
            notes.add("Il lui faut : " + Component.translatable(entry.needs()).getString());
        }
        if (entry.variants().size() > 1)
        {
            notes.add(entry.variants().size() + " variantes, une par matière : toutes suivent ce réglage.");
        }
        if (entry.state() == RecipeLevels.State.WAITING)
        {
            notes.add("Débloquée par une recherche de l'hôtel de ville.");
        }
        return notes;
    }

    /** The detail card's height, laid out as {@link #detail} draws it. */
    private int detailHeight(final Entry entry, final int width)
    {
        int ry = 4 + 20;
        final List<ItemStack> takes = entry.variants().isEmpty() ? List.of() : entry.variants().get(0);
        int widest = 0;
        for (final List<ItemStack> variant : entry.variants())
        {
            widest = Math.max(widest, variant.size());
        }
        final int max = width - 4;
        int ix = 4;
        for (int i = 0; i < Math.max(widest, takes.size()); i++)
        {
            if (ix + 18 > max)
            {
                ix = 4;
                ry += 18;
            }
            ix += 18;
        }
        final String arrow = "→";
        if (ix + 4 + font.width(arrow) + 18 > max)
        {
            ix = 4;
            ry += 18;
        }
        else
        {
            ix += 4;
        }
        ix += font.width(arrow) + 4;
        for (int i = 0; i < entry.outputs().size(); i++)
        {
            if (ix + 18 > max)
            {
                ix = 4;
                ry += 18;
            }
            ix += 18;
        }
        ry += 18;
        for (final String line : notes(entry))
        {
            ry += 10 * font.split(Component.literal(line), width - 8).size();
        }
        return ry + 2;
    }

    // --- The grid, by level ---

    @Override
    protected int renderBody(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width)
    {
        if (entries == null)
        {
            return y;
        }
        if (entries.isEmpty())
        {
            graphics.drawString(font, "Aucune recette pour ce métier.", x + 2, y + 2, Palette.MUTED, false);
            return y + 14;
        }
        final int cols = Math.max(1, width / CELL);
        for (int tier = 1; tier <= RecipeLevels.MAX; tier++)
        {
            final List<Entry> in = new ArrayList<>();
            for (final Entry entry : entries)
            {
                if (!entry.other() && Math.max(1, Math.min(RecipeLevels.MAX, entry.level())) == tier)
                {
                    in.add(entry);
                }
            }
            if (in.isEmpty())
            {
                continue;
            }
            int hx = x + 1;
            hx += Ui.levelBadge(graphics, font, hx, y, "Niveau " + tier, tier) + 4;
            if (tier > level)
            {
                Ui.lock(graphics, hx, y + 1, Palette.MUTED);
            }
            y += 15;
            for (int i = 0; i < in.size(); i++)
            {
                tile(graphics, mouseX, mouseY, x + (i % cols) * CELL, y + (i / cols) * CELL, in.get(i));
            }
            y += (in.size() + cols - 1) / cols * CELL + 4;
        }
        final List<Entry> others = entries.stream().filter(Entry::other).toList();
        if (!others.isEmpty())
        {
            Ui.label(graphics, font, "AUTRES RECETTES", x + 1, y + 2);
            y += 15;
            for (int i = 0; i < others.size(); i++)
            {
                tile(graphics, mouseX, mouseY, x + (i % cols) * CELL, y + (i / cols) * CELL, others.get(i));
            }
            y += (others.size() + cols - 1) / cols * CELL + 4;
        }
        return y;
    }

    private void tile(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final Entry entry)
    {
        final boolean over = Ui.inside(mouseX, mouseY, x, y, PLATE, PLATE);
        final boolean on = entry.key().equals(selected);
        final boolean dim = entry.state() != RecipeLevels.State.ON;
        final int fill = dim ? Palette.PAPER_DARK : over ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
        Ui.plate(graphics, x, y, x + PLATE, y + PLATE, fill, on ? Palette.SELECTED : over ? Palette.EDGE : entry.state() == RecipeLevels.State.ON ? Palette.GREEN : Palette.RULE,
          fill);
        if (on)
        {
            graphics.renderOutline(x + 1, y + 1, PLATE - 2, PLATE - 2, Palette.SELECTED);
        }
        graphics.renderItem(entry.icon(), x + 3, y + 3);
        if (dim)
        {
            // Items render in depth: the veil and the marks go above them
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 250);
            graphics.fill(x + 1, y + 1, x + PLATE - 1, y + PLATE - 1, entry.state() == RecipeLevels.State.OFF ? 0x66DCC48E : 0x99DCC48E);
            if (entry.state() == RecipeLevels.State.LOCKED || entry.state() == RecipeLevels.State.WAITING)
            {
                Ui.lock(graphics, x + PLATE - Ui.LOCK_W - 1, y + PLATE - Ui.LOCK_H - 1, Palette.INK);
            }
            graphics.pose().popPose();
        }
        else
        {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 250);
            graphics.drawString(font, "✔", x + PLATE - 8, y + PLATE - 9, Palette.GREEN, false);
            graphics.pose().popPose();
        }
        if (over)
        {
            final String state = switch (entry.state())
            {
                case ON -> "en marche · Maj+clic : couper";
                case OFF -> "coupée · Maj+clic : activer";
                case LOCKED -> "niveau " + entry.level() + " requis";
                case WAITING -> "attend une recherche";
            };
            hint = entry.name() + " — " + state;
        }
        if (entry.key().equals(target))
        {
            // The visible band of the grid, as PageScreen cuts it
            Anchors.mark(Anchors.CUISINE_PLAT, x, y, PLATE, PLATE, gridTop, y0 + h - 5);
        }
        addHit(x, y, PLATE, PLATE, () -> {
            if (Screen.hasShiftDown())
            {
                toggle(entry);
            }
            selected = entry.key();
        });
    }
}
