package fr.kodistan.interregne.client.build;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.terrain.Pinceau;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The build mode's screen: the world seen from above is the background, the mouse points where the building goes and a
 * click sets the ghost down. The ghost can then be nudged, turned, flipped or swapped for another variant, and the
 * order only leaves when the player validates. The movement keys slide the camera, the middle button orbits, the right
 * button opens the catalogue. The game is not paused.
 * <p>
 * The interface is a column of cards on the left (what is being placed, what the checks say, the ghost's tools, the
 * shortcuts), which folds into a small tab, and one dock at the bottom for the action of the moment.
 */
public final class BuildModeScreen extends Screen
{
    private static final int PAD = 8;
    private static final int GAP = 4;
    private static final int ROW = 11;
    private static final int DOCK_H = 24;
    /** Two orders closer than this are one click too many: the server answers only by chat. */
    private static final long SEND_COOLDOWN_MS = 700;
    private static final long STATUS_MS = 3000;
    /** Under this height the shortcuts start folded: the other cards come first. */
    private static final int HELP_MIN_HEIGHT = 330;
    /** After « Valider », the mode closes once the building shows in the colony, or after this without a refusal. */
    private static final long CLOSE_WAIT_MS = 2000;
    /** A refusal keeps the mode open; past this, a building that finally shows no longer closes it. */
    private static final long CLOSE_GIVE_UP_MS = 5000;

    /** Whether the column of cards is open; kept from one visit to the next. */
    private static boolean panelOpen = true;
    /** Whether the shortcuts are open; null until the first screen decides from its size. */
    @Nullable
    private static Boolean helpOpen;

    private record Button(int x, int y, int width, int height, Runnable action)
    {
    }

    private final List<Button> buttons = new ArrayList<>();
    private final List<int[]> panels = new ArrayList<>();
    private long lastFrame;
    private long lastSent;
    @Nullable
    private String status;
    private long statusAt;
    private boolean orbiting;
    /** The catalogue's building being placed ({@code "lumberjack"}), or null when not known (a path, the camp, a hut set by hand). */
    @Nullable
    private final String building;
    /** When « Valider » armed the closing ({@link PlacementClose.Outcome#CLOSE}), or 0. */
    private long closeArmedAt;
    /** How many of the building the colony had placed before the order. */
    private int closeBaseline;
    /** The server answered by chat since the order: a refusal, the mode stays open to show it. */
    private boolean closeRefused;
    /** This frame, the y the dock stands on: over the line of keys while the tutorial runs. */
    private int bottom;
    /** This frame, the checks card is left out (see render). */
    private boolean hideChecks;
    /** This frame, the name of the terraforming mode under the mouse when the modes show as icons, drawn last. */
    @Nullable
    private String tooltip;

    public BuildModeScreen()
    {
        this(null);
    }

    /**
     * @param building the catalogue's building being placed, for the closing after « Valider » (Duncan's points 2, 3, 10)
     */
    public BuildModeScreen(@Nullable final String building)
    {
        super(Component.literal("Construire"));
        this.building = building;
    }

    /**
     * What the mode draws over the world this frame ({@code x, y, width, height} each): the cards, the hint, the dock, the
     * messages. The tutorial's bubble keeps off them, the hint above all, which says what the step asks.
     */
    public List<int[]> occupied()
    {
        return List.copyOf(panels);
    }

    @Override
    protected void init()
    {
        BuildMode.ensureStarted();
        lastFrame = Util.getMillis();
        if (helpOpen == null)
        {
            helpOpen = height >= HELP_MIN_HEIGHT;
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    @Override
    public void renderBackground(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        // The world is the background
    }

    @Override
    public void onClose()
    {
        BuildMode.end();
        super.onClose();
    }

    // --- Frame ---

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        final long now = Util.getMillis();
        final double seconds = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        steer(seconds);
        BuildMode.checks();

        // Checks of a ghost that follows the mouse say nothing while the mouse is on the panels (last frame's): the ghost stays
        // where it was, under the panel
        hideChecks = !BuildMode.placed() && overUi(mouseX, mouseY);
        buttons.clear();
        panels.clear();
        if (!BuildMode.forPath() && !BuildMode.forTerra())
        {
            fr.kodistan.interregne.client.colony.BuildingNames.draw(graphics, AerialCamera::ecran);
        }
        final int right;
        if (panelOpen)
        {
            right = renderCards(graphics, mouseX, mouseY);
        }
        else
        {
            right = renderTab(graphics, mouseX, mouseY);
        }
        bottom = renderKeysLine(graphics, right);
        renderDock(graphics, mouseX, mouseY, right);
        renderMessages(graphics, right);
        if (tooltip != null)
        {
            // Wrapped: the modes' help is longer than the free area at GUI scale 4
            final List<FormattedCharSequence> lignes = new ArrayList<>();
            for (final String part : tooltip.split("\n"))
            {
                lignes.addAll(font.split(Component.literal(part), Math.min(200, width - 24)));
            }
            graphics.renderTooltip(font, lignes, mouseX, mouseY);
            tooltip = null;
        }

        if (!BuildMode.placed() && !orbiting && !overUi(mouseX, mouseY))
        {
            final BlockHitResult hit = AerialCamera.pick(mouseX / (double) width, mouseY / (double) height, BuildMode.aimsAtWater());
            if (hit != null)
            {
                BuildMode.aim(hit);
            }
        }
    }

    /**
     * Moves the camera with the player's own movement keys (so ZQSD on an AZERTY keyboard), faster with sprint.
     */
    private void steer(final double seconds)
    {
        final double forward = (held(minecraft.options.keyUp) ? 1 : 0) - (held(minecraft.options.keyDown) ? 1 : 0);
        final double right = (held(minecraft.options.keyRight) ? 1 : 0) - (held(minecraft.options.keyLeft) ? 1 : 0);
        final double speed = AerialCamera.distance() * (held(minecraft.options.keySprint) ? 1.8 : 0.9) * seconds;
        AerialCamera.move(forward * speed, right * speed, seconds);
    }

    private boolean held(final KeyMapping key)
    {
        final InputConstants.Key bound = key.getKey();
        return bound.getType() == InputConstants.Type.KEYSYM && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), bound.getValue());
    }

    // --- Left column ---

    private int cardWidth()
    {
        return Mth.clamp(width / 4, 150, 190);
    }

    /**
     * The folded column: one small tab with the state of the ghost, to unfold it. Returns the x where the free area begins.
     */
    private int renderTab(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final String label = Ui.fitBold(font, BuildMode.name(), 110);
        final int w = 16 + 10 + font.width(Component.literal(label).withStyle(ChatFormatting.BOLD)) + 8;
        final int h = 18;
        final boolean hover = Ui.inside(mouseX, mouseY, PAD, PAD, w, h);
        final int fill = hover ? Palette.CARD_HOVER : Palette.PAPER_LIGHT;
        Ui.plate(graphics, PAD, PAD, PAD + w, PAD + h, fill, Palette.EDGE, fill);
        graphics.drawString(font, ">", PAD + 6, PAD + 5, Palette.INK, false);
        graphics.fill(PAD + 17, PAD + 7, PAD + 22, PAD + 12, stateColor(BuildMode.hasPosition() ? BuildMode.worst() : Ui.State.WAIT));
        graphics.drawString(font, Component.literal(label).withStyle(ChatFormatting.BOLD), PAD + 26, PAD + 5, Palette.INK, false);
        add(PAD, PAD, w, h, () -> panelOpen = true);
        panels.add(new int[] {PAD, PAD, w, h});
        if (BuildMode.forSupplies())
        {
            return PAD + w + PAD;
        }
        final int cw = font.width("Catalogue") + 16;
        catalogueButton(graphics, mouseX, mouseY, PAD + w + GAP, PAD + 2, cw);
        panels.add(new int[] {PAD + w + GAP, PAD + 2, cw, 14});
        return PAD + w + GAP + cw + PAD;
    }

    /**
     * The cards. Returns the x where the free area begins.
     */
    private int renderCards(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int w = cardWidth();
        final int inner = w - 12;
        int y = PAD;

        // What is being placed
        final int variants = BuildMode.variantCount();
        final boolean supplies = BuildMode.forSupplies();
        final boolean path = BuildMode.forPath();
        final boolean terra = BuildMode.forTerra();
        final String serie = supplies || path || terra ? null : serie();
        final String loin = supplies || path || terra ? null : loin();
        final TerraLayout terraLayout = terra ? terraLayout(inner) : null;
        final int headH = 6 + 12 + (variants > 1 ? 16 : 0) + (serie != null ? 12 : 0) + (loin != null ? 12 : 0) + (supplies ? 18 : 0) + (path ? 24 : 0)
                            + (terraLayout != null ? terraLayout.height() : 0) + (supplies ? 0 : 18) + 4;
        card(graphics, PAD, y, w, headH);
        int cy = y + 6;
        graphics.drawString(font, Component.literal(Ui.fitBold(font, BuildMode.name(), inner - 20)).withStyle(ChatFormatting.BOLD), PAD + 6, cy + 1, Palette.INK, false);
        smallButton(graphics, mouseX, mouseY, PAD + w - 6 - 14, cy - 1, 14, 12, "<", () -> panelOpen = false);
        cy += 14;
        if (serie != null)
        {
            graphics.drawString(font, Ui.fit(font, serie, inner), PAD + 6, cy + 1, Palette.AMBER_TEXT, false);
            cy += 12;
        }
        if (loin != null)
        {
            graphics.drawString(font, Ui.fit(font, loin, inner), PAD + 6, cy + 1, Palette.AMBER_TEXT, false);
            cy += 12;
        }
        if (variants > 1)
        {
            graphics.drawString(font, "Variante " + (BuildMode.variantIndex() + 1) + " / " + variants, PAD + 6, cy + 2, Palette.MUTED, false);
            smallButton(graphics, mouseX, mouseY, PAD + w - 6 - 30, cy, 14, 12, "<", () -> BuildMode.switchVariant(-1));
            smallButton(graphics, mouseX, mouseY, PAD + w - 6 - 14, cy, 14, 12, ">", () -> BuildMode.switchVariant(1));
            cy += 16;
        }
        if (supplies)
        {
            // The camp and the ship have one plan per style
            button(graphics, mouseX, mouseY, PAD + 6, cy + 1, inner, 14, "Changer de style", Ui.ButtonStyle.SECONDARY, true, BuildMode::chooseStyle);
        }
        if (path)
        {
            final int points = PathTool.points();
            graphics.drawString(font, Ui.fit(font, points + (points > 1 ? " points" : " point") + " · " + PathTool.length() + " blocs", inner), PAD + 6, cy + 1,
              Palette.MUTED, false);
            final long price = PathTool.price();
            final boolean affordable = price <= PathTool.owned();
            Ui.priceLine(graphics, font, PAD + 6, cy + 13, inner, points < 2 ? "—" : price == 0 ? "gratuit" : price + " Couronnes", affordable);
            cy += 24;
        }
        else if (terraLayout != null)
        {
            cy = renderTerraCard(graphics, mouseX, mouseY, PAD + 6, cy, inner, terraLayout);
        }
        else if (supplies)
        {
            cy += 18;
        }
        // Back to the catalogue, which only the right click did before
        catalogueButton(graphics, mouseX, mouseY, PAD + 6, cy + 1, inner);
        y += headH + GAP;

        // Only what is wrong with the spot: when all is well the ghost's green ground says so
        final List<PlacementCheck.Row> problems = hideChecks ? List.of() : BuildMode.checks().stream().filter(row -> row.state() != Ui.State.OK).toList();
        if (!problems.isEmpty())
        {
            // Each reason whole, on as many lines as it needs: « La caserne doit tenir d… » hid the end (naif-2, 100)
            final List<List<FormattedCharSequence>> texts = new ArrayList<>();
            int lines = 0;
            for (final PlacementCheck.Row row : problems)
            {
                final List<FormattedCharSequence> split = font.split(Component.literal(row.text()), inner - 10);
                texts.add(split);
                lines += Math.max(1, split.size());
            }
            final int checkH = 6 + problems.size() * (ROW - font.lineHeight - 1) + lines * (font.lineHeight + 1) + 4;
            card(graphics, PAD, y, w, checkH);
            int ry = y + 6;
            for (int i = 0; i < problems.size(); i++)
            {
                graphics.fill(PAD + 6, ry + 2, PAD + 11, ry + 7, stateColor(problems.get(i).state()));
                for (final FormattedCharSequence line : texts.get(i))
                {
                    graphics.drawString(font, line, PAD + 15, ry, Palette.INK, false);
                    ry += font.lineHeight + 1;
                }
                ry += ROW - font.lineHeight - 1;
            }
            y += checkH + GAP;
        }

        // The shortcuts
        y = renderHelp(graphics, mouseX, mouseY, y, w);
        return PAD + w + PAD;
    }

    /**
     * The visible way back to the catalogue (Escape leaves the build mode); not for the camp or the ship, which have none.
     */
    private void catalogueButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w)
    {
        if (BuildMode.forSupplies())
        {
            return;
        }
        button(graphics, mouseX, mouseY, x, y, w, 14, "Catalogue", Ui.ButtonStyle.SECONDARY, true, this::openCatalogue);
        Anchors.mark(Anchors.BUILD_CATALOGUE, x, y, w, 14);
    }

    /**
     * « Habitations : 1 / 5 » while the tutorial asks a series of the building being placed.
     */
    @Nullable
    private String serie()
    {
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        if (tache == null || tache.type() != Parcours.Tache.Type.BATIR)
        {
            return null;
        }
        return PlacementClose.serie(building, BuildMode.name(), tache.cle(), tache.nombre(), ClientTutorial.placed(building));
    }

    /**
     * « Loin de ta ville : 45 blocs » during the tutorial, the ghost far from every finished building (advice only).
     */
    @Nullable
    private String loin()
    {
        final com.minecolonies.api.colony.IColonyView town = ClientTutorial.guide() ? ClientTutorial.colony() : null;
        final net.minecraft.world.level.levelgen.structure.BoundingBox box = BuildMode.footprint();
        if (town == null || box == null || PlacementClose.TOWN_HALL.equals(building))
        {
            return null;
        }
        final java.util.List<int[]> huts = new java.util.ArrayList<>();
        for (final com.minecolonies.api.colony.buildings.views.IBuildingView view : town.getBuildings())
        {
            if (view.getBuildingLevel() > 0)
            {
                huts.add(new int[] {view.getPosition().getX(), view.getPosition().getZ()});
            }
        }
        return PlacementClose.loin(new int[] {box.minX(), box.minZ(), box.maxX(), box.maxZ()}, huts);
    }

    @Nullable
    private String dockSerie()
    {
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        if (tache == null || tache.type() != Parcours.Tache.Type.BATIR)
        {
            return null;
        }
        return PlacementClose.dock(building, tache.cle(), tache.nombre(), ClientTutorial.placed(building));
    }

    /**
     * The shortcuts, unfoldable. Returns the y below the card.
     */
    private int renderHelp(final GuiGraphics graphics, final int mouseX, final int mouseY, final int y, final int w)
    {
        final List<String[]> rows = helpRows();
        final boolean open = Boolean.TRUE.equals(helpOpen);
        // Unfolded only if it fits under the other cards and above the bottom
        final List<List<FormattedCharSequence>> texts = new ArrayList<>();
        int full = 6 + 12 + 6;
        for (final String[] row : rows)
        {
            // A text too long beside its keys goes on as many lines as it needs, never cut
            final List<FormattedCharSequence> split = font.split(Component.literal(row[1]), Math.max(20, w - 12 - (font.width(row[0]) + 8) - 4));
            texts.add(split);
            full += ROW + (Math.max(1, split.size()) - 1) * 10;
        }
        final boolean show = open && y + full <= height - PAD;
        final int h = show ? full : 6 + 12 + 6 - 4;
        card(graphics, PAD, y, w, h);
        Anchors.mark(Anchors.BUILD_KEYS, PAD, y, w, h);
        final boolean hover = Ui.inside(mouseX, mouseY, PAD, y, w, 18);
        graphics.drawString(font, "Raccourcis", PAD + 6, y + 6, hover ? Palette.INK : Palette.MUTED, false);
        graphics.drawString(font, show ? "v" : ">", PAD + w - 6 - font.width(">"), y + 6, hover ? Palette.INK : Palette.MUTED, false);
        add(PAD, y, w, 18, () -> helpOpen = !open);
        if (show)
        {
            int ry = y + 6 + 14;
            for (int i = 0; i < rows.size(); i++)
            {
                final int caps = keycaps(graphics, PAD + 6, ry, rows.get(i)[0]);
                final List<FormattedCharSequence> lines = texts.get(i);
                for (int l = 0; l < lines.size(); l++)
                {
                    graphics.drawString(font, lines.get(l), PAD + 6 + caps + 4, ry + 2 + l * 10, Palette.INK, false);
                }
                ry += ROW + (Math.max(1, lines.size()) - 1) * 10;
            }
        }
        return y + h + GAP;
    }

    /**
     * The shortcuts that apply now: the keys, then what they do.
     */
    private List<String[]> helpRows()
    {
        final List<String[]> rows = new ArrayList<>();
        final boolean terra = BuildMode.forTerra();
        if (BuildMode.forPath())
        {
            rows.add(new String[] {"Clic gauche", "Placer"});
            rows.add(new String[] {"Retour", "Annuler"});
            rows.add(new String[] {"Entrée", "Valider"});
        }
        else if (terra)
        {
            rows.add(new String[] {"Clic gauche", "Poser une zone"});
            rows.add(new String[] {"Retour", "Retirer la zone"});
            if (TerraTool.mode() == Pinceau.Mode.APLANIR)
            {
                rows.add(new String[] {"Ctrl ↑↓", "Hauteur"});
            }
            else if (TerraTool.mode() == Pinceau.Mode.ELEVER)
            {
                rows.add(new String[] {"Ctrl ↑↓", "Monter, creuser"});
            }
            rows.add(new String[] {"Entrée", "Valider"});
            rows.add(new String[] {"Ctrl Z", "Annuler le dernier geste"});
        }
        else if (BuildMode.placed())
        {
            rows.add(new String[] {"Clic gauche", "Reprendre en main"});
            rows.add(new String[] {"Flèches", "Décaler"});
            rows.add(new String[] {"Ctrl ↑↓", "Monter, descendre"});
            rows.add(new String[] {"Entrée", "Valider"});
        }
        else
        {
            rows.add(new String[] {"Clic gauche", "Poser"});
        }
        if (!BuildMode.forPath() && !terra)
        {
            rows.add(new String[] {"R F", "Tourner, retourner"});
        }
        if (BuildMode.variantCount() > 1)
        {
            rows.add(new String[] {"Tab", "Autre variante"});
        }
        if (!BuildMode.forSupplies())
        {
            rows.add(new String[] {"Clic droit", "Catalogue"});
        }
        if (!BuildMode.forSupplies() && !BuildMode.forPath())
        {
            rows.add(new String[] {"P", "Tracer un chemin"});
        }
        rows.add(new String[] {keyName(minecraft.options.keyUp) + keyName(minecraft.options.keyLeft) + keyName(minecraft.options.keyDown) + keyName(minecraft.options.keyRight), "Caméra"});
        rows.add(new String[] {"Clic molette", "Orbiter"});
        rows.add(new String[] {"Molette", "Zoom"});
        if (BuildMode.forPath())
        {
            rows.add(new String[] {"Échap", PathTool.points() > 0 ? "Tout effacer" : "Quitter"});
        }
        else if (terra)
        {
            rows.add(new String[] {"Échap", TerraTool.zones() > 0 ? "Tout effacer" : "Quitter"});
        }
        else if (!BuildMode.placed())
        {
            rows.add(new String[] {"Échap", "Quitter"});
        }
        return rows;
    }

    private static String keyName(final KeyMapping key)
    {
        return key.getTranslatedKeyMessage().getString().toUpperCase();
    }

    // --- Bottom dock and messages ---

    /**
     * The action of the moment: aiming says what a click does, a ghost set down offers to validate or to take it back.
     */
    /**
     * While the tutorial runs, one quiet line at the bottom of the free area with the keys a newcomer needs (tour 1, E2: the
     * shortcuts card is folded away and he never found how to move or turn). Returns the y the dock must stay above.
     */
    private int renderKeysLine(final GuiGraphics graphics, final int left)
    {
        if (!ClientTutorial.actif() || BuildMode.forPath() || BuildMode.forTerra() || BuildMode.forSupplies())
        {
            return height - PAD;
        }
        final String keys = keyName(minecraft.options.keyUp) + keyName(minecraft.options.keyLeft) + keyName(minecraft.options.keyDown)
                              + keyName(minecraft.options.keyRight);
        final String text = keysLine(keys);
        final int room = width - PAD - left;
        final List<FormattedCharSequence> lines = font.split(Component.literal(text), room);
        final int h = lines.size() * 10;
        final int top = height - 3 - h;
        int lineW = 0;
        for (int i = 0; i < lines.size(); i++)
        {
            final int w = font.width(lines.get(i));
            lineW = Math.max(lineW, w);
            graphics.drawString(font, lines.get(i), left + (room - w) / 2, top + i * 10, KEYS_COLOR, true);
        }
        panels.add(new int[] {left + (room - lineW) / 2, top, lineW, h});
        return top - 3;
    }

    /** The keys line: {@code keys} are the four movement keys as the player has them (ZQSD on AZERTY). */
    static String keysLine(final String keys)
    {
        return keys + " bouger · Molette zoomer · Clic molette pivoter · R tourner";
    }

    private static final int KEYS_COLOR = 0xFFE6DCC4;

    private void renderDock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left)
    {
        final int centre = left + (width - PAD - left) / 2;
        final int y = bottom - DOCK_H;
        if (BuildMode.forPath())
        {
            renderPathDock(graphics, mouseX, mouseY, left, centre, y);
            return;
        }
        if (BuildMode.forTerra())
        {
            renderTerraDock(graphics, mouseX, mouseY, left, centre, y);
            return;
        }
        if (!BuildMode.placed())
        {
            final String encore = dockSerie();
            final boolean survol = BuildMode.hasBuilding() && BuildMode.hasPosition();
            // Before the click already: why the spot is refused, in red where the hint stands, or the ground that will be levelled
            // over it (naif j1, 024 and 020)
            final String refus = survol && !BuildMode.forSupplies() && BuildMode.worst() == Ui.State.BAD ? PlacementCheck.refus(BuildMode.checks()) : null;
            final String text = refus != null ? refus : !BuildMode.hasBuilding() ? "Chargement du plan…" : survol ? (encore != null ? encore : "Clique pour poser")
              : "Place ta souris sur le sol";
            final int[] plaque = renderHintPlate(graphics, left, centre, y, text, refus != null ? Palette.RED : Palette.INK);
            int dockY = plaque[1];
            int dockX = plaque[0];
            int dockRight = plaque[0] + plaque[2];
            final int blocs = refus == null && survol && !BuildMode.forSupplies() ? BuildMode.blocsAAplanir() : 0;
            if (blocs > 0)
            {
                final int[] sol = renderLevelPlate(graphics, left, centre, dockY, PlacementCheck.aplani(blocs));
                dockX = Math.min(dockX, sol[0]);
                dockRight = Math.max(dockRight, sol[0] + sol[2]);
                dockY = sol[1];
            }
            Anchors.mark(Anchors.BUILD_DOCK, dockX, dockY, dockRight - dockX, plaque[1] + plaque[3] - dockY);
            return;
        }
        final Ui.State state = BuildMode.worst();
        final String refus = state == Ui.State.BAD ? PlacementCheck.refus(BuildMode.checks()) : null;
        if (refus != null)
        {
            renderRefusalDock(graphics, mouseX, mouseY, left, y, refus);
            return;
        }
        // Ground to level is no reserve: the button stays green and says what it does, the figure on a plate over it (R8)
        final int blocs = BuildMode.forSupplies() ? 0 : BuildMode.blocsAAplanir();
        final String confirm = BuildMode.forSupplies() ? (BuildMode.isCamp() ? "Poser le camp" : "Poser le navire")
          : blocs > 0 ? "Aplanir et construire" : "Construire";
        final String cancel = "Reprendre";
        final int[] at = dockLayout(left, y, 84, font.width(cancel) + 16, Math.max(150, font.width(confirm) + 40), font.width(confirm) + 16);
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, cancel, Ui.ButtonStyle.SECONDARY, true, BuildMode::pickUp);
        final int cx = at[3];
        final int confirmW = at[4];
        final boolean hover = Ui.inside(mouseX, mouseY, cx, y, confirmW, DOCK_H);
        Ui.solidButton(graphics, font, cx, y, confirmW, DOCK_H, confirm, state, hover);
        add(cx, y, confirmW, DOCK_H, this::confirm);
        Anchors.mark(Anchors.BUILD_CONFIRM, cx, y, confirmW, DOCK_H);
        // Reprendre and the validation, side by side or stacked; the plate goes over both
        int dockX = Math.min(at[0], cx);
        int dockY = Math.min(at[1], y);
        int dockRight = Math.max(at[0] + at[2], cx + confirmW);
        if (blocs > 0)
        {
            final int[] plaque = renderLevelPlate(graphics, left, cx + confirmW / 2, dockY, PlacementCheck.aplani(blocs));
            dockX = Math.min(dockX, plaque[0]);
            dockRight = Math.max(dockRight, plaque[0] + plaque[2]);
            dockY = plaque[1];
        }
        Anchors.mark(Anchors.BUILD_DOCK, dockX, dockY, dockRight - dockX, y + DOCK_H - dockY);
    }

    /**
     * The hint plate on the dock's row, in this colour, kept inside the free area (on two lines if it must). Returns {x, y, w, h}.
     */
    private int[] renderHintPlate(final GuiGraphics graphics, final int left, final int centre, final int y, final String text, final int color)
    {
        final int room = width - PAD - left;
        final List<FormattedCharSequence> lines = font.split(Component.literal(text), Math.max(40, room - 16));
        int textW = 0;
        for (final FormattedCharSequence line : lines)
        {
            textW = Math.max(textW, font.width(line));
        }
        final int w = Math.min(room, textW + 16);
        final int h = Math.max(DOCK_H - 6, 8 + lines.size() * 10);
        final int x = Mth.clamp(centre - w / 2, left, width - PAD - w);
        final int top = y + DOCK_H - 3 - h;
        Ui.plate(graphics, x, top, x + w, top + h, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
        for (int i = 0; i < lines.size(); i++)
        {
            graphics.drawString(font, lines.get(i), x + (w - font.width(lines.get(i))) / 2, top + (h - lines.size() * 10) / 2 + 1 + i * 10, color, false);
        }
        panels.add(new int[] {x, top, w, h});
        return new int[] {x, top, w, h};
    }

    /**
     * The light plate « Le sol sera aplani : N blocs », centred over {@code centreX} and just above {@code above}, kept inside
     * the free area (on two lines if it must). Returns {x, y, w, h}.
     */
    private int[] renderLevelPlate(final GuiGraphics graphics, final int left, final int centreX, final int above, final String text)
    {
        final int room = width - PAD - left;
        final List<FormattedCharSequence> lines = font.split(Component.literal(text), Math.max(40, room - 16));
        int textW = 0;
        for (final FormattedCharSequence line : lines)
        {
            textW = Math.max(textW, font.width(line));
        }
        final int w = Math.min(room, textW + 16);
        final int h = 8 + lines.size() * 10;
        final int x = Mth.clamp(centreX - w / 2, left, width - PAD - w);
        final int top = above - GAP - h;
        Ui.plate(graphics, x, top, x + w, top + h, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
        for (int i = 0; i < lines.size(); i++)
        {
            graphics.drawString(font, lines.get(i), x + (w - font.width(lines.get(i))) / 2, top + 5 + i * 10, Palette.INK, false);
        }
        panels.add(new int[] {x, top, w, h});
        return new int[] {x, top, w, h};
    }

    /**
     * A spot the server is sure to refuse: no button that only leads to a refusal by chat (naif-1, 088), but a
     * grey button that says why, whole, on two lines if it must. « Reprendre » stays beside it.
     */
    private void renderRefusalDock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int y, final String refus)
    {
        final String cancel = "Reprendre";
        final int room = width - PAD - left;
        final int wanted = Math.min(room, font.width(refus) + 16);
        final int[] at = dockLayout(left, y, 84, font.width(cancel) + 16, Math.max(150, wanted), wanted);
        final int cx = at[3];
        final int cw = at[4];
        final List<FormattedCharSequence> lines = font.split(Component.literal(refus), cw - 12);
        final int h = Math.max(DOCK_H, 8 + lines.size() * 10);
        final int top = y + DOCK_H - h;
        if (at[1] != y)
        {
            // Stacked: « Reprendre » goes over the taller button
            at[1] = top - GAP - DOCK_H;
        }
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, cancel, Ui.ButtonStyle.SECONDARY, true, BuildMode::pickUp);
        Ui.plate(graphics, cx, top, cx + cw, y + DOCK_H, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        for (int i = 0; i < lines.size(); i++)
        {
            graphics.drawString(font, lines.get(i), cx + (cw - font.width(lines.get(i))) / 2, top + (h - lines.size() * 10) / 2 + 1 + i * 10, Palette.RED, false);
        }
        panels.add(new int[] {cx, top, cw, h});
        // Not BUILD_CONFIRM: the tutorial would point its arrow at a button that refuses
        final int dockX = Math.min(at[0], cx);
        final int dockY = Math.min(at[1], top);
        Anchors.mark(Anchors.BUILD_DOCK, dockX, dockY, Math.max(at[0] + at[2], cx + cw) - dockX, y + DOCK_H - dockY);
    }

    /**
     * Places the dock's two buttons (a secondary one, then the validation) in the free area right of the column: side by side at
     * their usual widths when they fit, narrowed down to their labels otherwise, and stacked, the validation at the bottom, when even
     * that is too wide (GUI scale 4 on a 1553 px wide window leaves about 214 px). Returns {x, y, w} of the secondary button then
     * {x, w} of the validation, which stays on the dock's row.
     */
    private int[] dockLayout(final int left, final int y, final int secondaryW, final int secondaryMin, final int confirmW, final int confirmMin)
    {
        final int room = width - PAD - left;
        int sw = secondaryW;
        int cw = confirmW;
        int over = sw + GAP + cw - room;
        if (over > 0)
        {
            final int cut = Math.min(over, Math.max(0, sw - secondaryMin));
            sw -= cut;
            over -= cut;
            cw -= Math.min(over, Math.max(0, cw - confirmMin));
        }
        if (sw + GAP + cw <= room)
        {
            final int x = left + (room - sw - GAP - cw) / 2;
            return new int[] {x, y, sw, x + sw + GAP, cw};
        }
        final int w = Math.min(room, Math.max(secondaryMin, confirmMin));
        final int x = left + (room - w) / 2;
        return new int[] {x, y - DOCK_H - GAP, w, x, w};
    }

    /**
     * The dock of a path being traced: a hint until there are two points, then one button to take the last point back and one to
     * validate, the price inside it as a coin and a figure. Green when it can be paid and nothing is wrong with the line; grey
     * otherwise, with what the player has against what it costs in red when it is the money that is short.
     */
    private void renderPathDock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int centre, final int y)
    {
        final int points = PathTool.points();
        if (points < 2)
        {
            final String text = points == 1 ? "Clic gauche pour poser le point suivant" : BuildMode.hasPosition() ? "Clic gauche pour poser le premier point" : "Place ta souris sur le sol";
            final int w = font.width(text) + 16;
            Ui.plate(graphics, centre - w / 2, y + 3, centre + w / 2, y + DOCK_H - 3, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
            graphics.drawString(font, text, centre - w / 2 + 8, y + (DOCK_H - 8) / 2, Palette.INK, false);
            panels.add(new int[] {centre - w / 2, y + 3, w, DOCK_H - 6});
            Anchors.mark(Anchors.BUILD_PATH_HINT, centre - w / 2, y + 3, w, DOCK_H - 6);
            return;
        }
        final long price = PathTool.price();
        final long owned = PathTool.owned();
        final boolean payable = price <= owned;
        final boolean enabled = payable && PathTool.valid();
        final String label = "Valider le chemin";
        final String figure = price == 0 ? "gratuit" : payable ? Long.toString(price) : owned + " / " + price;
        final int priceW = 9 + 3 + font.width(figure);
        final int content = font.width(label) + 8 + priceW;
        final String undo = "Retirer le point";
        final int[] at = dockLayout(left, y, Math.max(84, font.width(undo) + 16), font.width(undo) + 16, content + 20, content + 12);
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, undo, Ui.ButtonStyle.SECONDARY, true, PathTool::undo);
        final int cx = at[3];
        final int confirmW = at[4];
        final boolean hover = enabled && Ui.inside(mouseX, mouseY, cx, y, confirmW, DOCK_H);
        if (enabled)
        {
            Ui.plate(graphics, cx, y, cx + confirmW, y + DOCK_H, hover ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        }
        else
        {
            Ui.plate(graphics, cx, y, cx + confirmW, y + DOCK_H, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final int textY = y + (DOCK_H - 8) / 2;
        final int startX = cx + (confirmW - (font.width(label) + 8 + priceW)) / 2;
        graphics.drawString(font, label, startX, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
        final int priceX = startX + font.width(label) + 8;
        if (price > 0)
        {
            Ui.coin(graphics, priceX, textY - 1, 9);
        }
        graphics.drawString(font, figure, priceX + (price > 0 ? 12 : 0), textY, enabled ? Palette.GREEN_TEXT : payable ? Palette.MUTED : Palette.RED, false);
        if (enabled)
        {
            add(cx, y, confirmW, DOCK_H, this::confirm);
        }
        Anchors.mark(Anchors.BUILD_PATH_CONFIRM, cx, y, confirmW, DOCK_H);
    }

    // --- Terraforming tool (conception C2, C5) ---

    /** The terraforming tool's three modes, in the order of their buttons, with the item shown when they turn into icons. */
    private static final Pinceau.Mode[] MODES = {Pinceau.Mode.APLANIR, Pinceau.Mode.LISSER, Pinceau.Mode.ELEVER};
    private static final String[] MODE_NAMES = {"Aplanir", "Lisser", "Élever"};
    private static final net.minecraft.world.item.Item[] MODE_ICONS = {net.minecraft.world.item.Items.IRON_SHOVEL, net.minecraft.world.item.Items.IRON_HOE,
      net.minecraft.world.item.Items.IRON_PICKAXE};
    private static final int TOGGLE_H = 14;
    private static final int TOGGLE_GAP = 2;

    /**
     * How the tool's part of the left card is laid out this frame: the modes as words or as icons (GUI scale 4, or words that do
     * not fit), the brushes on the modes' row when there is room, the state and the blocks on one line or two.
     */
    private record TerraLayout(boolean icons, boolean brushesBeside, @Nullable String state, String blocks, boolean oneLine,
                               List<FormattedCharSequence> aide, boolean undo, int height)
    {
    }

    /** What each mode does, in a few words: on the card while no zone is set, and over its button (naif j1, 031). */
    private static final String[] MODE_AIDES = {"Clique sur le sol : la zone sera mise à cette hauteur", "Adoucit les bosses et les creux de la zone",
      "Monte ou creuse la zone, bloc par bloc"};

    private TerraLayout terraLayout(final int inner)
    {
        int widest = 0;
        for (final String name : MODE_NAMES)
        {
            widest = Math.max(widest, font.width(name));
        }
        final boolean icons = minecraft.getWindow().getGuiScale() >= 4 || widest + 6 > (inner - 2 * TOGGLE_GAP) / 3;
        final boolean beside = icons && 3 * 18 + 2 * TOGGLE_GAP + 6 + 3 * brushWidth() + 2 * TOGGLE_GAP <= inner;
        final String state = switch (TerraTool.mode())
        {
            case APLANIR -> TerraTool.ecart() == 0 ? null : "Hauteur : " + signed(TerraTool.ecart());
            case ELEVER -> TerraTool.pas() > 0 ? "Élever de " + TerraTool.pas() : "Creuser de " + -TerraTool.pas();
            case LISSER -> null;
        };
        final int n = TerraTool.blocs();
        final String blocks = n + (n > 1 ? " blocs" : " bloc");
        final boolean oneLine = state == null || font.width(state + " · " + blocks) <= inner;
        // No zone yet: « Hauteur : 0 · 0 bloc » means nothing, the mode's help instead
        final List<FormattedCharSequence> aide = TerraTool.zones() == 0 ? font.split(Component.literal(MODE_AIDES[TerraTool.mode().ordinal()]), inner)
          : List.of();
        final int lignes = aide.isEmpty() ? (oneLine ? 12 : 24) : aide.size() * 10 + 2;
        final boolean undo = TerraTool.annulable();
        final int height = (TOGGLE_H + TOGGLE_GAP) * (beside ? 1 : 2) + lignes + 12 + (undo ? 16 : 0);
        return new TerraLayout(icons, beside, state, blocks, oneLine, aide, undo, height);
    }

    private int brushWidth()
    {
        return Math.max(18, font.width("15") + 8);
    }

    private static String signed(final int n)
    {
        return n > 0 ? "+" + n : n < 0 ? "-" + -n : "0";
    }

    /**
     * The tool's part of the left card: the modes, the brushes, the state of the gesture (« Hauteur : +1 »), the blocks moved,
     * the price, and « Annuler le dernier geste » when the server says it can be. Returns the y under it.
     */
    private int renderTerraCard(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top, final int inner,
      final TerraLayout layout)
    {
        int cy = top + 1;
        final int modeW = layout.icons() ? 18 : (inner - 2 * TOGGLE_GAP) / 3;
        for (int i = 0; i < MODES.length; i++)
        {
            final Pinceau.Mode mode = MODES[i];
            final int bx = x + i * (modeW + TOGGLE_GAP);
            final boolean hover = Ui.inside(mouseX, mouseY, bx, cy, modeW, TOGGLE_H);
            Ui.card(graphics, bx, cy, modeW, TOGGLE_H, TerraTool.mode() == mode, hover, false);
            fr.kodistan.interregne.client.dev.PlayDriver.seen(MODE_NAMES[i], bx, cy, modeW, TOGGLE_H, true);
            if (layout.icons())
            {
                graphics.pose().pushPose();
                graphics.pose().translate(bx + (modeW - 12) / 2f, cy + 1, 0);
                graphics.pose().scale(0.75f, 0.75f, 1);
                graphics.renderItem(new net.minecraft.world.item.ItemStack(MODE_ICONS[i]), 0, 0);
                graphics.pose().popPose();
            }
            else
            {
                graphics.drawString(font, MODE_NAMES[i], bx + (modeW - font.width(MODE_NAMES[i])) / 2, cy + 3, Palette.INK, false);
            }
            if (hover)
            {
                tooltip = layout.icons() ? MODE_NAMES[i] + "\n" + MODE_AIDES[i] : MODE_AIDES[i];
            }
            add(bx, cy, modeW, TOGGLE_H, () -> TerraTool.setMode(mode));
        }
        int bx;
        final int brushW;
        if (layout.brushesBeside())
        {
            brushW = brushWidth();
            bx = x + inner - 3 * brushW - 2 * TOGGLE_GAP;
        }
        else
        {
            cy += TOGGLE_H + TOGGLE_GAP;
            brushW = (inner - 2 * TOGGLE_GAP) / 3;
            bx = x;
        }
        for (final int cote : TerraTool.pinceaux())
        {
            final String label = Integer.toString(cote);
            final boolean hover = Ui.inside(mouseX, mouseY, bx, cy, brushW, TOGGLE_H);
            Ui.card(graphics, bx, cy, brushW, TOGGLE_H, TerraTool.cote() == cote, hover, false);
            fr.kodistan.interregne.client.dev.PlayDriver.seen(label, bx, cy, brushW, TOGGLE_H, true);
            graphics.drawString(font, label, bx + (brushW - font.width(label)) / 2, cy + 3, Palette.INK, false);
            add(bx, cy, brushW, TOGGLE_H, () -> TerraTool.setCote(cote));
            bx += brushW + TOGGLE_GAP;
        }
        cy += TOGGLE_H + TOGGLE_GAP;
        if (!layout.aide().isEmpty())
        {
            for (final FormattedCharSequence line : layout.aide())
            {
                graphics.drawString(font, line, x, cy + 1, Palette.MUTED, false);
                cy += 10;
            }
            cy += 2;
        }
        else if (layout.state() != null && layout.oneLine())
        {
            graphics.drawString(font, layout.state() + " · " + layout.blocks(), x, cy + 1, Palette.MUTED, false);
            cy += 12;
        }
        else
        {
            if (layout.state() != null)
            {
                graphics.drawString(font, layout.state(), x, cy + 1, Palette.MUTED, false);
                cy += 12;
            }
            graphics.drawString(font, layout.blocks(), x, cy + 1, Palette.MUTED, false);
            cy += 12;
        }
        final long price = TerraTool.price();
        final String text = TerraTool.zones() == 0 ? "—" : TerraTool.offertParLeTuto() ? TerraOffre.OFFERT : TerraTool.gratuit() ? "gratuit"
                              : price + " Couronnes";
        Ui.priceLine(graphics, font, x, cy + 1, inner, text, price <= TerraTool.owned());
        cy += 12;
        if (layout.undo())
        {
            button(graphics, mouseX, mouseY, x, cy + 1, inner, 14, "Annuler le dernier geste", Ui.ButtonStyle.SECONDARY, true, TerraTool::annuler);
            cy += 16;
        }
        return cy - 1;
    }

    /**
     * The terraforming tool's dock, made like the path's: a hint until a zone is set, then « Retirer la zone » and the validation,
     * named by the mode's verb with the price inside it. Green when it can be paid and nothing is refused; grey otherwise, with
     * what the player has against what it costs in red when it is the money that is short; « gratuit » without a coin in creative,
     * « Offert » for the tutorial's first gesture, green even without a Couronne.
     */
    private void renderTerraDock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int centre, final int y)
    {
        if (TerraTool.zones() == 0)
        {
            final String text = BuildMode.hasPosition() ? "Clic gauche pour poser la zone" : "Place ta souris sur le sol";
            // Kept in the free area, on two lines if it must (GUI scale 4 on 1280 × 720 leaves about 146 px)
            renderHintPlate(graphics, left, centre, y, text, Palette.INK);
            return;
        }
        final boolean free = TerraTool.gratuit();
        final long price = TerraTool.price();
        final long owned = TerraTool.owned();
        final boolean payable = price <= owned;
        final boolean enabled = payable && TerraTool.valid();
        final String label = switch (TerraTool.mode())
        {
            case APLANIR -> "Aplanir";
            case LISSER -> "Lisser";
            case ELEVER -> TerraTool.pas() > 0 ? "Élever" : "Creuser";
        };
        // Nothing to do: « — » like the card on the left, no coin with a 0
        final boolean rien = TerraTool.blocs() == 0;
        final boolean coin = !free && !rien;
        final String figure = TerraOffre.figure(rien, TerraTool.offertParLeTuto(), free, price, owned);
        final int priceW = (coin ? 12 : 0) + font.width(figure);
        final int content = font.width(label) + 8 + priceW;
        final String undo = "Retirer la zone";
        final int[] at = dockLayout(left, y, Math.max(84, font.width(undo) + 16), font.width(undo) + 16, content + 20, content + 12);
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, undo, Ui.ButtonStyle.SECONDARY, true, TerraTool::undo);
        panels.add(new int[] {at[0], at[1], at[2], DOCK_H});
        final int cx = at[3];
        final int confirmW = at[4];
        final boolean hover = enabled && Ui.inside(mouseX, mouseY, cx, y, confirmW, DOCK_H);
        fr.kodistan.interregne.client.dev.PlayDriver.seen(label, cx, y, confirmW, DOCK_H, enabled);
        Anchors.mark(Anchors.BUILD_TERRA_CONFIRM, cx, y, confirmW, DOCK_H);
        if (enabled)
        {
            Ui.plate(graphics, cx, y, cx + confirmW, y + DOCK_H, hover ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        }
        else
        {
            Ui.plate(graphics, cx, y, cx + confirmW, y + DOCK_H, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        final int textY = y + (DOCK_H - 8) / 2;
        final int startX = cx + (confirmW - content) / 2;
        graphics.drawString(font, label, startX, textY, enabled ? Palette.GREEN_TEXT : Palette.MUTED, false);
        final int priceX = startX + font.width(label) + 8;
        if (coin)
        {
            Ui.coin(graphics, priceX, textY - 1, 9);
        }
        graphics.drawString(font, figure, priceX + (coin ? 12 : 0), textY, enabled ? Palette.GREEN_TEXT : payable ? Palette.MUTED : Palette.RED, false);
        panels.add(new int[] {cx, y, confirmW, DOCK_H});
        if (enabled)
        {
            add(cx, y, confirmW, DOCK_H, this::confirm);
        }
    }

    /** Ctrl Z on the key that reads Z, whatever the keyboard (W on AZERTY's physical place). */
    private static boolean toucheZ(final int keyCode, final int scanCode)
    {
        final String name = GLFW.glfwGetKeyName(keyCode, scanCode);
        return name != null ? name.equalsIgnoreCase("z") : keyCode == GLFW.GLFW_KEY_Z;
    }

    /**
     * The server's last word (a refusal, mostly) and the order just sent, at the top of the free area.
     */
    private void renderMessages(final GuiGraphics graphics, final int left)
    {
        final int room = Math.min(width - PAD - left - 16, 420);
        int y = PAD;
        final Component refusal = BuildMode.recentMessage();
        if (refusal != null)
        {
            // The server's good news (site started, done, paid) is not a refusal: green, not the red plate
            final boolean bon = bonneNouvelle(refusal);
            y = bubble(graphics, font.split(bon ? Component.literal(refusal.getString()) : refusal, room), left, y,
              bon ? Palette.GREEN_SOFT : Palette.RED_SOFT, bon ? Palette.GREEN : Palette.RED) + GAP;
        }
        if (status != null && Util.getMillis() - statusAt < STATUS_MS)
        {
            bubble(graphics, font.split(Component.literal(status), room), left, y, Palette.GREEN_SOFT, Palette.GREEN);
        }
    }

    /**
     * A plate of text lines centred in the free area; returns the y under it.
     */
    private int bubble(final GuiGraphics graphics, final List<FormattedCharSequence> lines, final int left, final int y, final int fill, final int edge)
    {
        int textW = 0;
        for (final FormattedCharSequence line : lines)
        {
            textW = Math.max(textW, font.width(line));
        }
        final int w = textW + 16;
        final int x = left + (width - PAD - left - w) / 2;
        final int h = 8 + lines.size() * 10;
        Ui.plate(graphics, x, y, x + w, y + h, fill, edge, fill);
        for (int i = 0; i < lines.size(); i++)
        {
            graphics.drawString(font, lines.get(i), x + 8, y + 5 + i * 10, Palette.INK, false);
        }
        panels.add(new int[] {x, y, w, h});
        return y + h;
    }

    // --- Drawing helpers ---

    private void card(final GuiGraphics graphics, final int x, final int y, final int w, final int h)
    {
        Ui.plate(graphics, x, y, x + w, y + h, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
        panels.add(new int[] {x, y, w, h});
    }

    /**
     * Draws a key as a small plate; several keys in one string are written together. Returns the width drawn.
     */
    private int keycaps(final GuiGraphics graphics, final int x, final int y, final String keys)
    {
        final int w = font.width(keys) + 8;
        Ui.plate(graphics, x, y, x + w, y + ROW, Palette.PAPER_DARK, Palette.RULE, Palette.PAPER_DARK);
        graphics.drawString(font, keys, x + 4, y + 2, Palette.INK, false);
        return w;
    }

    private void button(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w, final int h, final String label,
      final Ui.ButtonStyle style, final boolean enabled, final Runnable action)
    {
        Ui.button(graphics, font, x, y, w, h, label, style, enabled, enabled && Ui.inside(mouseX, mouseY, x, y, w, h));
        if (enabled)
        {
            add(x, y, w, h, action);
        }
    }

    private void smallButton(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int w, final int h,
      final String label, final Runnable action)
    {
        final boolean hover = Ui.inside(mouseX, mouseY, x, y, w, h);
        final int fill = hover ? Palette.CARD_HOVER : Palette.PAPER_DARK;
        Ui.plate(graphics, x, y, x + w, y + h, fill, Palette.RULE, fill);
        graphics.drawString(font, label, x + (w - font.width(label)) / 2 + 1, y + (h - 8) / 2 + 1, Palette.INK, false);
        add(x, y, w, h, action);
    }

    private void add(final int x, final int y, final int w, final int h, final Runnable action)
    {
        buttons.add(new Button(x, y, w, h, action));
    }

    private static int stateColor(final Ui.State state)
    {
        return switch (state)
        {
            case OK -> Palette.GREEN;
            case WAIT -> Palette.AMBER;
            case BAD -> Palette.RED;
        };
    }

    private boolean overUi(final double mouseX, final double mouseY)
    {
        for (final int[] panel : panels)
        {
            if (Ui.inside(mouseX, mouseY, panel[0], panel[1], panel[2], panel[3]))
            {
                return true;
            }
        }
        return false;
    }

    // --- Actions ---

    private void openCatalogue()
    {
        CatalogueScreen.open(minecraft.player.blockPosition(), this);
    }

    /**
     * The player validated: the order goes out, and the ghost goes back to following the mouse for the next one. When
     * {@link PlacementClose} says so, the mode then closes ({@link #tick}). The path and the terraforming tool never close,
     * not even on the tutorial's first gesture: they are tools one keeps using.
     */
    private void confirm()
    {
        final long now = Util.getMillis();
        if (!(BuildMode.placed() || BuildMode.forPath() || BuildMode.forTerra()) || now - lastSent < SEND_COOLDOWN_MS)
        {
            return;
        }
        final boolean forBuilding = !BuildMode.forPath() && !BuildMode.forTerra() && !BuildMode.forSupplies();
        if (forBuilding && PlacementCheck.refus(BuildMode.checks()) != null)
        {
            // The grey button says why; Entrée does not send it either
            return;
        }
        final int before = forBuilding ? ClientTutorial.placed(building) : 0;
        final PlacementClose.Outcome outcome = forBuilding ? closeRule(before) : PlacementClose.Outcome.STAY;
        if (BuildMode.send())
        {
            if (!BuildMode.active())
            {
                // The starting camp is placed: there is nothing left to place
                if (minecraft.screen == this)
                {
                    minecraft.setScreen(null);
                }
                return;
            }
            lastSent = now;
            status = "Ordre de construction envoyé";
            statusAt = now;
            BuildMode.clearMessage();
            BuildMode.pickUp();
            if (outcome == PlacementClose.Outcome.CLOSE)
            {
                closeArmedAt = now;
                closeBaseline = before;
                closeRefused = false;
            }
        }
    }

    /**
     * What « Valider » leads to for this building: the tutorial's placing step, if any, then the general rule.
     */
    private PlacementClose.Outcome closeRule(final int before)
    {
        String stepBuilding = null;
        int count = 1;
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        if (tache != null && tache.type() == Parcours.Tache.Type.BATIR)
        {
            stepBuilding = tache.cle();
            count = tache.nombre();
        }
        return PlacementClose.after(building, stepBuilding, count, before);
    }

    /**
     * The closing armed by « Valider »: as soon as the colony shows the new building, or after {@link #CLOSE_WAIT_MS}
     * without a refusal by chat. Only this very screen closes: another one that replaced it (the founding window, the
     * farm's crop choice) is never touched, the closing is dropped ({@link #removed}).
     */
    @Override
    public void tick()
    {
        if (closeArmedAt == 0)
        {
            return;
        }
        if (minecraft == null || minecraft.screen != this)
        {
            closeArmedAt = 0;
            return;
        }
        final Component said = BuildMode.recentMessage();
        if (said != null && !siteStarted(said.getString()) && !bonneNouvelle(said))
        {
            closeRefused = true;
        }
        final long elapsed = Util.getMillis() - closeArmedAt;
        final boolean shows = building != null && ClientTutorial.placed(building) > closeBaseline;
        if (shows || !closeRefused && elapsed >= CLOSE_WAIT_MS)
        {
            closeArmedAt = 0;
            minecraft.setScreen(null);
        }
        else if (elapsed >= CLOSE_GIVE_UP_MS)
        {
            closeArmedAt = 0;
        }
    }

    /**
     * The server's lines that say the order went through (InstantBuilder, ConstructionSite): not a refusal.
     */
    private static boolean siteStarted(final String line)
    {
        return line.startsWith("Chantier lancé") || line.startsWith("Écarte-toi du chantier");
    }

    /** Our server lines are green for what went through (the path's site too) and red for a refusal: the colour tells them apart. */
    static boolean bonneNouvelle(final Component line)
    {
        final var color = line.getStyle().getColor();
        return color != null && color.getValue() == net.minecraft.ChatFormatting.GREEN.getColor() || bonneNouvelle(line.getString());
    }

    static boolean bonneNouvelle(final String line)
    {
        return line.startsWith("Chantier lancé") || line.startsWith("Chantier terminé") || line.startsWith("Chantier du chemin") || line.startsWith("Payé")
                 || line.startsWith("Terrassement :") || line.startsWith("Dernier geste annulé");
    }

    @Override
    public void removed()
    {
        closeArmedAt = 0;
        super.removed();
    }

    /**
     * Moves the ghost one block the way an arrow points on the screen.
     */
    private void nudge(final int forward, final int right)
    {
        final double yaw = Math.toRadians(AerialCamera.yaw());
        final int[] f = axis(-Math.sin(yaw), Math.cos(yaw));
        final int[] r = axis(-Math.cos(yaw), -Math.sin(yaw));
        BuildMode.nudge(f[0] * forward + r[0] * right, 0, f[1] * forward + r[1] * right);
    }

    /** The grid direction (x, z) a vector points the most toward. */
    private static int[] axis(final double x, final double z)
    {
        return Math.abs(x) >= Math.abs(z) ? new int[] {(int) Math.signum(x), 0} : new int[] {0, (int) Math.signum(z)};
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0)
        {
            for (final Button b : buttons)
            {
                if (Ui.inside(mouseX, mouseY, b.x, b.y, b.width, b.height))
                {
                    b.action.run();
                    return true;
                }
            }
            if (!overUi(mouseX, mouseY))
            {
                if (BuildMode.placed())
                {
                    // Clicking the ghost again takes it back to the mouse
                    final Vec3[] ray = AerialCamera.ray(mouseX / (double) width, mouseY / (double) height);
                    if (ray != null && BuildMode.hitsGhost(ray[0], ray[1]))
                    {
                        BuildMode.pickUp();
                    }
                }
                else
                {
                    final BlockHitResult hit = AerialCamera.pick(mouseX / (double) width, mouseY / (double) height, BuildMode.aimsAtWater());
                    if (hit != null)
                    {
                        BuildMode.setDown(hit);
                    }
                }
            }
            return true;
        }
        if (button == 1)
        {
            if (!BuildMode.forSupplies())
            {
                openCatalogue();
            }
            return true;
        }
        if (button == 2)
        {
            orbiting = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY)
    {
        if (button == 2)
        {
            AerialCamera.rotate(dragX * 0.5, dragY * 0.4);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        if (button == 2)
        {
            orbiting = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        AerialCamera.zoom(Math.pow(0.88, scrollY));
        return true;
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        // Letters are the same physical keys on QWERTY and AZERTY here (R, F, H)
        switch (keyCode)
        {
            case GLFW.GLFW_KEY_ESCAPE ->
            {
                if (BuildMode.placed())
                {
                    BuildMode.pickUp();
                }
                else if (BuildMode.forPath() && PathTool.points() > 0)
                {
                    PathTool.clear();
                }
                else if (BuildMode.forTerra() && TerraTool.zones() > 0)
                {
                    TerraTool.clear();
                }
                else
                {
                    onClose();
                }
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE ->
            {
                if (BuildMode.forPath())
                {
                    PathTool.undo();
                    return true;
                }
                if (BuildMode.forTerra())
                {
                    TerraTool.undo();
                    return true;
                }
            }
            case GLFW.GLFW_KEY_P ->
            {
                if (!BuildMode.forPath() && !BuildMode.forSupplies())
                {
                    BuildMode.beginPath();
                    return true;
                }
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER ->
            {
                confirm();
                return true;
            }
            case GLFW.GLFW_KEY_R ->
            {
                BuildMode.rotate(hasShiftDown() ? Rotation.COUNTERCLOCKWISE_90 : Rotation.CLOCKWISE_90);
                return true;
            }
            case GLFW.GLFW_KEY_F ->
            {
                BuildMode.mirror();
                return true;
            }
            case GLFW.GLFW_KEY_H ->
            {
                panelOpen = !panelOpen;
                return true;
            }
            case GLFW.GLFW_KEY_TAB ->
            {
                BuildMode.switchVariant(hasShiftDown() ? -1 : 1);
                return true;
            }
            default ->
            {
            }
        }
        if (BuildMode.forTerra())
        {
            if (hasControlDown() && (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN))
            {
                TerraTool.decaler(keyCode == GLFW.GLFW_KEY_UP ? 1 : -1);
                return true;
            }
            if (hasControlDown() && toucheZ(keyCode, scanCode))
            {
                TerraTool.annuler();
                return true;
            }
        }
        if (BuildMode.placed())
        {
            switch (keyCode)
            {
                // With Ctrl the up and down arrows raise and lower the ghost; the others move it over the ground
                case GLFW.GLFW_KEY_UP -> {
                    if (hasControlDown())
                    {
                        BuildMode.nudge(0, 1, 0);
                    }
                    else
                    {
                        nudge(1, 0);
                    }
                }
                case GLFW.GLFW_KEY_DOWN -> {
                    if (hasControlDown())
                    {
                        BuildMode.nudge(0, -1, 0);
                    }
                    else
                    {
                        nudge(-1, 0);
                    }
                }
                case GLFW.GLFW_KEY_RIGHT -> nudge(0, 1);
                case GLFW.GLFW_KEY_LEFT -> nudge(0, -1);
                default ->
                {
                    return super.keyPressed(keyCode, scanCode, modifiers);
                }
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
