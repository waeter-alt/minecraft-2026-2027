package fr.kodistan.interregne.client.hut;

import fr.kodistan.interregne.colony.Malus;
import com.minecolonies.api.colony.ICitizenDataView;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.modules.IBuildingModuleView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.colony.buildings.workerbuildings.ITownHallView;
import com.minecolonies.api.colony.requestsystem.request.IRequest;
import com.minecolonies.api.entity.citizen.VisibleCitizenStatus;
import com.minecolonies.core.client.gui.WindowHutNameEntry;
import com.ldtteam.blockui.views.BOWindow;
import com.minecolonies.core.client.gui.huts.WindowHutLiving;
import com.minecolonies.core.client.gui.huts.WindowHutWorkerModulePlaceholder;
import com.minecolonies.core.colony.buildings.views.LivingBuildingView;
import com.minecolonies.core.network.messages.server.colony.building.RecallCitizenHutMessage;
import com.minecolonies.core.colony.buildings.moduleviews.WorkerBuildingModuleView;
import com.minecolonies.core.network.messages.server.colony.OpenInventoryMessage;
import com.minecolonies.core.network.messages.server.colony.building.worker.RecallCitizenMessage;
import fr.kodistan.interregne.client.CrateRows;
import fr.kodistan.interregne.client.build.DeplacementMode;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.hud.Grievances;
import fr.kodistan.interregne.client.ui.Icon;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.ParchmentScreen;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.war.ClientWarRuins;
import fr.kodistan.interregne.colony.BuildCosts;
import fr.kodistan.interregne.colony.Yields;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import com.minecolonies.api.crafting.ItemStorage;
import fr.kodistan.interregne.network.TerminalDepositPayload;
import fr.kodistan.interregne.network.TerminalWithdrawPayload;
import fr.kodistan.interregne.warehouse.MagicNetwork;
import net.minecraft.client.gui.components.EditBox;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The hut window: how the building is doing in one line, its workers, what it makes, what it waits for, and on the
 * right what the next level costs and brings. Its modules (recipes, settings…) are the left navigation.
 */
public final class HutScreen extends ParchmentScreen implements BodyKit.Host
{
    private int navW()
    {
        return HutNav.navWidth(w);
    }

    /**
     * The right column (level, upgrade): a little narrower when the window is.
     */
    private int sideW()
    {
        return w >= 470 ? 150 : 134;
    }
    private static final int WORKER_H = 24;
    private static final int REQUEST_H = 18;
    private static final int SMALL_H = 12;

    /**
     * Something clickable drawn this frame.
     */
    private record Hit(int x, int y, int width, int height, Runnable action)
    {
    }

    private record Worker(ICitizenDataView citizen, String jobKey)
    {
    }

    private record Banner(Ui.State state, String title, String text, @Nullable String action, @Nullable Runnable onAction)
    {
    }

    private IBuildingView building;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Ui.Slot> slots = new ArrayList<>();
    private int scroll;
    private int contentHeight;

    /**
     * A line of help for what the mouse is over, drawn as a tooltip.
     */
    @Nullable
    private String hint;

    /**
     * A warehouse's stock, its search field, and when it is next counted.
     */
    private final List<ItemStorage> stock = new ArrayList<>();
    @Nullable
    private EditBox stockSearch;
    private int stockRefresh;

    /**
     * The building's own middle column (bank, depot, relais…), null for a standard hut; the page of it shown ({@code ""} is
     * the overview), its amount field and whether a page drew the field this frame.
     */
    @Nullable
    private final HutBody body;
    private String tab = "";
    @Nullable
    private EditBox bodyField;
    private boolean fieldDrawn;
    /** Whether the body was told the window opened: init runs again on every resize and on the way back from a page on top. */
    private boolean bodyOpened;
    private final BodyKit kit = new BodyKit(this);

    private final fr.kodistan.interregne.client.ui.Repit repit = new fr.kodistan.interregne.client.ui.Repit();

    private HutScreen(final IBuildingView building, @Nullable final Screen parent)
    {
        super(Component.literal(nameOf(building)), parent);
        this.building = building;
        this.body = HutBodies.of(building);
        repit.armer();
    }

    // --- What the building's own body may use (see BodyKit.Host) ---

    @Override
    public Font font()
    {
        return font;
    }

    @Override
    public void hit(final int x, final int y, final int width, final int height, final Runnable action)
    {
        addHit(x, y, width, height, action);
    }

    @Override
    public void hint(final String text)
    {
        hint = text;
    }

    @Override
    public void anchor(final String id, final int x, final int y, final int width, final int height)
    {
        Anchors.mark(id, x, y, width, height, mainTop(), mainBottom());
    }

    @Override
    public int visible()
    {
        return mainBottom() - mainTop();
    }

    @Override
    @Nullable
    public EditBox field()
    {
        return bodyField;
    }

    @Override
    public void fieldShown()
    {
        fieldDrawn = true;
    }

    @Override
    public void slot(final int x, final int y, final int size, final ItemStack stack)
    {
        if (y >= mainTop() && y + size <= mainBottom())
        {
            slots.add(new Ui.Slot(x, y, size, stack));
        }
    }

    /**
     * The pages of this building's body, after the overview in the left navigation.
     */
    List<HutBody.Tab> bodyTabs()
    {
        return body == null ? List.of() : body.tabs(building);
    }

    /**
     * Shows a page of the body ({@code ""} for the overview), from this window or from a page of the building opened on top of it.
     */
    void showTab(final String key)
    {
        tab = key;
        scroll = 0;
        Minecraft.getInstance().setScreen(this);
    }

    public static boolean enabled()
    {
        return Minecraft.getInstance().player != null;
    }

    public static void open(final IBuildingView building)
    {
        Minecraft.getInstance().setScreen(new HutScreen(building, null));
    }

    /**
     * The hut window of a building with its own body, on one of the body's pages (UiShot).
     */
    public static void openTab(final IBuildingView building, final String tab)
    {
        final HutScreen screen = new HutScreen(building, null);
        screen.tab = tab;
        Minecraft.getInstance().setScreen(screen);
    }

    /**
     * Open a building from another of our screens: our hut window when it has one, Escape coming back here; the
     * building's own window otherwise.
     */
    /**
     * Our hut window for any building, Escape coming back to the parent (the colony hub…).
     */
    public static void openWith(final IBuildingView building, final Screen parent)
    {
        Minecraft.getInstance().setScreen(new HutScreen(building, parent));
    }

    public static void openFrom(final IBuildingView building, final Screen parent)
    {
        final BOWindow window = building.getWindow();
        if (window != null && (window.getClass() == WindowHutWorkerModulePlaceholder.class || window.getClass() == WindowHutLiving.class) && enabled())
        {
            Minecraft.getInstance().setScreen(new HutScreen(building, parent));
        }
        else if (window != null)
        {
            window.open();
        }
    }

    private static String nameOf(final IBuildingView building)
    {
        final String custom = building.getCustomName();
        if (custom != null && !custom.isEmpty())
        {
            return custom;
        }
        return CatalogueIndex.buildingName(idOf(building), Component.translatable(building.getBuildingDisplayName()).getString());
    }

    private static String idOf(final IBuildingView building)
    {
        return building.getBuildingType().getRegistryName().getPath();
    }

    public static boolean isWarehouse(final IBuildingView building)
    {
        return idOf(building).equals("warehouse");
    }

    @Override
    protected void init()
    {
        super.init();
        if (isWarehouse(building))
        {
            final String typed = stockSearch == null ? "" : stockSearch.getValue();
            stockSearch = new fr.kodistan.interregne.client.ui.ParchmentField(font, 0, 0, 110, 12, Component.literal("Rechercher…"));
            stockSearch.setValue(typed);
            stockSearch.setResponder(text -> scroll = 0);
            addWidget(stockSearch);
        }
        if (body != null && body.wantsField())
        {
            final String typed = bodyField == null ? "" : bodyField.getValue();
            bodyField = new fr.kodistan.interregne.client.ui.ParchmentField(font, 0, 0, 76, 12, Component.literal("Montant"));
            bodyField.setFilter(text -> text.matches("[0-9 ]*"));
            bodyField.setValue(typed);
            addWidget(bodyField);
        }
        if (body != null)
        {
            body.widgets(font, this::addWidget);
            if (!bodyOpened)
            {
                bodyOpened = true;
                body.opened(building);
            }
        }
    }

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // A captured mouse has no cursor: its hidden position must not hover or light up anything
        final boolean captured = body != null && body.capturing();
        if (body != null && body.fullscreen())
        {
            renderFullscreen(graphics, captured ? Integer.MIN_VALUE : mouseX, captured ? Integer.MIN_VALUE : mouseY);
            return;
        }
        super.render(graphics, captured ? Integer.MIN_VALUE : mouseX, captured ? Integer.MIN_VALUE : mouseY, partialTick);
    }

    /**
     * The body alone over the whole screen (La récolte at GUI scale 4, where the window's main column is only ~115 px wide):
     * its 16:10 scene as large as fits, its buttons under it, centred.
     */
    private void renderFullscreen(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        hits.clear();
        slots.clear();
        hint = null;
        graphics.fill(0, 0, width, height, 0xFF15110C);
        final int below = 64;
        final int w = Math.max(120, Math.min(width - 16, (height - below - 12) * 16 / 10));
        final int x = (width - w) / 2;
        final int y = Math.max(6, (height - (w * 10 / 16 + below)) / 2);
        body.render(kit, graphics, mouseX, mouseY, tab, building, x, y, w);
        if (hint != null)
        {
            graphics.renderTooltip(font, font.split(Component.literal(hint), 220), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        // The hidden cursor's clicks could land on ✕ or a button: while captured, they are all the body's
        if (body != null && body.capturing())
        {
            body.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        // « Améliorer » comes up right where « Ouvrir » was: the second half of a double click must not pay
        if (repit.retient())
        {
            return true;
        }
        if (stockSearch != null && !stockSearch.isMouseOver(mouseX, mouseY))
        {
            stockSearch.setFocused(false);
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(final int key, final int scanCode, final int modifiers)
    {
        if (body != null)
        {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE && body.escape())
            {
                return true;
            }
            if (body.capturing())
            {
                return true;
            }
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void removed()
    {
        super.removed();
        if (body != null)
        {
            body.removed();
        }
    }

    /** Ticks since the town no longer has this building. */
    private int absent;

    @Override
    public void tick()
    {
        // The colony view may swap the building view on an update: always show the newest one
        final IBuildingView fresh = building.getColony().getBuilding(building.getID());
        if (fresh != null)
        {
            building = fresh;
            absent = 0;
        }
        else if (++absent > 20)
        {
            // Torn down meanwhile (a second's grace: a full update of the town empties its list for a moment)
            onClose();
            return;
        }
        if (body != null)
        {
            body.tick(building);
        }
        if (isWarehouse(building) && stockRefresh-- <= 0)
        {
            stockRefresh = 20;
            stock.clear();
            stock.addAll(fr.kodistan.interregne.client.dev.DevOverrides.stock != null ? fr.kodistan.interregne.client.dev.DevOverrides.stock : TerminalScreen.stockOf(building));
        }
    }

    @Override
    protected void renderContent(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        hits.clear();
        slots.clear();
        hint = null;
        fieldDrawn = false;
        renderHeader(graphics, mouseX, mouseY);
        renderNav(graphics, mouseX, mouseY);
        renderMain(graphics, mouseX, mouseY);
        renderSide(graphics, mouseX, mouseY);
        if (bodyField != null && fieldDrawn)
        {
            bodyField.render(graphics, mouseX, mouseY, 0);
        }
        for (final Ui.Slot slot : slots)
        {
            if (Ui.inside(mouseX, mouseY, slot.x(), slot.y(), slot.size(), slot.size()))
            {
                graphics.renderTooltip(font, slot.stack(), mouseX, mouseY);
            }
        }
        if (hint != null)
        {
            graphics.renderTooltip(font, font.split(Component.literal(hint), 220), mouseX, mouseY);
        }
    }

    // --- Header: level and rename, after the title the shell draws ---

    @Override
    protected int headerReserve()
    {
        return HutNav.headerWidth(font, building);
    }

    private void renderHeader(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        HutNav.header(graphics, font, titleRight, y0, building, headerText(), mouseX, mouseY, (x, y, w, h, a) -> hits.add(new Hit(x, y, w, h, a)));
    }

    @Override
    protected Integer headerFill()
    {
        return Palette.levelFill(building.getBuildingLevel());
    }

    @Override
    protected int headerEdge()
    {
        return Palette.levelEdge(building.getBuildingLevel());
    }

    @Override
    protected int headerText()
    {
        return Palette.levelText(building.getBuildingLevel());
    }

    /**
     * A heading on a band of this level's colour, across the side panel; returns the y below it.
     */
    private int levelHeading(final GuiGraphics graphics, final int x, int y, final int width, final String text, final int level)
    {
        Ui.plate(graphics, x - 3, y - 2, x + width + 3, y + 12, Palette.levelFill(level), Palette.levelEdge(level), Palette.levelFill(level));
        final Component bold = Component.literal(Ui.fitBold(font, text, width - 2)).withStyle(ChatFormatting.BOLD);
        graphics.drawString(font, bold, x, y + 1, Palette.levelText(level), false);
        return y + 16;
    }

    // --- Left: the building's pages and its tools ---

    private void renderNav(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int before = hits.size();
        HutNav.nav(graphics, font, x0, y0, w, h, building, this, tab.isEmpty() ? HutNav.OVERVIEW : HutNav.tabKey(tab), mouseX, mouseY, (x, y, w, h, a) -> hits.add(new Hit(x, y, w, h, a)));
        // The tools are the last rows, one under the other at the column's foot; the pages end 4 or more above them
        int first = hits.size() - 1;
        while (first > before && hits.get(first - 1).y() + Ui.NAV_ROW + 1 == hits.get(first).y())
        {
            first--;
        }
        final int toolsTop = first >= before ? hits.get(first).y() : y0 + h - 6;
        Anchors.mark(Anchors.HUT_NAV, x0 + 5, y0 + 23, navW() - 8, Math.max(1, toolsTop - 4 - (y0 + 23)));
        if (first >= before)
        {
            Anchors.mark(Anchors.HUT_TOOLS, x0 + 5, toolsTop, navW() - 8, hits.get(hits.size() - 1).y() + Ui.NAV_ROW - toolsTop);
        }
        if (body instanceof RelaisBody)
        {
            // The pages follow the overview, one row each (HutNav.nav); the open one is no button
            int y = y0 + (Ui.rail(navW()) ? 26 : 36);
            for (final HutBody.Tab page : bodyTabs())
            {
                y += Ui.NAV_ROW + 1;
                final String ancre = page.key().equals(tab) ? null : RelaisBody.ancreOnglet(page.key());
                if (ancre != null)
                {
                    Anchors.mark(ancre, x0 + 5, y, navW() - 8, Ui.NAV_ROW);
                }
            }
        }
    }

    boolean fromHub()
    {
        return parent instanceof ColonyHubScreen;
    }

    @Override
    protected String crumb()
    {
        return parent instanceof ColonyHubScreen ? "Ville" : null;
    }

    // --- Middle: state, workers, production, requests ---

    private int mainLeft()
    {
        return x0 + navW() + 7;
    }

    private int mainWidth()
    {
        return w - navW() - sideW() - 14;
    }

    private int mainTop()
    {
        return y0 + HEADER + 4;
    }

    private int mainBottom()
    {
        return y0 + h - 5;
    }

    private void renderMain(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int x = mainLeft();
        final int width = mainWidth();
        final int top = mainTop();
        final int bottom = mainBottom();
        scroll = body != null && body.busy() ? 0 : Math.max(0, Math.min(scroll, contentHeight - (bottom - top)));
        final boolean overMain = Ui.inside(mouseX, mouseY, x, top, width, bottom - top);
        final int my = overMain ? mouseY : Integer.MIN_VALUE;
        Anchors.mark(Anchors.HUT_BODY, x, top, width, bottom - top);

        if (isWarehouse(building))
        {
            renderStock(graphics, mouseX, mouseY, x, top, width, bottom);
            return;
        }
        graphics.enableScissor(x, top, x + width, bottom);
        // 2 px under the scissor's edge: an accent above a capital or « ô » on the first line was cut (« Hötel »)
        int y = top - scroll + 2;
        // The mine says it itself, with what it stops
        if (!(body instanceof MineBody) && ClientWarRuins.enRuines(building) && !building.isBuilding() && !building.isRepairing() && !building.isDeconstructing())
        {
            final String reparer = "Réparer ›";
            final int rw = font.width(reparer) + 6;
            Ui.banner(graphics, font, x, y, width, Ui.State.BAD, "En ruines", "", rw + 4);
            Ui.solidButton(graphics, font, x + width - rw - 2, y + 1, rw, 12, reparer, Ui.State.BAD, Ui.inside(mouseX, my, x + width - rw - 2, y + 1, rw, 12));
            addHit(x + width - rw - 2, y + 1, rw, 12, this::openBuildWindow);
            y += 20;
        }
        if (body != null)
        {
            final int end = body.render(kit, graphics, mouseX, my, tab, building, x, y, width);
            if (!tab.isEmpty() || !body.keepsWorkers())
            {
                graphics.disableScissor();
                contentHeight = end + scroll - top;
                scrollbar(graphics, x, width, top, bottom);
                return;
            }
            // A hut with a worker: its state, workers and requests under the body (its production is the body's)
            y = end + 4;
        }
        final List<Worker> workers = workers();
        final List<IRequest<?>> requests = requests(workers);

        final Banner banner = banner(workers, requests);
        final int aw = banner.action() == null ? 0 : font.width(banner.action()) + 6;
        final int bannerY = y;
        y += Ui.banner(graphics, font, x, y, width, banner.state(), banner.title(), banner.text(), aw == 0 ? 0 : aw + 4);
        if (banner.action() != null)
        {
            final int ax = x + width - aw - 2;
            final boolean over = Ui.inside(mouseX, my, ax, bannerY + 1, aw, 12);
            Ui.solidButton(graphics, font, ax, bannerY + 1, aw, 12, banner.action(), banner.state(), over);
            addHit(ax, bannerY + 1, aw, 12, banner.onAction());
        }
        y += 20;

        if (hasJobs())
        {
            y = renderWorkers(graphics, mouseX, my, x, y, width, workers);
        }
        if (building instanceof LivingBuildingView home)
        {
            y = renderResidents(graphics, mouseX, my, x, y, width, home);
        }
        // Guards produce nothing, and the level of their building does not make them any faster
        else if (body == null && !HutNav.isGuardTower(building))
        {
            y = renderProduction(graphics, mouseX, my, x, y, width, workers);
        }
        y = renderRequests(graphics, mouseX, my, x, y, width, requests);
        graphics.disableScissor();

        contentHeight = y + scroll - top;
        scrollbar(graphics, x, width, top, bottom);
    }

    private void scrollbar(final GuiGraphics graphics, final int x, final int width, final int top, final int bottom)
    {
        if (contentHeight > bottom - top)
        {
            final int track = bottom - top;
            final int thumb = Math.max(12, track * track / contentHeight);
            final int thumbY = top + (track - thumb) * scroll / Math.max(1, contentHeight - track);
            graphics.fill(x + width + 2, top, x + width + 4, bottom, Palette.PAPER_DARK);
            graphics.fill(x + width + 2, thumbY, x + width + 4, thumbY + thumb, Palette.RULE);
        }
    }

    /**
     * Whether the warehouse's register serves the player where he stands: the server's own rule ({@code Terminal.aPortee},
     * 8 blocks around the walls). A radius from the hut block let him press « 1 » or « 64 » from afar and only got
     * « Approche-toi » in the chat, behind this window (naif-5b, 042-043).
     */
    public static boolean registreAPortee(final IBuildingView view)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.level.dimension().equals(view.getColony().getDimension()))
        {
            return false;
        }
        final var corners = mc.level.getBlockEntity(view.getPosition()) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut
                              && hut.getSchematicCorners().getA() != null && hut.getSchematicCorners().getB() != null ? hut.getInWorldCorners() : null;
        return fr.kodistan.interregne.warehouse.Terminal.aPorteeClient(view.getPosition(), corners == null ? null : corners.getA(),
          corners == null ? null : corners.getB(), mc.player.position());
    }

    /**
     * A warehouse's middle column: everything in its racks, searchable; with the magic network, storing all that is
     * carried in one click and taking one item or a stack from each line. Too far to use it, the buttons are gone, a red
     * banner says so and the stock is only a faded list (Duncan, R29: a small line over grey buttons went unseen).
     */
    private void renderStock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top, final int width, final int bottom)
    {
        final boolean magic = MagicNetwork.enabled();
        final boolean loin = magic && !registreAPortee(building);
        final boolean buttons = magic && !loin;
        int searchTop = top + 1;
        if (loin)
        {
            searchTop = top + renderTropLoin(graphics, x, top, width) + 4;
        }
        if (buttons)
        {
            final String deposit = "Tout ranger";
            final int bw = font.width(deposit) + 10;
            final boolean over = Ui.inside(mouseX, mouseY, x, top, bw, 14);
            Ui.button(graphics, font, x, top, bw, 14, deposit, Ui.ButtonStyle.PRIMARY, true, over);
            Anchors.mark(Anchors.WAREHOUSE_STORE, x, top, bw, 14);
            hits.add(new Hit(x, top, bw, 14, () -> {
                PacketDistributor.sendToServer(new TerminalDepositPayload(building.getID()));
                stockRefresh = 5;
            }));
            if (over)
            {
                hint = "Range tout ce que tu portes, sauf ta barre d'action.";
            }
        }
        if (stockSearch != null)
        {
            stockSearch.setWidth(loin ? width : 110);
            stockSearch.setX(x + width - stockSearch.getWidth());
            stockSearch.setY(searchTop);
            stockSearch.render(graphics, mouseX, mouseY, 0);
            Anchors.mark(Anchors.WAREHOUSE_SEARCH, stockSearch.getX(), stockSearch.getY(), stockSearch.getWidth(), stockSearch.getHeight());
        }

        final int listTop = searchTop + (loin ? 15 : 18);
        scroll = Math.max(0, Math.min(scroll, contentHeight - (bottom - listTop)));
        final int my = Ui.inside(mouseX, mouseY, x, listTop, width, bottom - listTop) ? mouseY : Integer.MIN_VALUE;
        final String query = stockSearch == null ? "" : stockSearch.getValue().trim().toLowerCase(Locale.ROOT);
        graphics.enableScissor(x, listTop, x + width, bottom);
        if (!loin)
        {
            // Its core is the first line, whatever the list holds; from afar nothing can be taken: no bubble may point here
            Anchors.mark(Anchors.WAREHOUSE_LIST, x, listTop, width, bottom - listTop, x, listTop, width, Math.min(22, bottom - listTop));
        }
        int y = listTop - scroll;
        int shown = 0;
        for (final ItemStorage storage : stock)
        {
            final ItemStack icon = storage.getItemStack().copyWithCount(1);
            final String name = icon.getHoverName().getString();
            if (!query.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(query))
            {
                continue;
            }
            shown++;
            if (loin)
            {
                graphics.fill(x, y + 20, x + width, y + 21, Palette.RULE);
            }
            else
            {
                Ui.card(graphics, x, y, width, 20, false, false, false);
            }
            Icon.of(icon).draw(graphics, x + 2, y + 2, 16);
            if (loin)
            {
                // Items ignore the shader colour: the page's own colour over the icon fades it
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 200);
                graphics.fill(x + 2, y + 2, x + 18, y + 18, Palette.PAPER & 0x00FFFFFF | 0x80000000);
                graphics.pose().popPose();
            }
            if (Ui.inside(mouseX, my, x + 2, y + 2, 16, 16))
            {
                slots.add(new Ui.Slot(x + 2, y + 2, 16, icon));
            }
            final String count = storage.getAmount() >= 10_000 ? storage.getAmount() / 1000 + "k" : String.valueOf(storage.getAmount());
            graphics.drawString(font, Component.literal(count).withStyle(ChatFormatting.BOLD), x + 22, y + 6, loin ? Palette.MUTED : Palette.INK, false);
            // Narrow window: « 1 » and « 64 » instead of « Un » and « Une pile » when names would lack room
            final int fullButtonsW = font.width("Une pile") + 10 + 3 + font.width("Un") + 10 + 4;
            final boolean shortLabels = width - 56 - fullButtonsW - 6 < 110;
            final String pile = shortLabels ? "64" : "Une pile";
            final String one = shortLabels ? "1" : "Un";
            final int buttonsW = buttons ? font.width(pile) + 10 + 3 + font.width(one) + 10 + 4 : 0;
            graphics.drawString(font, Ui.fit(font, name, width - 56 - buttonsW - 6), x + 56, y + 6, loin ? Palette.MUTED : Palette.INK, false);
            if (buttons)
            {
                int bx = x + width - 4 - (font.width(pile) + 10);
                stockButton(graphics, mouseX, my, bx, y + 3, pile, () -> take(storage, 64));
                bx -= font.width(one) + 10 + 3;
                stockButton(graphics, mouseX, my, bx, y + 3, one, () -> take(storage, 1));
            }
            y += loin ? 21 : 22;
        }
        // From very far the racks are not loaded: an unknown stock is not an empty one
        if (shown == 0 && !(loin && stock.isEmpty() && minecraft.level.getBlockEntity(building.getPosition()) == null))
        {
            graphics.drawString(font, stock.isEmpty() ? "L'entrepôt est vide." : "Rien ne correspond.", x + 2, y + 2, Palette.MUTED, false);
            y += 14;
        }
        graphics.disableScissor();
        contentHeight = y + scroll - listTop;
        if (contentHeight > bottom - listTop)
        {
            final int track = bottom - listTop;
            final int thumb = Math.max(12, track * track / contentHeight);
            final int thumbY = listTop + (track - thumb) * scroll / Math.max(1, contentHeight - track);
            graphics.fill(x + width + 2, listTop, x + width + 4, bottom, Palette.PAPER_DARK);
            graphics.fill(x + width + 2, thumbY, x + width + 4, thumbY + thumb, Palette.RULE);
        }
    }

    private void stockButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final String label,
      final Runnable action)
    {
        final int bw = font.width(label) + 10;
        Ui.button(graphics, font, x, y, bw, 14, label, Ui.ButtonStyle.SECONDARY, true, Ui.inside(mouseX, mouseY, x, y, bw, 14));
        addHit(x, y, bw, 14, action);
    }

    /**
     * The red banner of a warehouse opened from too far: a padlock, then why nothing can be used and what to do.
     *
     * @return its height.
     */
    private int renderTropLoin(final GuiGraphics graphics, final int x, final int y, final int width)
    {
        final int lock = 25;
        final int textX = x + lock + 5;
        final int textW = width - lock - 9;
        final List<net.minecraft.util.FormattedCharSequence> title =
          font.split(Component.literal("Trop loin de l'entrepôt").withStyle(ChatFormatting.BOLD), textW);
        final List<net.minecraft.util.FormattedCharSequence> text = font.split(Component.literal("Approche-toi pour l'utiliser."), textW);
        final int height = 10 + 10 * (title.size() + text.size());
        Ui.plate(graphics, x, y, x + width, y + height, Palette.RED_SOFT, Palette.RED, Palette.RED_SOFT);
        graphics.fill(x + 1, y + 1, x + lock, y + height - 1, Palette.RED);
        final int lx = x + 7;
        final int ly = y + (height - 16) / 2;
        graphics.fill(lx + 3, ly, lx + 9, ly + 2, Palette.PAPER_LIGHT);
        graphics.fill(lx + 2, ly + 1, lx + 4, ly + 7, Palette.PAPER_LIGHT);
        graphics.fill(lx + 8, ly + 1, lx + 10, ly + 7, Palette.PAPER_LIGHT);
        graphics.fill(lx, ly + 7, lx + 12, ly + 16, Palette.PAPER_LIGHT);
        graphics.fill(lx + 5, ly + 10, lx + 7, ly + 14, Palette.RED);
        int ty = y + 6;
        for (final net.minecraft.util.FormattedCharSequence line : title)
        {
            graphics.drawString(font, line, textX, ty, Palette.RED, false);
            ty += 10;
        }
        for (final net.minecraft.util.FormattedCharSequence line : text)
        {
            graphics.drawString(font, line, textX, ty, Palette.INK, false);
            ty += 10;
        }
        return height;
    }

    private void take(final ItemStorage storage, final int amount)
    {
        PacketDistributor.sendToServer(new TerminalWithdrawPayload(building.getID(), storage.getItemStack().copyWithCount(1), amount));
        stockRefresh = 5;
    }

    /**
     * A click target inside the scrolling middle column: only its visible part counts.
     */
    private void addHit(final int x, int y, final int width, final int height, @Nullable final Runnable action)
    {
        if (action == null)
        {
            return;
        }
        final int top = Math.max(y, mainTop());
        final int bottom = Math.min(y + height, mainBottom());
        if (bottom > top)
        {
            hits.add(new Hit(x, top, width, bottom - top, action));
        }
    }

    /** Guard places each level of this barracks or tower adds. */
    private String placesParNiveau()
    {
        return fr.kodistan.interregne.garrison.Caserne.is(building) ? fr.kodistan.interregne.garrison.Caserne.PLACES_PAR_NIVEAU + " places" : "1 place";
    }

    private int renderWorkers(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width,
      final List<Worker> workers)
    {
        // A tower's knight and archer pages share one pool of places, filled by guards bought at the academy or the archery
        final boolean tower = HutNav.isGuardTower(building);
        final String title = tower ? "GARNISON" : "OUVRIERS";
        Ui.label(graphics, font, title, x, y);
        int max = 0;
        for (final WorkerBuildingModuleView module : building.getModuleViews(WorkerBuildingModuleView.class))
        {
            max = tower ? Math.max(max, module.getMaxInhabitants()) : max + module.getMaxInhabitants();
        }
        final String filled = workers.size() + " / " + max;
        graphics.drawString(font, filled, x + font.width(title) + 6, y, Palette.INK, false);

        final int recallW = font.width("Rappeler") + 10;
        final int manageW = font.width("Gérer") + 10;
        final int recallX = x + width - recallW;
        final int manageX = recallX - manageW - 3;
        if (x + font.width(title) + 6 + font.width(filled) + 6 > (tower ? recallX : manageX))
        {
            y += 12;
        }
        final boolean canHire = !tower && building.allowsAssignment();
        if (!tower)
        {
            Ui.button(graphics, font, manageX, y - 2, manageW, SMALL_H, "Gérer", Ui.ButtonStyle.SECONDARY, canHire,
              Ui.inside(mouseX, mouseY, manageX, y - 2, manageW, SMALL_H));
        }
        if (canHire)
        {
            addHit(manageX, y - 2, manageW, SMALL_H, this::hire);
        }
        final boolean canRecall = !workers.isEmpty();
        Ui.button(graphics, font, recallX, y - 2, recallW, SMALL_H, "Rappeler", Ui.ButtonStyle.SECONDARY, canRecall,
          Ui.inside(mouseX, mouseY, recallX, y - 2, recallW, SMALL_H));
        if (canRecall)
        {
            addHit(recallX, y - 2, recallW, SMALL_H, () -> new RecallCitizenMessage(building).sendToServer());
        }
        y += 14;
        if (fr.kodistan.interregne.garrison.Tourelle.BATIMENTS.contains(building.getBuildingType().getRegistryName().getPath()) && building.getBuildingLevel() >= 1)
        {
            y = renderTourelle(graphics, mouseX, mouseY, x, y, width, building.getBuildingLevel());
        }

        // Where the places come from: players took the academy or the archery for it
        if (tower)
        {
            final boolean barracks = fr.kodistan.interregne.garrison.Caserne.is(building);
            y = Ui.wrapped(graphics, font, Component.literal(placesParNiveau()
              + " par niveau de " + (barracks ? "la caserne" : "la tour")), x + 2, y, width - 4, Palette.MUTED, 10) + 2;
        }

        // The barracks houses both kinds in one pool of places: say how it is shared
        if (fr.kodistan.interregne.garrison.Caserne.is(building))
        {
            final String knight = com.minecolonies.api.colony.jobs.ModJobs.knight.get().getTranslationKey();
            final long legion = workers.stream().filter(worker -> worker.jobKey().equals(knight)).count();
            y = Ui.wrapped(graphics, font, Component.literal("Légionnaires : " + legion + " · Archères : " + (workers.size() - legion)), x + 2, y, width - 4, Palette.MUTED, 10) + 4;
        }

        if (workers.isEmpty())
        {
            if (!tower)
            {
                return y;
            }
            return Ui.wrapped(graphics, font, Component.literal("Les légionnaires s'achètent à l'Académie de combat, les archères à l'Archerie."), x + 2, y,
              width - 4, Palette.MUTED, 10) + 4;
        }
        for (final Worker worker : workers)
        {
            final ICitizenDataView citizen = worker.citizen();
            // Sickness already has its chip: the line does not repeat it
            final String job = CitizenBits.jobName(worker.jobKey(), citizen.isFemale());
            y = citizenCard(graphics, mouseX, mouseY, x, y, width, citizen, citizen.isSick() ? job : job + " · " + CitizenBits.activity(citizen));
        }
        return y + 2;
    }

    /**
     * The turret of a guard tower or barracks in one line of icons: damage, rate, reach, and the flame, lit from level 5;
     * wraps where the column is narrow, the whole sentence on hover.
     */
    private int renderTourelle(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width, final int level)
    {
        final boolean flame = fr.kodistan.interregne.garrison.Tourelle.enflammee(level);
        final String[] texts = {String.valueOf(fr.kodistan.interregne.garrison.Tourelle.degats(level)),
          fr.kodistan.interregne.garrison.Tourelle.secondes(level), fr.kodistan.interregne.garrison.Tourelle.portee(level) + " blocs",
          flame ? "enflammées" : "niv. " + fr.kodistan.interregne.garrison.Tourelle.NIVEAU_FLAMME};
        final ItemStack[] icons = {new ItemStack(Items.ARROW), new ItemStack(Items.CLOCK), new ItemStack(Items.SPYGLASS), new ItemStack(Items.BLAZE_POWDER)};
        final String label = "Tourelle";
        graphics.drawString(font, label, x + 2, y + 1, Palette.INK, false);
        int cx = x + 2 + font.width(label) + 6;
        int cy = y;
        for (int i = 0; i < texts.length; i++)
        {
            final int segment = 11 + font.width(texts[i]) + 6;
            if (cx + segment > x + width && cx > x + 2)
            {
                cx = x + 2;
                cy += 11;
            }
            Icon.of(icons[i]).draw(graphics, cx, cy, 9);
            final boolean off = i == 3 && !flame;
            if (off)
            {
                // Not lit yet: the flame is faded under the paper
                graphics.fill(cx, cy, cx + 9, cy + 9, 0xA0000000 | (Palette.PANEL & 0xFFFFFF));
            }
            graphics.drawString(font, texts[i], cx + 11, cy + 1, off ? Palette.MUTED : i == 3 ? Palette.RED : Palette.INK, false);
            cx += segment;
        }
        if (Ui.inside(mouseX, mouseY, x, y, width, cy + 10 - y))
        {
            hint = fr.kodistan.interregne.garrison.Tourelle.degats(level) + " dégâts par flèche, "
                     + fr.kodistan.interregne.garrison.Tourelle.cadenceTexte(level) + ", portée " + fr.kodistan.interregne.garrison.Tourelle.portee(level)
                     + " blocs. " + (flame ? "Flèches enflammées : la cible prend feu." : "Flèches enflammées au niveau " + fr.kodistan.interregne.garrison.Tourelle.NIVEAU_FLAMME + ".");
        }
        return cy + 13;
    }

    /**
     * A citizen as a card: face, name, a line under it, their problems as chips (a click settles one), the rest of the
     * card opening their sheet; returns the y below it.
     */
    private int citizenCard(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width, final ICitizenDataView citizen,
      final String line)
    {
        final Component fullName = Component.literal(citizen.getName()).withStyle(ChatFormatting.BOLD);
        final List<CitizenBits.Chip> chips = CitizenBits.chips(citizen);
        int chipsW = 0;
        for (final CitizenBits.Chip chip : chips)
        {
            chipsW += font.width(chip.text()) + 11;
        }
        // Chips beside the name when they fit, otherwise under the line, wrapping as often as needed
        final boolean inline = font.width(fullName) + chipsW + 30 <= width;
        int chipLines = 0;
        if (!inline && !chips.isEmpty())
        {
            chipLines = 1;
            int cx = x + 24;
            for (final CitizenBits.Chip chip : chips)
            {
                final int chipW = font.width(chip.text()) + 8;
                if (cx + chipW > x + width - 4 && cx > x + 24)
                {
                    chipLines++;
                    cx = x + 24;
                }
                cx += chipW + 3;
            }
        }
        final int cardH = WORKER_H - 2 + chipLines * 13;
        final boolean overCard = Ui.inside(mouseX, mouseY, x, y, width, cardH);
        Ui.card(graphics, x, y, width, cardH, false, overCard, false);
        CitizenBits.face(graphics, citizen, x + 4, y + 3, 16);
        final String nameText = fit(citizen.getName(), inline ? width - 28 - chipsW : width - 32);
        graphics.drawString(font, Component.literal(nameText).withStyle(ChatFormatting.BOLD), x + 24, y + 3, Palette.INK, false);
        graphics.drawString(font, fit(line, width - 28), x + 24, y + 12, Palette.MUTED, false);

        int chipX = inline ? x + width - 4 - chipsW + 3 : x + 24;
        int chipY = inline ? y + 2 : y + 22;
        for (final CitizenBits.Chip chip : chips)
        {
            final int chipW = font.width(chip.text()) + 8;
            if (!inline && chipX + chipW > x + width - 4 && chipX > x + 24)
            {
                chipX = x + 24;
                chipY += 13;
            }
            final boolean over = chip.action() != null && Ui.inside(mouseX, mouseY, chipX, chipY, chipW, 11);
            if (Ui.inside(mouseX, mouseY, chipX, chipY, chipW, 11) && chip.hover() != null)
            {
                hint = chip.hover();
            }
            Ui.chip(graphics, font, chipX, chipY, chip.text(), chip.soft(), chip.ink(), chip.action() != null, over);
            if (chip.action() != null)
            {
                addHit(chipX, chipY, chipW, 11, chip.action());
            }
            chipX += chipW + 3;
        }
        // After the chips, so a click on a chip settles the problem instead
        addHit(x, y, width, cardH, () -> CitizenScreen.open(citizen, this));
        return y + cardH + 2;
    }

    private int renderResidents(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width, final LivingBuildingView home)
    {
        Ui.label(graphics, font, "HABITANTS", x, y);
        final String filled = home.getResidents().size() + " / " + home.getMax();
        graphics.drawString(font, filled, x + font.width("HABITANTS") + 6, y, Palette.INK, false);
        final int recallW = font.width("Rappeler") + 10;
        final int manageW = font.width("Gérer") + 10;
        final int recallX = x + width - recallW;
        final int manageX = recallX - manageW - 3;
        if (x + font.width("HABITANTS") + 6 + font.width(filled) + 6 > manageX)
        {
            y += 12;
        }
        final boolean built = home.getBuildingLevel() > 0;
        final boolean overManage = Ui.inside(mouseX, mouseY, manageX, y - 2, manageW, SMALL_H);
        Ui.button(graphics, font, manageX, y - 2, manageW, SMALL_H, "Gérer", Ui.ButtonStyle.SECONDARY, built, overManage);
        if (built)
        {
            addHit(manageX, y - 2, manageW, SMALL_H, this::house);
        }
        final boolean canRecall = !home.getResidents().isEmpty();
        final boolean overRecall = Ui.inside(mouseX, mouseY, recallX, y - 2, recallW, SMALL_H);
        Ui.button(graphics, font, recallX, y - 2, recallW, SMALL_H, "Rappeler", Ui.ButtonStyle.SECONDARY, canRecall, overRecall);
        if (canRecall)
        {
            addHit(recallX, y - 2, recallW, SMALL_H, () -> new RecallCitizenHutMessage(home).sendToServer());
        }
        y += 14;
        if (home.getResidents().isEmpty())
        {
            return y;
        }
        for (final int id : home.getResidents())
        {
            final ICitizenDataView citizen = home.getColony().getCitizen(id);
            if (citizen != null)
            {
                final String job = citizen.getJob() == null || citizen.getJob().isEmpty() ? "Sans emploi" : CitizenBits.jobName(citizen.getJob(), citizen.isFemale());
                y = citizenCard(graphics, mouseX, mouseY, x, y, width, citizen, citizen.isSick() ? job : job + " · " + CitizenBits.activity(citizen));
            }
        }
        return y + 2;
    }

    private void house()
    {
        if (building instanceof LivingBuildingView home)
        {
            HousingScreen.open(home, this);
        }
    }

    /**
     * Whether people work here (the town hall, a house… have no jobs).
     */
    private boolean hasJobs()
    {
        return !building.getModuleViews(WorkerBuildingModuleView.class).isEmpty();
    }

    private void hire()
    {
        HireScreen.open(building, this);
    }

    private int renderProduction(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width, final List<Worker> workers)
    {
        final String id = idOf(building);
        final List<List<ItemStack>> flow = CatalogueIndex.flow(id);
        final Component rate = CatalogueIndex.production(id);
        final int level = building.getBuildingLevel();
        y = Ui.separator(graphics, x, y - 4, width);
        Ui.label(graphics, font, "PRODUCTION", x, y);
        y += 12;
        if (!flow.isEmpty())
        {
            y = Ui.flow(graphics, font, x, y, width, flow, slots) + 4;
        }
        if (rate != null)
        {
            y = Ui.wrapped(graphics, font, rate, x, y, width, Palette.INK, 10);
        }
        if (level == 0)
        {
            return y + 2;
        }
        if (Yields.isRawProducer(building.getBuildingType()))
        {
            graphics.drawString(font, fit("Récoltes ×" + format(Yields.outputMultiplier(level)), width), x, y, Palette.INK, false);
            y += 10;
        }
        // Hungry or sick workers: the same average slowdown the server applies to the hut
        double slowdown = 0;
        for (final Worker worker : workers)
        {
            slowdown += Malus.factor(worker.citizen().getSaturation(), worker.citizen().isSick());
        }
        slowdown = workers.isEmpty() ? 1.0 : slowdown / workers.size();
        final double speed = Yields.speedMultiplier(level);
        if (slowdown <= 1.0)
        {
            return Ui.wrapped(graphics, font, Component.literal("Vitesse de travail ×" + format(speed)), x, y, width, Palette.INK, 10) + 2;
        }
        return Ui.wrapped(graphics, font, Component.literal("Vitesse de travail ×" + format(speed / slowdown) + " (×" + format(speed) + " " + Malus.percent(slowdown) + ")"),
          x, y, width, Palette.RED, 10) + 2;
    }

    private int renderRequests(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width,
      final List<IRequest<?>> requests)
    {
        y = Ui.separator(graphics, x, y - 4, width);
        Icon.module("requests").draw(graphics, x, y - 3, 12);
        Ui.label(graphics, font, "DEMANDES EN COURS", x + 15, y);
        graphics.drawString(font, Integer.toString(requests.size()), x + 15 + font.width("DEMANDES EN COURS") + 6, y, Palette.INK, false);
        y += 12;
        if (requests.isEmpty())
        {
            return y + 2;
        }
        for (final IRequest<?> request : requests)
        {
            if (Ui.inside(mouseX, mouseY, x - 2, y - 1, width + 4, REQUEST_H - 1))
            {
                graphics.fill(x - 2, y - 1, x + width + 2, y + REQUEST_H - 2, Palette.CARD_HOVER);
            }
            addHit(x - 2, y - 1, width + 4, REQUEST_H - 1, () -> RequestScreen.open(request, building.getColony(), null, this));
            final List<ItemStack> stacks = request.getDisplayStacks();
            final ItemStack stack = stacks.isEmpty() ? new ItemStack(Items.PAPER) : stacks.get(0);
            Icon.of(stack).draw(graphics, x + 1, y, 16);
            slots.add(new Ui.Slot(x + 1, y, 16, stack));
            final String state = CitizenBits.requestStateText(request);
            final int chipW = font.width(state) + 8;
            Ui.chip(graphics, font, x + width - chipW, y + 3, state, CitizenBits.requestState(request));
            final String text = request.getShortDisplayString().getString();
            graphics.drawString(font, fit(text, width - chipW - 26), x + 20, y + 5, Palette.INK, false);
            y += REQUEST_H;
        }
        return y + 2;
    }

    private List<Worker> workers()
    {
        final List<Worker> workers = new ArrayList<>();
        final IColonyView colony = building.getColony();
        for (final WorkerBuildingModuleView module : building.getModuleViews(WorkerBuildingModuleView.class))
        {
            final String jobKey = module.getJobEntry().getTranslationKey();
            for (final int id : module.getAssignedCitizens())
            {
                final ICitizenDataView citizen = colony.getCitizen(id);
                if (citizen != null)
                {
                    workers.add(new Worker(citizen, jobKey));
                }
            }
        }
        return workers;
    }

    /**
     * The building's own open requests and its workers', once each.
     */
    private List<IRequest<?>> requests(final List<Worker> workers)
    {
        final Map<Object, IRequest<?>> found = new LinkedHashMap<>();
        try
        {
            building.getOpenRequestsOfBuilding().forEach(r -> found.put(r.getId(), r));
            for (final Worker worker : workers)
            {
                building.getOpenRequests(worker.citizen()).forEach(r -> found.put(r.getId(), r));
            }
        }
        catch (final RuntimeException e)
        {
            // The colony's request system is not synced yet: nothing to show
        }
        return new ArrayList<>(found.values());
    }

    /** A dish ordered from this kitchen that it cannot cook, and the page of its recipes. */
    private record Attente(String plat, String module)
    {
    }

    @Nullable
    private Attente attente;
    private long attenteDemandee = Long.MIN_VALUE / 2;

    /** The server's answer to {@link #platEnAttente}. */
    void platBloque(final net.minecraft.nbt.CompoundTag tag)
    {
        if (tag.getLong("pos") == building.getPosition().asLong())
        {
            final String plat = tag.getString("bloque");
            attente = plat.isEmpty() ? null : new Attente(net.minecraft.core.registries.BuiltInRegistries.ITEM
              .get(net.minecraft.resources.ResourceLocation.parse(plat)).getDescription().getString(), tag.getString("module"));
        }
    }

    /**
     * The dish on here that the restaurant ordered and that waits for ingredients: the kitchen said « Tout va bien », the order
     * showing at the restaurant only. Asked of the server every three seconds while the window is open.
     */
    @Nullable
    private Attente platEnAttente()
    {
        final long now = net.minecraft.Util.getMillis();
        if (now - attenteDemandee > 3000)
        {
            attenteDemandee = now;
            PacketDistributor.sendToServer(new fr.kodistan.interregne.production.ArtisanNetwork.Action(building.getColony().getID(), building.getPosition(), "",
              fr.kodistan.interregne.production.ArtisanNetwork.Action.BLOQUE, ""));
        }
        return attente;
    }

    /**
     * The building's state in one line, worst first.
     */
    private Banner banner(final List<Worker> workers, final List<IRequest<?>> requests)
    {
        final String name = title.getString();
        if (building.isBuilding() || building.isRepairing() || building.isDeconstructing())
        {
            return new Banner(Ui.State.WAIT, "Chantier", "", null, null);
        }
        if (building.getBuildingLevel() == 0)
        {
            return new Banner(Ui.State.BAD, "Pas construit", "", null, null);
        }
        if (building instanceof LivingBuildingView home)
        {
            final int residents = home.getResidents().size();
            if (residents == 0)
            {
                return new Banner(Ui.State.WAIT, "Vide", "", "Loger ›", this::house);
            }
            return new Banner(Ui.State.OK, residents >= home.getMax() ? "Pleine" : "Habitée", "", null, null);
        }
        // A tower is filled by guards bought at the academy or the archery, never hired here
        if (workers.isEmpty() && HutNav.isGuardTower(building))
        {
            return new Banner(Ui.State.WAIT, "Sans garnison", "", null, null);
        }
        if (workers.isEmpty() && hasJobs() && !HutNav.isGuardSchool(building))
        {
            if (Embauche.personneLibre(building.getColony()))
            {
                return new Banner(Ui.State.WAIT, "En attente", "aucun habitant libre : loges-en d'autres", null, null);
            }
            return new Banner(Ui.State.BAD, "Bloqué", "aucun ouvrier : rien n'est produit", "Embaucher ›", this::hire);
        }
        // The slowest worker: sick or hungry, they still work, slowed down
        Worker slowest = null;
        double worst = 1.0;
        for (final Worker worker : workers)
        {
            final double factor = Malus.factor(worker.citizen().getSaturation(), worker.citizen().isSick());
            if (factor > worst)
            {
                worst = factor;
                slowest = worker;
            }
        }
        if (slowest != null)
        {
            final ICitizenDataView citizen = slowest.citizen();
            final String why = citizen.isSick() ? (Malus.hungry(citizen.getSaturation()) ? "malade et affamé" : "malade")
              : Malus.starving(citizen.getSaturation()) ? "mourant de faim" : "affamé";
            return new Banner(Ui.State.BAD, "Ralenti", citizen.getName() + " est " + why + " : " + Malus.times(worst) + " moins vite. "
              + (citizen.isSick() ? "L'hôpital le soigne, ou l'Intendance contre des couronnes." : "L'Intendance le nourrit contre des couronnes."), null, null);
        }
        final Attente attente = "kitchen".equals(idOf(building)) ? platEnAttente() : null;
        if (attente != null)
        {
            return new Banner(Ui.State.WAIT, "Ingrédients manquants", attente.plat(), "Recettes ›",
              () -> ArtisanRecipesScreen.open(building, attente.module(), this));
        }
        if (!requests.isEmpty())
        {
            final String missing = requests.get(0).getShortDisplayString().getString();
            // A minimum stock is ordered again as long as it is not full: « il manque 16 » stood over 48 of them
            return requests.get(0).getRequest() instanceof com.minecolonies.api.colony.requestsystem.requestable.MinimumStack
              ? new Banner(Ui.State.WAIT, "Réassort", missing, null, null)
              : new Banner(Ui.State.WAIT, "En attente", "il manque " + missing, null, null);
        }
        for (final Worker worker : workers)
        {
            if (worker.citizen().getHappiness() < CitizenBits.MALHEUREUX)
            {
                return new Banner(Ui.State.WAIT, "Moral bas", worker.citizen().getName() + " est malheureux : le bonus de niveau est réduit", null, null);
            }
        }
        return new Banner(Ui.State.OK, "Tout va bien", "", null, null);
    }

    // --- Right: the next level, or the site in progress ---

    private void renderSide(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int left = detailPanel(graphics, sideW());
        Anchors.mark(Anchors.HUT_LEVEL, left, y0 + 20, x0 + w - 3 - left, h - 23);
        final int x = left + 6;
        final int width = sideW() - 14;
        int y = y0 + 26;
        final int level = building.getBuildingLevel();
        // The whole panel is tinted with the level it is about: the next one, or the current one when there is none
        final boolean site = building.isRepairing() || building.isDeconstructing();
        final int tint = site || level >= building.getBuildingMaxLevel() ? level : level + 1;
        graphics.fill(left, y0 + 20, x0 + w - 3, y0 + h - 3, Palette.levelSoft(tint));
        graphics.fill(left, y0 + 20, left + 2, y0 + h - 3, Palette.levelEdge(tint));
        final int buttonY = actionY();

        if (building.isBuilding() || building.isRepairing() || building.isDeconstructing())
        {
            renderSite(graphics, x, y, width);
            return;
        }

        final boolean canUpgrade = level < building.getBuildingMaxLevel();
        final String secondary = "Réparer, démolir…";
        // Nothing stands yet: nothing to repair nor to tear down
        final boolean travaux = TravauxScreen.utile(building);
        final int secondaryY = canUpgrade && travaux ? buttonY - Ui.BUTTON_H - 3 : buttonY;
        if (!canUpgrade)
        {
            levelHeading(graphics, x, y, width, "Niveau maximum", level);
            moveButton(graphics, mouseX, mouseY, x, secondaryY - Ui.BUTTON_H - 3, width);
            Anchors.mark(Anchors.HUT_REPAIR, x, secondaryY, width, Ui.BUTTON_H);
            sideButton(graphics, mouseX, mouseY, x, secondaryY, width, secondary, Ui.ButtonStyle.SECONDARY, true, this::openBuildWindow);
            return;
        }

        final int target = level + 1;
        final String full = level == 0 ? "Construire le bâtiment" : "Passer au niveau " + target;
        // Narrow side column: the short form rather than a cut one
        final String heading = font.width(Component.literal(full).withStyle(ChatFormatting.BOLD)) <= width - 2 ? full : level == 0 ? "Construire" : "Niveau " + target;
        y = levelHeading(graphics, x, y, width, heading, target);

        final UpgradeOffer offer = UpgradeOffer.of(building);
        final int gainsTop = y;
        if (offer.refusal() != null)
        {
            y = Ui.wrapped(graphics, font, Component.literal(offer.refusal()), x, y, width, Palette.RED, 9) + 3;
        }
        else if (level > 0)
        {
            Ui.label(graphics, font, "DÉBLOQUE", x, y);
            y += 11;
            final List<String> gains = body == null ? null : body.upgradeGains(building, target);
            if (gains != null && HutNav.isGuardSchool(building))
            {
                for (final String gain : gains)
                {
                    y = Ui.wrapped(graphics, font, Component.literal(gain), x, y, width, Palette.GREEN, 10);
                }
                y += 2;
            }
            else if (gains != null)
            {
                for (final String gain : gains)
                {
                    graphics.drawString(font, fit(gain, width), x, y, Palette.GREEN, false);
                    y += 10;
                }
                y += 2;
            }
            else if ("residence".equals(idOf(building)))
            {
                // No one works here: the level is the number of beds (MineColonies), and a work speed said nothing
                graphics.drawString(font, fit("+ 1 lit", width), x, y, Palette.GREEN, false);
                y += 12;
            }
            else if (HutNav.isGuardTower(building))
            {
                graphics.drawString(font, fit("+ " + placesParNiveau(), width), x, y, Palette.GREEN, false);
                y += 12;
            }
            else
            {
                if (Yields.isRawProducer(building.getBuildingType()))
                {
                    graphics.drawString(font, fit("+ Récoltes ×" + format(Yields.outputMultiplier(target)), width), x, y, Palette.GREEN, false);
                    y += 10;
                }
                if ("relais_commercial".equals(idOf(building)))
                {
                    graphics.drawString(font, fit("+ " + fr.kodistan.interregne.commerce.Contracts.PAR_NIVEAU + " contrats", width), x, y, Palette.GREEN, false);
                    y += 10;
                }
                graphics.drawString(font, fit("+ Vitesse ×" + format(Yields.speedMultiplier(target)), width), x, y, Palette.GREEN, false);
                y += 12;
            }
        }
        else
        {
            final String desc = CatalogueIndex.buildingDesc(idOf(building));
            if (desc != null)
            {
                y = Ui.wrapped(graphics, font, Component.literal(desc), x, y, width, Palette.MUTED, 9) + 3;
            }
        }

        Anchors.mark(Anchors.PREFIX_VOISIN + "debloque", x, gainsTop, width, y - gainsTop);
        final int priceTop = y;
        Ui.label(graphics, font, "PRIX", x, y);
        y += 11;
        y = Ui.priceLine(graphics, font, x, y, width, offer.price(), offer.affordable());
        for (final CrateRows.Row row : offer.crates())
        {
            y = Ui.crateLine(graphics, font, x, y, width, row);
        }
        Anchors.mark(Anchors.PREFIX_VOISIN + "prix", x, priceTop, width, y - priceTop);

        moveButton(graphics, mouseX, mouseY, x, secondaryY - Ui.BUTTON_H - 3, width);
        if (travaux)
        {
            Anchors.mark(Anchors.HUT_REPAIR, x, secondaryY, width, Ui.BUTTON_H);
            sideButton(graphics, mouseX, mouseY, x, secondaryY, width, secondary, Ui.ButtonStyle.SECONDARY, true, this::openBuildWindow);
        }
        // Green when it can be done now, grey with the reason otherwise
        Anchors.mark(Anchors.HUT_UPGRADE, x, buttonY, width, Ui.BUTTON_H);
        sideButton(graphics, mouseX, mouseY, x, buttonY, width, offer.action(font, width - 6), Ui.ButtonStyle.PRIMARY, offer.canBuy(), () ->
        {
            offer.buy(building);
            onClose();
        });
    }

    private void sideButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, int y, final int width, final String label,
      final Ui.ButtonStyle style, final boolean enabled, final Runnable action)
    {
        Ui.button(graphics, font, x, y, width, Ui.BUTTON_H, fit(label, width - 6), style, enabled, Ui.inside(mouseX, mouseY, x, y, width, Ui.BUTTON_H));
        if (enabled)
        {
            hits.add(new Hit(x, y, width, Ui.BUTTON_H, action));
        }
    }

    private void moveButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int width)
    {
        final DeplacementMode.Bouton bouton = DeplacementMode.bouton(building);
        if (bouton == DeplacementMode.Bouton.ABSENT)
        {
            return;
        }
        sideButton(graphics, mouseX, mouseY, x, y, width, "Déplacer", Ui.ButtonStyle.SECONDARY, bouton == DeplacementMode.Bouton.ACTIF,
          () -> DeplacementMode.prendre(building, this));
        if (bouton == DeplacementMode.Bouton.TROP_LOIN && Ui.inside(mouseX, mouseY, x, y, width, Ui.BUTTON_H))
        {
            hint = "Approche-toi du bâtiment.";
        }
    }

    private void openBuildWindow()
    {
        TravauxScreen.open(building, this);
    }

    private void renderSite(final GuiGraphics graphics, final int x, int y, final int width)
    {
        final int level = building.getBuildingLevel();
        String heading;
        final String sub;
        final int seconds;
        if (building.isDeconstructing())
        {
            heading = "Démolition en cours";
            sub = null;
            seconds = BuildCosts.secondsForFlat();
        }
        else if (building.isRepairing())
        {
            heading = "Réparation en cours";
            sub = null;
            seconds = BuildCosts.secondsForFlat();
        }
        else
        {
            heading = level == 0 ? "Construction en cours" : "Amélioration en cours";
            sub = level == 0 ? "Niveau 1" : "Niveau " + level + " → " + (level + 1);
            seconds = UpgradeOffer.siteSeconds(building, level + 1);
        }
        // Demolition is red like its site bar; repair keeps the current level's colour
        final int colourLevel = building.isRepairing() || building.isDeconstructing() ? level : level + 1;
        heading = siteHeading(font, heading, width - 2);
        y = building.isDeconstructing() ? Ui.wrapped(graphics, font, Component.literal(heading).withStyle(ChatFormatting.BOLD), x, y, width, Palette.RED, 10)
                                        : levelHeading(graphics, x, y, width, heading, colourLevel);
        if (sub != null)
        {
            graphics.drawString(font, sub, x, y, Palette.MUTED, false);
            y += 10;
        }
        y += 4;
        Ui.label(graphics, font, "AVANCEMENT", x, y);
        y += 11;
        final Float progress = UpgradeOffer.siteProgress(building, title.getString());
        if (progress == null)
        {
            Ui.wrapped(graphics, font, Component.literal("Approche-toi pour suivre l'avancement."), x, y, width, Palette.MUTED, 9);
            return;
        }
        if (building.isDeconstructing())
        {
            Ui.progressBar(graphics, x, y, width, 6, progress, Ui.State.BAD);
        }
        else
        {
            Ui.progressBar(graphics, x, y, width, 6, progress, Palette.levelFill(colourLevel), Palette.levelEdge(colourLevel));
        }
        y += 10;
        final int left = Math.max(1, Math.round((1 - progress) * seconds));
        graphics.drawString(font, progressLine(font, progress, left, width), x, y, Palette.INK, false);
    }

    /**
     * A site's heading in bold within {@code width}: « Amélioration en cours » loses its « en cours » in the narrow
     * column rather than being cut, the level line under it already saying what is built.
     */
    static String siteHeading(final Font font, final String heading, final int width)
    {
        if (font.width(Component.literal(heading).withStyle(ChatFormatting.BOLD)) <= width || !heading.endsWith(" en cours"))
        {
            return heading;
        }
        return heading.substring(0, heading.length() - " en cours".length());
    }

    /**
     * « 17 % · encore 43 s environ », shortened by words to fit {@code width} instead of overflowing the panel.
     */
    static String progressLine(final Font font, final float progress, final int left, final int width)
    {
        final String percent = Math.round(progress * 100) + " %";
        final String time = BuildCosts.formatSeconds(left);
        for (final String line : List.of(percent + " · encore " + time + " environ", percent + " · encore " + time, percent + " · " + time))
        {
            if (font.width(line) <= width)
            {
                return line;
            }
        }
        return Ui.fit(font, percent + " · " + time, width);
    }

    private static String format(final double value)
    {
        return String.format(Locale.FRANCE, value == Math.floor(value) ? "%.0f" : "%.2f", value).replaceAll("0$", "");
    }

    @Override
    protected boolean clicked(final double mouseX, final double mouseY)
    {
        if (body != null && body.mouseClicked(mouseX, mouseY, 0))
        {
            return true;
        }
        if (bodyField != null && fieldDrawn && bodyField.isMouseOver(mouseX, mouseY))
        {
            setFocused(bodyField);
            bodyField.setFocused(true);
            return bodyField.mouseClicked(mouseX, mouseY, 0);
        }
        if (bodyField != null)
        {
            bodyField.setFocused(false);
        }
        for (final Hit hit : List.copyOf(hits))
        {
            if (Ui.inside(mouseX, mouseY, hit.x(), hit.y(), hit.width(), hit.height()))
            {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                hit.action().run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        if (body != null && body.busy())
        {
            return true;
        }
        scroll -= (int) (scrollY * 12);
        return true;
    }
}
