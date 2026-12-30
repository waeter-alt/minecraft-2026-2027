package fr.kodistan.interregne.client.build;

import fr.kodistan.interregne.client.dev.PlayDriver;
import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.camera.OrientationVue;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.ClientTutorial;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import fr.kodistan.interregne.terrain.Brosse;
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
import java.util.function.DoublePredicate;

/**
 * The build mode's screen: the world seen from above is the background, the mouse points where the building goes and a
 * click sets the ghost down. The ghost can then be nudged, turned, flipped or swapped for another variant, and the
 * order only leaves when the player validates. The movement keys slide the camera, the middle button orbits, the right
 * button goes one notch back, then opens the catalogue ({@link ClicDroit}). The game is not paused.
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
    /** Under this height the shortcuts start folded: the other cards come first. */
    private static final int HELP_MIN_HEIGHT = 330;

    /** Whether the column of cards is open; kept from one visit to the next. */
    private static boolean panelOpen = true;
    /** Whether the shortcuts are open; null until the first screen decides from its size. */
    @Nullable
    private static Boolean helpOpen;
    /**
     * The player opened the shortcuts where they do not fit under the other cards: they take the whole column while this state
     * lasts, as in the walls' view. Left open from elsewhere, they only fold: the cards stay.
     */
    @Nullable
    private GestesVue.Etat helpSeul;

    private record Button(int x, int y, int width, int height, Runnable action)
    {
    }

    private final List<Button> buttons = new ArrayList<>();
    private final List<int[]> panels = new ArrayList<>();
    /** Those of {@link #panels} that let the mouse through. */
    private final List<int[]> plaques = new ArrayList<>();
    /** The room left around the site when the view goes to it. */
    private static final int MARGE_CHANTIER = 16;
    private static final int PAS_CHANTIER = 40;
    /** The least the building going up takes of the free picture, across or up. */
    private static final double PART_CHANTIER = 0.7;
    /** The view is getting nearer to the site: it goes on to the middle of it. */
    private boolean approche;
    private long lastFrame;
    private long lastSent;
    private boolean orbiting;
    private final GestesVue.SuiviTouches touches = new GestesVue.SuiviTouches();
    /** The key that acted last, while it is held: its repeats are one gesture for Ctrl+Z. */
    private int toucheTenue = GLFW.GLFW_KEY_UNKNOWN;
    /** The catalogue's building being placed ({@code "lumberjack"}), or null when not known (a path, the camp, a hut set by hand). */
    @Nullable
    private final String building;
    /** Where the tutorial's first decoration was ordered: the world arrow shows it once the player leaves the view. */
    @Nullable
    private net.minecraft.core.BlockPos repere;
    /** This frame, the y the dock stands on: over the line of keys while the tutorial runs. */
    private int bottom;
    /** This frame, the x where the cards end. */
    private int colonne;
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
     * @param building the catalogue's building being placed, for what follows « Construire » ({@link PlacementClose})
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
        touches.amorcer(this::enfoncee);
        helpSeul = null;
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
        if (repere != null)
        {
            ClientTutorial.reperer(repere, "Ta décoration", 10_000);
            repere = null;
        }
    }

    // --- Frame ---

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        final long now = Util.getMillis();
        final double seconds = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        montrerLeChantier(seconds);
        BuildMode.tenirLaVue();
        touches.purger(this::enfoncee);
        if (!enfoncee(toucheTenue))
        {
            toucheTenue = GLFW.GLFW_KEY_UNKNOWN;
        }
        steer(seconds);
        BuildMode.suivreSol(false);
        BuildMode.checks();

        // Checks of a ghost that follows the mouse say nothing while the mouse is on the panels (last frame's): the ghost stays
        // where it was, under the panel
        hideChecks = !BuildMode.placed() && overUi(mouseX, mouseY);
        buttons.clear();
        panels.clear();
        plaques.clear();
        if (!BuildMode.forPath() && !BuildMode.forTerra())
        {
            final int[] survol = plaqueSurvol();
            fr.kodistan.interregne.client.colony.BuildingNames.draw(graphics,
              // The name of the building going up would hide it
              at -> BuildMode.surLeChantier(net.minecraft.core.BlockPos.containing(at)) ? null : sousPlaque(AerialCamera.ecran(at), survol),
              ClientTutorial.actif() ? height - 26 : height);
        }
        final int right;
        if (DeplacementMode.actif())
        {
            right = renderDeplacerCard(graphics, mouseX, mouseY);
        }
        else if (panelOpen)
        {
            right = renderCards(graphics, mouseX, mouseY);
        }
        else
        {
            right = renderTab(graphics, mouseX, mouseY);
        }
        colonne = right;
        bottom = renderKeysLine(graphics, right);
        renderDock(graphics, mouseX, mouseY, right);
        renderMessages(graphics, right);
        // The chip keeps out of the panels and the buttons (the placed dock's buttons are not panels)
        final List<int[]> evite = new ArrayList<>(panels);
        for (final Button b : buttons)
        {
            evite.add(new int[] {b.x(), b.y(), b.width(), b.height()});
        }
        FaceAvant.puce(graphics, font, width, height, evite);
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

        renderSurvol(graphics);
        DeplacementMode.souris(mouseX / (double) width, mouseY / (double) height, orbiting || surPanneau(mouseX, mouseY));
        if (!BuildMode.placed() && !orbiting && !overUi(mouseX, mouseY))
        {
            // The brush stops on the water's surface: through it, its outline was drawn on the column whose bed the ray met, far
            // from the mouse on a deep lake (red patch of j1, 047)
            final BlockHitResult hit = AerialCamera.pick(mouseX / (double) width, mouseY / (double) height, BuildMode.aimsAtWater() || BuildMode.forTerra());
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
        if (BuildMode.forTerra() && hasControlDown())
        {
            // Ctrl+Z on AZERTY is « sprint + forward »: the view must not move while the brush's shortcuts are typed
            AerialCamera.move(0, 0, seconds);
            return;
        }
        final double forward = (held(minecraft.options.keyUp) ? 1 : 0) - (held(minecraft.options.keyDown) ? 1 : 0);
        final double right = (held(minecraft.options.keyRight) ? 1 : 0) - (held(minecraft.options.keyLeft) ? 1 : 0);
        if (forward != 0 || right != 0)
        {
            BuildMode.vueAuJoueur();
        }
        final double speed = AerialCamera.distance() * (held(minecraft.options.keySprint) ? 1.8 : 0.9) * seconds;
        AerialCamera.move(forward * speed, right * speed, seconds);
    }

    private boolean held(final KeyMapping key)
    {
        final InputConstants.Key bound = key.getKey();
        // Ctrl+Z on AZERTY is « sprint + forward »: the Z that undid does not move the view (the brush has its own rule, steer)
        return bound.getType() == InputConstants.Type.KEYSYM && enfoncee(bound.getValue())
                 && (BuildMode.forTerra() || !touches.consommee(bound.getValue()));
    }

    private boolean enfoncee(final int keyCode)
    {
        return keyCode >= GLFW.GLFW_KEY_SPACE && InputConstants.isKeyDown(minecraft.getWindow().getWindow(), keyCode);
    }

    // --- Left column ---

    private int cardWidth()
    {
        // Never so narrow that the longest shortcut breaks inside a word
        return Mth.clamp(width / 4, 12 + font.width("Clic droit, Échap") + 8 + 4 + font.width("Reprendre") + 1, 190);
    }

    /**
     * The folded column: one small tab with the state of the ghost, to unfold it. Returns the x where the free area begins.
     */
    private int renderTab(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final String label = Ui.fitBold(font, titre(), 110);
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

    /** What the card is about: the name of the thing in hand, the view's own when the hands are empty. */
    private String titre()
    {
        return BuildMode.mainsVides() ? getTitle().getString() : BuildMode.name();
    }

    /**
     * The cards. Returns the x where the free area begins.
     */
    private int renderCards(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int w = cardWidth();
        final int inner = w - 12;
        int y = PAD;
        helpSeul = helpSeul == etat() ? helpSeul : null;
        if (helpSeul != null)
        {
            // The icons' names are at the bottom, as when the card shows them
            terraIcones = BuildMode.forTerra() && terraLayout(inner).icons();
            renderHelp(graphics, mouseX, mouseY, y, w);
            return PAD + w + PAD;
        }

        // What is being placed
        final boolean fantome = BuildMode.hasBuilding();
        final int variants = fantome ? BuildMode.variantCount() : 1;
        final boolean supplies = BuildMode.forSupplies();
        final boolean path = BuildMode.forPath();
        final boolean terra = BuildMode.forTerra();
        final String serie = supplies || path || terra || BuildMode.mainsVides() ? null : serie();
        final String loin = supplies || path || terra ? null : loin();
        final TerraLayout terraLayout = terra ? terraLayout(inner) : null;
        terraIcones = terraLayout != null && terraLayout.icons();
        final int headH = 6 + 12 + (variants > 1 ? 16 : 0) + (fantome ? 16 : 0) + (serie != null ? 12 : 0) + (loin != null ? 12 : 0) + (supplies ? 18 : 0)
                            + (terraLayout != null ? terraLayout.height() : 0) + (supplies ? 0 : 18) + 4;
        card(graphics, PAD, y, w, headH);
        int cy = y + 6;
        graphics.drawString(font, Component.literal(Ui.fitBold(font, titre(), inner - 20)).withStyle(ChatFormatting.BOLD), PAD + 6, cy + 1, Palette.INK, false);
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
            smallButton(graphics, mouseX, mouseY, PAD + w - 6 - 30, cy, 14, 12, "<", () -> BuildMode.geste(false, () -> BuildMode.switchVariant(-1)));
            smallButton(graphics, mouseX, mouseY, PAD + w - 6 - 14, cy, 14, 12, ">", () -> BuildMode.geste(false, () -> BuildMode.switchVariant(1)));
            cy += 16;
        }
        if (fantome)
        {
            button(graphics, mouseX, mouseY, PAD + 6, cy + 1, inner, 14, "Retourner", Ui.ButtonStyle.SECONDARY, true, () -> BuildMode.geste(false, BuildMode::mirror));
            cy += 16;
        }
        if (supplies)
        {
            // The camp and the ship have one plan per style
            button(graphics, mouseX, mouseY, PAD + 6, cy + 1, inner, 14, "Changer de style", Ui.ButtonStyle.SECONDARY, true, BuildMode::chooseStyle);
        }
        if (terraLayout != null)
        {
            cy = renderTerraCard(graphics, mouseX, mouseY, PAD + 6, cy, inner, terraLayout);
        }
        else if (supplies)
        {
            cy += 18;
        }
        catalogueButton(graphics, mouseX, mouseY, PAD + 6, cy + 1, inner);
        y += headH + GAP;

        // The dock already says this one, in red
        final String enBas = BuildMode.worst() != Ui.State.BAD || BuildMode.forSupplies() && !BuildMode.placed() ? null : PlacementCheck.refus(BuildMode.checks());
        // Only what is wrong with the spot: when all is well the ghost's green ground says so
        final List<PlacementCheck.Row> problems = hideChecks ? List.of() : BuildMode.checks().stream()
          .filter(row -> row.state() != Ui.State.OK && !row.text().isEmpty() && !row.text().equals(enBas)).toList();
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
     * « Loin de ta ville » during the tutorial, the ghost far from every finished building (advice only).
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
        final List<GestesVue.Ligne> rows = helpRows();
        final boolean open = Boolean.TRUE.equals(helpOpen);
        final List<List<FormattedCharSequence>> texts = helpTexts(rows, w);
        final int full = helpHeight(texts);
        final boolean place = y + full <= height - PAD;
        final boolean show = helpSeul != null || open && place;
        final int h = show ? full : 6 + 12 + 6 - 4;
        card(graphics, PAD, y, w, h);
        Anchors.mark(Anchors.BUILD_KEYS, PAD, y, w, h);
        final boolean hover = Ui.inside(mouseX, mouseY, PAD, y, w, 18);
        graphics.drawString(font, "Raccourcis", PAD + 6, y + 6, hover ? Palette.INK : Palette.MUTED, false);
        graphics.drawString(font, show ? "v" : ">", PAD + w - 6 - font.width(">"), y + 6, hover ? Palette.INK : Palette.MUTED, false);
        add(PAD, y, w, 18, () -> {
            helpOpen = !show;
            // No room under the other cards: the list alone in the column. Beside them, it hid the building
            helpSeul = show || place ? null : etat();
        });
        if (show)
        {
            int ry = y + 6 + 14;
            for (int i = 0; i < rows.size(); i++)
            {
                final int caps = keycaps(graphics, PAD + 6, ry, rows.get(i).touches());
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

    /** What each key does, on as many lines as it needs beside its key in a card this wide, never cut. */
    private List<List<FormattedCharSequence>> helpTexts(final List<GestesVue.Ligne> rows, final int w)
    {
        final List<List<FormattedCharSequence>> texts = new ArrayList<>();
        for (final GestesVue.Ligne row : rows)
        {
            texts.add(font.split(Component.literal(row.effet()), Math.max(20, w - 12 - (font.width(row.touches()) + 8) - 4)));
        }
        return texts;
    }

    /** The unfolded card's height, its title included. */
    private static int helpHeight(final List<List<FormattedCharSequence>> texts)
    {
        int h = 6 + 12 + 6;
        for (final List<FormattedCharSequence> lines : texts)
        {
            h += ROW + (Math.max(1, lines.size()) - 1) * 10;
        }
        return h;
    }

    /**
     * The shortcuts that apply now: the keys, then what they do.
     */
    private List<GestesVue.Ligne> helpRows()
    {
        final List<GestesVue.Ligne> rows = GestesVue.lignes(etat(), BuildMode.variantCount(), keyName(minecraft.options.keyUp)
          + keyName(minecraft.options.keyLeft) + keyName(minecraft.options.keyDown) + keyName(minecraft.options.keyRight));
        if (!validable())
        {
            // The button is grey and Entrée does nothing: it is not listed
            rows.removeIf(row -> row.touches().equals(GestesVue.ENTREE));
        }
        return GestesVue.annulation(rows, BuildMode.annulable(), BuildMode.retablissable());
    }

    /** Whether the validation button is green: what it needs (a place, a path) is there, and the server would not refuse it. */
    private static boolean validable()
    {
        return BuildMode.forPath() ? PathTool.valid() && PathTool.price() <= PathTool.owned()
                 : BuildMode.worst() != Ui.State.BAD || PlacementCheck.refus(BuildMode.checks()) == null;
    }

    private static GestesVue.Etat etat()
    {
        if (BuildMode.forTerra())
        {
            return switch (TerraTool.mode())
            {
                case APLANIR -> GestesVue.Etat.APLANIR;
                case LISSER -> GestesVue.Etat.LISSER;
            };
        }
        if (BuildMode.forPath())
        {
            return PathTool.tracing() ? PathTool.points() < 2 ? GestesVue.Etat.PREMIER_SEGMENT : GestesVue.Etat.SEGMENT_OUVERT : PathTool.points() > 0 ? GestesVue.Etat.SEGMENTS_POSES : GestesVue.Etat.CHEMIN_VIDE;
        }
        if (BuildMode.regarde())
        {
            return GestesVue.Etat.BATIMENT_MONTE;
        }
        if (BuildMode.forSupplies())
        {
            return BuildMode.placed() ? GestesVue.Etat.CAMP_POSE : GestesVue.Etat.CAMP_EN_MAIN;
        }
        return BuildMode.mainsVides() ? GestesVue.Etat.MAINS_VIDES : BuildMode.placed() ? GestesVue.Etat.BATIMENT_POSE : GestesVue.Etat.BATIMENT_EN_MAIN;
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
        if (!ClientTutorial.actif() || BuildMode.forPath() || BuildMode.forTerra() || BuildMode.forSupplies() || DeplacementMode.actif())
        {
            return height - PAD;
        }
        final String keys = keyName(minecraft.options.keyUp) + keyName(minecraft.options.keyLeft) + keyName(minecraft.options.keyDown)
                              + keyName(minecraft.options.keyRight);
        final String text = keysLine(keys, !BuildMode.regarde() && !BuildMode.mainsVides());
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
        // It only informs: the ghost follows the mouse under it, and a click there aims at the ground behind it
        final int[] ligne = {left + (room - lineW) / 2, top, lineW, h};
        panels.add(ligne);
        plaques.add(ligne);
        // The tutorial's arrow, under the dock, hid « R tourner »
        Anchors.mark(Anchors.PAIR_SECOND, left + (room - lineW) / 2, top, lineW, h);
        return top - 3;
    }

    /**
     * The keys line: {@code keys} are the four movement keys as the player has them (ZQSD on AZERTY).
     *
     * @param fantome whether there is a ghost to turn
     */
    static String keysLine(final String keys, final boolean fantome)
    {
        return keys + " bouger · Molette zoomer · Clic molette pivoter" + (fantome ? " · R tourner" : "");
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
        if (DeplacementMode.actif())
        {
            renderDeplacerDock(graphics, mouseX, mouseY, left, centre, y);
            return;
        }
        if (BuildMode.forTerra())
        {
            renderTerraDock(graphics, left, centre, y);
            return;
        }
        if (BuildMode.regarde())
        {
            // The view stays as long as the player likes: the way out is written where « Construire » was
            final String quitter = "Quitter (Échap)";
            final String reste = dockSerie();
            final String encore = !BuildMode.encore() ? null : reste != null ? reste : "Poser encore";
            final int place = width - PAD - left;
            final int wq = Math.min(encore == null ? place : (place - GAP) / 2, Math.max(encore == null ? 120 : 0, font.width(quitter) + 24));
            final int we = encore == null ? 0 : Math.min((place - GAP) / 2, Math.max(80, font.width(encore) + 24));
            final int total = wq + (encore == null ? 0 : GAP + we);
            final int x = Mth.clamp(centre - total / 2, left, Math.max(left, width - PAD - total));
            button(graphics, mouseX, mouseY, x, y, wq, DOCK_H, quitter, Ui.ButtonStyle.SECONDARY, true, this::onClose);
            if (encore != null)
            {
                button(graphics, mouseX, mouseY, x + wq + GAP, y, we, DOCK_H, encore, reste != null ? Ui.ButtonStyle.PRIMARY : Ui.ButtonStyle.SECONDARY, true,
                  () -> BuildMode.reprendre(false));
            }
            return;
        }
        if (!BuildMode.placed())
        {
            final String encore = dockSerie();
            final boolean survol = BuildMode.hasBuilding() && BuildMode.hasPosition();
            // Before the click already: why the spot is refused, in red where the hint stands, or the ground that will be levelled
            // over it (naif j1, 024 and 020)
            final String refus = survol && !BuildMode.forSupplies() && BuildMode.worst() == Ui.State.BAD ? PlacementCheck.refus(BuildMode.checks()) : null;
            final String text = refus != null ? refus : BuildMode.mainsVides() ? "Choisis un bâtiment (Tab)" : !BuildMode.hasBuilding() ? "Chargement du plan…" : survol ? encore : null;
            final int[] plaque = text != null ? renderHintPlate(graphics, left, centre, y, text, refus != null ? Palette.RED : Palette.INK) : null;
            final int blocs = refus == null && survol && !BuildMode.forSupplies() ? BuildMode.blocsAAplanir() : 0;
            if (plaque == null && blocs == 0)
            {
                return;
            }
            final int bas = plaque != null ? plaque[1] + plaque[3] : y + DOCK_H - 3;
            int dockY = plaque != null ? plaque[1] : bas + GAP;
            int dockX = plaque != null ? plaque[0] : Integer.MAX_VALUE;
            int dockRight = plaque != null ? plaque[0] + plaque[2] : Integer.MIN_VALUE;
            if (blocs > 0)
            {
                final int[] sol = renderLevelPlate(graphics, left, centre, dockY);
                dockX = Math.min(dockX, sol[0]);
                dockRight = Math.max(dockRight, sol[0] + sol[2]);
                dockY = sol[1];
            }
            Anchors.mark(Anchors.BUILD_DOCK, dockX, dockY, dockRight - dockX, bas - dockY);
            return;
        }
        final Ui.State state = BuildMode.worst();
        final String refus = state == Ui.State.BAD ? PlacementCheck.refus(BuildMode.checks()) : null;
        if (refus != null)
        {
            renderRefusalDock(graphics, mouseX, mouseY, left, y, refus, "Reprendre", () -> BuildMode.geste(false, BuildMode::pickUp));
            return;
        }
        // Ground to level is no reserve: the button stays green and says what it does, the figure on a plate over it (R8)
        final int blocs = BuildMode.forSupplies() ? 0 : BuildMode.blocsAAplanir();
        final String confirm = BuildMode.forSupplies() ? (BuildMode.isCamp() ? "Poser le camp" : "Poser le navire")
          : blocs > 0 ? "Aplanir et construire" : "Construire";
        final int prix = BuildMode.prix();
        final String figure = Integer.toString(prix);
        final int prixW = prix == 0 ? 0 : 8 + 12 + font.width(figure);
        final String cancel = "Reprendre";
        final int[] at = dockLayout(left, y, 84, font.width(cancel) + 16, Math.max(150, font.width(confirm) + prixW + 40), font.width(confirm) + prixW + 16);
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, cancel, Ui.ButtonStyle.SECONDARY, true, () -> BuildMode.geste(false, BuildMode::pickUp));
        final int cx = at[3];
        final int confirmW = at[4];
        final boolean hover = Ui.inside(mouseX, mouseY, cx, y, confirmW, DOCK_H);
        Ui.solidButton(graphics, font, cx, y, confirmW, DOCK_H, prix == 0 ? confirm : "", state, hover);
        if (prix > 0)
        {
            // The price inside the button, as the path's
            PlayDriver.seen(confirm, cx, y, confirmW, DOCK_H, true);
            final int texteX = cx + (confirmW - font.width(confirm) - prixW) / 2;
            final int texteY = y + (DOCK_H - 8) / 2;
            graphics.drawString(font, confirm, texteX, texteY, Palette.WHITE, false);
            Ui.coin(graphics, texteX + font.width(confirm) + 8, texteY - 1, 9);
            graphics.drawString(font, figure, texteX + font.width(confirm) + 20, texteY, Palette.WHITE, false);
        }
        add(cx, y, confirmW, DOCK_H, this::confirm);
        Anchors.mark(Anchors.BUILD_CONFIRM, cx, y, confirmW, DOCK_H);
        // Reprendre and the validation, side by side or stacked; the plate goes over both
        int dockX = Math.min(at[0], cx);
        int dockY = Math.min(at[1], y);
        int dockRight = Math.max(at[0] + at[2], cx + confirmW);
        if (blocs > 0)
        {
            final int[] plaque = renderLevelPlate(graphics, left, cx + confirmW / 2, dockY);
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
        // It only informs: a click there aims at the ground behind it
        final int[] plaque = {x, top, w, h};
        panels.add(plaque);
        plaques.add(plaque);
        return plaque;
    }

    /**
     * The light plate with the legend of the levelled ground (« ■ comblé ■ creusé »), centred over {@code centreX} and just
     * above {@code above}, kept inside the free area. Returns {x, y, w, h}.
     */
    private int[] renderLevelPlate(final GuiGraphics graphics, final int left, final int centreX, final int above)
    {
        final int room = width - PAD - left;
        // Partie j3 (009, 024) : « le vert et le marron n'avaient pas de légende », le joueur ne savait pas ce qui serait creusé
        final int legendeW = 2 * (8 + 3 + 6) + font.width(LEGENDE_COMBLE) + font.width(LEGENDE_CREUSE);
        final int w = Math.min(room, legendeW + 16);
        final int h = 8 + 10;
        final int x = Mth.clamp(centreX - w / 2, left, width - PAD - w);
        final int top = above - GAP - h;
        Ui.plate(graphics, x, top, x + w, top + h, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
        final int ly = top + 5;
        int lx = x + (w - legendeW) / 2;
        final float[] vert = BuildMode.couleur();
        lx = pastille(graphics, lx, ly, 0xFF000000 | (int) (vert[0] * 255) << 16 | (int) (vert[1] * 255) << 8 | (int) (vert[2] * 255), LEGENDE_COMBLE);
        pastille(graphics, lx + 6, ly, SolApercu.TERRE_ARGB, LEGENDE_CREUSE);
        // It only informs: a click there aims at the ground behind it
        final int[] plaque = {x, top, w, h};
        panels.add(plaque);
        plaques.add(plaque);
        return plaque;
    }

    private static final String LEGENDE_COMBLE = "comblé";
    private static final String LEGENDE_CREUSE = "creusé";

    /** A colour square then its word, on the legend line of the levelling plate. Returns the x after the word. */
    private int pastille(final GuiGraphics graphics, final int x, final int y, final int argb, final String mot)
    {
        graphics.fill(x, y - 1, x + 8, y + 7, Palette.EDGE);
        graphics.fill(x + 1, y, x + 7, y + 6, argb);
        graphics.drawString(font, mot, x + 11, y, Palette.MUTED, false);
        return x + 11 + font.width(mot);
    }

    /**
     * A spot the server is sure to refuse: no button that only leads to a refusal by chat (naif-1, 088), but a
     * grey button that says why, whole, on two lines if it must. The way back ({@code cancel}) stays beside it.
     */
    private void renderRefusalDock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int y, final String refus,
      final String cancel, final Runnable annuler)
    {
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
            // Stacked: the way back goes over the taller button
            at[1] = top - GAP - DOCK_H;
        }
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, cancel, Ui.ButtonStyle.SECONDARY, true, annuler);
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
            final String text = points == 1 ? "Clique la fin du segment" : "Clique le début du chemin";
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
        final boolean enabled = validable();
        final String label = "Valider le chemin";
        final String figure = price == 0 ? "gratuit" : payable ? Long.toString(price) : owned + " / " + price;
        final int priceW = 9 + 3 + font.width(figure);
        final int content = font.width(label) + 8 + priceW;
        final String undo = PathTool.tracing() ? "Annuler le segment" : "Retirer le point";
        // Sized for the longer of its two labels, so « Valider » does not move when a run starts
        final int undoW = Math.max(font.width("Annuler le segment"), font.width("Retirer le point")) + 16;
        final int[] at = dockLayout(left, y, Math.max(84, undoW), undoW, content + 20, content + 12);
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
            // A click on the grey button must not start a run on the ground behind it
            panels.add(new int[] {cx, y, confirmW, DOCK_H});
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
        // The card may be folded away: the grey button keeps its reason in sight, in red over it
        final String refus = PathTool.valid() ? null : PlacementCheck.refus(BuildMode.checks());
        if (refus != null)
        {
            final int room = width - PAD - left;
            final List<FormattedCharSequence> lines = font.split(Component.literal(refus), Math.max(40, room - 16));
            int textW = 0;
            for (final FormattedCharSequence line : lines)
            {
                textW = Math.max(textW, font.width(line));
            }
            final int w = Math.min(room, textW + 16);
            final int h = 8 + lines.size() * 10;
            final int x = Mth.clamp(cx + confirmW / 2 - w / 2, left, width - PAD - w);
            final int top = Math.min(at[1], y) - GAP - h;
            Ui.plate(graphics, x, top, x + w, top + h, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
            for (int i = 0; i < lines.size(); i++)
            {
                graphics.drawString(font, lines.get(i), x + (w - font.width(lines.get(i))) / 2, top + 5 + i * 10, Palette.RED, false);
            }
            panels.add(new int[] {x, top, w, h});
        }
    }

    // --- Terraforming tool (conception v2, 2.6) ---

    /** The brush's two modes, in the order of their buttons and of the keys 1 and 2, with the item shown when they turn into icons. */
    private static final Brosse.Mode[] MODES = {Brosse.Mode.APLANIR, Brosse.Mode.LISSER};
    private static final String[] MODE_NAMES = {"Aplanir", "Lisser"};
    private static final net.minecraft.world.item.Item[] MODE_ICONS = {net.minecraft.world.item.Items.IRON_SHOVEL, net.minecraft.world.item.Items.IRON_HOE};
    private static final int TOGGLE_H = 14;
    private static final int TOGGLE_GAP = 2;

    /**
     * How the tool's part of the left card is laid out this frame: the modes as words or as icons (GUI scale 4, or words that do
     * not fit), the state line wrapped to the card.
     */
    private record TerraLayout(boolean icons, List<FormattedCharSequence> etat, int height)
    {
    }

    /** The modes are icons this frame: the hint at the bottom then names the one in hand (partie j3, 045). */
    private boolean terraIcones;

    private TerraLayout terraLayout(final int inner)
    {
        int widest = 0;
        for (final String name : MODE_NAMES)
        {
            widest = Math.max(widest, font.width(name));
        }
        final boolean icons = minecraft.getWindow().getGuiScale() >= 4 || widest + 6 > (inner - TOGGLE_GAP) / 2;
        final String phrase = terraEtat();
        // An empty state line takes no room: font.split would still give one blank line
        final List<FormattedCharSequence> etat = phrase.isEmpty() ? List.of() : font.split(Component.literal(phrase), inner);
        // Modes, size, undo / redo, then the state line
        final int height = 3 * (TOGGLE_H + TOGGLE_GAP) + etat.size() * 10 + 2;
        return new TerraLayout(icons, etat, height);
    }

    /** The card's one sentence: what the server is doing, what it kept, else nothing. */
    private static String terraEtat()
    {
        if (TerraTool.occupe())
        {
            return "Annulation en cours…";
        }
        final int gardees = ClientTerra.gardees();
        if (gardees > 0)
        {
            return gardees + (gardees > 1 ? " colonnes gardées" : " colonne gardée") + " : modifiée" + (gardees > 1 ? "s" : "") + " depuis";
        }
        return "";
    }

    private static int modeIndex(final Brosse.Mode mode)
    {
        for (int i = 0; i < MODES.length; i++)
        {
            if (MODES[i] == mode)
            {
                return i;
            }
        }
        return 0;
    }

    /**
     * The tool's part of the left card: the modes, the size with − and +, Annuler and Rétablir (grey when the server
     * holds nothing to undo or redo, or while an undo runs), and the state line. Returns the y under it.
     */
    private int renderTerraCard(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int top, final int inner,
      final TerraLayout layout)
    {
        int cy = top + 1;
        final int modeW = (inner - TOGGLE_GAP) / 2;
        for (int i = 0; i < MODES.length; i++)
        {
            final Brosse.Mode mode = MODES[i];
            final int bx = x + i * (modeW + TOGGLE_GAP);
            final boolean hover = Ui.inside(mouseX, mouseY, bx, cy, modeW, TOGGLE_H);
            Ui.card(graphics, bx, cy, modeW, TOGGLE_H, TerraTool.mode() == mode, hover, TerraTool.tenu());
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
            if (hover && layout.icons())
            {
                tooltip = MODE_NAMES[i];
            }
            add(bx, cy, modeW, TOGGLE_H, () -> TerraTool.setMode(mode));
        }
        cy += TOGGLE_H + TOGGLE_GAP;

        // Taille   [−] 7 [+]
        graphics.drawString(font, "Taille", x, cy + 3, Palette.MUTED, false);
        final String valeur = Integer.toString(TerraTool.diametre());
        final int valeurW = Math.max(font.width("33"), font.width(valeur)) + 8;
        final int plusX = x + inner - 14;
        final int valeurX = plusX - TOGGLE_GAP - valeurW;
        final int moinsX = valeurX - TOGGLE_GAP - 14;
        smallButton(graphics, mouseX, mouseY, moinsX, cy + 1, 14, 12, "−", () -> TerraTool.changerTaille(-1));
        fr.kodistan.interregne.client.dev.PlayDriver.seen("Plus petit", moinsX, cy + 1, 14, 12, true);
        graphics.drawString(font, valeur, valeurX + (valeurW - font.width(valeur)) / 2, cy + 3, Palette.INK, false);
        smallButton(graphics, mouseX, mouseY, plusX, cy + 1, 14, 12, "+", () -> TerraTool.changerTaille(1));
        fr.kodistan.interregne.client.dev.PlayDriver.seen("Plus grand", plusX, cy + 1, 14, 12, true);
        cy += TOGGLE_H + TOGGLE_GAP;

        // Annuler   Rétablir : clickable while one runs, the server takes them in turn
        final int half = (inner - TOGGLE_GAP) / 2;
        final int annulables = TerraTool.annulables();
        final int retablissables = TerraTool.retablissables();
        button(graphics, mouseX, mouseY, x, cy, half, TOGGLE_H, "Annuler", Ui.ButtonStyle.SECONDARY,
          annulables > 0, TerraTool::annuler);
        button(graphics, mouseX, mouseY, x + half + TOGGLE_GAP, cy, inner - half - TOGGLE_GAP, TOGGLE_H, "Rétablir",
          Ui.ButtonStyle.SECONDARY, retablissables > 0, TerraTool::retablir);
        cy += TOGGLE_H + TOGGLE_GAP;

        for (final FormattedCharSequence line : layout.etat())
        {
            graphics.drawString(font, line, x, cy + 1, Palette.MUTED, false);
            cy += 10;
        }
        return cy + 1;
    }

    /**
     * The terraforming tool's hint at the bottom, made like the path's: how to hold the brush in this mode. Gone while a
     * gesture is held: the ground itself shows what it does.
     */
    private void renderTerraDock(final GuiGraphics graphics, final int left, final int centre, final int y)
    {
        if (TerraTool.tenu())
        {
            return;
        }
        // Partie j3 : le hachuré rouge n'était expliqué nulle part (046, 052), et à l'échelle 4 les outils n'avaient pas de nom (045)
        if (!BuildMode.hasPosition())
        {
            return;
        }
        final String refus = TerraTool.refus();
        final String text = refus != null ? refus : terraIcones ? MODE_NAMES[modeIndex(TerraTool.mode())] : null;
        if (text != null)
        {
            renderHintPlate(graphics, left, centre, y, text, Palette.INK);
        }
    }

    /**
     * The server's last word (a refusal, mostly), at the top of the free area.
     */
    private void renderMessages(final GuiGraphics graphics, final int left)
    {
        final int room = Math.min(width - PAD - left - 16, 420);
        final String deplace = DeplacementMode.bandeau();
        final String refuse = DeplacementMode.message();
        if (deplace != null || refuse != null)
        {
            bubble(graphics, font.split(Component.literal(deplace != null ? deplace : refuse), room), left, PAD,
              deplace != null ? Palette.GREEN_SOFT : Palette.RED_SOFT, deplace != null ? Palette.GREEN : Palette.RED);
            return;
        }
        final Component refusal = BuildMode.recentMessage();
        if (refusal != null)
        {
            // Red for a refusal alone: the site started, done or paid is green, any other line (the town's region) neutral
            final boolean bon = bonneNouvelle(refusal);
            final boolean non = refus(refusal);
            bubble(graphics, font.split(Component.literal(refusal.getString()), room), left, PAD,
              bon ? Palette.GREEN_SOFT : non ? Palette.RED_SOFT : Palette.AMBER_SOFT, bon ? Palette.GREEN : non ? Palette.RED : Palette.AMBER);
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

    // --- Moving tool (DeplacementMode) ---

    /** While the building is on its way: the wording of Minecraft's own pause menu. */
    private static final String RETOUR = "Retour au jeu";

    /** What is in hand and its three keys, as the validated mock-up has them; hands empty, how to take a building. */
    private int renderDeplacerCard(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final boolean enMain = DeplacementMode.enMain();
        final String titre = enMain ? DeplacementMode.nom() : BuildMode.name();
        final String niveau = enMain ? DeplacementMode.niveau() : null;
        final String[][] keys = DeplacementMode.attend() ? new String[][] {{"Échap", RETOUR}} : enMain ? new String[][] {{"R", "Tourner"}, {"Entrée", "Valider"}, {"Échap", "Annuler"}}
          : new String[][] {{"Clic", "Choisir"}, {"Échap", "Quitter"}};
        int colonneTouches = 0;
        int libelles = 0;
        for (final String[] key : keys)
        {
            colonneTouches = Math.max(colonneTouches, font.width(key[0]) + 8);
            libelles = Math.max(libelles, font.width(key[1]));
        }
        // As narrow as what it says: the view behind it is where the building goes
        final int w = Mth.clamp(12 + Math.max(font.width(Component.literal(titre).withStyle(ChatFormatting.BOLD)), colonneTouches + 5 + libelles), 104, 190);
        final int inner = w - 12;
        final int h = 6 + 14 + (niveau == null ? 0 : 12) + keys.length * (ROW + 3) + (enMain ? 0 : 18) + 3;
        card(graphics, PAD, PAD, w, h);
        int y = PAD + 6;
        graphics.drawString(font, Component.literal(Ui.fitBold(font, titre, inner)).withStyle(ChatFormatting.BOLD), PAD + 6, y + 1, Palette.INK, false);
        y += 14;
        if (niveau != null)
        {
            graphics.drawString(font, niveau, PAD + 6, y, Palette.MUTED, false);
            y += 12;
        }
        for (final String[] key : keys)
        {
            keycaps(graphics, PAD + 6, y, key[0]);
            graphics.drawString(font, key[1], PAD + 6 + colonneTouches + 5, y + 2, Palette.INK, false);
            y += ROW + 3;
        }
        if (!enMain)
        {
            catalogueButton(graphics, mouseX, mouseY, PAD + 6, y + 1, inner);
        }
        return PAD + w + PAD;
    }

    private void renderDeplacerDock(final GuiGraphics graphics, final int mouseX, final int mouseY, final int left, final int centre, final int y)
    {
        if (!DeplacementMode.enMain())
        {
            return;
        }
        final String cancel = DeplacementMode.attend() ? RETOUR : "Annuler";
        final String confirm = DeplacementMode.libelleValider();
        final String refus = PlacementCheck.refus(BuildMode.checks());
        if (refus != null && !DeplacementMode.attend())
        {
            renderRefusalDock(graphics, mouseX, mouseY, left, y, refus, cancel, DeplacementMode::annuler);
            return;
        }
        final int[] at = dockLayout(left, y, 84, font.width(cancel) + 16, Math.max(120, font.width(confirm) + 40), font.width(confirm) + 16);
        button(graphics, mouseX, mouseY, at[0], at[1], at[2], DOCK_H, cancel, Ui.ButtonStyle.SECONDARY, true, DeplacementMode.attend() ? this::onClose : DeplacementMode::annuler);
        button(graphics, mouseX, mouseY, at[3], y, at[4], DOCK_H, confirm, Ui.ButtonStyle.PRIMARY, DeplacementMode.validable(), DeplacementMode::valider);
        if (!DeplacementMode.validable())
        {
            // A click on the grey button must not set the ghost down behind it
            panels.add(new int[] {at[3], y, at[4], DOCK_H});
        }
        if (DeplacementMode.averti())
        {
            renderHintPlate(graphics, left, centre, Math.min(at[1], y) - GAP - DOCK_H + 3, "Tes blocs à l'intérieur suivront.", Palette.AMBER_TEXT);
        }
    }

    @Nullable
    private Vec3 toitSurvole()
    {
        final var dessous = DeplacementMode.survole();
        return dessous == null || minecraft.level == null ? null : fr.kodistan.interregne.client.colony.BuildingNames.roof(minecraft.level, dessous.getPosition());
    }

    /** Where the name of the building under the mouse goes, over its roof: x, y, width. */
    @Nullable
    private int[] plaqueSurvol()
    {
        final Vec3 toit = toitSurvole();
        final double[] at = toit == null ? null : AerialCamera.ecran(toit);
        if (at == null)
        {
            return null;
        }
        final int w = font.width(DeplacementMode.nomAffiche(DeplacementMode.survole())) + 12;
        return new int[] {Mth.clamp((int) (at[0] * width) - w / 2, 2, Math.max(2, width - w - 2)), Mth.clamp((int) (at[1] * height) - 14, 2, height - 17), w};
    }

    /** No small label where it would stick out from behind the plate: its own building's, or a close neighbour's. */
    @Nullable
    private double[] sousPlaque(@Nullable final double[] at, @Nullable final int[] plaque)
    {
        if (at == null || plaque == null)
        {
            return at;
        }
        final double x = at[0] * width;
        final double y = at[1] * height;
        return x > plaque[0] - 40 && x < plaque[0] + plaque[2] + 40 && y > plaque[1] - 2 && y < plaque[1] + 28 ? null : at;
    }

    private void renderSurvol(final GuiGraphics graphics)
    {
        final int[] plaque = plaqueSurvol();
        if (plaque == null)
        {
            return;
        }
        final int x = plaque[0];
        final int y = plaque[1];
        Ui.plate(graphics, x, y, x + plaque[2], y + 15, Palette.AMBER_SOFT, Palette.AMBER, Palette.AMBER_SOFT);
        graphics.drawString(font, DeplacementMode.nomAffiche(DeplacementMode.survole()), x + 6, y + 4, Palette.INK, false);
    }

    private void deplacerKey(final int keyCode, final int scanCode)
    {
        switch (keyCode)
        {
            case GLFW.GLFW_KEY_ESCAPE ->
            {
                if (!DeplacementMode.annuler())
                {
                    onClose();
                }
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> DeplacementMode.valider();
            case GLFW.GLFW_KEY_TAB ->
            {
                if (!DeplacementMode.attend())
                {
                    openCatalogue();
                }
            }
            case GLFW.GLFW_KEY_UP -> nudge(1, 0);
            case GLFW.GLFW_KEY_DOWN -> nudge(-1, 0);
            case GLFW.GLFW_KEY_RIGHT -> nudge(0, 1);
            case GLFW.GLFW_KEY_LEFT -> nudge(0, -1);
            default ->
            {
                if (touche(keyCode, scanCode, "r", GLFW.GLFW_KEY_R))
                {
                    DeplacementMode.tourner();
                }
            }
        }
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
            if (plaques.contains(panel))
            {
                continue;
            }
            if (Ui.inside(mouseX, mouseY, panel[0], panel[1], panel[2], panel[3]))
            {
                return true;
            }
        }
        return false;
    }

    // --- Actions ---

    /** The mouse is on a card or on a button (those of a ghost set down stand on no card): a right click there does nothing. */
    private boolean surPanneau(final double mouseX, final double mouseY)
    {
        return overUi(mouseX, mouseY) || buttons.stream().anyMatch(b -> Ui.inside(mouseX, mouseY, b.x, b.y, b.width, b.height));
    }

    private void openCatalogue()
    {
        CatalogueScreen.open(minecraft.player.blockPosition(), this);
    }

    /**
     * The player validated: the order goes out and the view stays, without the ghost, over the building going up. He leaves
     * it himself, by Escape or the dock's button (retour R7 de Duncan). {@link PlacementClose} says whether the ghost comes
     * back for a next one.
     */
    private void confirm()
    {
        final long now = Util.getMillis();
        if (!(BuildMode.placed() || BuildMode.forPath() || BuildMode.forTerra()) || now - lastSent < SEND_COOLDOWN_MS)
        {
            return;
        }
        final boolean forBuilding = !BuildMode.forPath() && !BuildMode.forTerra() && !BuildMode.forSupplies();
        if (forBuilding)
        {
            BuildMode.suivreSol(true);
        }
        if ((forBuilding || BuildMode.forSupplies()) && PlacementCheck.refus(BuildMode.checks(true)) != null || BuildMode.forPath() && !validable())
        {
            // The grey button says why; Entrée does not send it either
            return;
        }
        final int before = forBuilding ? ClientTutorial.placed(building) : 0;
        final boolean camp = BuildMode.forSupplies();
        final PlacementClose.Suite suite = forBuilding ? suite(before) : PlacementClose.Suite.REGARDER;
        final net.minecraft.core.BlockPos ici = forBuilding && (building == null || building.isEmpty()) ? BuildMode.surface() : null;
        if (BuildMode.send())
        {
            lastSent = now;
            BuildMode.clearMessage();
            if (forBuilding || camp)
            {
                BuildMode.regarder(suite == PlacementClose.Suite.ENCORE, before);
                if (minecraft.screen != this)
                {
                    // MineColonies' camp window closes the screen on its way out: the view is the player's to leave
                    minecraft.setScreen(this);
                }
                repere = ici != null && PlacementClose.decorationDemandee.getAsBoolean() ? ici : repere;
            }
            else
            {
                BuildMode.pickUp();
            }
        }
    }

    /**
     * The view slides until the site is in the middle of the free area, and stands back when it is too big for it: set down at
     * the bottom of the screen, it went up behind the buttons (fourth visit, 173 to 175). Asked again at each frame: the ground
     * under the camera, levelled or lower, moves the picture. A site already in sight does not move.
     */
    private void montrerLeChantier(final double seconds)
    {
        if (!BuildMode.montre(seconds) || bottom == 0)
        {
            approche = false;
            return;
        }
        final List<Vec3> coins = BuildMode.coinsDuChantier();
        if (coins == null)
        {
            return;
        }
        // Folded, the column is only a line at the top
        final double x0 = (panelOpen ? colonne : 0) + MARGE_CHANTIER;
        final double x1 = width - MARGE_CHANTIER;
        final double y0 = panelOpen ? 2 * MARGE_CHANTIER : PAD + 18 + MARGE_CHANTIER;
        final double y1 = bottom - DOCK_H - MARGE_CHANTIER;
        Vec3 centre = Vec3.ZERO;
        for (final Vec3 coin : coins)
        {
            centre = centre.add(coin.scale(1.0 / coins.size()));
        }
        final Vec3 vise = auSol((x0 + x1) / 2, (y0 + y1) / 2, centre.y);
        if (vise == null)
        {
            // The camera is lower than the middle of the building
            AerialCamera.zoom(1 + seconds);
            return;
        }
        final double dx = centre.x - vise.x;
        final double dz = centre.z - vise.z;
        if (tropLoin(coins, x1 - x0, y1 - y0))
        {
            // A small building seen from high above: nearer, and in the middle so that it stays in view on the way
            approche = true;
            AerialCamera.zoom(1 - seconds);
            AerialCamera.glisser(dx, dz);
            return;
        }
        // The camera slid by that much, or the corners the other way: the same picture
        final double part = partSuffisante(p -> coins.stream().allMatch(coin ->
        {
            final double[] at = AerialCamera.ecran(coin.subtract(dx * p, 0, dz * p));
            return at != null && at[0] * width >= x0 && at[0] * width <= x1 && at[1] * height >= y0 && at[1] * height <= y1;
        }));
        if (part < 0)
        {
            AerialCamera.zoom(1 + seconds);
        }
        approche |= part != 0;
        AerialCamera.glisser(approche ? dx : 0, approche ? dz : 0);
    }

    /** Whether the building takes less than {@link #PART_CHANTIER} of the free picture ({@code large} by {@code haut}), both ways. */
    private boolean tropLoin(final List<Vec3> coins, final double large, final double haut)
    {
        double minX = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (final Vec3 coin : coins)
        {
            final double[] at = AerialCamera.ecran(coin);
            if (at == null)
            {
                return false;
            }
            minX = Math.min(minX, at[0] * width);
            maxX = Math.max(maxX, at[0] * width);
            minY = Math.min(minY, at[1] * height);
            maxY = Math.max(maxY, at[1] * height);
        }
        return Math.max((maxX - minX) / large, (maxY - minY) / haut) < PART_CHANTIER;
    }

    /** The smallest part of the way (0..1) that is enough, or -1 when even the whole of it is not. */
    static double partSuffisante(final DoublePredicate assez)
    {
        for (int i = 0; i <= PAS_CHANTIER; i++)
        {
            if (assez.test(i / (double) PAS_CHANTIER))
            {
                return i / (double) PAS_CHANTIER;
            }
        }
        return -1;
    }

    /** Where the ray through this point of the screen meets the height {@code sol}, or null when it does not. */
    @Nullable
    private Vec3 auSol(final double x, final double y, final double sol)
    {
        final Vec3[] ray = AerialCamera.ray(x / width, y / height);
        if (ray == null || ray[0].y <= sol || ray[1].y >= sol)
        {
            return null;
        }
        return ray[0].lerp(ray[1], (ray[0].y - sol) / (ray[0].y - ray[1].y));
    }

    /**
     * What follows the order of this building: the tutorial's placing step, if any, then the general rule.
     */
    private PlacementClose.Suite suite(final int before)
    {
        String stepBuilding = null;
        int count = 1;
        final Parcours.Tache tache = ClientTutorial.actif() ? ClientTutorial.tache() : null;
        if (tache != null && tache.type() == Parcours.Tache.Type.BATIR)
        {
            stepBuilding = tache.cle();
            count = tache.nombre();
        }
        return PlacementClose.apres(building, stepBuilding, count, before);
    }

    /**
     * The brush, and the server's refusal of the last order ({@link BuildMode#refusRecu}).
     */
    @Override
    public void tick()
    {
        if (BuildMode.forTerra() && minecraft != null && minecraft.screen == this)
        {
            // The mouse as the game reads it (a capture's forced mouse included), in fractions of the window
            final var window = minecraft.getWindow();
            TerraTool.tick(minecraft.mouseHandler.xpos() / Math.max(1, window.getScreenWidth()), minecraft.mouseHandler.ypos() / Math.max(1, window.getScreenHeight()));
        }
        if (BuildMode.refusRecu())
        {
            repere = null;
        }
    }

    /** Our refusals are written in red: another player's chat or news of the town is not one. */
    static boolean refus(final Component ligne)
    {
        final var couleur = ligne.getStyle().getColor();
        return couleur != null && couleur.getValue() == ChatFormatting.RED.getColor() && !siteStarted(ligne.getString()) && !bonneNouvelle(ligne);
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
        return line.startsWith("Chantier lancé") || line.startsWith("Chantier terminé") || line.startsWith("Chemin posé") || line.startsWith("Payé")
                 || line.startsWith("Terrassement :") || line.startsWith("Dernier geste annulé");
    }

    @Override
    public void removed()
    {
        TerraTool.relacher();
        touches.vider();
        orbiting = false;
        OrientationVue.garder();
        super.removed();
    }

    /**
     * The brush's keys: Ctrl+Z undoes, Ctrl+Y and Ctrl+Shift+Z redo (read by the letter, so AZERTY's Z works), 1 and 2 pick the
     * mode, the up and down arrows and the keypad's + and − change the size. True when the key was the tool's.
     */
    private boolean terraKey(final int keyCode, final int scanCode, final int modifiers)
    {
        final boolean ctrl = hasControlDown() || (modifiers & (net.minecraft.client.Minecraft.ON_OSX ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL)) != 0;
        if (ctrl && touche(keyCode, scanCode, "z", GLFW.GLFW_KEY_Z))
        {
            if (hasShiftDown())
            {
                TerraTool.retablir();
            }
            else
            {
                TerraTool.annuler();
            }
            return true;
        }
        if (ctrl && touche(keyCode, scanCode, "y", GLFW.GLFW_KEY_Y))
        {
            TerraTool.retablir();
            return true;
        }
        switch (keyCode)
        {
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_KP_1 -> TerraTool.setMode(MODES[0]);
            case GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_KP_2 -> TerraTool.setMode(MODES[1]);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_KP_ADD -> TerraTool.changerTaille(1);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_KP_SUBTRACT -> TerraTool.changerTaille(-1);
            default ->
            {
                return false;
            }
        }
        return true;
    }

    /** Read by the letter written on the key, whatever the keyboard. */
    private static boolean touche(final int keyCode, final int scanCode, final String lettre, final int qwerty)
    {
        return GestesVue.touche(GestesVue.CLAVIER, keyCode, scanCode, lettre, qwerty);
    }

    /**
     * Moves the ghost one block the way an arrow points on the screen.
     */
    private void nudge(final int forward, final int right)
    {
        final double yaw = Math.toRadians(AerialCamera.yaw());
        final int[] f = axis(-Math.sin(yaw), Math.cos(yaw));
        final int[] r = axis(-Math.cos(yaw), -Math.sin(yaw));
        final int dx = f[0] * forward + r[0] * right;
        final int dz = f[1] * forward + r[1] * right;
        if (DeplacementMode.actif())
        {
            DeplacementMode.decaler(dx, dz);
            return;
        }
        BuildMode.nudge(dx, 0, dz);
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
            if (BuildMode.vientDeCommander())
            {
                return true;
            }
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
                if (DeplacementMode.clic(mouseX / (double) width, mouseY / (double) height))
                {
                    return true;
                }
                if (BuildMode.forTerra())
                {
                    // Shift is read now only: held for the whole gesture or not at all
                    TerraTool.appuyer(hasShiftDown());
                }
                else if (BuildMode.placed())
                {
                    // Clicking the ghost again takes it back to the mouse
                    final Vec3[] ray = AerialCamera.ray(mouseX / (double) width, mouseY / (double) height);
                    if (ray != null && BuildMode.hitsGhost(ray[0], ray[1]))
                    {
                        BuildMode.geste(false, BuildMode::pickUp);
                    }
                    else if (BuildMode.worst() == Ui.State.BAD)
                    {
                        // The spot is refused: a click elsewhere tries that one, without « Reprendre » first
                        final BlockHitResult hit = AerialCamera.pick(mouseX / (double) width, mouseY / (double) height, BuildMode.aimsAtWater());
                        if (hit != null)
                        {
                            BuildMode.geste(false, () -> BuildMode.setDown(hit));
                        }
                    }
                }
                else if (!BuildMode.regarde())
                {
                    // Watching the building rise, a click on the ground does nothing: only the buttons end it
                    final BlockHitResult hit = AerialCamera.pick(mouseX / (double) width, mouseY / (double) height, BuildMode.aimsAtWater());
                    if (hit != null)
                    {
                        BuildMode.geste(false, () -> BuildMode.setDown(hit));
                    }
                }
            }
            return true;
        }
        if (button == 1)
        {
            if (!surPanneau(mouseX, mouseY))
            {
                clicDroit();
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
            BuildMode.vueAuJoueur();
            OrientationVue.tourner(dragX * 0.5, dragY * 0.4);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0)
        {
            TerraTool.relacher();
        }
        if (button == 2)
        {
            orbiting = false;
            OrientationVue.garder();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY)
    {
        if (BuildMode.forTerra() && hasControlDown())
        {
            TerraTool.changerTaille(scrollY > 0 ? 1 : scrollY < 0 ? -1 : 0);
            return true;
        }
        BuildMode.vueAuJoueur();
        AerialCamera.zoom(Math.pow(0.88, scrollY));
        return true;
    }

    @Override
    public boolean keyReleased(final int keyCode, final int scanCode, final int modifiers)
    {
        touches.relacher(keyCode);
        if (keyCode == toucheTenue)
        {
            toucheTenue = GLFW.GLFW_KEY_UNKNOWN;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyPressed(final int keyCode, final int scanCode, final int modifiers)
    {
        final GestesVue.Appui appui = touches.appui(keyCode, scanCode, modifiers);
        final boolean suite = keyCode == toucheTenue;
        toucheTenue = keyCode;
        if (DeplacementMode.actif())
        {
            // The camera reads its own keys (steer); undo and the variants have nothing to act on here
            deplacerKey(keyCode, scanCode);
            return true;
        }
        final boolean terra = BuildMode.forTerra();
        if (terra && terraKey(keyCode, scanCode, modifiers))
        {
            return true;
        }
        if (!terra && appui != GestesVue.Appui.AUTRE)
        {
            if (appui == GestesVue.Appui.ANNULER)
            {
                BuildMode.annuler();
            }
            else if (appui == GestesVue.Appui.RETABLIR)
            {
                BuildMode.retablir();
            }
            return true;
        }
        switch (keyCode)
        {
            case GLFW.GLFW_KEY_ESCAPE ->
            {
                echap();
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER ->
            {
                confirm();
                return true;
            }
            case GLFW.GLFW_KEY_TAB ->
            {
                if (!BuildMode.forSupplies())
                {
                    openCatalogue();
                }
                return true;
            }
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_KP_1 -> BuildMode.geste(suite, () -> BuildMode.choisirVariante(0));
            case GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_KP_2 -> BuildMode.geste(suite, () -> BuildMode.choisirVariante(1));
            case GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_KP_3 -> BuildMode.geste(suite, () -> BuildMode.choisirVariante(2));
            default ->
            {
            }
        }
        if (touche(keyCode, scanCode, "r", GLFW.GLFW_KEY_R))
        {
            BuildMode.geste(suite, () -> BuildMode.rotate(Rotation.CLOCKWISE_90));
            return true;
        }
        if (terra && touche(keyCode, scanCode, "p", GLFW.GLFW_KEY_P))
        {
            BuildMode.beginPath();
            return true;
        }
        if (terra && touche(keyCode, scanCode, "h", GLFW.GLFW_KEY_H))
        {
            panelOpen = !panelOpen;
            return true;
        }
        if (BuildMode.placed())
        {
            // With Ctrl the up and down arrows raise and lower the ghost; the others move it over the ground
            final boolean ctrl = (modifiers & (net.minecraft.client.Minecraft.ON_OSX ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL)) != 0;
            final Runnable decaler = switch (keyCode)
            {
                case GLFW.GLFW_KEY_UP -> ctrl ? () -> BuildMode.nudge(0, 1, 0) : () -> nudge(1, 0);
                case GLFW.GLFW_KEY_DOWN -> ctrl ? () -> BuildMode.nudge(0, -1, 0) : () -> nudge(-1, 0);
                case GLFW.GLFW_KEY_RIGHT -> () -> nudge(0, 1);
                case GLFW.GLFW_KEY_LEFT -> () -> nudge(0, -1);
                default -> null;
            };
            if (decaler != null)
            {
                BuildMode.geste(suite, decaler);
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** One notch back in the preview, then the catalogue ({@link ClicDroit}). */
    private void clicDroit()
    {
        if (DeplacementMode.actif() && DeplacementMode.enMain())
        {
            DeplacementMode.annuler();
            return;
        }
        final ClicDroit.Cran cran = BuildMode.forTerra() ? ClicDroit.terrain(TerraTool.tenu())
          : BuildMode.forPath() ? ClicDroit.chemin(PathTool.points())
            : ClicDroit.batiment(!BuildMode.forSupplies(), BuildMode.placed(), BuildMode.hasBuilding());
        switch (cran)
        {
            case REPRENDRE -> BuildMode.geste(false, BuildMode::pickUp);
            case LACHER ->
            {
                BuildMode.geste(false, BuildMode::lacher);
                openCatalogue();
            }
            case RETIRER -> PathTool.undo();
            case CATALOGUE -> openCatalogue();
            case RIEN ->
            {
            }
        }
    }

    /** One step back, then out. */
    private void echap()
    {
        if (BuildMode.placed())
        {
            BuildMode.geste(false, BuildMode::pickUp);
        }
        else if (BuildMode.forPath() && PathTool.tracing())
        {
            PathTool.undo();
        }
        else if (BuildMode.forPath() && PathTool.points() > 0)
        {
            PathTool.effacer();
        }
        else
        {
            onClose();
        }
    }
}
