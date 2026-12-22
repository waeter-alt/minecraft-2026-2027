package fr.kodistan.interregne.client.catalogue;

import com.ldtteam.structurize.storage.StructurePackMeta;
import com.ldtteam.structurize.storage.StructurePacks;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.dev.DevOverrides;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.ScrollGrid;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.client.walls.ClientWalls;
import fr.kodistan.interregne.client.walls.WallPlannerScreen;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.HutQuotas;
import fr.kodistan.interregne.colony.UniqueHuts;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.build.PathCard;
import fr.kodistan.interregne.network.WallSyncPayload;
import fr.kodistan.interregne.tutorial.TutorialSpeed;
import fr.kodistan.interregne.region.Crate;
import fr.kodistan.interregne.region.CrateRequirements;
import fr.kodistan.interregne.walls.WallLevels;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The build catalogue: what to build, sorted by chain of production, with its price and what it brings, on one page.
 * Opens when the build wand is used; "Placer" hands the blueprint to the build mode, which places it from above.
 * <p>
 * Everything is always shown: what the town hall's level does not unlock yet stays on the page, greyed with a padlock and the
 * level that opens it, to make the player want to raise the town hall ({@link BuildingUnlocks} holds the table).
 */
public final class CatalogueScreen extends ParchmentScreen
{
    private static final int RIGHT_W = 138;
    private static final int CARD_H = 32;
    private static final int CARD_MIN_W = 100;
    private static final int GAP = 4;
    /** Between the amenities' two big cards and their list: plainly more than between two cards. */
    private static final int HEAD_GAP = 16;
    /** What the two big cards leave under them: the gap, then two whole rows of the list; one on a screen too low for two. */
    private static final int HEAD_ROOM = HEAD_GAP + 2 * CARD_H + GAP;
    private static final int HEAD_ROOM_LOW = HEAD_GAP + CARD_H;
    private static final int ROW = 17;
    private static final int STYLE_H = 28;
    private static final int STYLE_RAIL_H = 22;
    private static final int RAIL_CELL = 24;
    private static final int WALL_BUTTON_H = 26;

    private static CatalogueIndex.Need lastNeed = CatalogueIndex.Need.FUNDAMENTALS;

    private final BlockPos anchor;
    private CompletableFuture<List<CatalogueIndex.Entry>> loading;
    private boolean loaded;
    private int ticks;
    private List<CatalogueIndex.Entry> entries = List.of();
    private CatalogueIndex.Need need = lastNeed;
    @Nullable
    private CatalogueIndex.Entry selected;
    private int variant;
    private final ScrollGrid grid = new ScrollGrid(2, GAP);
    private final Map<CatalogueIndex.Entry, List<MutableComponent>> requirements = new HashMap<>();
    private final List<int[]> variantSquares = new ArrayList<>();
    private final List<Ui.Slot> flowSlots = new ArrayList<>();
    /** The town hall's level, read each tick: what the locks compare to. */
    private int townHallLevel;
    /** Whether the Style gallery was ever opened, read once: the button wears a dot until then. */
    private final boolean styleSeen = StyleScreen.seen();
    private int fullNavWidth = -1;
    /** Where the Murailles page's two buttons sit this frame, {x, y, width, height}; null when not shown or not usable. */
    @Nullable
    private int[] wallPlanButton;
    @Nullable
    private int[] wallHubButton;
    /** « Ouvrir » under the selected card, {x, y, width, height}, and the building it opens; null when the town has none built. */
    @Nullable
    private int[] openButton;
    @Nullable
    private IBuildingView openTarget;
    /**
     * Opened with nothing chosen (Duncan's points 1 and 12): no category, no card, « Placer » greyed, until the player
     * clicks a category himself. Set at each opening while {@link ClientTutorial#freshCatalogue()} says so.
     */
    private boolean fresh;
    /** The category's starred card was brought into view since it was chosen (or the plans loaded): the player scrolls freely after. */
    private boolean starShown;
    /** The card the tutorial's frame is on, when it is scrolled out of sight: index in the list and side (-1 above, 1 below), else -1. */
    private int tutoCachee = -1;
    private int tutoCote;
    /** That card's anchor, once brought into view by the catalogue itself: once per card, the player scrolls freely after. */
    @Nullable
    private String tutoMontree;

    private CatalogueScreen(final BlockPos anchor, @Nullable final Screen parent)
    {
        super(Component.literal("Que veux-tu construire ?"), parent);
        this.anchor = anchor;
        this.fresh = ClientTutorial.freshCatalogue();
    }

    /**
     * Opens the catalogue around this position; closing it returns to {@code parent} (the build mode, when it was open).
     */
    public static void open(final BlockPos anchor, @Nullable final Screen parent)
    {
        net.minecraft.client.Minecraft.getInstance().setScreen(new CatalogueScreen(anchor, parent));
    }

    /**
     * Opens the catalogue on one category, for the UiShot dev capture tool.
     */
    public static void openForUiShot(final BlockPos anchor, final CatalogueIndex.Need need)
    {
        lastNeed = need;
        open(anchor, null);
    }

    /**
     * For UiShot: this category shown as if the player had clicked it (past the tutorial's « choose a category » opening).
     */
    public void categoryForUiShot(final CatalogueIndex.Need each)
    {
        fresh = false;
        need = each;
        lastNeed = each;
        starShown = false;
        tutoMontree = null;
        grid().reset();
    }

    /**
     * Opens the style gallery directly, skipping the catalogue click, for the UiShot dev capture tool.
     */
    public static void openStyleGalleryForUiShot(final BlockPos anchor)
    {
        net.minecraft.client.Minecraft.getInstance().setScreen(new StyleScreen(new CatalogueScreen(anchor, null)));
    }

    @Override
    protected void init()
    {
        super.init();
        if (loading == null)
        {
            reload();
        }
        if (!fresh)
        {
            Signals.fire(Signals.CATALOGUE_CATEGORY, need.name());
        }
    }

    /**
     * Whether a card is chosen for the player (a category opened, the catalogue loaded): never during the tutorial's
     * course, where he clicks the card himself (Duncan's point 12). Outside it (course done, skipped), as before.
     */
    private static boolean autoSelect()
    {
        return !inCourse();
    }

    private static boolean inCourse()
    {
        return ClientTutorial.actif() && ClientTutorial.suivi() != null;
    }

    void reload()
    {
        StructurePacks.ensureSelectedPack();
        StylePacks.ensureOfferedSelection();
        final StructurePackMeta pack = StructurePacks.getSelectedPack();
        loaded = false;
        loading = pack == null || minecraft.level == null ? CompletableFuture.completedFuture(List.of())
          : CatalogueIndex.of(pack.getName(), minecraft.level.registryAccess());
        CatalogueIndex.preloadAll();
        tick();
    }

    @Override
    public void tick()
    {
        townHallLevel = readTownHallLevel();
        // The colony's research reaches the client after a while: check the locks again every second
        if (++ticks % 20 == 0)
        {
            requirements.clear();
        }
        if (!loaded && loading != null && loading.isDone())
        {
            loaded = true;
            final String previous = selected == null ? null : selected.key();
            entries = loading.getNow(List.of());
            starShown = false;
            tutoMontree = null;
            requirements.clear();
            selected = null;
            variant = 0;
            visible().stream().filter(e -> e.key().equals(previous)).findFirst()
              .or(() -> autoSelect() ? visible().stream().findFirst() : java.util.Optional.empty()).ifPresent(this::select);
        }
    }

    // --- The town hall's level ---

    @Nullable
    private IColonyView colonyView()
    {
        return minecraft == null || minecraft.level == null ? null : IColonyManager.getInstance().getClosestColonyView(minecraft.level, anchor);
    }

    private int readTownHallLevel()
    {
        if (DevOverrides.townHallLevel != null)
        {
            return DevOverrides.townHallLevel;
        }
        final IColonyView colony = colonyView();
        final IBuildingView townHall = colony == null ? null : colony.getTownHall();
        return townHall == null ? 0 : townHall.getBuildingLevel();
    }

    /**
     * Whether the whole category waits for a higher town hall: Aménagements, Décoration and Murailles show a banner, not cards.
     */
    private boolean categoryLocked(final CatalogueIndex.Need each)
    {
        return each.unlockLevel() > townHallLevel;
    }

    private boolean levelLocked(final CatalogueIndex.Entry entry)
    {
        return entry.unlockLevel() > townHallLevel;
    }

    private boolean unavailable(final CatalogueIndex.Entry entry)
    {
        return levelLocked(entry) || atQuota(entry) || locked(entry);
    }

    /**
     * How many of this building the colony has, built or still a construction site.
     */
    private int countBuilt(final CatalogueIndex.Entry entry)
    {
        if (DevOverrides.hutCount != null && HutQuotas.has(entry.buildingId()))
        {
            return DevOverrides.hutCount;
        }
        final IColonyView colony = colonyView();
        if (entry.hut() == null || colony == null)
        {
            return 0;
        }
        int count = 0;
        for (final var building : colony.getBuildings())
        {
            if (building.getBuildingType().getRegistryName().getPath().equals(entry.buildingId()))
            {
                count++;
            }
        }
        return count;
    }

    /**
     * A building the town hall allows only so many of (the mines), when the colony has them all: greyed until a higher town hall.
     */
    private boolean atQuota(final CatalogueIndex.Entry entry)
    {
        return HutQuotas.has(entry.buildingId()) && !levelLocked(entry) && HutQuotas.atQuota(entry.buildingId(), countBuilt(entry), townHallLevel);
    }

    /**
     * The category's cards: those the town hall has unlocked first, in the unlock table's order, then the locked ones by the level
     * that opens them. A building already built is a status, not a reason to sink to the end.
     */
    private List<CatalogueIndex.Entry> visible()
    {
        if (fresh || need == CatalogueIndex.Need.WALLS || categoryLocked(need))
        {
            return List.of();
        }
        // A card never changes place while the town stays at its level: the catalogue's own order (CatalogueIndex.rank), what
        // waits for a level of the town hall after the rest. Stars first and built ones last moved the cards at each step:
        // the Académie took the Caserne's row once it was built, and the player, clicking from memory, placed a Tour de
        // garde (naif-1b, 109). A card out of sight is brought into view by its star or the tutorial's frame instead
        final Comparator<CatalogueIndex.Entry> order = Comparator.comparingInt((CatalogueIndex.Entry e) -> etat(e) == CarteEtat.VERROUILLE ? 1 : 0)
          .thenComparingInt(e -> etat(e) == CarteEtat.VERROUILLE ? e.unlockLevel() : 0).thenComparingInt(CatalogueIndex::rank);
        return entries.stream().filter(e -> e.need() == need).sorted(order).toList();
    }

    /**
     * What the card says: placeable (no mark), waiting for a level, or no longer placeable (unique built, quota reached).
     */
    private CarteEtat etat(final CatalogueIndex.Entry entry)
    {
        final boolean unique = entry.hut() != null && UniqueHuts.isUnique(entry.buildingId());
        return CarteEtat.de(unique, unique && existing(entry) != null ? 1 : 0, atQuota(entry), levelLocked(entry) || locked(entry));
    }

    /**
     * The building a card shows as its status: the unique one (built or a site), or, for a type that can no longer be placed,
     * the nearest one built. A Mine built and at its maximum wore the padlock and the grey veil (naif-5b, 070-072).
     */
    @Nullable
    private com.minecolonies.api.colony.buildings.views.IBuildingView bati(final CatalogueIndex.Entry entry)
    {
        final var unique = existing(entry);
        if (unique != null || entry.hut() == null || !unavailable(entry))
        {
            return unique;
        }
        return nearestBuilt(entry.buildingId());
    }

    /**
     * This colony's own copy of a building it may have only once, built or still a construction site; null when it has none.
     */
    @Nullable
    private com.minecolonies.api.colony.buildings.views.IBuildingView existing(final CatalogueIndex.Entry entry)
    {
        if (entry.hut() == null || minecraft.level == null || !UniqueHuts.isUnique(entry.buildingId()))
        {
            return null;
        }
        final IColonyView colony = colonyView();
        if (colony == null)
        {
            return null;
        }
        for (final var building : colony.getBuildings())
        {
            if (building.getBuildingType().getRegistryName().getPath().equals(entry.buildingId()))
            {
                return building;
            }
        }
        return null;
    }

    /**
     * The buildings an open objective of the tutorial asks and the town has not placed yet: their cards and categories wear a
     * golden star (conception 3, « Repères permanents »).
     */
    private static java.util.Set<String> stars()
    {
        return avecOuvrir(ClientTutorial.demandes());
    }

    /**
     * The full star: the one building the card's task of the moment asks, not every building of its objective (naif-3, 070
     * and 128: « Construis la banque » with a full star on the mine, two full stars in Armée).
     */
    private static java.util.Set<String> suivies()
    {
        final fr.kodistan.interregne.tutorial.Parcours.Tache tache = ClientTutorial.tache();
        final java.util.Set<String> du = tache != null && tache.type() == fr.kodistan.interregne.tutorial.Parcours.Tache.Type.BATIR
                                           && ClientTutorial.demandesSuivies().contains(tache.cle()) ? java.util.Set.of(tache.cle()) : java.util.Set.of();
        return avecOuvrir(du);
    }

    /**
     * The building the followed task opens (to harvest, recruit, upgrade…) is starred too: its card offers « Ouvrir ».
     */
    private static java.util.Set<String> avecOuvrir(final java.util.Set<String> types)
    {
        final String ouvrir = ClientTutorial.aOuvrir();
        if (ouvrir == null)
        {
            return types;
        }
        final java.util.Set<String> all = new java.util.LinkedHashSet<>(types);
        all.add(ouvrir);
        return all;
    }

    private static boolean starred(final CatalogueIndex.Entry entry, final java.util.Set<String> stars)
    {
        return entry.hut() != null && stars.contains(entry.buildingId());
    }

    private boolean starred(final CatalogueIndex.Need each, final java.util.Set<String> stars)
    {
        return !stars.isEmpty() && entries.stream().anyMatch(e -> e.need() == each && starred(e, stars));
    }

    /**
     * A small golden star with a dark edge, its top-left corner here (9 × 9 GUI pixels).
     */
    static void star(final GuiGraphics graphics, final net.minecraft.client.gui.Font font, final int x, final int y)
    {
        star(graphics, font, x, y, false);
    }

    /**
     * The star, or for {@code pale} only its pale outline: an open objective the card does not follow (tour 1, T5).
     */
    static void star(final GuiGraphics graphics, final net.minecraft.client.gui.Font font, final int x, final int y, final boolean pale)
    {
        if (pale)
        {
            final int line = 0xFFB89A5E;
            graphics.drawString(font, "☆", x, y, line, false);
            return;
        }
        final int edge = 0xFF4A2E0C;
        graphics.drawString(font, "★", x - 1, y, edge, false);
        graphics.drawString(font, "★", x + 1, y, edge, false);
        graphics.drawString(font, "★", x, y - 1, edge, false);
        graphics.drawString(font, "★", x, y + 1, edge, false);
        graphics.drawString(font, "★", x, y, 0xFFF2C230, false);
    }

    private void select(final CatalogueIndex.Entry entry)
    {
        selected = entry;
        variant = 0;
        Signals.fire(Signals.CATALOGUE_SELECT, selectionId(entry));
    }

    /**
     * How the tutorial names a card: its building id, or the plan's name for a plan without hut.
     */
    private static String selectionId(final CatalogueIndex.Entry entry)
    {
        return entry.hut() != null ? entry.buildingId() : entry.name();
    }

    /**
     * A full card's status on one line under the name, the short form (« Hôtel niv. 3 ») when the sentence does not fit: a third
     * line would touch the card's bottom, and the right panel keeps the whole sentence.
     */
    private List<String> quotaLines(final CatalogueIndex.Entry entry, final int cardW)
    {
        final String text = HutQuotas.cardText(entry.buildingId(), countBuilt(entry), townHallLevel);
        final boolean more = HutQuotas.nextLevel(entry.buildingId(), townHallLevel) > 0;
        final int width = cardW - 25 - (more ? Ui.LOCK_W + 3 : 0) - 4;
        return List.of(font.width(text) <= width ? text : HutQuotas.cardShort(entry.buildingId(), countBuilt(entry), townHallLevel));
    }

    private List<MutableComponent> requirementsOf(final CatalogueIndex.Entry entry)
    {
        final List<MutableComponent> own = requirementsOfMineColonies(entry);
        final String unique = uniqueRefusal(entry);
        final boolean capped = atQuota(entry);
        if (unique == null && !capped && !levelLocked(entry))
        {
            return own;
        }
        final List<MutableComponent> all = new ArrayList<>();
        if (levelLocked(entry))
        {
            all.add(Component.literal("Hôtel de ville niveau " + entry.unlockLevel() + " requis.").withStyle(ChatFormatting.RED));
        }
        all.addAll(own);
        if (unique != null)
        {
            all.add(Component.literal(unique).withStyle(ChatFormatting.RED));
        }
        if (capped)
        {
            all.add(Component.literal(HutQuotas.message(entry.buildingId(), townHallLevel)).withStyle(ChatFormatting.RED));
        }
        return all;
    }

    /**
     * A building a colony has only once, when this colony already has it: greyed even in creative, where MineColonies' own
     * requirements are skipped. Not cached, a building may have been built since the window opened.
     */
    private String uniqueRefusal(final CatalogueIndex.Entry entry)
    {
        final var building = existing(entry);
        return building == null ? null
          : UniqueHuts.message(entry.buildingId(), building.getColony().getName(), building.getPosition());
    }

    private List<MutableComponent> requirementsOfMineColonies(final CatalogueIndex.Entry entry)
    {
        if (entry.hut() == null || minecraft.player == null || minecraft.level == null)
        {
            return List.of();
        }
        return requirements.computeIfAbsent(entry, e -> {
            try
            {
                return e.hut().areRequirementsMet(minecraft.level, anchor, minecraft.player) ? List.<MutableComponent>of()
                  : readable(e.hut().getRequirements(minecraft.level, anchor, minecraft.player));
            }
            catch (final RuntimeException ex)
            {
                return List.of();
            }
        });
    }

    /**
     * MineColonies' research lines ("Le/La X nécessite une recherche" / "à l'Université pour construire") as one plain sentence.
     */
    private static List<MutableComponent> readable(final List<MutableComponent> requirements)
    {
        final List<MutableComponent> lines = new ArrayList<>();
        for (final MutableComponent requirement : requirements)
        {
            final String key = requirement.getContents() instanceof TranslatableContents t ? t.getKey() : "";
            if (key.equals("com.minecolonies.coremod.research.item1"))
            {
                lines.add(Component.literal("Se débloque par une recherche à l'Université."));
            }
            else if (!key.equals("com.minecolonies.coremod.research.item2"))
            {
                lines.add(requirement);
            }
        }
        return lines;
    }

    private boolean locked(final CatalogueIndex.Entry entry)
    {
        return !requirementsOfMineColonies(entry).isEmpty();
    }

    private int cost(final CatalogueIndex.Entry entry)
    {
        return entry.hut() != null ? BuildCosts.forLevel(entry.buildingId(), 1) : BuildCosts.forDecoration(entry.blocks());
    }

    private Map<Crate, Integer> crates(final CatalogueIndex.Entry entry)
    {
        return entry.hut() != null ? CrateRequirements.forLevel(1) : CrateRequirements.forDecoration(entry.blocks());
    }

    private long owned()
    {
        if (minecraft.player == null)
        {
            return 0;
        }
        final IColonyView colony = colonyView();
        return Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory())) + ClientTreasury.of(colony);
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        renderLeft(graphics, mouseX, mouseY);
        renderCards(graphics, mouseX, mouseY);
        renderDetail(graphics, mouseX, mouseY);
    }

    // --- Left column: the Style button and the categories ---

    /**
     * Icons only when the window is narrow, or too short to list every category under the Style button; the names then show on hover.
     */
    private boolean rail()
    {
        final boolean tooShort = y0 + 25 + STYLE_H + 6 + CatalogueIndex.Need.values().length * (ROW + 1) > y0 + h - 4;
        return Ui.rail(Ui.navWidth(w)) || tooShort;
    }

    private int railColumns()
    {
        return navTop() + CatalogueIndex.Need.values().length * (ROW + 1) <= y0 + h - 4 ? 1 : 2;
    }

    private int navTop()
    {
        return y0 + 25 + (rail() ? STYLE_RAIL_H : STYLE_H) + 6;
    }

    /**
     * Wide enough for the longest category name, its padlock, and the icon.
     */
    private int fullNavWidth()
    {
        if (fullNavWidth < 0)
        {
            int widest = 0;
            for (final CatalogueIndex.Need each : CatalogueIndex.Need.values())
            {
                widest = Math.max(widest, font.width(each.label()));
            }
            fullNavWidth = Math.max(Ui.NAV_FULL, 6 + 20 + widest + 4 + Ui.LOCK_W + 6);
        }
        return fullNavWidth;
    }

    private int leftW()
    {
        return rail() ? 12 + railColumns() * RAIL_CELL : fullNavWidth();
    }

    /**
     * The Style button: {x, y, width, height}.
     */
    private int[] styleRect()
    {
        return new int[] {x0 + 6, y0 + 25, leftW() - 12, rail() ? STYLE_RAIL_H : STYLE_H};
    }

    /**
     * Where the i-th category sits in the left column: {x, y, width}. One per row with its name, or an icon in a rail.
     */
    private int[] navCell(final int index)
    {
        final int top = navTop();
        if (!rail())
        {
            return new int[] {x0 + 6, top + index * (ROW + 1), leftW() - 12};
        }
        final int columns = railColumns();
        return new int[] {x0 + 6 + (index % columns) * RAIL_CELL, top + (index / columns) * (ROW + 1), RAIL_CELL};
    }

    /**
     * The i-th category's clickable cell, {x, y, width, height}: drawn, clicked and pointed at by the tutorial from this one place.
     */
    private int[] categoryRect(final int index)
    {
        final int[] cell = navCell(index);
        return new int[] {cell[0], cell[1], cell[2], ROW};
    }

    private void renderLeft(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        renderStyleButton(graphics, mouseX, mouseY);
        final int[] style = styleRect();
        Anchors.mark(Anchors.CATALOGUE_STYLE, style[0], style[1], style[2], style[3]);
        int[] nav = null;
        final java.util.Set<String> stars = stars();
        final CatalogueIndex.Need[] needs = CatalogueIndex.Need.values();
        for (int i = 0; i < needs.length; i++)
        {
            final CatalogueIndex.Need each = needs[i];
            final int[] cell = categoryRect(i);
            final boolean on = each == need && !fresh;
            Ui.navItem(graphics, font, cell[0], cell[1], cell[2], Icon.of(each.icon()), rail() ? railLabel(each) : each.label(), on,
              inside(mouseX, mouseY, cell[0], cell[1], cell[2], cell[3]));
            Anchors.mark(Anchors.category(each.name()), cell[0], cell[1], cell[2], cell[3]);
            nav = nav == null ? cell.clone() : union(nav, cell);
            if (starred(each, stars))
            {
                // In a row, where a padlock would sit (left of it when there is one); in a rail, the icon's top-right corner
                final int sx = rail() ? cell[0] + cell[2] - 9 : cell[0] + cell[2] - Ui.LOCK_W - 3 - (categoryLocked(each) ? 11 : 0);
                star(graphics, font, sx, rail() ? cell[1] - 1 : cell[1] + 5, !starred(each, suivies()));
            }
            if (categoryLocked(each))
            {
                if (rail())
                {
                    // Over the icon's corner, on a small patch of paper so it reads on any item
                    final int lx = cell[0] + cell[2] - Ui.LOCK_W - 2;
                    graphics.fill(lx - 1, cell[1] + 7, lx + Ui.LOCK_W + 1, cell[1] + 7 + Ui.LOCK_H + 1, Palette.PAPER_LIGHT);
                    Ui.lock(graphics, lx, cell[1] + 8, Palette.AMBER_TEXT);
                }
                else
                {
                    Ui.lock(graphics, cell[0] + cell[2] - Ui.LOCK_W - 3, cell[1] + 4, on ? Palette.GOLD_TEXT : Palette.AMBER_TEXT);
                }
            }
        }
        if (nav != null)
        {
            // The whole column (large zone): its core is the first tabs, down to Fondamentaux at least
            Anchors.mark(Anchors.CATALOGUE_CATEGORIES, nav[0], nav[1], nav[2], nav[3], nav[0], nav[1], nav[2], Math.min(nav[3], 2 * (ROW + 1)));
        }
        verticalRule(graphics, x0 + leftW());
    }

    /**
     * The rectangle {x, y, width, height} holding both.
     */
    private static int[] union(final int[] a, final int[] b)
    {
        final int x = Math.min(a[0], b[0]);
        final int y = Math.min(a[1], b[1]);
        return new int[] {x, y, Math.max(a[0] + a[2], b[0] + b[2]) - x, Math.max(a[1] + a[3], b[1] + b[3]) - y};
    }

    /**
     * A category's tooltip in a rail, where its name is not drawn: the name, and what the town hall has opened of it.
     */
    private String railLabel(final CatalogueIndex.Need each)
    {
        if (each.group() != null && hasTown())
        {
            return each.label() + " · " + BuildingUnlocks.unlocked(each.group(), townHallLevel) + " / " + BuildingUnlocks.total(each.group());
        }
        return categoryLocked(each) ? each.label() + " · niveau " + each.unlockLevel() : each.label();
    }

    /**
     * The Style button, at the top of the left column: the active style's picture, a label and its name, and a dot until the gallery
     * has been opened once. In a rail only the picture stays, with a tooltip.
     */
    private void renderStyleButton(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int[] r = styleRect();
        final boolean over = inside(mouseX, mouseY, r[0], r[1], r[2], r[3]);
        Ui.plate(graphics, r[0], r[1], r[0] + r[2], r[1] + r[3], over ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        final StructurePackMeta pack = StructurePacks.getSelectedPack();
        final int pictureW = rail() ? r[2] - 6 : 36;
        final int pictureH = r[3] - 6;
        if (pack != null)
        {
            StyleScreen.drawPicture(graphics, pack, r[0] + 3, r[1] + 3, pictureW, pictureH);
            graphics.renderOutline(r[0] + 2, r[1] + 2, pictureW + 2, pictureH + 2, Palette.EDGE);
        }
        final String name = pack == null ? "—" : StyleNames.name(pack);
        if (!rail())
        {
            final int textX = r[0] + 3 + pictureW + 6;
            graphics.drawString(font, "STYLE", textX, r[1] + 5, Palette.GREEN_SOFT, false);
            Icon.of(Items.PAINTING).draw(graphics, textX + font.width("STYLE") + 3, r[1] + 3, 10);
            graphics.drawString(font, fit(name, r[0] + r[2] - 4 - textX), textX, r[1] + 16, Palette.GOLD_TEXT, false);
        }
        if (!styleSeen)
        {
            final int dx = r[0] + r[2] - 8;
            graphics.fill(dx - 1, r[1] + 1, dx + 6, r[1] + 8, Palette.EDGE);
            graphics.fill(dx, r[1] + 2, dx + 5, r[1] + 7, Palette.AMBER);
        }
        if (over)
        {
            graphics.renderTooltip(font, rail() ? Component.literal("Style : " + name + " (changer)") : Component.literal(styleSeen ? "Voir tous les styles" : "Nouveau : voir tous les styles"),
              mouseX, mouseY);
        }
    }

    // --- Centre: the category's page ---

    private int centerLeft()
    {
        return x0 + leftW() + 6;
    }

    private int centerWidth()
    {
        return w - leftW() - RIGHT_W - 12;
    }

    private List<FormattedCharSequence> needDesc()
    {
        return font.split(Component.literal(fresh ? "Choisis une catégorie à gauche." : need.desc()), centerWidth());
    }

    /**
     * What the town hall has opened of the category and of the whole catalogue, or what the category holds.
     */
    private List<FormattedCharSequence> statusLines()
    {
        if (fresh)
        {
            return List.of();
        }
        if (need.group() != null && !hasTown())
        {
            // « 0 / 7 débloqués » before the town hall even stands reads as « nothing to build »
            return List.of();
        }
        if (need.group() != null)
        {
            final String text = BuildingUnlocks.unlocked(need.group(), townHallLevel) + " / " + BuildingUnlocks.total(need.group()) + " débloqués · "
              + BuildingUnlocks.unlocked(townHallLevel) + " / " + BuildingUnlocks.total() + " en tout";
            return font.split(Component.literal(text), centerWidth());
        }
        if ((need == CatalogueIndex.Need.GROUNDS || need == CatalogueIndex.Need.DECORATION) && !categoryLocked(need) && loaded)
        {
            final long plans = entries.stream().filter(e -> e.need() == need).count();
            return font.split(Component.literal(plans + (plans > 1 ? " plans" : " plan")), centerWidth());
        }
        return List.of();
    }

    @Override
    protected boolean showWallet()
    {
        // Gold and Influence belong to a town: the town hall, the only thing to build before, is free
        return hasTown();
    }

    private static boolean hasTown()
    {
        return fr.kodistan.interregne.client.colony.VilleJoueur.aUneVille();
    }

    private int cardsTop()
    {
        // The amenities start with two big cards, the path traced by hand and the terraforming, which have no plan to choose
        return headTop() + (pathCardShown() && !headScrolled() ? headHeight() + HEAD_GAP : 0);
    }

    private boolean headScrolled()
    {
        return pathCardShown() && !grid.headShown();
    }

    private int headTop()
    {
        return y0 + 25 + (needDesc().size() + statusLines().size()) * 9 + 5;
    }

    /**
     * The big cards stay the biggest thing on the page, but never so tall that fewer than two rows of plans show under them, or one
     * when two would squeeze them.
     */
    private int headHeight()
    {
        final int under = y0 + h - 6 - headTop();
        final int room = under - HEAD_ROOM >= PathCard.MIN_HEIGHT ? under - HEAD_ROOM : under - HEAD_ROOM_LOW;
        return Math.max(PathCard.MIN_HEIGHT, Math.min(room, Math.min(PathCard.MAX_HEIGHT, headWidth())));
    }

    private int headWidth()
    {
        return (centerWidth() - GAP) / 2;
    }

    /** The two big cards head the amenities, once that category is unlocked. */
    private boolean pathCardShown()
    {
        return !fresh && need == CatalogueIndex.Need.GROUNDS && !categoryLocked(need);
    }

    private boolean overPathCard(final double mouseX, final double mouseY)
    {
        return pathCardShown() && !headScrolled() && inside(mouseX, mouseY, centerLeft(), headTop(), headWidth(), headHeight());
    }

    private boolean overTerraCard(final double mouseX, final double mouseY)
    {
        return pathCardShown() && !headScrolled() && inside(mouseX, mouseY, centerLeft() + centerWidth() - headWidth(), headTop(), headWidth(), headHeight());
    }

    private ScrollGrid grid()
    {
        // Two columns only when each card still has room for a building's name
        grid.setColumns(centerWidth() >= 2 * CARD_MIN_W + GAP ? 2 : 1);
        grid.setHead(pathCardShown() ? headHeight() + HEAD_GAP : 0);
        grid.layout(centerLeft(), headTop(), centerWidth(), y0 + h - 6, CARD_H);
        return grid;
    }

    /**
     * The i-th card of the category, {x, y, width, height}, scrolled: drawn, clicked and pointed at by the tutorial from this one
     * place. The grid must be laid out ({@link #grid()}) this frame.
     */
    private int[] cardRect(final int index)
    {
        return new int[] {grid.x(index), grid.y(index), grid.cardWidth(), CARD_H};
    }

    /**
     * The visible card under the mouse, or -1.
     */
    private int cardAt(final double mouseX, final double mouseY, final int count)
    {
        final ScrollGrid laid = grid();
        laid.clamp(count);
        for (int i = laid.first(); i < laid.end(count); i++)
        {
            final int[] r = cardRect(i);
            if (inside(mouseX, mouseY, r[0], r[1], r[2], r[3]))
            {
                return i;
            }
        }
        return -1;
    }

    /**
     * The « Placer » button under the selected card's detail, {x, y, width, height}.
     */
    private int[] placeRect()
    {
        return new int[] {x0 + w - RIGHT_W + 6, actionY(), RIGHT_W - 14, Ui.BUTTON_H};
    }

    private void renderCards(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        wallPlanButton = null;
        wallHubButton = null;
        final int left = centerLeft();
        int descY = y0 + 25;
        for (final FormattedCharSequence line : needDesc())
        {
            graphics.drawString(font, line, left, descY, fresh ? Palette.INK : Palette.MUTED, false);
            descY += 9;
        }
        for (final FormattedCharSequence line : statusLines())
        {
            graphics.drawString(font, line, left, descY, Palette.AMBER_TEXT, false);
            descY += 9;
        }
        grid();
        final int top = cardsTop();
        // The grid of cards (large zone): its core is the first row
        Anchors.mark(Anchors.CATALOGUE_LIST, left, top, centerWidth(), Math.max(CARD_H, y0 + h - 6 - top), left, top, centerWidth(),
          Math.min(CARD_H + GAP, Math.max(CARD_H, y0 + h - 6 - top)));
        if (fresh)
        {
            return;
        }
        if (need == CatalogueIndex.Need.WALLS)
        {
            renderWalls(graphics, mouseX, mouseY, left, top);
            return;
        }
        if (categoryLocked(need))
        {
            renderLockedCategory(graphics, left, top);
            return;
        }
        if (pathCardShown())
        {
            final int headW = headWidth();
            final int headH = headHeight();
            // Scrolled away, the path's card is above the list: the tutorial says « Fais défiler »
            Anchors.mark(Anchors.CATALOGUE_PATH, left, headScrolled() ? headTop() - headH - HEAD_GAP : headTop(), headW, headH, headTop(), y0 + h - 6);
            Anchors.mark(Anchors.CATALOGUE_TERRA, left + centerWidth() - headW, headScrolled() ? headTop() - headH - HEAD_GAP : headTop(), headW, headH,
              headTop(), y0 + h - 6);
        }
        if (pathCardShown() && !headScrolled())
        {
            final int headW = headWidth();
            final int headH = headHeight();
            PathCard.path(graphics, font, left, headTop(), headW, headH, overPathCard(mouseX, mouseY));
            PathCard.terraforming(graphics, font, left + centerWidth() - headW, headTop(), headW, headH, overTerraCard(mouseX, mouseY));
        }
        if (entries.isEmpty() && !loaded)
        {
            graphics.drawCenteredString(font, "Chargement des plans…", left + centerWidth() / 2, top + 40, Palette.MUTED);
            return;
        }
        if (!loaded)
        {
            graphics.drawString(font, "⟳", left + centerWidth() - 6, y0 + 7, Palette.MUTED, false);
        }
        final List<CatalogueIndex.Entry> list = visible();
        if (list.isEmpty())
        {
            for (final FormattedCharSequence line : font.split(Component.literal("Rien dans cette catégorie pour ce style."), centerWidth() - 10))
            {
                graphics.drawString(font, line, left + 5, top + 40, Palette.MUTED, false);
            }
            return;
        }
        final ScrollGrid grid = grid();
        grid.clamp(list.size());
        final java.util.Set<String> stars = stars();
        if (!starShown)
        {
            starShown = true;
            for (int i = 0; i < list.size(); i++)
            {
                if (starred(list.get(i), stars))
                {
                    grid.reveal(i, list.size());
                    break;
                }
            }
        }
        final int cardW = grid.cardWidth();
        final long owned = owned();
        final boolean free = minecraft.player != null && minecraft.player.isCreative();
        // Every card, even scrolled away: the tutorial then says « Fais défiler » instead of losing its target
        final fr.kodistan.interregne.client.tutorial.Conseil tip = fr.kodistan.interregne.client.tutorial.Conseils.dernier(this);
        final String cherchee = tip == null ? null : tip.ancre();
        tutoCachee = -1;
        for (int i = 0; i < list.size(); i++)
        {
            final int[] r = cardRect(i);
            final CatalogueIndex.Entry each = list.get(i);
            final String ancre = Anchors.card(selectionId(each));
            Anchors.mark(ancre, r[0], r[1], r[2], r[3], cardsTop(), y0 + h - 6);
            final String avecArticle = each.hut() == null ? null : fr.kodistan.interregne.client.tutorial.conseils.Monde.nom(each.buildingId());
            Anchors.nommer(ancre, avecArticle == null || avecArticle.equals("le bâtiment") ? each.name() : avecArticle);
            if (ancre.equals(cherchee) && (r[1] < cardsTop() || r[1] + r[3] > y0 + h - 6))
            {
                // The card the tutorial frames is out of sight: brought into view once, and the wheel turned its way goes
                // straight to it afterwards (naif-1b, 027-029)
                if (!ancre.equals(tutoMontree))
                {
                    tutoMontree = ancre;
                    grid.reveal(i, list.size());
                }
                else
                {
                    tutoCachee = i;
                    tutoCote = r[1] < cardsTop() ? -1 : 1;
                }
            }
        }
        String cutName = null;
        for (int i = grid.first(); i < grid.end(list.size()); i++)
        {
            final CatalogueIndex.Entry entry = list.get(i);
            final int[] rect = cardRect(i);
            final int cx = rect[0];
            final int cy = rect[1];
            final CarteEtat state = etat(entry);
            final boolean done = state == CarteEtat.PLUS_POSABLE;
            // The status of a card no longer placeable; null when none is found (then the quota or lock text says why)
            final var built = done ? bati(entry) : null;
            final boolean byLevel = state == CarteEtat.VERROUILLE && levelLocked(entry);
            final boolean capped = done && built == null && atQuota(entry);
            final boolean locked = state != CarteEtat.POSABLE;
            Ui.card(graphics, cx, cy, cardW, CARD_H, entry == selected, inside(mouseX, mouseY, cx, cy, cardW, CARD_H), locked);
            if (entry.icon().isItem())
            {
                entry.icon().draw(graphics, cx + 5, cy + 8, 16);
            }
            else
            {
                entry.icon().draw(graphics, cx + 3, cy + 6, 20);
            }
            if (byLevel || done)
            {
                // Greyed: a veil of the card's own paper over the picture
                graphics.fill(cx + 2, cy + 4, cx + 25, cy + 28, 0xA0DCC48E);
            }
            final int nameY = capped && quotaLines(entry, cardW).size() > 1 ? cy + 3 : cy + 6;
            final boolean starredCard = starred(entry, stars);
            final int nameW = cardW - 30 - (starredCard ? 10 : 0);
            if (font.width(entry.name()) > nameW && inside(mouseX, mouseY, cx, cy, cardW, CARD_H))
            {
                cutName = entry.name();
            }
            graphics.drawString(font, fit(entry.name(), nameW), cx + 25, nameY, locked ? Palette.MUTED : Palette.INK, false);
            if (starredCard)
            {
                star(graphics, font, cx + cardW - 12, cy + 4, !starred(entry, suivies()));
            }
            if (built != null)
            {
                final int level = built.getBuildingLevel();
                String status = level > 0 ? "✔ Bâti · niv. " + level : "⚒ En chantier";
                if (HutQuotas.has(entry.buildingId()))
                {
                    final String full = status + " · " + HutQuotas.cardShort(entry.buildingId(), countBuilt(entry), townHallLevel);
                    status = font.width(full) <= cardW - 25 - 4 ? full : status;
                }
                graphics.drawString(font, status, cx + 25, cy + 18, level > 0 ? Palette.GREEN_LIGHT : Palette.AMBER_TEXT, false);
            }
            else if (byLevel)
            {
                Ui.lock(graphics, cx + 25, cy + 17, Palette.AMBER_TEXT);
                graphics.drawString(font, fit("Niveau " + entry.unlockLevel(), cardW - 25 - Ui.LOCK_W - 8), cx + 25 + Ui.LOCK_W + 3, cy + 18, Palette.AMBER_TEXT, false);
            }
            else if (capped)
            {
                final boolean more = HutQuotas.nextLevel(entry.buildingId(), townHallLevel) > 0;
                final List<String> lines = quotaLines(entry, cardW);
                int ly = lines.size() > 1 ? cy + 12 : cy + 18;
                if (more)
                {
                    Ui.lock(graphics, cx + 25, ly - 1, Palette.AMBER_TEXT);
                }
                for (final String line : lines)
                {
                    graphics.drawString(font, line, cx + 25 + (more ? Ui.LOCK_W + 3 : 0), ly, more ? Palette.AMBER_TEXT : Palette.MUTED, false);
                    ly += 9;
                }
            }
            else if (locked)
            {
                graphics.drawString(font, "Verrouillé", cx + 25, cy + 18, Palette.RED, false);
            }
            else
            {
                final int cost = cost(entry);
                Ui.coin(graphics, cx + 25, cy + 18, 8);
                graphics.drawString(font, free || cost == 0 ? "gratuit" : Integer.toString(cost), cx + 35, cy + 18, free || owned >= cost ? Palette.INK : Palette.RED, false);
                final int crates = crates(entry).values().stream().mapToInt(Integer::intValue).sum();
                if (crates > 0)
                {
                    final String text = crates + (crates > 1 ? " caisses" : " caisse");
                    graphics.drawString(font, text, cx + cardW - 5 - font.width(text), cy + 18, Palette.MUTED, false);
                }
            }
        }
        grid.renderScrollbar(graphics, list.size(), 1);
        if (cutName != null)
        {
            graphics.renderTooltip(font, Component.literal(cutName), mouseX, mouseY);
        }
    }

    /**
     * Aménagements and Décoration before the town hall opens them: a banner and how many plans wait, instead of a wall of grey cards.
     */
    private void renderLockedCategory(final GuiGraphics graphics, final int left, final int top)
    {
        final int width = centerWidth();
        int y = top;
        y += 14 + Ui.banner(graphics, font, left, y, width, Ui.State.WAIT, "Verrouillé", "débloqué au niveau " + need.unlockLevel() + " de l'hôtel de ville") + 8;
        final long plans = entries.stream().filter(e -> e.need() == need).count();
        final String teaser = need == CatalogueIndex.Need.GROUNDS ? "routes, voies ferrées, ponts, pièces de mur et canaux" : "de quoi embellir toute la ville";
        final String text = !loaded ? "Chargement des plans…" : plans == 0 ? "Aucun plan dans ce style." : plans + (plans > 1 ? " plans vous attendent : " : " plan vous attend : ") + teaser + ".";
        y = Ui.wrapped(graphics, font, Component.literal(text), left + 2, y, width - 4, Palette.INK, 10) + 4;
        Ui.wrapped(graphics, font, Component.literal("Votre hôtel de ville est au niveau " + townHallLevel + "."), left + 2, y, width - 4, Palette.MUTED, 10);
    }

    /**
     * The Murailles page: the big button first (trace the wall in two clicks from the wand), then the wall's state and what it is.
     * The upgrade stays on the town hall's Murailles page, one click away.
     */
    private void renderWalls(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top)
    {
        final int width = centerWidth();
        final IColonyView colony = colonyView();
        final IBuildingView townHall = colony == null ? null : colony.getTownHall();
        final WallSyncPayload wall = colony == null ? null : ClientWalls.of(colony);
        final boolean unlocked = townHallLevel >= BuildingUnlocks.WALLS_LEVEL;
        final boolean busy = wall != null && wall.building();
        final boolean canTrace = unlocked && !busy && townHall != null;
        int y = top;
        final String label = !unlocked ? "Niveau " + BuildingUnlocks.WALLS_LEVEL + " requis" : busy ? "Chantier en cours" : wall != null ? "Retoucher le tracé" : "Tracer la muraille";
        Ui.button(graphics, font, x, y, width, WALL_BUTTON_H, fit(label, width - 32), Ui.ButtonStyle.PRIMARY, canTrace, canTrace && inside(mouseX, mouseY, x, y, width, WALL_BUTTON_H));
        if (!unlocked)
        {
            Ui.lock(graphics, x + 8, y + (WALL_BUTTON_H - Ui.LOCK_H) / 2, Palette.MUTED);
        }
        else if (canTrace)
        {
            wallPlanButton = new int[] {x, y, width, WALL_BUTTON_H};
            Anchors.mark(Anchors.CATALOGUE_WALL_TRACE, x, y, width, WALL_BUTTON_H);
        }
        y += WALL_BUTTON_H + 6;
        if (wall != null && townHall != null)
        {
            final boolean over = inside(mouseX, mouseY, x, y, width, Ui.BUTTON_H);
            Ui.button(graphics, font, x, y, width, Ui.BUTTON_H, fit("Améliorer : hôtel de ville", width - 8), Ui.ButtonStyle.SECONDARY, true, over);
            wallHubButton = new int[] {x, y, width, Ui.BUTTON_H};
            y += Ui.BUTTON_H + 6;
        }
        if (!unlocked)
        {
            y += 14 + Ui.banner(graphics, font, x, y, width, Ui.State.WAIT, "Murailles verrouillées",
              "hôtel de ville niveau " + BuildingUnlocks.WALLS_LEVEL + " requis (il est au niveau " + townHallLevel + ")") + 6;
        }
        else if (wall != null)
        {
            y += 14 + Ui.banner(graphics, font, x, y, width, busy ? Ui.State.WAIT : Ui.State.OK, "Muraille",
              busy ? "en construction" : "niveau " + wall.level() + " · " + WallLevels.of(wall.level()).name()) + 6;
        }
        else
        {
            y += 14 + Ui.banner(graphics, font, x, y, width, Ui.State.WAIT, "Murailles", "aucune muraille") + 6;
        }
        // The town's first wall is a gift (wall, towers and first gate; gates 2 to 5 are paid): said before the trace
        final boolean offerte = wall == null && colony != null && ClientWalls.premiereOfferte(colony);
        final String about = "Pose des points au sol, vue du ciel : la muraille suit le relief entre eux. Elle peut rester ouverte, une tour se dresse "
          + "sur chaque point et il lui faut au moins une porte" + (offerte
          ? ". Ta première muraille est offerte, quelle que soit sa taille : mur, tours et première porte."
          : " (la première est offerte). Le prix dépend de sa longueur : il s'affiche dans la vue aérienne avant de valider.");
        for (final FormattedCharSequence line : font.split(Component.literal(about), width - 4))
        {
            if (y + 9 > y0 + h - 6)
            {
                break;
            }
            graphics.drawString(font, line, x + 2, y, Palette.MUTED, false);
            y += 9;
        }
    }

    // --- Right: the card's detail, or the category's ---

    private void renderDetail(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int left = detailPanel(graphics, RIGHT_W);
        variantSquares.clear();
        flowSlots.clear();
        if (selected == null)
        {
            renderCategoryDetail(graphics, left);
            return;
        }
        final int x = left + 6;
        final int width = RIGHT_W - 14;
        int y = y0 + 26;
        final int descTop = y - 2;
        for (final FormattedCharSequence line : font.split(Component.literal(selected.name()).withStyle(ChatFormatting.BOLD), width))
        {
            graphics.drawString(font, line, x, y, Palette.INK, false);
            y += 10;
        }
        y += 2;
        if (selected.hut() != null && selected.about() != null)
        {
            y = Ui.wrapped(graphics, font, Component.literal(selected.about()), x, y, width, Palette.MUTED, 9);
        }
        else if (selected.hut() != null)
        {
            // The hut's first description line is often just its name again, already shown in bold above
            final List<MutableComponent> desc = selected.hut().getDesc().stream()
              .filter(line -> !line.getString().strip().equalsIgnoreCase(selected.name().strip())).toList();
            if (!desc.isEmpty())
            {
                y = Ui.wrapped(graphics, font, desc.get(0), x, y, width, Palette.MUTED, 9);
            }
        }
        else
        {
            final String about = (selected.about() == null ? "" : selected.about() + " ") + selected.blocks() + " blocs.";
            y = Ui.wrapped(graphics, font, Component.literal(about), x, y, width, Palette.MUTED, 9);
        }

        final List<MutableComponent> missing = requirementsOf(selected);
        final int[] place = placeRect();
        // A type the town already built opens from here too, wherever the player stands (naif-4: 15 steps lost walking to it)
        openTarget = selected.hut() == null ? null : nearestBuilt(selected.buildingId());
        openButton = null;
        if (openTarget != null && !missing.isEmpty())
        {
            // It can only be opened: no price, time, variants nor red reasons, which read as a refusal (naif-5b, 073, 094)
            y = Ui.separator(graphics, x, y, width);
            Anchors.mark(Anchors.CATALOGUE_DESCRIPTION, x - 2, descTop, width + 4, Math.max(10, y - 4 - descTop));
            if (etat(selected) == CarteEtat.PLUS_POSABLE)
            {
                graphics.drawString(font, "✔ Bâti · niv. " + openTarget.getBuildingLevel(), x, y + 1, Palette.GREEN_LIGHT, false);
            }
            openButton = place.clone();
            Ui.button(graphics, font, place[0], place[1], place[2], place[3], "Ouvrir", Ui.ButtonStyle.PRIMARY, true, inside(mouseX, mouseY, place[0], place[1], place[2], place[3]));
            Anchors.mark(Anchors.CATALOGUE_OPEN, place[0], place[1], place[2], place[3]);
            return;
        }

        // What goes in and what comes out, drawn: icons and arrows, read at a glance
        final List<List<ItemStack>> flow = selected.hut() == null ? List.of() : CatalogueIndex.flow(selected.buildingId());
        final Component rate = selected.hut() == null ? null : CatalogueIndex.production(selected.buildingId());
        if (!flow.isEmpty() || rate != null)
        {
            y = Ui.separator(graphics, x, y, width);
            if (!flow.isEmpty())
            {
                y = Ui.flow(graphics, font, x, y, width, flow, flowSlots);
            }
            if (rate != null)
            {
                y = Ui.wrapped(graphics, font, rate, x, y + 2, width, Palette.INK, 9);
            }
        }

        y = Ui.separator(graphics, x, y, width);
        Anchors.mark(Anchors.CATALOGUE_DESCRIPTION, x - 2, descTop, width + 4, Math.max(10, y - 4 - descTop));
        final int priceTop = y - 2;
        Ui.label(graphics, font, "PRIX", x, y);
        y += 11;
        final boolean free = minecraft.player != null && minecraft.player.isCreative();
        final int cost = cost(selected);
        y = Ui.priceLine(graphics, font, x, y, width, free ? "Gratuit (créatif)" : cost == 0 ? "Gratuit" : cost + " Couronnes", free || owned() >= cost);
        for (final CrateRows.Row row : CrateRows.forCrates(crates(selected)))
        {
            y = Ui.crateLine(graphics, font, x, y, width, row);
        }
        // The course's first constructions go faster: the card says so, as the site will
        final int seconds = selected.hut() != null
          ? TutorialSpeed.apply(BuildCosts.secondsForLevel(1), ClientTutorial.isAccelerated(selected.buildingId(), 1))
          : BuildCosts.secondsForFlat();
        graphics.drawString(font, "⌛ " + BuildCosts.formatSeconds(seconds), x, y + 1, Palette.INK, false);
        y += 11;
        Anchors.mark(Anchors.CATALOGUE_PRICE, x - 2, priceTop, width + 4, y - priceTop);

        if (selected.variants().size() > 1)
        {
            y = Ui.separator(graphics, x, y, width);
            Ui.label(graphics, font, "VARIANTES", x, y);
            y += 11;
            for (int i = 0; i < selected.variants().size() && i < 8; i++)
            {
                final int vx = x + i * 15;
                final boolean on = i == variant;
                variantSquares.add(new int[] {vx, y});
                Ui.plate(graphics, vx, y, vx + 13, y + 13, on ? Palette.LEATHER : Palette.PAPER_LIGHT, on ? Palette.SELECTED : Palette.RULE, on ? Palette.LEATHER : Palette.PAPER_LIGHT);
                graphics.drawCenteredString(font, String.valueOf((char) ('A' + i)), vx + 7, y + 3, on ? Palette.GOLD_TEXT : Palette.INK);
            }
            y += 18;
        }

        final int buttonY = place[1];
        if (!missing.isEmpty())
        {
            y += 4;
        }
        for (final MutableComponent requirement : missing)
        {
            for (final FormattedCharSequence line : font.split(requirement, width))
            {
                if (y < buttonY - 10)
                {
                    graphics.drawString(font, line, x, y, Palette.RED, false);
                    y += 9;
                }
            }
        }

        final boolean canPlace = missing.isEmpty();
        if (openTarget != null)
        {
            // Placer stays beside it while another can be placed; when it cannot (unique, cap), Ouvrir takes its place
            final int half = (place[2] - 4) / 2;
            openButton = canPlace ? new int[] {place[0] + half + 4, place[1], place[2] - half - 4, place[3]} : place.clone();
            if (canPlace)
            {
                place[2] = half;
            }
        }
        if (openButton == null || canPlace)
        {
            final boolean hover = canPlace && inside(mouseX, mouseY, place[0], place[1], place[2], place[3]);
            final int quotaLevel = atQuota(selected) ? HutQuotas.nextLevel(selected.buildingId(), townHallLevel) : 0;
            final String action = canPlace ? "Placer" : levelLocked(selected) ? "Niveau " + selected.unlockLevel() + " requis"
              : quotaLevel > 0 ? "Niveau " + quotaLevel + " requis" : quotaLevel < 0 ? "Maximum atteint" : "Verrouillé";
            Ui.button(graphics, font, place[0], place[1], place[2], place[3], fit(action, place[2] - 6), Ui.ButtonStyle.PRIMARY, canPlace, hover);
            Anchors.mark(Anchors.CATALOGUE_PLACE, place[0], place[1], place[2], place[3]);
        }
        if (openButton != null)
        {
            final int[] o = openButton;
            Ui.button(graphics, font, o[0], o[1], o[2], o[3], "Ouvrir", Ui.ButtonStyle.PRIMARY, true, inside(mouseX, mouseY, o[0], o[1], o[2], o[3]));
            Anchors.mark(Anchors.CATALOGUE_OPEN, o[0], o[1], o[2], o[3]);
        }

        for (final Ui.Slot slot : flowSlots)
        {
            if (inside(mouseX, mouseY, slot.x(), slot.y(), slot.size(), slot.size()))
            {
                graphics.renderTooltip(font, slot.stack(), mouseX, mouseY);
            }
        }
    }

    /**
     * The right panel when no card is picked: the wall's five levels on the Murailles page, or what a locked category will hold.
     */
    private void renderCategoryDetail(final GuiGraphics graphics, final int left)
    {
        final int x = left + 6;
        final int width = RIGHT_W - 14;
        int y = y0 + 26;
        if (need == CatalogueIndex.Need.WALLS)
        {
            final IColonyView colony = colonyView();
            final WallSyncPayload wall = colony == null ? null : ClientWalls.of(colony);
            y = Ui.wrapped(graphics, font, Component.literal("Niveaux").withStyle(ChatFormatting.BOLD), x, y, width, Palette.INK, 10) + 2;
            for (int level = 1; level <= WallLevels.MAX; level++)
            {
                final WallLevels.Level look = WallLevels.of(level);
                if (y + 22 > actionY() + Ui.BUTTON_H)
                {
                    break;
                }
                final int badge = Ui.levelBadge(graphics, font, x, y, "Niv. " + level, level);
                graphics.drawString(font, fit(look.name(), width - badge - 4), x + badge + 4, y + 2, wall != null && wall.level() == level ? Palette.GREEN : Palette.INK, false);
                graphics.drawString(font, fit(look.height() + " blocs de haut", width), x, y + 13, Palette.MUTED, false);
                y += 25;
            }
            Ui.wrapped(graphics, font, Component.literal("Chaque niveau demande un hôtel de ville du même niveau."), x, y + 2, width, Palette.MUTED, 9);
            return;
        }
        if (fresh || inCourse() && !categoryLocked(need))
        {
            renderNothingChosen(graphics, x, y, width);
            return;
        }
        if (categoryLocked(need))
        {
            Ui.lock(graphics, x, y, Palette.AMBER_TEXT);
            graphics.drawString(font, fit("Niveau " + need.unlockLevel(), width - Ui.LOCK_W - 4), x + Ui.LOCK_W + 4, y + 1, Palette.AMBER_TEXT, false);
            y += 14;
            Ui.wrapped(graphics, font, Component.literal("Améliorez l'hôtel de ville au niveau " + need.unlockLevel() + " pour débloquer " + need.label().toLowerCase() + "."),
              x, y, width, Palette.MUTED, 9);
        }
    }

    /**
     * The right panel with no card chosen, in the tutorial: where the description and the price will show, and « Placer »
     * greyed, so its walkthrough can light each of them.
     */
    private void renderNothingChosen(final GuiGraphics graphics, final int x, final int top, final int width)
    {
        int y = Ui.wrapped(graphics, font, Component.literal("Choisis un bâtiment pour voir sa description et son prix."), x, top, width, Palette.MUTED, 9);
        Anchors.mark(Anchors.CATALOGUE_DESCRIPTION, x - 2, top - 2, width + 4, Math.max(10, y - top + 2));
        y = Ui.separator(graphics, x, y, width);
        final int priceTop = y - 2;
        Ui.label(graphics, font, "PRIX", x, y);
        y += 11;
        graphics.drawString(font, "—", x, y + 1, Palette.MUTED, false);
        y += 11;
        Anchors.mark(Anchors.CATALOGUE_PRICE, x - 2, priceTop, width + 4, y - priceTop);
        final int[] place = placeRect();
        Ui.button(graphics, font, place[0], place[1], place[2], place[3], "Placer", Ui.ButtonStyle.PRIMARY, false, false);
        Anchors.mark(Anchors.CATALOGUE_PLACE, place[0], place[1], place[2], place[3]);
    }

    /**
     * The card chosen, for the UiShot tool's report: its building id (or plan name), or {@code "aucune"}.
     */
    public String selectionForUiShot()
    {
        return selected == null ? "aucune" : selectionId(selected);
    }

    /**
     * Whether the catalogue still waits for a category to be chosen (the tutorial's opening without preselection).
     */
    public boolean freshForUiShot()
    {
        return fresh;
    }

    // --- Clicks ---

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        final int[] style = styleRect();
        if (inside(mouseX, mouseY, style[0], style[1], style[2], style[3]))
        {
            minecraft.setScreen(new StyleScreen(this));
            return true;
        }
        final CatalogueIndex.Need[] needs = CatalogueIndex.Need.values();
        for (int i = 0; i < needs.length; i++)
        {
            final CatalogueIndex.Need each = needs[i];
            final int[] cell = categoryRect(i);
            if (inside(mouseX, mouseY, cell[0], cell[1], cell[2], cell[3]))
            {
                fresh = false;
                need = each;
                lastNeed = each;
                starShown = false;
                tutoMontree = null;
                Signals.fire(Signals.CATALOGUE_CATEGORY, each.name());
                grid.reset();
                if (autoSelect())
                {
                    visible().stream().findFirst().ifPresentOrElse(this::select, () -> selected = null);
                }
                else
                {
                    selected = null;
                    Signals.fire(Signals.CATALOGUE_SELECT, "");
                }
                return true;
            }
        }
        if (wallPlanButton != null && inside(mouseX, mouseY, wallPlanButton[0], wallPlanButton[1], wallPlanButton[2], wallPlanButton[3]))
        {
            final IColonyView colony = colonyView();
            if (colony != null && colony.getTownHall() != null)
            {
                minecraft.setScreen(new WallPlannerScreen(colony.getTownHall()));
            }
            return true;
        }
        if (wallHubButton != null && inside(mouseX, mouseY, wallHubButton[0], wallHubButton[1], wallHubButton[2], wallHubButton[3]))
        {
            final IColonyView colony = colonyView();
            if (colony != null && colony.getTownHall() != null)
            {
                ColonyHubScreen.openOn(colony.getTownHall(), ColonyHubScreen.Page.WALLS);
            }
            return true;
        }

        if (overPathCard(mouseX, mouseY))
        {
            BuildMode.openPath();
            return true;
        }
        if (overTerraCard(mouseX, mouseY))
        {
            BuildMode.openTerra();
            return true;
        }
        final List<CatalogueIndex.Entry> list = visible();
        final int hit = cardAt(mouseX, mouseY, list.size());
        if (hit >= 0)
        {
            select(list.get(hit));
            return true;
        }

        if (selected != null)
        {
            final int[] open = openButton;
            if (open != null && openTarget != null && inside(mouseX, mouseY, open[0], open[1], open[2], open[3]))
            {
                // The same window as a right click on the building: the town hall's dashboard, not its sheet (naif-5b, 095)
                openTarget.openGui(false);
                return true;
            }
            final int[] place = placeRect();
            if (open != null && requirementsOf(selected).isEmpty())
            {
                place[2] = (place[2] - 4) / 2;
            }
            if (inside(mouseX, mouseY, place[0], place[1], place[2], place[3]) && requirementsOf(selected).isEmpty())
            {
                place();
                return true;
            }
            for (int i = 0; i < variantSquares.size(); i++)
            {
                if (inside(mouseX, mouseY, variantSquares.get(i)[0], variantSquares.get(i)[1], 13, 13))
                {
                    variant = i;
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        if (tutoCachee >= 0 && scrollY != 0 && (scrollY < 0) == (tutoCote > 0))
        {
            grid.reveal(tutoCachee, visible().size());
            tutoCachee = -1;
            return true;
        }
        grid.scroll(scrollY);
        grid().clamp(visible().size());
        return true;
    }

    /**
     * The town's finished building of this type nearest to the player, or null.
     */
    @Nullable
    private IBuildingView nearestBuilt(final String type)
    {
        final IColonyView colony = colonyView();
        if (colony == null || minecraft == null || minecraft.player == null)
        {
            return null;
        }
        IBuildingView best = null;
        double bestDist = Double.MAX_VALUE;
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() == null || !type.equals(view.getBuildingType().getRegistryName().getPath()) || view.getBuildingLevel() < 1)
            {
                continue;
            }
            final double d = view.getPosition().distToCenterSqr(minecraft.player.position());
            if (d < bestDist)
            {
                best = view;
                bestDist = d;
            }
        }
        return best;
    }

    private void place()
    {
        if (BuildMode.begin(selected, variant))
        {
            minecraft.setScreen(new BuildModeScreen(selected.hut() != null ? selected.buildingId() : null));
        }
    }

    private static boolean inside(final double mouseX, final double mouseY, final int x, final int y, final int width, final int height)
    {
        return Ui.inside(mouseX, mouseY, x, y, width, height);
    }
}
