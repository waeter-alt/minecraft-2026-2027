package fr.kodistan.interregne.client.build;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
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
        renderNames(graphics);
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
        final String serie = supplies || path ? null : serie();
        final String loin = supplies || path ? null : loin();
        final int headH = 6 + 12 + (variants > 1 ? 16 : 0) + (serie != null ? 12 : 0) + (loin != null ? 12 : 0) + (supplies ? 18 : 0) + (path ? 24 : 0) + (supplies ? 0 : 18) + 4;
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

    /**
     * During the tutorial, each building of the town has its name written small above it, seen from the sky (naif-3, 084,
     * 129: the player could not tell his buildings apart from above).
     */
    private void renderNames(final GuiGraphics graphics)
    {
        final com.minecolonies.api.colony.IColonyView town = ClientTutorial.guide() && !BuildMode.forPath() ? ClientTutorial.colony() : null;
        if (town == null || minecraft.level == null)
        {
            return;
        }
        final float scale = 0.75f;
        // Where each name went, to write one « Habitation » where two touching houses would overlap theirs (naif-4, 068)
        final java.util.List<Object[]> drawn = new java.util.ArrayList<>();
        for (final com.minecolonies.api.colony.buildings.views.IBuildingView view : town.getBuildings())
        {
            if (view.getBuildingType() == null || view.getParent() != null && !view.getParent().equals(net.minecraft.core.BlockPos.ZERO))
            {
                continue;
            }
            final Vec3 at = toit(view.getPosition());
            final double[] f = AerialCamera.ecran(at);
            if (f == null || f[0] < 0 || f[0] > 1 || f[1] < 0 || f[1] > 1)
            {
                continue;
            }
            final String type = view.getBuildingType().getRegistryName().getPath();
            final String nom = fr.kodistan.interregne.client.catalogue.CatalogueIndex.buildingName(type, Component.translatable(view.getBuildingDisplayName()).getString());
            final int w = font.width(nom);
            final double cx = f[0] * width;
            final double cy = f[1] * height;
            final double half = (w / 2.0 + 3) * scale;
            boolean twin = false;
            for (final Object[] other : drawn)
            {
                if (nom.equals(other[0]) && Math.abs(cx - (double) other[1]) < half + (double) other[3] && Math.abs(cy - (double) other[2]) < 11 * scale)
                {
                    twin = true;
                    break;
                }
            }
            if (twin)
            {
                continue;
            }
            drawn.add(new Object[] {nom, cx, cy, half});
            graphics.pose().pushPose();
            graphics.pose().translate(cx, cy, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.fill(-w / 2 - 3, -2, w / 2 + 3, 9, 0x90000000);
            graphics.drawString(font, nom, -w / 2, 0, 0xFFF3E6C4, false);
            graphics.pose().popPose();
        }
    }

    /**
     * The middle of a building's roof: the highest block over its footprint, not the top of its blueprint's box, which every
     * level shares (padded to the level 5's size): seen from above at a slant, a name that high floated over the
     * neighbour (naif-4, 068).
     */
    private Vec3 toit(final net.minecraft.core.BlockPos pos)
    {
        if (minecraft.level.getBlockEntity(pos) instanceof com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding hut
              && hut.getSchematicCorners() != null && hut.getSchematicCorners().getA() != null && hut.getSchematicCorners().getB() != null)
        {
            final var corners = hut.getInWorldCorners();
            final var a = corners.getA();
            final var b = corners.getB();
            final int top = Math.max(a.getY(), b.getY()) + 1;
            int roof = pos.getY() + 1;
            for (int x = Math.min(a.getX(), b.getX()); x <= Math.max(a.getX(), b.getX()); x++)
            {
                for (int z = Math.min(a.getZ(), b.getZ()); z <= Math.max(a.getZ(), b.getZ()); z++)
                {
                    roof = Math.max(roof, Math.min(top, minecraft.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z)));
                }
            }
            return new Vec3((a.getX() + b.getX() + 1) / 2.0, roof + 0.3, (a.getZ() + b.getZ() + 1) / 2.0);
        }
        return new Vec3(pos.getX() + 0.5, pos.getY() + 6, pos.getZ() + 0.5);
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
        final int full = 6 + 12 + rows.size() * ROW + 6;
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
            for (final String[] row : rows)
            {
                final int caps = keycaps(graphics, PAD + 6, ry, row[0]);
                graphics.drawString(font, Ui.fit(font, row[1], w - 12 - caps - 4), PAD + 6 + caps + 4, ry + 2, Palette.INK, false);
                ry += ROW;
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
        if (BuildMode.forPath())
        {
            rows.add(new String[] {"Clic gauche", "Poser un point"});
            rows.add(new String[] {"Retour", "Reprendre le dernier"});
            rows.add(new String[] {"Entrée", "Valider"});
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
        if (!BuildMode.forPath())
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
        if (!ClientTutorial.actif() || BuildMode.forPath() || BuildMode.forSupplies())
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
        if (!BuildMode.placed())
        {
            final String encore = dockSerie();
            final String text = !BuildMode.hasBuilding() ? "Chargement du plan…" : BuildMode.hasPosition() ? (encore != null ? encore : "Clique pour poser")
              : "Place ta souris sur le sol";
            final int w = font.width(text) + 16;
            Ui.plate(graphics, centre - w / 2, y + 3, centre + w / 2, y + DOCK_H - 3, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
            graphics.drawString(font, text, centre - w / 2 + 8, y + (DOCK_H - 8) / 2, Palette.INK, false);
            panels.add(new int[] {centre - w / 2, y + 3, w, DOCK_H - 6});
            Anchors.mark(Anchors.BUILD_DOCK, centre - w / 2, y + 3, w, DOCK_H - 6);
            return;
        }
        final Ui.State state = BuildMode.worst();
        final String refus = state == Ui.State.BAD ? PlacementCheck.refus(BuildMode.checks()) : null;
        if (refus != null)
        {
            renderRefusalDock(graphics, mouseX, mouseY, left, y, refus);
            return;
        }
        final String confirm = switch (state)
        {
            case OK -> BuildMode.forSupplies() ? (BuildMode.isCamp() ? "Poser le camp" : "Poser le navire") : "Valider la construction";
            case WAIT -> "Valider malgré les réserves";
            case BAD -> "Valider malgré tout";
        };
        final String cancel = "Reprendre";
        final int[] at = dockLayout(left, y, 84, font.width(cancel) + 16, Math.max(150, font.width(confirm) + 40), font.width(confirm) + 16);
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, cancel, Ui.ButtonStyle.SECONDARY, true, BuildMode::pickUp);
        final int cx = at[3];
        final int confirmW = at[4];
        final boolean hover = Ui.inside(mouseX, mouseY, cx, y, confirmW, DOCK_H);
        Ui.solidButton(graphics, font, cx, y, confirmW, DOCK_H, confirm, state, hover);
        add(cx, y, confirmW, DOCK_H, this::confirm);
        Anchors.mark(Anchors.BUILD_CONFIRM, cx, y, confirmW, DOCK_H);
        // Reprendre and Valider, side by side or stacked
        final int dockX = Math.min(at[0], cx);
        final int dockY = Math.min(at[1], y);
        Anchors.mark(Anchors.BUILD_DOCK, dockX, dockY, Math.max(at[0] + at[2], cx + confirmW) - dockX, y + DOCK_H - dockY);
    }

    /**
     * A spot the server is sure to refuse: no « Valider malgré tout » that only leads to a refusal by chat (naif-1, 088), but a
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
        Anchors.mark(Anchors.BUILD_CONFIRM, cx, top, cw, h);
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
            final boolean bon = bonneNouvelle(refusal.getString());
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
     * {@link PlacementClose} says so, the mode then closes ({@link #tick}).
     */
    private void confirm()
    {
        final long now = Util.getMillis();
        if (!(BuildMode.placed() || BuildMode.forPath()) || now - lastSent < SEND_COOLDOWN_MS)
        {
            return;
        }
        final boolean forBuilding = !BuildMode.forPath() && !BuildMode.forSupplies();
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
        if (said != null && !siteStarted(said.getString()) && !bonneNouvelle(said.getString()))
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

    static boolean bonneNouvelle(final String line)
    {
        return line.startsWith("Chantier lancé") || line.startsWith("Chantier terminé") || line.startsWith("Payé");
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
