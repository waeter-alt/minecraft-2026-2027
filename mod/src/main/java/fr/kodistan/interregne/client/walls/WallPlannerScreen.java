package fr.kodistan.interregne.client.walls;

import com.mojang.blaze3d.platform.InputConstants;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.ClicDroit;
import fr.kodistan.interregne.client.build.GestesVue;
import fr.kodistan.interregne.client.build.Historique;
import fr.kodistan.interregne.client.camera.AerialCamera;
import fr.kodistan.interregne.client.camera.OrientationVue;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.WallBuildPayload;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.client.ui.Ui;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.walls.WallLayout;
import fr.kodistan.interregne.walls.WallLevels;
import fr.kodistan.interregne.walls.WallTrace;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The wall planner, opened from the hub's « Murailles » page: the camera hovers above the colony, the player places
 * points on the ground and the wall's ghost follows the relief between them. Step 1: tracing only, nothing is built.
 */
public final class WallPlannerScreen extends Screen
{
    private static final double RANGE = 128;
    private static final int PAD = 8;
    private static final int LINE = 11;
    /**
     * Pixels of right-button travel after which the press rotates the view instead of undoing.
     */
    private static final double DRAG_SLOP = 4;

    private final IBuildingView townHall;
    private final IColonyView colony;
    private final WallTrace trace = new WallTrace();
    private WallLevels.Level level = WallLevels.of(1);
    private int levelNumber = 1;
    /**
     * The colony's built wall, loaded into the planner to be retraced; null for a first wall.
     */
    @Nullable
    private fr.kodistan.interregne.network.WallSyncPayload existing;
    /**
     * Previewing the wall at its next level, to upgrade it.
     */
    private boolean upgrade;
    /**
     * The gate being moved, taken off the wall until it is set down again.
     */
    @Nullable
    private WallTrace.Point heldGate;
    /** Its place among the gates, and how far the mouse went with it: a plain click leaves it where it stands. */
    private int heldIndex;
    private double heldTravel;
    private long lastClick;
    @Nullable
    private WallTrace.Point lastClickAt;
    /**
     * When the last order went to the server: the button waits for its answer.
     */
    private long sentAt;
    /**
     * When « Démolir » was first clicked: a second click within a few seconds tears the wall down.
     */
    private long demolishArmedAt;
    private int originalCost;
    private String originalKey = "";
    private String originalTrace = "";
    /**
     * The tower being dragged, -1 when none.
     */
    private int dragging = -1;
    @Nullable
    private WallTrace.Point grab;
    /** The tower under the left button now held: a drag moves it, a plain click chooses it (or ends the trace on it). */
    private int pressed = -1;
    private double pressTravel;
    /** The tower a click chose: the next click on the ground is its new place. -1 when none. */
    private int selected = -1;
    /** The ground under the mouse at the last look, before any magnet. */
    @Nullable
    private WallTrace.Point survol;
    /** After « Entourer ma ville »: the buildings it had to leave outside, said until the trace changes. */
    @Nullable
    private String horsMurs;
    private int horsMursVersion = -1;
    /** The building whose room the wall crosses, by its name with « du / de la / de l' »; null when none. */
    @Nullable
    private String fautif;
    @Nullable
    private WallLayout fautifDe;
    private boolean vueReglee;

    private boolean hiddenGui;
    private long lastFrame;

    @Nullable
    private WallTrace.Point candidate;
    private boolean closing;
    private boolean finishing;
    /** Where the mouse was when the last tower was put down (the tower itself may have snapped away from it). */
    @Nullable
    private WallTrace.Point visee;

    /**
     * The gates placed so far, by their centre cell on the trace, in the order they were placed (the first is free).
     */
    private final List<WallTrace.Point> gates = new ArrayList<>();
    /** The trace, gates and roads {@link #accommodement} was worked out for. */
    private String allGatesKey = "";
    private boolean gateMode;
    private boolean wasDone;
    @Nullable
    private WallTrace.Point gateSpot;
    /** Where the mouse is on the screen, for {@link #aimGate}. */
    private double sourisX;
    private double sourisY;
    @Nullable
    private WallTrace.Point gateHover;
    @Nullable
    private WallLayout committed;
    private String committedKey = "";
    @Nullable
    private WallLayout layout;
    private String layoutKey = "";

    /** The « Raccourcis » drawer is open: it takes the panel, the figures come back when it folds. */
    private boolean helpOpen;
    /**
     * The information panel folded into a small tab.
     */
    private boolean panelHidden;
    private int borderAge = Integer.MAX_VALUE / 2;

    private double rightTravel;
    private boolean rightDown;

    /**
     * The finished trace is being touched up (step 1 again) rather than reviewed before building (step 3).
     */
    private boolean retouche;
    /** The player went to step 1 himself, or opened a standing wall on it: not just a tower moved on the way ({@link #pasAffiche}). */
    private boolean retoucheVoulue;
    /**
     * Dev captures only: a mock-up says itself whether the town's first wall is still a gift, instead of the server
     * ({@link ClientWalls#premiereOfferte}).
     */
    @Nullable
    private Boolean maquetteOfferte;
    /**
     * A word to the player about something the planner did on its own (a gate it had to take off), shown above the
     * main button until the trace changes.
     */
    @Nullable
    private String avis;
    private String avisKey = "";
    /** The trace's version the gates were last checked against. */
    private int reposeVersion = -1;
    /** The trace the gates stand on, as it was then. */
    @Nullable
    private WallTrace.Etat reposeTrace;
    /** The gates as they stood when a tower's drag began: until it is let go, they are set again from these. */
    @Nullable
    private List<WallTrace.Point> gatesAvant;
    /**
     * What the server answered when it turned the last order down, shown above the main button until the trace changes.
     */
    @Nullable
    private String refusServeur;
    private String refusKey = "";
    /** The stretches left for a gate of the player's, worked out with {@link #committed}. */
    private List<WallTrace.Point> pans = List.of();
    /** With no stretch left: what refuses them ({@link WallLayout#pansRefuses}). */
    private boolean[] pansRefuses = new boolean[2];
    /**
     * Dev captures only: a mock-up, cut off from the colony's real wall, with this much money.
     */
    private boolean maquette;
    @Nullable
    private Long maquetteBourse;
    /** Dev captures only: the ground « under the mouse » while a gate is aimed. */
    @Nullable
    private WallTrace.Point maquetteSouris;

    /** What Ctrl+Z gives back: the player's own drawing, never the step he is at. */
    private record Plan(WallTrace.Etat trace, List<WallTrace.Point> gates)
    {
    }

    /** Ctrl+Z and Ctrl+Y over what has not been sent; emptied whenever the server's wall is loaded ({@link #adopt}). */
    private Historique<Plan> historique = new Historique<>();
    /** Over a standing wall: the player's own steps since it was loaded, that the right click takes back one by one. */
    private final java.util.ArrayDeque<Plan> crans = new java.util.ArrayDeque<>();
    private final GestesVue.SuiviTouches touches = new GestesVue.SuiviTouches();
    /** When the trace was last finished and where the mouse last clicked then ({@link #clicRetenu}). */
    private long finiA;
    private double finiX;
    private double finiY;
    private double clicX;
    private double clicY;

    /**
     * A town's planner as it was left for the catalogue: the same screen, or a new one (« Murailles » in the catalogue, back
     * after placing a building), takes it up again with its view.
     */
    private record Brouillon(Plan plan, boolean gateMode, boolean retouche, boolean retoucheVoulue, boolean upgrade, Historique<Plan> historique, List<Plan> crans,
      @Nullable fr.kodistan.interregne.network.WallSyncPayload muraille, double x, double z, float yaw, float pitch, double recul)
    {
    }

    /** By town (RegionalTreasury.keyOf). */
    private static final java.util.Map<String, Brouillon> BROUILLONS = new java.util.HashMap<>();

    static
    {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class,
          event -> {
              BROUILLONS.clear();
              WallPlannerScreen.DESSINS.clear();
          });
    }

    /** This screen is under the catalogue, and comes back with its draft. */
    private boolean auCatalogue;
    /** The trace's version when the screen was made: past it, a dev capture drew something the draft must not replace. */
    private final int versionOuverture;

    private record Button(int x, int y, int width, int height, Runnable action)
    {
    }

    private final List<Button> buttons = new ArrayList<>();
    private int panelX1;
    private int panelY1;

    public WallPlannerScreen(final IBuildingView townHall)
    {
        super(Component.literal("Murailles"));
        this.townHall = townHall;
        this.colony = townHall.getColony();
        adopt(ClientWalls.of(colony));
        versionOuverture = trace.version();
    }

    /**
     * Each town's wall as its player drew it (key as RegionalTreasury.keyOf), as the server last told this client.
     */
    private static final java.util.Map<String, fr.kodistan.interregne.walls.WallsNetwork.DessinPayload> DESSINS = new java.util.HashMap<>();

    /**
     * The server's word on a wall's drawing; it comes just before the wall itself ({@link ClientWalls#put}).
     */
    public static void dessin(final fr.kodistan.interregne.walls.WallsNetwork.DessinPayload payload)
    {
        if (payload.trace().isEmpty())
        {
            DESSINS.remove(payload.colony());
        }
        else
        {
            DESSINS.put(payload.colony(), payload);
        }
    }

    /**
     * Loads the colony's wall as the server last sent it (or nothing): its trace, gates and level.
     */
    private void adopt(@Nullable final fr.kodistan.interregne.network.WallSyncPayload wall)
    {
        existing = wall;
        upgrade = false;
        lacherGestes();
        // Ctrl+Z never goes back on what the server has taken
        historique.vider();
        crans.clear();
        trace.clear();
        gates.clear();
        layoutKey = "";
        committedKey = "";
        levelNumber = wall == null ? 1 : Math.max(1, wall.level());
        level = WallLevels.of(levelNumber);
        if (wall == null)
        {
            return;
        }
        // The player's own drawing, not the wall as it stands (towers moved, stretches added for the roads): what he
        // retraces and what an upgrade sends again. Gone only for a wall the server has not described (then what stands)
        final fr.kodistan.interregne.walls.WallsNetwork.DessinPayload dessin = DESSINS.get(wall.colony());
        final boolean drawn = dessin != null && !dessin.trace().isEmpty();
        for (final WallTrace.Point point : WallTrace.unflat(drawn ? dessin.trace() : wall.points()))
        {
            trace.add(point);
        }
        if (wall.closed())
        {
            trace.close();
        }
        else
        {
            trace.finish();
        }
        gates.addAll(WallTrace.unflat(drawn ? dessin.userGates() : wall.gates()));
        originalKey = shapeKey();
        originalTrace = trace.points() + "|" + trace.closed();
        reposeTrace = trace.etat();
        wasDone = true;
        gateMode = false;
        retouche = true;
        retoucheVoulue = true;
        if (!wall.building())
        {
            ClientWalls.demanderEtat(colony);
        }
    }

    /**
     * Previews the wall at its next level (or back to its own).
     */
    private void setUpgrade(final boolean on)
    {
        upgrade = on && existing != null && levelNumber < WallLevels.MAX;
        level = WallLevels.of(target());
        layoutKey = "";
        committedKey = "";
    }

    /**
     * The level the planner lays the wall out at.
     */
    private int target()
    {
        return upgrade ? levelNumber + 1 : levelNumber;
    }

    private boolean building()
    {
        return existing != null && existing.building();
    }

    /**
     * Opens the planner on the colony's wall, previewing its next level.
     */
    public static void openUpgrade(final IBuildingView townHall)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.setUpgrade(true);
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
    }

    /**
     * Dev captures only: the planner on the last demo wall previewing its next level; build sends the upgrade.
     */
    public static void upgradeDemo(final IBuildingView townHall, final boolean build)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.focus = demoFocus;
        screen.setUpgrade(true);
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
        if (build)
        {
            screen.build();
        }
    }

    /**
     * Whether this wall is the town's first, which the server builds for nothing but its gates beyond the first.
     */
    private boolean offerte()
    {
        return existing == null && (maquetteOfferte != null ? maquetteOfferte : ClientWalls.premiereOfferte(colony));
    }

    /**
     * The server turned the order down: its reason takes the line above the main button (the planner hides the chat),
     * until the trace changes.
     */
    public void refusServeur(final String message)
    {
        refusServeur = message;
        refusKey = shapeKey() + "|" + target();
        sentAt = 0;
    }

    /**
     * Hands a refusal to the planner if it is open. False when it is not: the caller keeps its chat line.
     */
    public static boolean refus(final String message)
    {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof final WallPlannerScreen screen)
        {
            screen.refusServeur(message);
            return true;
        }
        return false;
    }

    /**
     * Dev captures only: one moment of the planner as a first-time player meets it, cut off from the colony's real wall.
     * {@code vide}, {@code trace} (two points), {@code sans-porte}, {@code aucune-place} (too short for a gate),
     * {@code diagonale}, {@code obstacles}, {@code offerte} (one gate: nothing to pay), {@code offerte-portes} (three
     * gates: two to pay), {@code payant}, {@code trop-cher}, {@code refus}, {@code porte-seule} (a square just closed:
     * the first gate follows the mouse, played by a point of the ground), {@code limite} (a click past the town's limit, brought back onto it).
     */
    public static void openMaquette(final IBuildingView townHall, final String cas)
    {
        if (cas.endsWith("-offerte"))
        {
            openMaquette(townHall, cas.substring(0, cas.length() - "-offerte".length()));
            if (net.minecraft.client.Minecraft.getInstance().screen instanceof final WallPlannerScreen opened)
            {
                opened.maquetteOfferte = true;
            }
            return;
        }
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.maquette = true;
        screen.adopt(null);
        screen.maquetteOfferte = false;
        screen.maquetteBourse = 1200L;
        WallPlanner.batiments(screen.colony);
        final BlockPos c = townHall.getPosition();
        final int side = 32;
        final WallTrace.Point nw = screen.maquetteOrigine(side);
        final WallTrace.Point ne = new WallTrace.Point(nw.x() + side, nw.z());
        screen.focus = new BlockPos(nw.x() + side / 2, c.getY(), nw.z() + side / 2);
        switch (cas)
        {
            case "vide" ->
            {
            }
            case "ouverture", "entourer", "dehors", "aide" ->
            {
                // The planner as it opens on the town (no focus given): the whole town and its limit in the picture;
                // « entourer » then presses « Entourer ma ville », « aide » opens the commands
                screen.focus = null;
                screen.maquetteOfferte = true;
                if (cas.equals("aide"))
                {
                    screen.helpOpen = true;
                    screen.vueReglee = true;
                }
            }
            case "trace" ->
            {
                screen.trace.add(nw);
                screen.trace.add(ne);
            }
            case "aucune-place" ->
            {
                screen.trace.add(new WallTrace.Point(nw.x() + 10, nw.z() + side / 2));
                screen.trace.add(new WallTrace.Point(nw.x() + 22, nw.z() + side / 2));
                screen.trace.finish();
                // Measured rather than assumed: the shortest straight stretch that takes a gate at this level
                for (int length = 8; length <= 30; length++)
                {
                    final List<WallTrace.Point> points = List.of(nw, new WallTrace.Point(nw.x() + length, nw.z()));
                    final WallLayout test = WallLayout.of(points, false, List.of(), screen.level, WallPlanner::probe, screen::inColony);
                    if (test.gateSpot(new WallTrace.Point(nw.x() + length / 2, nw.z()), List.of()) != null)
                    {
                        fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: shortest stretch with a gate, {} blocks between its two points (announced: {})", length, screen.panPourPorte());
                        break;
                    }
                }
            }
            case "diagonale" ->
            {
                screen.trace.add(nw);
                screen.trace.add(new WallTrace.Point(nw.x() + side, nw.z() + side));
                screen.trace.finish();
            }
            case "obstacles" ->
            {
                screen.trace.add(new WallTrace.Point(c.getX() - 28, c.getZ()));
                screen.trace.add(new WallTrace.Point(c.getX() + 28, c.getZ()));
                screen.trace.finish();
                screen.focus = null;
            }
            case "limite" ->
            {
                // A first tower inside, then a click 40 blocks past the town's eastern limit: where the planner puts it
                int reach = 0;
                while (reach < 200 && screen.inColony(c.getX() + reach, c.getZ()))
                {
                    reach++;
                }
                WallTrace.Point clic = null;
                WallTrace.Point pose = null;
                // Along the eastern limit, the first place where no building stands in the way of the showing
                for (int dz = -60; dz <= 60 && pose == null; dz += 10)
                {
                    final WallTrace.Point first = new WallTrace.Point(c.getX() + reach - 40, c.getZ() + dz);
                    screen.trace.clear();
                    screen.trace.add(first);
                    clic = new WallTrace.Point(c.getX() + reach + 40, c.getZ() + dz + 3);
                    final WallTrace.Point at = screen.aimant(clic, false);
                    if (WallLayout.of(List.of(first, at), false, List.of(), screen.level, WallPlanner::probe, screen::inColony).blocked() == 0)
                    {
                        pose = at;
                    }
                }
                if (pose == null)
                {
                    pose = screen.aimant(clic, false);
                }
                screen.trace.add(pose);
                screen.focus = new BlockPos(pose.x() - 12, c.getY(), pose.z());
                fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: the town ends {} blocks east; a click at {} past it puts the tower at {} (in the town: {})",
                  reach, clic, pose, screen.inColony(pose.x(), pose.z()));
            }
            default ->
            {
                screen.trace.add(nw);
                screen.trace.add(ne);
                screen.trace.add(new WallTrace.Point(nw.x() + side, nw.z() + side));
                screen.trace.add(new WallTrace.Point(nw.x(), nw.z() + side));
                screen.trace.close();
                if (cas.equals("offerte") || cas.equals("offerte-portes"))
                {
                    screen.gates.add(new WallTrace.Point(nw.x() + side / 2, nw.z()));
                }
                else if (cas.equals("route-coin"))
                {
                    // The player's own gate on the west side, clear of the road's corner
                    screen.gates.add(new WallTrace.Point(nw.x(), nw.z() + side / 2));
                }
                else if (!cas.equals("sans-porte") && !cas.equals("porte-seule"))
                {
                    screen.gates.add(new WallTrace.Point(nw.x() + side / 2, nw.z()));
                    screen.gates.add(new WallTrace.Point(nw.x() + side / 2, nw.z() + side));
                }
                switch (cas)
                {
                    case "offerte" -> screen.maquetteOfferte = true;
                    case "offerte-portes" ->
                    {
                        screen.maquetteOfferte = true;
                        screen.gates.add(new WallTrace.Point(nw.x() + side / 2, nw.z() + side));
                        screen.gates.add(new WallTrace.Point(nw.x() + side, nw.z() + side / 2));
                    }
                    case "trop-cher" -> screen.maquetteBourse = 170L;
                    case "route-coin" -> screen.routeCoin(nw, side);
                    case "refus" -> screen.refusServeur("La muraille s'éloigne trop de l'hôtel de ville.");
                    default ->
                    {
                    }
                }
            }
        }
        if (!cas.equals("porte-seule"))
        {
            // A mock-up shows its moment as it is given: only « porte-seule » goes through the end of the trace as a player does
            screen.wasDone = screen.trace.done();
            screen.gateMode = screen.trace.done() && screen.gates.isEmpty();
        }
        else
        {
            // The mouse of a capture rests anywhere: a point of its south side stands in for it
            screen.maquetteSouris = new WallTrace.Point(nw.x() + side / 2 + 3, nw.z() + side);
        }
        if (cas.equals("choisie"))
        {
            // A tower chosen by a click, waiting for its new place
            screen.allerAuPas(1);
            screen.selected = 1;
        }
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
        if (screen.maquetteRoute != null)
        {
            // The made-up road is drawn on the ground, or the gate it gets would stand on bare grass
            WallPlanner.routeMaquette(screen.maquetteRoute);
        }
        if (cas.equals("dehors"))
        {
            // A made-up hen house right against the town's north limit: no wall fits behind it
            int z = c.getZ();
            while (z > c.getZ() - 200 && screen.inColony(c.getX(), z - 1))
            {
                z--;
            }
            WallPlanner.essai(new net.minecraft.world.level.levelgen.structure.BoundingBox(c.getX() - 5, c.getY(), z + 2, c.getX() + 5, c.getY() + 4, z + 12));
        }
        if (cas.equals("entourer") || cas.equals("dehors"))
        {
            screen.entourer();
        }
    }

    /**
     * Dev trials only (they act on the world: run them on a copy of the save). {@code chemin-pose} has the server lay a
     * hand path across the mock-up square; {@code chemin} then shows the square over it; {@code frole} a stretch as
     * close to the town hall as the rules turn red; {@code loin} sends a wall beyond the server's reach and leaves the
     * planner open, to see where the refusal shows.
     */
    public static void openEssai(final IBuildingView townHall, final String cas)
    {
        final WallPlannerScreen probe = new WallPlannerScreen(townHall);
        final BlockPos c = townHall.getPosition();
        if (cas.equals("ville") || cas.equals("ville-vrai") || cas.equals("ville-bati"))
        {
            // What a beginner means by « entoure ta ville »: a rectangle round all his buildings, a few blocks clear of
            // their room, each corner put where the planner's magnet puts a click there
            final boolean bati = cas.equals("ville-bati");
            final boolean vrai = bati || cas.equals("ville-vrai");
            final WallPlannerScreen screen = new WallPlannerScreen(townHall);
            screen.maquette = !vrai;
            screen.adopt(null);
            screen.maquetteOfferte = vrai ? null : Boolean.TRUE;
            screen.maquetteBourse = vrai ? null : Long.valueOf(1200L);
            WallPlanner.batiments(screen.colony);
            int x0 = c.getX();
            int z0 = c.getZ();
            int x1 = c.getX();
            int z1 = c.getZ();
            final StringBuilder boxes = new StringBuilder();
            for (final net.minecraft.world.level.levelgen.structure.BoundingBox box : WallPlanner.boites())
            {
                x0 = Math.min(x0, box.minX());
                z0 = Math.min(z0, box.minZ());
                x1 = Math.max(x1, box.maxX());
                z1 = Math.max(z1, box.maxZ());
                boxes.append(" [").append(box.minX()).append(',').append(box.minZ()).append(" → ").append(box.maxX()).append(',').append(box.maxZ()).append(']');
            }
            final int m = 8;
            for (final WallTrace.Point clic : List.of(new WallTrace.Point(x0 - m, z0 - m), new WallTrace.Point(x1 + m, z0 - m), new WallTrace.Point(x1 + m, z1 + m),
              new WallTrace.Point(x0 - m, z1 + m)))
            {
                screen.trace.add(screen.aimant(clic, false));
            }
            screen.trace.close();
            final WallTrace.Point seule = WallLayout.bestGate(screen.trace.points(), true, List.of(), screen.level, WallPlanner::probe, screen::inColony);
            if (seule != null)
            {
                screen.gates.add(seule);
            }
            screen.wasDone = true;
            screen.retouche = false;
            screen.gateMode = seule == null;
            final WallLayout.Accommodement accommode = screen.accommode(screen.trace.points(), true);
            final WallLayout essai = WallLayout.of(accommode.points(), true, accommode.gates(), screen.level, WallPlanner::probe, screen::inColony);
            final int[] causes = essai.causes();
            fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: enclosure round the whole town {}: {} ; length {}, cost {}, gate set alone {}, in a building {}, on a road {}, ravine {}, outside the town {}, gates {}; town hall at {},{} ; buildings' room:{}",
              screen.trace.points(), essai.blocked() == 0 && essai.gates().size() > 0 ? "ACCEPTEE" : "REFUSEE", essai.length(), essai.cost(screen.level), seule,
              causes[WallLayout.BATIMENT], causes[WallLayout.ROUTE], causes[WallLayout.RAVIN], causes[WallLayout.HORS_VILLE], causes[WallLayout.PORTE] + causes[WallLayout.TROP_DE_PORTES],
              c.getX(), c.getZ(), boxes);
            screen.focus = new BlockPos((x0 + x1) / 2, c.getY(), (z0 + z1) / 2);
            net.minecraft.client.Minecraft.getInstance().setScreen(screen);
            if (bati)
            {
                screen.build();
            }
            return;
        }
        if (cas.startsWith("tour-"))
        {
            // A beginner's enclosure: a square around the town hall, with a gate set for him.
            // « tour-vrai-N » is the real planner (the server's offer, the player's own purse); « tour-bati-N » then
            // sends it: the server's own verdict shows on the screen (a site, or its refusal)
            final boolean bati = cas.startsWith("tour-bati-");
            final boolean vrai = bati || cas.startsWith("tour-vrai-");
            final int r = Integer.parseInt(cas.substring(vrai ? 10 : 5));
            final WallPlannerScreen screen = new WallPlannerScreen(townHall);
            screen.maquette = !vrai;
            screen.adopt(null);
            screen.maquetteOfferte = vrai ? null : Boolean.FALSE;
            screen.maquetteBourse = vrai ? null : Long.valueOf(100000L);
            WallPlanner.batiments(screen.colony);
            screen.trace.add(new WallTrace.Point(c.getX() - r, c.getZ() - r));
            screen.trace.add(new WallTrace.Point(c.getX() + r, c.getZ() - r));
            screen.trace.add(new WallTrace.Point(c.getX() + r, c.getZ() + r));
            screen.trace.add(new WallTrace.Point(c.getX() - r, c.getZ() + r));
            screen.trace.close();
            final WallTrace.Point seule = WallLayout.bestGate(screen.trace.points(), true, List.of(), screen.level, WallPlanner::probe, screen::inColony);
            if (seule != null)
            {
                screen.gates.add(seule);
            }
            screen.wasDone = true;
            screen.retouche = false;
            screen.gateMode = seule == null;
            final WallLayout.Accommodement accommode = screen.accommode(screen.trace.points(), true);
            final WallLayout essai = WallLayout.of(accommode.points(), true, accommode.gates(), screen.level, WallPlanner::probe, screen::inColony);
            final int[] causes = essai.causes();
            int reach = 0;
            while (reach < 200 && screen.inColony(c.getX() + reach, c.getZ()))
            {
                reach++;
            }
            // The same trace against the buildings as they stand today (not their room at the highest level), for the record
            final WallLayout.Ground debout = WallPlanner.solBatimentsDebout();
            final WallTrace.Point seuleDebout = WallLayout.bestGate(screen.trace.points(), true, List.of(), screen.level, debout, screen::inColony);
            final List<WallTrace.Point> portesDebout = new ArrayList<>(seuleDebout == null ? List.<WallTrace.Point>of() : List.of(seuleDebout));
            final WallLayout.Accommodement accommodeDebout = WallLayout.accommoder(screen.trace.points(), true, portesDebout, screen::onRoad);
            portesDebout.clear();
            portesDebout.addAll(accommodeDebout.gates());
            final WallLayout essaiDebout = WallLayout.of(accommodeDebout.points(), true, portesDebout, screen.level, debout, screen::inColony);
            fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: enclosure of half-side {} around the town hall: {} ; length {}, cost {}, gate set alone {}, in a building {}, on a road {}, ravine {}, outside the town {}, gates that do not hold {}; the town reaches {} blocks east ; with the buildings as they stand today: {} (in a building {}, other {})",
              r, essai.blocked() == 0 && (seule != null || essai.gates().size() > 0) ? "ACCEPTEE" : "REFUSEE", essai.length(), essai.cost(screen.level), seule,
              causes[WallLayout.BATIMENT], causes[WallLayout.ROUTE], causes[WallLayout.RAVIN], causes[WallLayout.HORS_VILLE], causes[WallLayout.PORTE] + causes[WallLayout.TROP_DE_PORTES], reach,
              essaiDebout.blocked() == 0 && !portesDebout.isEmpty() ? "ACCEPTEE" : "REFUSEE", essaiDebout.causes()[WallLayout.BATIMENT], essaiDebout.blocked() - essaiDebout.causes()[WallLayout.BATIMENT]);
            net.minecraft.client.Minecraft.getInstance().setScreen(screen);
            if (bati)
            {
                screen.build();
            }
            return;
        }
        if (cas.startsWith("bloc"))
        {
            // A player's lone blocks (planks, three high) where a tower and a stretch of wall go: « bloc-pose » has the
            // server set them, « bloc » shows the trace over them (no red any more), « bloc-bati » builds it
            final WallTrace.Point at = probe.maquetteOrigine(32);
            final int y = WallPlanner.probe(at.x(), at.z()).ground() + 1;
            if (cas.equals("bloc-pose"))
            {
                final net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
                if (player != null)
                {
                    player.connection.sendCommand("fill " + (at.x() + 2) + " " + y + " " + (at.z() + 2) + " " + (at.x() + 2) + " " + (y + 2) + " " + (at.z() + 2) + " minecraft:oak_planks");
                    player.connection.sendCommand("fill " + (at.x() + 14) + " " + y + " " + at.z() + " " + (at.x() + 15) + " " + y + " " + (at.z() + 1) + " minecraft:cobblestone");
                }
                openMaquette(townHall, "trace");
                return;
            }
            final boolean bati = cas.equals("bloc-bati");
            final WallPlannerScreen screen = new WallPlannerScreen(townHall);
            screen.maquette = !bati;
            screen.adopt(null);
            screen.maquetteOfferte = bati ? null : Boolean.TRUE;
            screen.maquetteBourse = bati ? null : Long.valueOf(1200L);
            WallPlanner.batiments(screen.colony);
            screen.trace.add(at);
            screen.trace.add(new WallTrace.Point(at.x() + 32, at.z()));
            screen.trace.finish();
            screen.focus = new BlockPos(at.x() + 10, c.getY(), at.z() + 6);
            final WallLayout essai = WallLayout.of(screen.trace.points(), false, List.of(), screen.level, WallPlanner::probe, screen::inColony);
            fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: a tower and a wall over a player's lone blocks at {}: {} part(s) in the way (block seen there: {})",
              at, essai.blocked(), net.minecraft.client.Minecraft.getInstance().level.getBlockState(new BlockPos(at.x() + 2, y, at.z() + 2)));
            net.minecraft.client.Minecraft.getInstance().setScreen(screen);
            if (bati)
            {
                // An open trace needs no gate: the order goes at the first frame
                screen.batirDesQuePret = true;
            }
            return;
        }
        final WallTrace.Point nw = probe.maquetteOrigine(32);
        switch (cas)
        {
            case "chemin-pose" ->
            {
                PacketDistributor.sendToServer(new fr.kodistan.interregne.routes.HandPathPayload(probe.colony.getID(),
                  List.of(nw.x() + 10, nw.z() - 8, nw.x() + 10, nw.z() + 12)));
                openMaquette(townHall, "trace");
            }
            case "chemin" -> openMaquette(townHall, "payant");
            case "frole" ->
            {
                int last = -1;
                final StringBuilder counts = new StringBuilder();
                for (int k = 0; k <= 40; k++)
                {
                    final List<WallTrace.Point> points = List.of(new WallTrace.Point(c.getX() - 28, c.getZ() - k), new WallTrace.Point(c.getX() + 28, c.getZ() - k));
                    WallPlanner.batiments(probe.colony);
                    final int blocked = WallLayout.of(points, false, List.of(), probe.level, WallPlanner::probe, probe::inColony).blocked();
                    counts.append(k).append('=').append(blocked).append(' ');
                    if (blocked == 0 && last < 0 && k > 0)
                    {
                        last = k - 1;
                    }
                }
                fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: stretch k blocks north of the town hall, blocked cells: {}; shown: k={}", counts, last);
                final WallPlannerScreen screen = new WallPlannerScreen(townHall);
                screen.maquette = true;
                screen.adopt(null);
                screen.maquetteOfferte = false;
                screen.maquetteBourse = 1200L;
                screen.trace.add(new WallTrace.Point(c.getX() - 28, c.getZ() - Math.max(0, last)));
                screen.trace.add(new WallTrace.Point(c.getX() + 28, c.getZ() - Math.max(0, last)));
                screen.trace.finish();
                net.minecraft.client.Minecraft.getInstance().setScreen(screen);
            }
            case "loin" ->
            {
                final List<WallTrace.Point> points = List.of(new WallTrace.Point(c.getX() + 170, c.getZ()), new WallTrace.Point(c.getX() + 200, c.getZ()));
                PacketDistributor.sendToServer(new WallBuildPayload(probe.colony.getID(), WallTrace.flat(points),
                  WallTrace.flat(List.of(new WallTrace.Point(c.getX() + 185, c.getZ()))), false, probe.levelNumber));
                openMaquette(townHall, "payant");
            }
            default ->
            {
            }
        }
    }

    /**
     * Dev captures only (« route-coin »): the mock-up's square with the player's gate on its west side and a made-up
     * road at 45 degrees (a staircase, as the game lays them) onto its north-east corner. The square shared by the other
     * mock-ups is tried first, then the free ground round the town hall, until the preview (road accommodated, tower
     * moved or straight stretch added, its gate) shows nothing red and the road crosses no building's room.
     */
    private void routeCoin(final WallTrace.Point first, final int side)
    {
        final BlockPos c = townHall.getPosition();
        final List<WallTrace.Point> candidates = new ArrayList<>();
        candidates.add(first);
        for (int ring = 1; ring <= 12; ring++)
        {
            for (int k = 0; k < 16; k++)
            {
                final double angle = k * Math.PI / 8;
                candidates.add(new WallTrace.Point(c.getX() + (int) Math.round(Math.cos(angle) * ring * 8), c.getZ() + (int) Math.round(Math.sin(angle) * ring * 8)));
            }
        }
        for (final WallTrace.Point nw : candidates)
        {
            placeRouteCoin(nw, side);
            boolean roadClear = true;
            for (final long cell : maquetteRoute)
            {
                final fr.kodistan.interregne.walls.Terrain.Probe probe = WallPlanner.probe((int) (cell >> 32), (int) cell);
                roadClear &= probe.loaded() && !probe.blocked() && !probe.water();
            }
            final WallLayout shown = apercu(trace.points(), true);
            if (roadClear && shown.blocked() == 0 && shown.gates().size() >= 2)
            {
                final WallLayout.Accommodement a = accommode(trace.points(), true);
                fr.kodistan.interregne.InterregneMod.LOGGER.info("UiShot: a road onto the corner {},{}: trace {} -> {}, gates {}, notes {}", nw.x() + side, nw.z(),
                  trace.points(), a.points(), a.gates(), a.notes());
                return;
            }
        }
        placeRouteCoin(first, side);
        fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot: no free ground for the road-on-a-corner mock-up, shown on the shared square");
    }

    private void placeRouteCoin(final WallTrace.Point nw, final int side)
    {
        trace.clear();
        trace.add(nw);
        trace.add(new WallTrace.Point(nw.x() + side, nw.z()));
        trace.add(new WallTrace.Point(nw.x() + side, nw.z() + side));
        trace.add(new WallTrace.Point(nw.x(), nw.z() + side));
        trace.close();
        gates.clear();
        // The player's own gate on the west side, clear of the road's corner
        gates.add(new WallTrace.Point(nw.x(), nw.z() + side / 2));
        final java.util.Set<Long> route = new java.util.HashSet<>();
        final int cx = nw.x() + side;
        final int cz = nw.z();
        for (int k = -12; k <= 30; k++)
        {
            route.add(fr.kodistan.interregne.walls.WallRegistry.cell(cx + k, cz - k));
            route.add(fr.kodistan.interregne.walls.WallRegistry.cell(cx + k + 1, cz - k));
        }
        maquetteRoute = route;
        // The corner and the road leaving it, both in the picture
        focus = new BlockPos(nw.x() + side * 3 / 4, townHall.getPosition().getY(), nw.z() + side / 4);
    }

    @Nullable
    private static WallTrace.Point maquetteCoin;
    /** Dev trials only: send the order as soon as the main button turns green. */
    private boolean batirDesQuePret;
    /** What the main button does, for the shortcuts: « Bâtir », « Réparer », « Modifier »... */
    private String verbe = "Bâtir";

    /**
     * Dev captures only: the corner of a square of free ground near the town hall (its sides and one diagonal clear),
     * found once and shared by every mock-up.
     */
    private WallTrace.Point maquetteOrigine(final int side)
    {
        if (maquetteCoin != null)
        {
            return maquetteCoin;
        }
        WallPlanner.batiments(colony);
        final BlockPos c = townHall.getPosition();
        for (int ring = 1; ring <= 12; ring++)
        {
            for (int k = 0; k < 16; k++)
            {
                final double angle = k * Math.PI / 8;
                final int x = c.getX() + (int) Math.round(Math.cos(angle) * ring * 8);
                final int z = c.getZ() + (int) Math.round(Math.sin(angle) * ring * 8);
                final List<WallTrace.Point> square = List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + side, z),
                  new WallTrace.Point(x + side, z + side), new WallTrace.Point(x, z + side));
                final List<WallTrace.Point> gate = List.of(new WallTrace.Point(x + side / 2, z), new WallTrace.Point(x + side / 2, z + side));
                final List<WallTrace.Point> diagonal = List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + side, z + side));
                if (WallLayout.of(square, true, gate, level, WallPlanner::probe, this::inColony).blocked() == 0
                      && WallLayout.of(diagonal, false, List.of(), level, WallPlanner::probe, this::inColony).blocked() == 0)
                {
                    maquetteCoin = new WallTrace.Point(x, z);
                    return maquetteCoin;
                }
            }
        }
        fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot: no free square for the wall mock-ups");
        maquetteCoin = new WallTrace.Point(c.getX() - side / 2, c.getZ() - side / 2);
        return maquetteCoin;
    }

    private String shapeKey()
    {
        return trace.points() + "|" + trace.closed() + "|" + gates;
    }

    /**
     * The wall is drawn as it stands. A chosen tower shown at another place already counts as a change: it is what
     * « Entrée » sends, so the ghost, the word and the price must be those of a change, not of a repair.
     */
    private boolean intouchee()
    {
        return !tourDeplacee() && shapeKey().equals(originalKey);
    }

    private boolean tourDeplacee()
    {
        return trace.bougerait(selected, candidate);
    }

    /**
     * The wall standing, improved or repaired on its own trace: a wall once placed is improvable whatever happens,
     * so the planner shows no obstacle and refuses nothing (the server builds through, see Walls#forgivingReader).
     */
    private boolean forgiving()
    {
        return existing != null && (upgrade || !tourDeplacee() && (trace.points() + "|" + trace.closed()).equals(originalTrace));
    }

    @org.jetbrains.annotations.Nullable
    private WallLayout.Keep forgive()
    {
        final boolean on = forgiving();
        WallPlanner.forgiving(on);
        return on ? WallLayout.Keep.NOTHING : null;
    }

    /**
     * The built wall, unchanged: its ghost would lie exactly on its own blocks and flicker against them.
     */
    private boolean overBuiltWall()
    {
        return existing != null && !upgrade && intouchee();
    }

    /**
     * Dev captures only: the planner with a trace already placed around the town hall, closed or left open.
     */
    public static void openDemo(final IBuildingView townHall, final boolean closed)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.trace.clear();
        screen.gates.clear();
        final BlockPos c = townHall.getPosition();
        final int r = 20;
        screen.trace.add(new WallTrace.Point(c.getX() - r, c.getZ() - r));
        screen.trace.add(new WallTrace.Point(c.getX() + r, c.getZ() - r));
        screen.trace.add(new WallTrace.Point(c.getX() + r + 10, c.getZ()));
        screen.trace.add(new WallTrace.Point(c.getX() + r, c.getZ() + r));
        screen.trace.add(new WallTrace.Point(c.getX() - r, c.getZ() + r));
        if (closed)
        {
            screen.trace.close();
            screen.gates.add(new WallTrace.Point(c.getX(), c.getZ() - r));
            screen.gates.add(new WallTrace.Point(c.getX(), c.getZ() + r));
        }
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
    }

    /**
     * Dev captures only: finds a free square of ground near the town hall, has the server build a closed wall on it,
     * and opens the planner looking at it. False when no free square was found.
     */
    public static boolean buildDemo(final IBuildingView townHall)
    {
        return buildDemo(townHall, false);
    }

    /**
     * Dev captures only: the square of the last demo wall, {x, z, side, closed (1) or not (0)}.
     */
    @Nullable
    private static int[] demoSquare;

    /**
     * Same; with {@code pond}, the server first floods the ground under the demo wall's east side, 3 deep, so the
     * wall stands half in water (screen05 of 2026-12-22).
     */
    public static boolean buildDemo(final IBuildingView townHall, final boolean pond)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        final BlockPos c = townHall.getPosition();
        int least = Integer.MAX_VALUE;
        // A closed square first, then a single straight stretch: a dense colony rarely has room for a whole enclosure
        for (final int shape : new int[] {16, 0})
        {
            for (int ring = 1; ring <= 12; ring++)
            {
                for (int k = 0; k < 16; k++)
                {
                    final double angle = k * Math.PI / 8;
                    final int x = c.getX() + (int) Math.round(Math.cos(angle) * ring * 8);
                    final int z = c.getZ() + (int) Math.round(Math.sin(angle) * ring * 8);
                    final boolean closed = shape > 0;
                    final int side = closed ? shape : 24;
                    final List<WallTrace.Point> points = closed ? List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + side, z),
                      new WallTrace.Point(x + side, z + side), new WallTrace.Point(x, z + side)) : List.of(new WallTrace.Point(x, z), new WallTrace.Point(x + side, z));
                    final List<WallTrace.Point> gate = List.of(new WallTrace.Point(x + side / 2, z));
                    final WallLayout test = WallLayout.of(points, closed, gate, screen.level, WallPlanner::probe, screen::inColony);
                    least = Math.min(least, test.blocked());
                    if (test.blocked() == 0)
                    {
                        demoSquare = new int[] {x, z, side, closed ? 1 : 0};
                        if (pond)
                        {
                            onServer(level -> {
                                for (int px = x + side - 5; px <= x + side + 7; px++)
                                {
                                    for (int pz = z - 7; pz <= z + (closed ? side + 7 : 7); pz++)
                                    {
                                        final int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, px, pz) - 1;
                                        for (int py = top - 2; py <= top + 6; py++)
                                        {
                                            level.setBlock(new BlockPos(px, py, pz), py <= top ? net.minecraft.world.level.block.Blocks.WATER.defaultBlockState()
                                                                                      : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                                        }
                                    }
                                }
                            });
                        }
                        PacketDistributor.sendToServer(new WallBuildPayload(screen.colony.getID(), WallTrace.flat(points), WallTrace.flat(gate), closed, 1));
                        screen.focus = new BlockPos(x + side / 2, c.getY(), z + (closed ? side / 2 : 0));
                        demoFocus = screen.focus;
                        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
                        return true;
                    }
                }
            }
        }
        fr.kodistan.interregne.InterregneMod.LOGGER.warn("UiShot: demo wall, fewest blocked cells {}", least);
        return false;
    }

    /**
     * Dev captures only: runs this on the integrated server's thread (in order with the packets sent after it).
     */
    private static void onServer(final java.util.function.Consumer<net.minecraft.server.level.ServerLevel> task)
    {
        final net.minecraft.server.MinecraftServer server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        if (server != null)
        {
            server.execute(() -> task.accept(server.overworld()));
        }
    }

    /**
     * Dev captures only: the colony's wall torn down at once, before a demo builds a new one; its town hall raised to
     * level 3 if lower, so the demo wall may be built and upgraded.
     */
    public static void clearDemo(final IBuildingView townHall)
    {
        final int id = townHall.getColony().getID();
        onServer(level -> {
            final com.minecolonies.api.colony.IColony colony = IColonyManager.getInstance().getColonyByWorld(id, level);
            if (colony != null && colony.getBuildingManager().getTownHall() != null && colony.getBuildingManager().getTownHall().getBuildingLevel() < 3)
            {
                colony.getBuildingManager().getTownHall().setBuildingLevel(3);
            }
            if (colony != null && fr.kodistan.interregne.walls.WallRegistry.get(level.getServer()).of(colony) != null)
            {
                for (final long packed : fr.kodistan.interregne.walls.WallRegistry.get(level.getServer()).of(colony).placed())
                {
                    level.setBlock(BlockPos.of(packed), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                }
                fr.kodistan.interregne.walls.WallRegistry.get(level.getServer()).remove(colony);
            }
        });
    }

    /**
     * Dev captures only: a player's clutter on the last demo wall (screen05): a breach filled with planks and a chest,
     * a crafting table right against its inner face. Before the fix, its upgrade was refused for "obstacles".
     */
    public static void clutterDemo(final IBuildingView townHall)
    {
        final int[] square = demoSquare;
        final int id = townHall.getColony().getID();
        if (square == null)
        {
            return;
        }
        onServer(level -> {
            final com.minecolonies.api.colony.IColony colony = IColonyManager.getInstance().getColonyByWorld(id, level);
            final fr.kodistan.interregne.walls.WallRegistry.Wall wall = colony == null ? null : fr.kodistan.interregne.walls.WallRegistry.get(level.getServer()).of(colony);
            if (wall == null)
            {
                return;
            }
            final boolean closed = square[3] == 1;
            final int cx = closed ? square[0] : square[0] + 6;
            final int cz = closed ? square[1] + square[2] / 2 : square[1];
            final fr.kodistan.interregne.walls.Terrain.Probe under = wall.ground().get(fr.kodistan.interregne.walls.WallRegistry.cell(cx, cz));
            final int ground = under == null ? level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + 8, cz + 8) - 1 : under.ground();
            for (int a = -1; a <= 1; a++)
            {
                for (int b = -3; b <= 3; b++)
                {
                    for (int y = ground + 1; y <= ground + 14; y++)
                    {
                        level.setBlock(closed ? new BlockPos(cx + b, y, cz + a) : new BlockPos(cx + a, y, cz + b), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            level.setBlock(new BlockPos(cx, ground + 1, cz), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
            level.setBlock(new BlockPos(cx, ground + 2, cz), net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState(), 2);
            level.setBlock(closed ? new BlockPos(cx + 1, ground + 1, cz + 1) : new BlockPos(cx + 1, ground + 1, cz + 1), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 2);
            level.setBlock(closed ? new BlockPos(cx + 5, ground + 1, cz) : new BlockPos(cx, ground + 1, cz + 5), net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState(), 2);
        });
    }

    /**
     * Dev captures only: the planner on the last demo wall, tearing it down.
     */
    public static void demolishDemo(final IBuildingView townHall)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.focus = demoFocus;
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
        PacketDistributor.sendToServer(new fr.kodistan.interregne.network.WallDemolishPayload(screen.colony.getID()));
        screen.sentAt = Util.getMillis();
    }

    /**
     * Dev captures only: the planner retracing the colony's built wall, its first tower pulled out by six blocks.
     */
    public static void openEditDemo(final IBuildingView townHall)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        if (screen.existing != null && !screen.trace.points().isEmpty())
        {
            final WallTrace.Point first = screen.trace.points().getFirst();
            screen.focus = new BlockPos(first.x(), townHall.getPosition().getY(), first.z());
            screen.trace.move(0, new WallTrace.Point(first.x() - 6, first.z() - 6));
        }
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
    }

    /**
     * Dev captures only: the planner again, looking at the last demo wall.
     */
    public static void reopenDemo(final IBuildingView townHall)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.focus = demoFocus;
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
    }

    @Nullable
    private static BlockPos demoFocus;
    /**
     * Dev captures only: the camera brought close and turned, to look at the wall's details.
     */
    private double closeYaw = Double.NaN;

    /**
     * Dev captures only: the last demo wall seen from close, turned by this many degrees.
     */
    public static void closeUpDemo(final IBuildingView townHall, final double yaw)
    {
        final WallPlannerScreen screen = new WallPlannerScreen(townHall);
        screen.focus = demoFocus;
        screen.closeYaw = yaw;
        net.minecraft.client.Minecraft.getInstance().setScreen(screen);
    }
    @Nullable
    private BlockPos focus;

    @Override
    protected void init()
    {
        touches.amorcer(this::enfoncee);
        if (!WallPlanner.active())
        {
            // Come from the placing view through the catalogue: ended now, not on the next tick, when it would stop this view's camera
            if (BuildMode.active())
            {
                BuildMode.end();
            }
            // Where he was looking when he opened the catalogue, even if the wall went up a little since and his draft is stale
            final Brouillon quittee = auCatalogue ? BROUILLONS.get(cle()) : null;
            final Brouillon repris = reprendreBrouillon();
            final Brouillon brouillon = repris != null ? repris : quittee;
            // Straight (north up until the player turns the view himself, hardly tilted) and far enough back for the whole town and its limit to be in the
            // picture: the first tower goes where the player sees his town end, not where his character happened to look
            final List<int[]> limite = colonyBorder();
            BlockPos at = focus != null ? focus : townHall.getPosition();
            double recul = 60;
            float pitch = 70;
            double plafond = AerialCamera.MAX_DISTANCE;
            if (!limite.isEmpty())
            {
                int x0 = Integer.MAX_VALUE;
                int z0 = Integer.MAX_VALUE;
                int x1 = Integer.MIN_VALUE;
                int z1 = Integer.MIN_VALUE;
                for (final int[] edge : limite)
                {
                    x0 = Math.min(x0, edge[0]);
                    z0 = Math.min(z0, edge[1]);
                    x1 = Math.max(x1, edge[0] + 1);
                    z1 = Math.max(z1, edge[1] + 1);
                }
                final double tout = Math.min(reculPour((x1 - x0) / 2.0 + 3, (z1 - z0) / 2.0 + 3, OrientationVue.ouverture(VUE_PITCH)), Math.max(60, WallPlanner.reculVisible()));
                fr.kodistan.interregne.InterregneMod.LOGGER.info("Murailles, vue d'ouverture : limite de {},{} à {},{} ({} arêtes), recul {} (fenêtre {}x{}, champ {})",
                  x0, z0, x1, z1, limite.size(), tout, width, height, minecraft.options.fov().get());
                plafond = Math.max(plafond, Math.min(tout * 1.2, WallPlanner.reculVisible()));
                if (focus == null)
                {
                    at = new BlockPos((x0 + x1) / 2, townHall.getPosition().getY(), (z0 + z1) / 2);
                    recul = tout;
                    pitch = VUE_PITCH;
                }
            }
            if (brouillon != null)
            {
                // Back from the catalogue: the view he left, not the whole town again
                final OrientationVue.Vue vue = OrientationVue.choisie();
                final float lacet = vue != null ? vue.lacet() : brouillon.yaw();
                WallPlanner.start(BlockPos.containing(brouillon.x(), townHall.getPosition().getY(), brouillon.z()), lacet, townHall.getPosition(), RANGE);
                AerialCamera.cadrer(lacet, vue != null ? vue.inclinaison() : brouillon.pitch(), brouillon.recul(), Math.max(plafond, brouillon.recul()));
            }
            else
            {
                final OrientationVue.Vue vue = OrientationVue.ouverture(pitch);
                WallPlanner.start(at, vue.lacet(), townHall.getPosition(), RANGE);
                AerialCamera.cadrer(vue.lacet(), vue.inclinaison(), recul, plafond);
            }
            WallPlanner.border(limite);
            borderAge = 0;
            if (!vueReglee)
            {
                // On a narrow window the panel would hide a third of the town: it opens folded
                vueReglee = true;
                panelHidden = panelHidden || width < 480;
            }
            hiddenGui = minecraft.options.hideGui;
            minecraft.options.hideGui = true;
            lastFrame = Util.getMillis();
            if (!Double.isNaN(closeYaw))
            {
                AerialCamera.zoom(0.6);
                AerialCamera.rotate(closeYaw, -25);
                helpOpen = false;
            }
        }
        WallPlanner.batiments(colony);
        seeThrough();
    }

    /** Nearly a plan, with just enough tilt for the buildings and the ghost to keep their relief. */
    private static final float VUE_PITCH = 80;

    /**
     * How far back the camera stands, looking this way, for a rectangle of ground of these half sides
     * around the point looked at to fit between the thread of steps (top) and the buttons (bottom).
     */
    private double reculPour(final double demiEst, final double demiNord, final OrientationVue.Vue vue)
    {
        // The rectangle as the screen sees it, turned: across, then up
        final double c = Math.abs(Math.cos(Math.toRadians(vue.lacet())));
        final double s = Math.abs(Math.sin(Math.toRadians(vue.lacet())));
        final double demiX = demiEst * c + demiNord * s;
        final double demiZ = demiEst * s + demiNord * c;
        final float pitch = vue.inclinaison();
        final double t = Math.tan(Math.toRadians(minecraft.options.fov().get() / 2.0));
        final double aspect = width / (double) Math.max(1, height);
        final double sin = Math.sin(Math.toRadians(pitch));
        final double cos = Math.cos(Math.toRadians(pitch));
        for (double d = 30; d < 400; d += 2)
        {
            // The far side shrinks, the near one grows: both are checked
            final double far = d + demiZ * cos;
            final double near = d - demiZ * cos;
            if (near > 1 && demiZ * sin / (far * t) <= 0.56 && demiZ * sin / (near * t) <= 0.62 && demiX / (near * t * aspect) <= 0.94)
            {
                return d;
            }
        }
        return 400;
    }

    /**
     * Sees through the colony's built wall to the ground under it, and prices its trace once to charge only the
     * difference on a retrace.
     */
    private void seeThrough()
    {
        WallPlanner.own(List.of());
        // A first wall reads the natural ground as it is, as the server does (see Walls.apply)
        WallPlanner.fresh(false);
        if (existing != null)
        {
            final List<WallTrace.Point> old = WallTrace.unflat(existing.points());
            final java.util.Set<Long> cells = WallLayout.ownCells(old, existing.closed());
            WallPlanner.own(cells);
            final WallLevels.Level own = WallLevels.of(levelNumber);
            originalCost = WallLayout.of(old, existing.closed(), WallTrace.unflat(existing.gates()), own, WallPlanner::probe, this::inColony).cost(own);
        }
    }

    private String cle()
    {
        return fr.kodistan.interregne.economy.RegionalTreasury.keyOf(colony.getDimension(), colony.getID());
    }

    /**
     * Tab: the catalogue over the planner, which keeps the drawing and the view for when he comes back.
     */
    private void ouvrirCatalogue()
    {
        if (!maquette)
        {
            // The camera says where it stands, not what it looks at: back along the view to the ground
            final net.minecraft.world.phys.Vec3 oeil = AerialCamera.position();
            final double yaw = Math.toRadians(AerialCamera.yaw());
            final double horizontal = Math.cos(Math.toRadians(AerialCamera.pitch())) * AerialCamera.distance();
            BROUILLONS.put(cle(), new Brouillon(plan(), gateMode, retouche, retoucheVoulue, upgrade, historique, List.copyOf(crans), existing, oeil.x - Math.sin(yaw) * horizontal,
              oeil.z + Math.cos(yaw) * horizontal, AerialCamera.yaw(), AerialCamera.pitch(), AerialCamera.distance()));
        }
        auCatalogue = true;
        lacherGestes();
        CatalogueScreen.open(minecraft.player.blockPosition(), this);
    }

    /**
     * Takes up the town's draft, or null when there is none for this screen, or when the wall has changed since: it would
     * overwrite the real one.
     */
    @Nullable
    private Brouillon reprendreBrouillon()
    {
        if (maquette || !auCatalogue && (upgrade || trace.version() != versionOuverture))
        {
            return null;
        }
        auCatalogue = false;
        final Brouillon brouillon = BROUILLONS.remove(cle());
        final fr.kodistan.interregne.network.WallSyncPayload live = ClientWalls.of(colony);
        if (brouillon == null || !java.util.Objects.equals(brouillon.muraille(), live) || !java.util.Objects.equals(existing, live))
        {
            return null;
        }
        historique = brouillon.historique();
        setUpgrade(brouillon.upgrade());
        reprendre(brouillon.plan());
        gateMode = brouillon.gateMode();
        retouche = brouillon.retouche();
        retoucheVoulue = brouillon.retoucheVoulue();
        crans.clear();
        crans.addAll(brouillon.crans());
        return brouillon;
    }

    private boolean enfoncee(final int touche)
    {
        return InputConstants.isKeyDown(minecraft.getWindow().getWindow(), touche);
    }

    @Override
    public void removed()
    {
        touches.vider();
        OrientationVue.garder();
        WallPlanner.stop();
        WallPlanner.own(List.of());
        WallPlanner.fresh(false);
        minecraft.options.hideGui = hiddenGui;
    }

    /** Leaving for good (Escape, « Quitter »): the draft goes with it. */
    @Override
    public void onClose()
    {
        BROUILLONS.remove(cle());
        ColonyHubScreen.openWalls(townHall);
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

    // --- Frame ---

    @Override
    public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
    {
        final long now = Util.getMillis();
        final double seconds = Math.min(0.1, (now - lastFrame) / 1000.0);
        lastFrame = now;
        touches.purger(this::enfoncee);
        steer(seconds);
        aim(mouseX, mouseY);
        if (layout != fautifDe)
        {
            // The building whose room the wall crosses: named in the reason, its room in red on the ground
            fautifDe = layout;
            final int index = forgiving() || building() ? -1 : WallPlanner.traversee(layout);
            WallPlanner.fautive(index);
            fautif = index < 0 || index >= WallPlanner.noms().size() || WallPlanner.noms().get(index).isBlank() ? null : du(WallPlanner.noms().get(index));
        }

        if (++borderAge > 40)
        {
            borderAge = 0;
            WallPlanner.border(colonyBorder());
            if (WallPlanner.batiments(colony))
            {
                // A building appeared, grew or came into view: the wall is laid out again around it
                layoutKey = "";
                committedKey = "";
            }
        }
        buttons.clear();
        if (refusServeur != null && !refusKey.equals(shapeKey() + "|" + target()))
        {
            refusServeur = null;
        }
        if (avis != null && !avisKey.equals(shapeKey()))
        {
            avis = null;
        }
        if (batirDesQuePret && pretTuto)
        {
            batirDesQuePret = false;
            build();
        }
        renderPans(graphics);
        renderPanel(graphics, mouseX, mouseY);
        renderDemolish(graphics, mouseX, mouseY);
        renderActions(graphics, mouseX, mouseY);
        final int barBottom = renderFil(graphics, mouseX, mouseY, renderSiteBar(graphics));
        hintBox = null;
        final String hint = consigne();
        {
            // One compact line under the thread, beside the panel (two when the window is narrow). It never hides the
            // ground one clicks: it folds away as soon as the mouse comes under it, and takes no click
            final int hy = barBottom > 0 ? barBottom + 2 : PAD;
            // « Démolir la muraille » sits under the panel: beside it when it reaches up to this line
            final int left = Math.max(panelX1, hy < demolirBas ? demolirDroite : 0) + 8;
            final int room = Math.max(60, width - PAD - left);
            // The gift is said before the first tower, in green: it changes how wide one dares to trace. Later, only
            // when there is something to pay after all: the further gates, never the wall
            final String vert = !offerte() || building() ? null : trace.isEmpty() ? "Offerte : entoure toute ta ville."
                                  : trace.done() && layout != null && layout.gatesCost(level) > 0 ? "Mur et 1ʳᵉ porte offerts." : null;
            final boolean uneLigne = vert != null && !hint.isEmpty() && font.width(hint) + 6 + font.width(vert) <= room - 16;
            final List<net.minecraft.util.FormattedCharSequence> lines = hint.isEmpty() ? new ArrayList<>() : new ArrayList<>(font.split(Component.literal(hint), room - 16));
            final int plain = lines.size();
            if (vert != null && !uneLigne)
            {
                lines.addAll(font.split(Component.literal(vert), room - 16));
            }
            // Nothing to say and no gift to tell: no plate at all
            if (!lines.isEmpty())
            {
                int textW = uneLigne ? font.width(hint) + 6 + font.width(vert) : 0;
                for (final net.minecraft.util.FormattedCharSequence line : lines)
                {
                    textW = Math.max(textW, font.width(line));
                }
                final int hw = textW + 12;
                final int hx = Math.max(left, Math.min((width - hw) / 2, width - PAD - hw));
                final int hh = 6 + lines.size() * 10;
                hintBox = new int[] {hx, hy, hw, hh};
                if (!Ui.inside(mouseX, mouseY, hx - 3, hy - 3, hw + 6, hh + 6))
                {
                    Ui.plate(graphics, hx, hy, hx + hw, hy + hh, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
                    for (int i = 0; i < lines.size(); i++)
                    {
                        graphics.drawString(font, lines.get(i), hx + 6, hy + 4 + i * 10, i >= plain ? Palette.GREEN : Palette.INK, false);
                    }
                    if (uneLigne)
                    {
                        graphics.drawString(font, vert, hx + 6 + font.width(hint) + 6, hy + 4, Palette.GREEN, false);
                    }
                }
            }
        }
        renderLien(graphics, mouseX, mouseY);
    }

    /**
     * A thin dotted line from the mouse to the tower's ghost when the ghost is not under it: the magnet pulled it into
     * line, or the town's limit or a building's room held it back. Without it the ghost reads as late, or stuck.
     */
    private void renderLien(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final WallTrace.Point ghost = dragging >= 0 && dragging < trace.points().size() ? trace.points().get(dragging) : closing || finishing ? null : candidate;
        if (ghost == null || survol == null || ghost.distanceSq(survol) <= 9)
        {
            return;
        }
        final fr.kodistan.interregne.walls.Terrain.Probe probe = WallPlanner.probe(ghost.x(), ghost.z());
        final double[] at = gui(ghost.x() + 1, (probe.loaded() ? probe.ground() : townHall.getPosition().getY()) + 1, ghost.z() + 1);
        if (at == null)
        {
            return;
        }
        final double dx = at[0] - mouseX;
        final double dy = at[1] - mouseY;
        final double length = Math.sqrt(dx * dx + dy * dy);
        for (double k = 4; k < length - 2; k += 3)
        {
            final int x = (int) Math.round(mouseX + dx * k / length);
            final int y = (int) Math.round(mouseY + dy * k / length);
            graphics.fill(x, y, x + 1, y + 1, 0xE0FFFFFF);
        }
        final int ex = (int) Math.round(at[0]);
        final int ey = (int) Math.round(at[1]);
        graphics.fill(ex - 1, ey - 1, ex + 2, ey + 2, 0xFFFFFFFF);
    }

    /** Where a point of the world falls on the screen, in GUI coordinates; null when it is behind the camera. */
    @Nullable
    private double[] gui(final double x, final double y, final double z)
    {
        final double[] f = AerialCamera.ecran(new net.minecraft.world.phys.Vec3(x, y, z));
        return f == null ? null : new double[] {f[0] * width, f[1] * height};
    }

    /**
     * The tower under the mouse, -1 when none: judged on the screen, against the tower as it is drawn (its whole height,
     * its whole width, a few pixels around), not against the two blocks of ground at its foot. Seen from above and
     * aslant, a tower's top is several blocks away from its foot: aiming at what one sees found nothing.
     */
    private int towerAt(final double mouseX, final double mouseY)
    {
        if (gateMode || building())
        {
            return -1;
        }
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        final List<WallTrace.Point> points = trace.points();
        for (int i = 0; i < points.size(); i++)
        {
            final WallTrace.Point p = points.get(i);
            final fr.kodistan.interregne.walls.Terrain.Probe probe = WallPlanner.probe(p.x(), p.z());
            final double y0 = (probe.loaded() ? probe.ground() : townHall.getPosition().getY()) + 1;
            final double[] a = gui(p.x() + 1, y0, p.z() + 1);
            final double[] b = gui(p.x() + 1, y0 + level.height() + level.towerExtra(), p.z() + 1);
            final double[] e = gui(p.x() + 1 + level.towerSize() / 2.0, y0, p.z() + 1);
            if (a == null || b == null)
            {
                continue;
            }
            final double radius = Math.max(7, e == null ? 7 : Math.hypot(e[0] - a[0], e[1] - a[1]) + 3);
            final double vx = b[0] - a[0];
            final double vy = b[1] - a[1];
            final double vv = vx * vx + vy * vy;
            final double k = vv < 1.0E-6 ? 0 : Math.max(0, Math.min(1, ((mouseX - a[0]) * vx + (mouseY - a[1]) * vy) / vv));
            final double distance = Math.hypot(mouseX - (a[0] + vx * k), mouseY - (a[1] + vy * k));
            if (distance <= radius && distance < bestDistance)
            {
                best = i;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * The mouse is followed as it moves, not at the next frame: the ghost is under it at once, and a click lands where
     * the ghost stands.
     */
    @Override
    public void mouseMoved(final double mouseX, final double mouseY)
    {
        if (WallPlanner.active() && !buttons.isEmpty())
        {
            aim((int) mouseX, (int) mouseY);
        }
    }

    /**
     * Moves the camera with the player's own movement keys (so ZQSD on an AZERTY keyboard), faster with sprint.
     */
    private void steer(final double seconds)
    {
        final double forward = (held(minecraft.options.keyUp) ? 1 : 0) - (held(minecraft.options.keyDown) ? 1 : 0);
        final double right = (held(minecraft.options.keyRight) ? 1 : 0) - (held(minecraft.options.keyLeft) ? 1 : 0);
        // A third of the picture's height a second: a full second of a key leaves the town in view
        final double speed = AerialCamera.distance() * (held(minecraft.options.keySprint) ? 0.7 : 0.3) * seconds;
        AerialCamera.move(forward * speed, right * speed, seconds);
    }

    private boolean held(final KeyMapping key)
    {
        final InputConstants.Key bound = key.getKey();
        return bound.getType() == InputConstants.Type.KEYSYM && enfoncee(bound.getValue()) && !touches.consommee(bound.getValue());
    }

    /**
     * Finds the column under the mouse, where the next point would go, and lays the wall out again when that changes.
     */
    private void aim(final int mouseX, final int mouseY)
    {
        final fr.kodistan.interregne.network.WallSyncPayload live = ClientWalls.of(colony);
        if (!maquette && live != existing && java.util.Objects.equals(live, existing))
        {
            // Sent again unchanged: nothing to load, and the player's drawing stays
            existing = live;
        }
        if (!maquette && live != existing && dragging < 0 && heldGate == null)
        {
            // The server's wall changed (a site started or ended): show it as it now stands
            adopt(live);
            seeThrough();
        }
        if (building())
        {
            // The site runs below: no ghost over it, the player watches it rise
            candidate = null;
            grab = null;
            gateSpot = null;
            closing = false;
            finishing = false;
            // Keep the figures of the wall being built in the panel
            final String key = "site|" + trace.version() + "|" + gates + "|" + ClientRoads.version();
            if (!key.equals(layoutKey) && !trace.isEmpty())
            {
                layoutKey = key;
                layout = apercu(trace.points(), trace.closed());
            }
            WallPlanner.show(null, null, false, null);
            return;
        }
        final boolean overUi = overUi(mouseX, mouseY);
        if (trace.done() && !wasDone)
        {
            finDuTrace();
        }
        wasDone = trace.done();
        if (trace.done() && trace.version() != reposeVersion)
        {
            reposeVersion = trace.version();
            reposerPortes();
        }
        if (!trace.done())
        {
            gateMode = false;
            retouche = false;
        }
        if (gateMode)
        {
            sourisX = mouseX;
            sourisY = mouseY;
            aimGate(maquetteSouris != null ? maquetteSouris : overUi ? null : WallPlanner.pick(mouseX / (double) width, mouseY / (double) height));
            return;
        }
        gateSpot = null;
        grab = null;
        final int count = trace.points().size();
        if (selected >= count)
        {
            selected = -1;
        }
        if (dragging >= count)
        {
            dragging = -1;
        }
        final WallTrace.Point hover = overUi ? null : WallPlanner.pick(mouseX / (double) width, mouseY / (double) height);
        survol = hover;
        // The tower under the mouse, as it is drawn: a click chooses it, a drag moves it (at step 3 too: taking hold of
        // a tower there goes back to step 1 by itself)
        final int over = overUi || dragging >= 0 ? -1 : towerAt(mouseX, mouseY);
        if (dragging >= 0)
        {
            grab = trace.points().get(dragging);
        }
        else if (over >= 0)
        {
            grab = trace.points().get(over);
        }
        candidate = null;
        closing = false;
        finishing = false;
        if (dragging >= 0)
        {
            // Moved by mouseDragged, as the mouse moves
        }
        else if (selected >= 0)
        {
            // The chosen tower's new place follows the mouse
            if (hover != null && over < 0)
            {
                candidate = aimantTour(selected, hover, hasShiftDown());
            }
        }
        else if (!trace.done() && hover != null)
        {
            if (over >= 0)
            {
                if (over == count - 1 && count >= 2)
                {
                    // Over the last tower: a click ends the wall there, open
                    candidate = trace.points().getLast();
                    finishing = true;
                }
                else if (over == 0 && count >= 3)
                {
                    candidate = trace.points().getFirst();
                    closing = true;
                }
            }
            else
            {
                candidate = aimant(hover, hasShiftDown());
                if (trace.surDerniereTour(hover, visee))
                {
                    candidate = trace.points().getLast();
                    finishing = true;
                }
                else if (count >= 3)
                {
                    final WallTrace.Point first = trace.points().getFirst();
                    if (candidate.distanceSq(first) <= 4 || hover.distanceSq(first) <= 4)
                    {
                        candidate = first;
                        closing = true;
                    }
                }
            }
        }
        final String key = trace.version() + "|" + candidate + "|" + closing + "|" + finishing + "|" + gates + "|" + ClientRoads.version() + "|" + target() + "|" + selected;
        if (!key.equals(layoutKey))
        {
            layoutKey = key;
            final List<WallTrace.Point> points = new ArrayList<>(trace.points());
            boolean closed = trace.closed();
            if (selected >= 0)
            {
                if (candidate != null)
                {
                    // The wall as it would run with the chosen tower there
                    points.set(selected, candidate);
                }
            }
            else if (closing)
            {
                closed = true;
            }
            else if (candidate != null && !finishing)
            {
                points.add(candidate);
            }
            layout = points.isEmpty() ? null : apercu(points, closed);
        }
        WallPlanner.choisie(selected >= 0 && candidate == null ? trace.points().get(selected) : selected >= 0 ? candidate : null);
        WallPlanner.show(Double.isNaN(closeYaw) && !overBuiltWall() ? layout : null, candidate != null ? candidate : grab, closing || finishing || candidate == null && grab != null, null);
    }

    private static final java.util.Set<String> FEMININS = java.util.Set.of("académie", "archerie", "banque", "bibliothèque", "boulangerie", "boîte", "cachette",
      "carrière", "caserne", "cuisine", "ferme", "fonderie", "forge", "grande", "habitation", "hutte", "maison", "mine", "petite", "résidence", "scierie", "taverne",
      "tour", "université", "école", "écurie", "aire");

    /** « du poulailler », « de la mine », « de l'hôtel de ville ». */
    static String du(final String nom)
    {
        final String bas = minuscule(nom);
        return "aeiouyhàâéèêîôûœ".indexOf(bas.charAt(0)) >= 0 && !bas.startsWith("hutte") ? "de l'" + bas : FEMININS.contains(bas.split("[ '’-]")[0]) ? "de la " + bas : "du " + bas;
    }

    /** « le poulailler », « la mine », « l'hôtel de ville ». */
    static String le(final String nom)
    {
        final String bas = minuscule(nom);
        return "aeiouyhàâéèêîôûœ".indexOf(bas.charAt(0)) >= 0 && !bas.startsWith("hutte") ? "l'" + bas : FEMININS.contains(bas.split("[ '’-]")[0]) ? "la " + bas : "le " + bas;
    }

    /** Whether the wall of this rectangle can stand as it is: no ravine under it, no building's room crossed, inside the town. */
    private boolean batissable(final fr.kodistan.interregne.walls.WallEnclos.Enclos enclos)
    {
        final int[] causes = WallLayout.of(enclos.coins(), true, List.of(), level, WallPlanner::probe, this::inColony).causes();
        return causes[WallLayout.RAVIN] == 0 && causes[WallLayout.BATIMENT] == 0 && causes[WallLayout.HORS_VILLE] == 0;
    }

    private static String minuscule(final String nom)
    {
        return nom.isEmpty() ? "bâtiment" : nom.toLowerCase(java.util.Locale.FRENCH);
    }

    /** Blocks kept between the proposed rectangle and the furthest a wall may stand inside the town's limit. */
    private static final int ENTOURER_RETRAIT = 3;

    /**
     * « Entourer ma ville » : the widest rectangle round the room of every building, inside the town's limit, as a first trace the
     * player may touch up or wipe. A building too close to the limit to be walled in stays outside, and a line says so.
     */
    private void entourer()
    {
        // Wide: as far as the town's limit lets it, this setback kept (naif-2, 183: no room left inside tight walls)
        WallPlanner.batiments(colony);
        final List<net.minecraft.world.level.levelgen.structure.BoundingBox> boxes = WallPlanner.boites();
        final List<fr.kodistan.interregne.walls.WallEnclos.Boite> boites = new ArrayList<>();
        for (final net.minecraft.world.level.levelgen.structure.BoundingBox box : boxes)
        {
            boites.add(new fr.kodistan.interregne.walls.WallEnclos.Boite(box.minX(), box.minZ(), box.maxX(), box.maxZ()));
        }
        final java.util.Map<Long, Boolean> dedans = new java.util.HashMap<>();
        final java.util.function.BiPredicate<Integer, Integer> ville = (x, z) -> dedans.computeIfAbsent(WallRegistryCell.of(x, z), k -> inColony(x, z));
        // The very cells WallLayout covers (the axis runs half a block past the trace's cells), not one more: a block too
        // many at a corner and a town whose buildings all hold was told no rectangle fits
        final int mi = WallLevels.WIDTH / 2;
        final int rayon = level.towerSize() / 2;
        final java.util.function.BiPredicate<Integer, Integer> mur = (x, z) -> ville.test(x + 1 - mi, z + 1 - mi) && ville.test(x + mi, z + 1 - mi)
          && ville.test(x + 1 - mi, z + mi) && ville.test(x + mi, z + mi);
        final java.util.function.BiPredicate<Integer, Integer> limite = (x, z) -> ville.test(x + 1 - rayon, z + 1 - rayon) && ville.test(x + rayon, z + 1 - rayon)
          && ville.test(x + 1 - rayon, z + rayon) && ville.test(x + rayon, z + rayon);
        final java.util.function.BiPredicate<Integer, Integer> tour = (x, z) -> limite.test(x, z) && centreLibre(x, z);
        final int coeur = WallPlanner.huttes().indexOf(townHall.getPosition());
        final int marge = level.towerSize() / 2 + 3;
        // The wall's three blocks on its wider side, and the block a building keeps clear round it
        final int ecart = mi + 1;
        final fr.kodistan.interregne.walls.WallEnclos.Enclos enclos =
          fr.kodistan.interregne.walls.WallEnclos.proposer(boites, coeur, tour, mur, marge, ecart, ENTOURER_RETRAIT, this::batissable);
        fr.kodistan.interregne.InterregneMod.LOGGER.info("Murailles, « Entourer ma ville » : {} bâtiment(s) {}, hôtel de ville n° {} -> {}", boites.size(), boites,
          coeur, enclos);
        if (enclos == null)
        {
            // The town's limit alone: a neighbour's room under a corner of the ring round the town hall is no fault of the limit
            final int coupable = fr.kodistan.interregne.walls.WallEnclos.coupable(boites, coeur, limite, mur, marge, ecart);
            final String gene = coupable >= 0 && coupable < WallPlanner.noms().size() ? le(WallPlanner.noms().get(coupable)) : "";
            avis = coupable >= 0 && coupable == coeur ? "Ton hôtel de ville est trop près de la limite : aucun mur ne passe derrière."
                     : gene.isEmpty() ? "Aucun rectangle ne tient autour de ta ville : trace ta muraille à la main."
                         : Character.toUpperCase(gene.charAt(0)) + gene.substring(1) + " bloque le passage du mur : trace ta muraille à la main.";
            avisKey = shapeKey();
            return;
        }
        noter();
        trace.clear();
        gates.clear();
        selected = -1;
        for (final WallTrace.Point coin : enclos.coins())
        {
            trace.add(coin);
        }
        trace.close();
        // Kept out by the limit, or only by the rectangle: the second kind, the player can wall in by hand
        final List<String> limites = new ArrayList<>();
        final List<String> angles = new ArrayList<>();
        for (final int index : enclos.dehors())
        {
            final String nom = le(index < WallPlanner.noms().size() ? WallPlanner.noms().get(index) : "");
            final List<String> dehors = fr.kodistan.interregne.walls.WallEnclos.colleALaLimite(boites.get(index), mur, ecart) ? limites : angles;
            if (!dehors.contains(nom))
            {
                dehors.add(nom);
            }
        }
        horsMursVersion = trace.version();
        final String parLimite = limites.isEmpty() ? "" : limites.size() == 1 ? majuscule(limites.getFirst()) + " reste hors des murs : trop près de la limite."
                                   : "Restent hors des murs, trop près de la limite : " + String.join(", ", limites) + ".";
        final String parAngle = angles.isEmpty() ? "" : angles.size() == 1 ? majuscule(angles.getFirst()) + " reste hors des murs : trace à la main pour l'entourer."
                                  : "Restent hors des murs : " + String.join(", ", angles) + ". Trace à la main pour les entourer.";
        horsMurs = enclos.dehors().isEmpty() ? null : (parLimite + " " + parAngle).trim();
    }

    private static String majuscule(final String texte)
    {
        return Character.toUpperCase(texte.charAt(0)) + texte.substring(1);
    }

    /**
     * Where a tower goes for a mouse over {@code hover}: pulled north-south or east-west from the last tower (a
     * diagonal only far from both), brought back inside the town when the mouse is past its limit, and slid along the
     * stretch off a trade road. Shift leaves the angle free; the town's limit holds all the same.
     */
    private WallTrace.Point aimant(final WallTrace.Point hover, final boolean free)
    {
        final WallTrace.Point from = trace.isEmpty() ? null : trace.points().getLast();
        final WallTrace.Point snapped = trace.snap(hover, free);
        final BlockPos hall = townHall.getPosition();
        final WallTrace.Point towards = from != null ? from : new WallTrace.Point(hall.getX(), hall.getZ());
        final WallTrace.Point inside = WallTrace.ramener(snapped, towards, this::tourDansLaVille);
        if (inside == null)
        {
            return snapped;
        }
        final WallTrace.Point clear = ClientRoads.any() ? WallLayout.offRoad(inside, from, cell -> ClientRoads.at((int) (cell >> 32), (int) cell) != null) : inside;
        return tourDansLaVille(clear) ? clear : inside;
    }

    /**
     * Why the tower does not go where the click is, or null when it does: said in the reason's line (naif-3, 115-116: a
     * tower slid along its axis, the next one was refused without a word).
     */
    @Nullable
    private String ecartDuClic(@Nullable final WallTrace.Point clic, final WallTrace.Point pose)
    {
        if (clic == null)
        {
            return null;
        }
        final boolean rien = !trace.isEmpty() && trace.points().getLast().equals(pose);
        if (!rien && pose.distanceSq(clic) <= 9)
        {
            return null;
        }
        final WallTrace.Point droit = trace.snap(clic, hasShiftDown());
        // Pulled onto its axis first: that is why it is not under the mouse, whatever held it back after (116)
        if (droit.distanceSq(clic) > 9)
        {
            return "Les murs vont droit : Maj + clic pour un angle libre.";
        }
        final int r = level.towerSize() / 2 + 1;
        for (int dx = -r; dx <= r; dx++)
        {
            for (int dz = -r; dz <= r; dz++)
            {
                final int index = WallPlanner.boiteSur(droit.x() + dx, droit.z() + dz);
                if (index >= 0)
                {
                    final String nom = index < WallPlanner.noms().size() ? WallPlanner.noms().get(index) : "";
                    return nom.isBlank() ? "Trop près d'un bâtiment." : "Trop près " + du(nom) + ".";
                }
            }
        }
        return !tourDansLaVille(droit) ? "Trop près de la limite de ta ville." : rien ? "Une tour est déjà là."
                 : "Pas de tour sur une route : une route se franchit par une porte.";
    }

    /**
     * The same for a tower being dragged: pulled into line with its neighbours, kept inside the town, off the roads.
     */
    private WallTrace.Point aimantTour(final int index, final WallTrace.Point at, final boolean free)
    {
        final List<WallTrace.Point> points = trace.points();
        final WallTrace.Point snapped = trace.snapMove(index, at, free);
        final BlockPos hall = townHall.getPosition();
        final WallTrace.Point inside = WallTrace.ramener(snapped, new WallTrace.Point(hall.getX(), hall.getZ()), this::tourDansLaVille);
        if (inside == null)
        {
            return snapped;
        }
        // Brought back from past the limit, it may have left its neighbours' line: pulled in again when that still fits
        final WallTrace.Point again = inside.equals(snapped) ? inside : trace.snapMove(index, inside, free);
        final WallTrace.Point kept = tourDansLaVille(again) ? again : inside;
        final WallTrace.Point neighbour = points.size() < 2 ? null : points.get(Math.floorMod(index - 1, points.size()));
        final WallTrace.Point clear = ClientRoads.any() ? WallLayout.offRoad(kept, neighbour, cell -> ClientRoads.at((int) (cell >> 32), (int) cell) != null) : kept;
        return tourDansLaVille(clear) ? clear : kept;
    }

    /**
     * Whether a tower centred here, and the wall that leaves it, stand wholly inside the town, off every building.
     */
    private boolean tourDansLaVille(final WallTrace.Point at)
    {
        final int r = level.towerSize() / 2 + 1;
        // Nor may its centre fall in a building's footprint: the click is brought back to the footprint's edge
        return inColony(at.x(), at.z()) && inColony(at.x() - r, at.z() - r) && inColony(at.x() + r, at.z() - r)
                 && inColony(at.x() - r, at.z() + r) && inColony(at.x() + r, at.z() + r)
                 && centreLibre(at.x(), at.z());
    }

    /** Whether the four centre cells of a tower, the only ones that condemn it, are free. */
    private static boolean centreLibre(final int x, final int z)
    {
        return !WallPlanner.probe(x, z).blocked() && !WallPlanner.probe(x + 1, z).blocked() && !WallPlanner.probe(x, z + 1).blocked()
                 && !WallPlanner.probe(x + 1, z + 1).blocked();
    }

    /**
     * The trace has just been finished. Nothing is set for the player: a wall that waits for its first gate goes to step 2,
     * where the gate follows his mouse; any other goes on to step 3.
     */
    private void finDuTrace()
    {
        retouche = false;
        retoucheVoulue = false;
        gateMode = porteManque();
        finiA = Util.getMillis();
        finiX = clicX;
        finiY = clicY;
    }

    /** How long, and how far in interface pixels, a click after the end of the trace may still be the one that ended it. */
    private static final long DOUBLE_CLIC = 500;
    private static final double DOUBLE_CLIC_PIXELS = 8;

    /**
     * A double click on the first tower closes the trace with its first click: the second one must not set a gate, nor press
     * the button that has just come under the mouse. Either the time or the way the mouse went is enough to mean another click.
     */
    private boolean clicRetenu(final double mouseX, final double mouseY)
    {
        return Util.getMillis() - finiA < DOUBLE_CLIC && Math.hypot(mouseX - finiX, mouseY - finiY) < DOUBLE_CLIC_PIXELS;
    }

    /**
     * Whether « Bâtir » waits for a gate. A new wall waits for the player's own ({@link WallLayout#porteAttendue}); one that
     * stands keeps to the older rule, any way through will do.
     */
    private boolean porteManque()
    {
        // The gate he is moving is still his
        if (!trace.closed() || !gates.isEmpty() || heldGate != null)
        {
            return false;
        }
        committed();
        final List<WallTrace.Point> toutes = withCrossings(trace.points(), true);
        return existing == null ? WallLayout.porteAttendue(true, true, gates, toutes, pans) : toutes.isEmpty();
    }

    /**
     * After the trace moved (a tower dragged, added, taken off): the gates follow it ({@link WallLayout#suivre}). Once the
     * tower is let go, the player is told of a gate that lost its stretch, and a wall left without one waits for it.
     */
    private void reposerPortes()
    {
        final List<WallTrace.Point> base = gatesAvant != null ? gatesAvant : List.copyOf(gates);
        final WallTrace.Etat etat = trace.etat();
        final WallTrace.Etat avant = reposeTrace != null ? reposeTrace : etat;
        if (dragging < 0)
        {
            reposeTrace = etat;
        }
        if (base.isEmpty())
        {
            return;
        }
        final WallLayout.Suivi suivi = WallLayout.suivre(base, avant, etat, existing == null, level, WallPlanner::probe, this::inColony);
        if (!suivi.gates().equals(gates))
        {
            gates.clear();
            gates.addAll(suivi.gates());
        }
        if (dragging >= 0 || suivi.retirees() + suivi.changees() == 0)
        {
            return;
        }
        final int n = suivi.retirees();
        avis = n == 0 ? "Une porte a changé de pan : vérifie sa place."
                 : existing != null ? n > 1 ? n + " portes retirées : plus aucun pan droit pour elles." : "Une porte a été retirée : plus aucun pan droit pour elle."
                 : n > 1 ? n + " portes n'ont plus leur pan : choisis où les remettre." : "Ta porte n'a plus son pan : choisis où la remettre.";
        avisKey = shapeKey();
        attendreLaPorte();
    }

    /**
     * A new tower on the stretch of wall within two blocks of this cell, if any.
     */
    private void insertTower(final WallTrace.Point at)
    {
        final List<WallTrace.Point> points = trace.points();
        final int n = points.size();
        final int stretches = trace.closed() ? n : n - 1;
        int best = -1;
        int bestDistance = 5;
        WallTrace.Point bestCell = null;
        for (int i = 0; i < stretches; i++)
        {
            for (final WallTrace.Point cell : WallTrace.line(points.get(i), points.get((i + 1) % n)))
            {
                final int distance = cell.distanceSq(at);
                if (distance < bestDistance)
                {
                    best = i;
                    bestDistance = distance;
                    bestCell = cell;
                }
            }
        }
        if (bestCell != null && !points.contains(bestCell))
        {
            noter();
            trace.insert(best + 1, bestCell);
        }
    }

    /**
     * The placed gate whose gatehouse covers this cell, if any.
     */
    @Nullable
    private WallTrace.Point gateNear(final WallTrace.Point at)
    {
        WallTrace.Point best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (final WallTrace.Point gate : gates)
        {
            final int reach = Math.max(Math.abs(gate.x() - at.x()), Math.abs(gate.z() - at.z()));
            final int distance = gate.distanceSq(at);
            if (reach <= WallLayout.GATE_HALF + 1 && distance < bestDistance)
            {
                best = gate;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** How far from the mouse the only gate, being dragged, looks for its stretch (blocks, squared): the whole town. A new one goes only where the player clicks. */
    private static final int PORTEE_GLISSEE = 256 * 256;
    /** On the screen, for the gold line drawn at the crest: from aslant it is several blocks away from the wall's foot. */
    private static final double PRES_DU_PAN = 10;
    private static final int PORTEE_SUIVANTE = 10;

    /**
     * The finished wall as its gates stand, without the one under the mouse, and the stretches left for another.
     */
    private WallLayout committed()
    {
        final List<WallTrace.Point> all = withCrossings(trace.points(), trace.closed());
        final String key = trace.version() + "|" + all + "|" + target() + "|" + ClientRoads.version();
        if (committed == null || !key.equals(committedKey))
        {
            committedKey = key;
            committed = WallLayout.of(accommode(trace.points(), trace.closed()).points(), trace.closed(), all, level, WallPlanner::probe, this::inColony, forgive());
            pans = committed.pans(all, level, WallPlanner::probe, this::inColony);
            pansRefuses = pans.isEmpty() ? committed.pansRefuses(all, level, WallPlanner::probe, this::inColony) : new boolean[2];
            creteDesPans = null;
        }
        return committed;
    }

    /** The crest of the wall along {@link #pans}, {x, y, z}; null until drawn. */
    @Nullable
    private List<double[]> creteDesPans;
    private static final int PAN = 0xE0FFD133;

    /**
     * While the first gate is to be placed: a gold line along every stretch that takes it. From above, the wall's ghost
     * alone does not tell a straight stretch long enough from the others.
     */
    private void renderPans(final GuiGraphics graphics)
    {
        if (!gateMode || !gates.isEmpty() || building())
        {
            return;
        }
        double[] avant = null;
        double[] ecranAvant = null;
        for (final double[] cell : crete())
        {
            final double[] at = gui(cell[0], cell[1], cell[2]);
            if (at != null && ecranAvant != null && Math.abs(cell[0] - avant[0]) + Math.abs(cell[2] - avant[2]) <= 1)
            {
                final int pas = (int) Math.ceil(Math.max(Math.abs(at[0] - ecranAvant[0]), Math.abs(at[1] - ecranAvant[1])));
                // A cell close to the camera may be drawn very large: no more points than the screen has
                for (int k = 0; k < Math.min(pas, width); k++)
                {
                    final int x = (int) Math.round(ecranAvant[0] + (at[0] - ecranAvant[0]) * k / pas);
                    final int y = (int) Math.round(ecranAvant[1] + (at[1] - ecranAvant[1]) * k / pas);
                    graphics.fill(x, y, x + 2, y + 2, PAN);
                }
            }
            avant = cell;
            ecranAvant = at;
        }
    }

    /** {@link #creteDesPans}, computed when needed. */
    private List<double[]> crete()
    {
        final WallLayout shown = committed();
        if (creteDesPans == null)
        {
            final java.util.Map<Long, Integer> tops = new java.util.HashMap<>();
            for (final WallLayout.Column column : shown.columns())
            {
                tops.put(WallRegistryCell.of(column.x(), column.z()), column.top());
            }
            creteDesPans = new ArrayList<>();
            for (final WallTrace.Point cell : pans)
            {
                final Integer top = tops.get(WallRegistryCell.of(cell.x(), cell.z()));
                creteDesPans.add(new double[] {cell.x() + 1, (top != null ? top : WallPlanner.probe(cell.x(), cell.z()).ground() + level.height()) + 1.5, cell.z() + 1});
            }
        }
        return creteDesPans;
    }

    /**
     * In gate mode: the gate would go on the straight stretch under the mouse, as it is drawn or at its foot (the one being
     * dragged, on the nearest); the layout shows it as a preview.
     */
    private void aimGate(@Nullable final WallTrace.Point hover)
    {
        candidate = null;
        closing = false;
        finishing = false;
        gateHover = hover;
        final WallLayout committed = committed();
        final List<WallTrace.Point> all = withCrossings(trace.points(), trace.closed());
        gateSpot = hover == null || committed.ownGates() >= WallLevels.MAX_GATES || committed.gateAt(hover) != null ? null
                     : heldGate != null ? WallLayout.plusProche(pans, hover, gates.isEmpty() ? PORTEE_GLISSEE : PORTEE_SUIVANTE)
                         : gates.isEmpty() && panSousLaSouris(sourisX, sourisY) != null ? panSousLaSouris(sourisX, sourisY)
                             : WallLayout.plusProche(pans, hover, PORTEE_SUIVANTE);
        final String key = trace.version() + "|gate|" + gateSpot + "|" + all + "|" + target();
        if (!key.equals(layoutKey))
        {
            layoutKey = key;
            if (gateSpot == null)
            {
                layout = committed;
            }
            else
            {
                final List<WallTrace.Point> preview = new ArrayList<>(all);
                preview.add(gateSpot);
                layout = WallLayout.of(accommode(trace.points(), trace.closed()).points(), trace.closed(), preview, level, WallPlanner::probe, this::inColony, forgive());
            }
        }
        WallPlanner.show(layout, null, false, gateSpot);
    }

    /** The place on a gold line drawn under the mouse, null when none is near. */
    @Nullable
    private WallTrace.Point panSousLaSouris(final double mouseX, final double mouseY)
    {
        final List<double[]> crete = crete();
        WallTrace.Point best = null;
        double pres = PRES_DU_PAN * PRES_DU_PAN;
        for (int i = 0; i < crete.size(); i++)
        {
            final double[] at = gui(crete.get(i)[0], crete.get(i)[1], crete.get(i)[2]);
            final double ecart = at == null ? Double.MAX_VALUE : (at[0] - mouseX) * (at[0] - mouseX) + (at[1] - mouseY) * (at[1] - mouseY);
            if (ecart < pres)
            {
                pres = ecart;
                best = pans.get(i);
            }
        }
        return best;
    }

    /**
     * The gates placed, then one wherever the trace crosses a trade road and none stands near (Manor Lords style).
     * Those are the roads': they take none of the {@link WallLevels#MAX_GATES} a wall may have, and cost nothing.
     */
    private List<WallTrace.Point> withCrossings(final List<WallTrace.Point> points, final boolean closed)
    {
        return accommode(points, closed).gates();
    }

    /**
     * The trace as the server will build it ({@link WallLayout#accommoder}, the same function): every road it meets
     * let through by a gate, a tower moved off it or a straight stretch added where the gate needs one. The player's
     * own towers stay where he put them in {@code trace}; the preview shows this one.
     */
    private WallLayout.Accommodement accommode(final List<WallTrace.Point> points, final boolean closed)
    {
        final String dessin = points + "|" + closed + "|" + gates;
        final String key = dessin + "|" + ClientRoads.version() + "|" + (maquetteRoute == null ? 0 : maquetteRoute.size()) + "|" + System.identityHashCode(existing);
        if (!key.equals(allGatesKey))
        {
            allGatesKey = key;
            final List<WallTrace.Point> debout = existing != null && dessin.equals(originalKey) ? WallTrace.unflat(existing.points()) : List.of();
            final List<WallTrace.Point> portes = debout.isEmpty() ? List.of() : WallTrace.unflat(existing.gates());
            // The wall as it stands, unless a road waits for its gate: what the server does with an unchanged drawing
            accommodement = !debout.isEmpty() && WallLayout.passent(debout, closed, portes, this::onRoad) ? new WallLayout.Accommodement(debout, portes, List.of())
                              : routes() && !points.isEmpty() ? WallLayout.accommoder(points, closed, List.copyOf(gates), this::onRoad)
                              : new WallLayout.Accommodement(List.copyOf(points), List.copyOf(gates), List.of());
        }
        return accommodement;
    }

    private WallLayout.Accommodement accommodement = new WallLayout.Accommodement(List.of(), List.of(), List.of());

    /**
     * Dev captures only: a made-up road's centre cells, in place of the server's (nothing is sent).
     */
    @Nullable
    private java.util.Set<Long> maquetteRoute;

    private boolean routes()
    {
        return maquetteRoute != null ? !maquetteRoute.isEmpty() : ClientRoads.any();
    }

    private boolean onRoad(final long cell)
    {
        return maquetteRoute != null ? maquetteRoute.contains(cell) : ClientRoads.at((int) (cell >> 32), (int) cell) != null;
    }

    /**
     * The trace as it stands once laid out, for the preview.
     */
    private WallLayout apercu(final List<WallTrace.Point> points, final boolean closed)
    {
        final WallLayout.Accommodement a = accommode(points, closed);
        return WallLayout.of(a.points(), closed, a.gates(), level, WallPlanner::probe, this::inColony, forgive());
    }

    private int gateCount()
    {
        return withCrossings(trace.points(), trace.closed()).size();
    }

    /**
     * Where each road crossed by the trace leads, one line per automatic gate.
     */
    private List<String> roadLines()
    {
        final List<String> out = new ArrayList<>();
        if (trace.isEmpty() || !routes())
        {
            return out;
        }
        final net.minecraft.client.multiplayer.ClientLevel world = net.minecraft.client.Minecraft.getInstance().level;
        final List<WallTrace.Point> all = withCrossings(trace.points(), trace.closed());
        for (int i = gates.size(); i < all.size(); i++)
        {
            final WallTrace.Point gate = all.get(i);
            int other = 0;
            for (int dz = -2; dz <= 2 && other == 0; dz++)
            {
                for (int dx = -2; dx <= 2 && other == 0; dx++)
                {
                    final int[] ends = ClientRoads.at(gate.x() + dx, gate.z() + dz);
                    if (ends != null)
                    {
                        other = ends[0] == colony.getID() ? ends[1] : ends[0];
                    }
                }
            }
            final IColonyView view = other <= 0 || world == null ? null : IColonyManager.getInstance().getColonyView(other, world.dimension());
            out.add(view != null ? "Route vers " + view.getName() : "Route");
        }
        return out;
    }

    private boolean inColony(final int x, final int z)
    {
        final net.minecraft.client.multiplayer.ClientLevel world = net.minecraft.client.Minecraft.getInstance().level;
        return world != null && colony.isCoordInColony(world, new BlockPos(x, 64, z));
    }

    // --- Panel ---

    private static int translucent(final int color)
    {
        return (color & 0x00FFFFFF) | 0xD0000000;
    }

    /**
     * The colony's limits around the town hall, as the unit edges between a claimed chunk and one that is not.
     */
    private java.util.List<int[]> colonyBorder()
    {
        final java.util.List<int[]> edges = new ArrayList<>();
        final int cx = townHall.getPosition().getX() >> 4;
        final int cz = townHall.getPosition().getZ() >> 4;
        final int reach = (int) (RANGE / 16) + 3;
        final java.util.Map<Long, Boolean> claimed = new java.util.HashMap<>();
        final java.util.function.BiPredicate<Integer, Integer> in = (x, z) -> claimed.computeIfAbsent(WallRegistryCell.of(x, z), k -> inColony(x * 16 + 8, z * 16 + 8));
        for (int x = cx - reach; x <= cx + reach; x++)
        {
            for (int z = cz - reach; z <= cz + reach; z++)
            {
                if (!in.test(x, z))
                {
                    continue;
                }
                for (int i = 0; i < 16; i++)
                {
                    if (!in.test(x, z - 1))
                    {
                        edges.add(new int[] {x * 16 + i, z * 16, 0});
                    }
                    if (!in.test(x, z + 1))
                    {
                        edges.add(new int[] {x * 16 + i, z * 16 + 16, 0});
                    }
                    if (!in.test(x - 1, z))
                    {
                        edges.add(new int[] {x * 16, z * 16 + i, 1});
                    }
                    if (!in.test(x + 1, z))
                    {
                        edges.add(new int[] {x * 16 + 16, z * 16 + i, 1});
                    }
                }
            }
        }
        return edges;
    }

    private static final class WallRegistryCell
    {
        static long of(final int x, final int z)
        {
            return ((long) x << 32) | (z & 0xFFFFFFFFL);
        }
    }

    /**
     * The bar of the wall's site (building, retouch, upgrade, demolition), drawn beside the panel since the aerial view
     * hides the usual HUD. Returns its bottom, or 0 when there is none.
     */
    private int renderSiteBar(final GuiGraphics graphics)
    {
        final java.util.Map<java.util.UUID, net.minecraft.client.gui.components.LerpingBossEvent> events =
          ((fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor) minecraft.gui.getBossOverlay()).interregne$events();
        net.minecraft.client.gui.components.LerpingBossEvent bar = null;
        for (final net.minecraft.client.gui.components.LerpingBossEvent event : events.values())
        {
            if (bar == null || event.getName().getString().toLowerCase(java.util.Locale.ROOT).contains("muraille"))
            {
                bar = event;
            }
        }
        if (bar == null)
        {
            return 0;
        }
        final int left = panelX1 + 8;
        final int right = width - PAD;
        final int w = Math.min(220, right - left);
        if (w < 60)
        {
            return 0;
        }
        final int x = Math.max(left, Math.min((width - w) / 2, right - w));
        final int y = PAD;
        final int h = 24;
        Ui.plate(graphics, x, y, x + w, y + h, translucent(Palette.PAPER_LIGHT), Palette.EDGE, translucent(Palette.PAPER_LIGHT));
        graphics.drawString(font, Ui.fit(font, bar.getName().getString(), w - 16), x + 8, y + 5, Palette.INK, false);
        final int bx = x + 8;
        final int by = y + 16;
        final int bw = w - 16;
        graphics.fill(bx, by, bx + bw, by + 3, Palette.PAPER_DARK);
        graphics.fill(bx, by, bx + Math.round(bw * Math.max(0, Math.min(1, bar.getProgress()))), by + 3, Palette.GREEN_LIGHT);
        return y + h;
    }

    private void renderPanel(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        if (panelHidden)
        {
            // Folded into a tab: a click brings the panel back
            final String label = "Infos ▸";
            final int w = font.width(label) + 14;
            final int h = Ui.BUTTON_H + 2;
            final boolean over = Ui.inside(mouseX, mouseY, PAD, PAD, w, h);
            Ui.plate(graphics, PAD, PAD, PAD + w, PAD + h, over ? Palette.PAPER_LIGHT : translucent(Palette.PANEL), Palette.EDGE, translucent(Palette.PAPER_LIGHT));
            graphics.drawString(font, label, PAD + 7, PAD + (h - 8) / 2, Palette.INK, false);
            buttons.add(new Button(PAD, PAD, w, h, () -> panelHidden = false));
            panelX1 = PAD + w;
            panelY1 = PAD + h;
            return;
        }
        final int panelW = Math.min(168, width - 2 * PAD);
        final int x = PAD;
        final int y = PAD;
        final int pad = 10;
        final int row = 12;
        final int inner = panelW - 2 * pad;
        final int blocked = layout == null || forgiving() ? 0 : layout.blocked();
        final List<String> roads = roadLines();
        // What the game changed in the trace to let the roads through, said before the player pays for it
        // A note too long for the panel goes on two rows, never cut
        final List<String> said = layout == null || trace.isEmpty() || building() ? List.of() : accommodement.notes();
        final List<net.minecraft.util.FormattedCharSequence> notes = new ArrayList<>();
        final List<Integer> noteColors = new ArrayList<>();
        for (final String note : said)
        {
            for (final net.minecraft.util.FormattedCharSequence part : font.split(Component.literal(note), inner))
            {
                notes.add(part);
                noteColors.add(note.equals(WallLayout.NOTE_ROUGE) ? 0xFFB03A2E : Palette.INK);
            }
        }
        if (helpOpen)
        {
            // The shortcuts take the whole panel, the figures come back when it folds: every line whole, at any window
            // size. A line too long for one row puts its effect on the next
            final List<GestesVue.Ligne> help = raccourcis();
            final int helpRow = 10;
            int rows = 0;
            for (final GestesVue.Ligne line : help)
            {
                rows += font.width(line.touches()) + 8 + font.width(line.effet()) <= inner ? 1 : 2;
            }
            final int height = pad + 10 + 6 + rows * helpRow + pad - 4;
            panelX1 = x + panelW;
            panelY1 = y + height;
            Ui.plate(graphics, x, y, x + panelW, y + height, translucent(Palette.PANEL), Palette.EDGE, translucent(Palette.PAPER_LIGHT));
            int hy = y + pad;
            tiroir(graphics, mouseX, mouseY, x, hy, panelW, pad);
            hy += 10 + 6;
            for (final GestesVue.Ligne line : help)
            {
                graphics.drawString(font, line.touches(), x + pad, hy, Palette.INK, false);
                if (font.width(line.touches()) + 8 + font.width(line.effet()) > inner)
                {
                    hy += helpRow;
                }
                graphics.drawString(font, line.effet(), x + pad + inner - font.width(line.effet()), hy, Palette.MUTED, false);
                hy += helpRow;
            }
            return;
        }
        final boolean batiment = layout != null && layout.causes()[WallLayout.BATIMENT] > 0;
        final int height = pad + 10 + row + 8 + row + roads.size() * row + notes.size() * row + (blocked > 0 ? row : 0) + (batiment ? row : 0) + row + 5 + 1 + 7 + row + pad - 4;
        panelX1 = x + panelW;
        panelY1 = y + height;
        Ui.plate(graphics, x, y, x + panelW, y + height, translucent(Palette.PANEL), Palette.EDGE, translucent(Palette.PAPER_LIGHT));
        // Fold button, top right
        final int fold = 11;
        final int fx = x + panelW - pad - fold + 3;
        final int fy = y + pad - 2;
        final boolean overFold = Ui.inside(mouseX, mouseY, fx - 2, fy - 2, fold + 4, fold + 4);
        graphics.fill(fx, fy, fx + fold, fy + fold, overFold ? 0x40000000 : 0x18000000);
        graphics.fill(fx + 3, fy + 5, fx + fold - 3, fy + 6, Palette.INK);
        buttons.add(new Button(fx - 2, fy - 2, fold + 4, fold + 4, () -> panelHidden = true));
        int ty = y + pad;
        graphics.drawString(font, Ui.fitBold(font, building() ? "Muraille en chantier" : gateMode ? "Portes de la muraille" : upgrade ? "Amélioration"
          : existing != null ? "Retouche" : "Tracé de la muraille", inner - fold - 4), x + pad, ty, Palette.INK, false);
        ty += 10 + 2;
        graphics.drawString(font, Ui.fit(font, levelLine(inner), inner), x + pad, ty, Palette.MUTED, false);
        ty += row + 8;
        // The roads' own gates are listed under this line: they are not among the five
        final int next = layout == null ? 0 : Math.max(0, layout.ownGates() - (gateMode && gateSpot != null ? 1 : 0));
        ty = stat(graphics, x + pad, ty, inner, "Portes", next + " / " + WallLevels.MAX_GATES + (next >= WallLevels.MAX_GATES ? ""
          : offerte() && next == 0 ? " · 1ʳᵉ offerte" : level.gatePrice(next) == 0 ? "" : " · +" + level.gatePrice(next)), row);
        for (final String road : roads)
        {
            graphics.drawString(font, Ui.fit(font, "  ⇄ " + road, inner), x + pad, ty, Palette.MUTED, false);
            ty += row;
        }
        for (int i = 0; i < notes.size(); i++)
        {
            graphics.drawString(font, notes.get(i), x + pad, ty, noteColors.get(i), false);
            ty += row;
        }
        if (blocked > 0)
        {
            // Ink, not red: red is kept for the ghost in the world, which these two squares are the key to
            int lx = x + pad;
            graphics.fill(lx, ty, lx + 7, ty + 7, 0xFFE0473A);
            lx += 10;
            graphics.drawString(font, "obstacle", lx, ty, Palette.MUTED, false);
            lx += font.width("obstacle") + 10;
            graphics.fill(lx, ty, lx + 7, ty + 7, 0xFFF0A030);
            graphics.drawString(font, Ui.fit(font, "hors zone", x + pad + inner - lx - 10), lx + 10, ty, Palette.MUTED, false);
            ty += row;
        }
        if (batiment)
        {
            graphics.fill(x + pad, ty + 3, x + pad + 7, ty + 5, 0xFFFFEDB8);
            graphics.drawString(font, Ui.fit(font, "place d'un bâtiment", inner - 10), x + pad + 10, ty, Palette.MUTED, false);
            ty += row;
        }
        graphics.fill(x + pad, ty + 3, x + pad + 7, ty + 5, 0xFF6FE0B8);
        graphics.drawString(font, Ui.fit(font, "limite de ta ville", inner - 10), x + pad + 10, ty, Palette.MUTED, false);
        ty += row;
        ty += 5;
        graphics.fill(x + pad, ty, x + pad + inner, ty + 1, 0x30000000);
        ty += 1 + 7;
        tiroir(graphics, mouseX, mouseY, x, ty, panelW, pad);
    }

    /** The « Raccourcis » line of the panel, as in the building view: a click opens the drawer or folds it. */
    private void tiroir(final GuiGraphics graphics, final int mouseX, final int mouseY, final int x, final int y, final int panelW, final int pad)
    {
        final int color = Ui.inside(mouseX, mouseY, x, y - 4, panelW, 16) ? Palette.INK : Palette.MUTED;
        graphics.drawString(font, "Raccourcis", x + pad, y, color, false);
        graphics.drawString(font, helpOpen ? "v" : ">", x + panelW - pad - font.width(">"), y, color, false);
        fr.kodistan.interregne.client.dev.PlayDriver.seen("Raccourcis", x, y - 4, panelW, 16, true);
        buttons.add(new Button(x, y - 4, panelW, 16, () -> helpOpen = !helpOpen));
    }

    /**
     * The shortcuts that apply now, read in the views' one table ({@link GestesVue}); Enter only builds when the button is
     * green, and is said in the button's own word.
     */
    private List<GestesVue.Ligne> raccourcis()
    {
        return GestesVue.annulation(GestesVue.valider(GestesVue.lignes(etat(), 0, keys().trim()), pretTuto ? verbe : null),
          historique.annulable(plan()), historique.retablissable());
    }

    private GestesVue.Etat etat()
    {
        if (building())
        {
            return GestesVue.Etat.MURAILLE_EN_CHANTIER;
        }
        if (trace.isEmpty())
        {
            return GestesVue.Etat.MURAILLE_VIDE;
        }
        if (selected >= 0)
        {
            return trace.done() ? GestesVue.Etat.TOUR_CHOISIE_RETOUCHE : GestesVue.Etat.TOUR_CHOISIE;
        }
        if (!trace.done())
        {
            return existing == null ? GestesVue.Etat.TRACE : GestesVue.Etat.TRACE_BATIE;
        }
        return gateMode ? GestesVue.Etat.PORTES : !retouche ? GestesVue.Etat.MURAILLE_PRETE
                 : existing == null ? GestesVue.Etat.RETOUCHE : GestesVue.Etat.RETOUCHE_BATIE;
    }

    /**
     * « Niv. 2 · Pierre brute · 5 blocs de haut », shortened to what fits.
     */
    private String levelLine(final int width)
    {
        final String head = (upgrade ? "Niv. " + levelNumber + " → " + target() : "Niv. " + target()) + " · " + level.name();
        for (final String tail : new String[] {" · " + level.height() + " blocs de haut", " · " + level.height() + " de haut", ""})
        {
            if (font.width(head + tail) <= width)
            {
                return head + tail;
            }
        }
        return head;
    }

    /**
     * « Démolir la muraille » under the panel; the first click arms it, the second (within 4 s) tears the whole wall
     * down, gates included.
     */
    private void renderDemolish(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        demolirDroite = 0;
        demolirBas = 0;
        if (existing == null || building() || Util.getMillis() - sentAt < 2500)
        {
            return;
        }
        final boolean armed = Util.getMillis() - demolishArmedAt < 4000;
        final String label = armed ? "Confirmer" : "Démolir la muraille";
        final boolean creative = minecraft.player != null && minecraft.player.isCreative();
        final long refund = creative ? 0 : existing.refund();
        final String back = refund > 0 ? "+" + compact(refund) : null;
        final int w = Math.min(width - 2 * PAD, font.width(label) + 16 + (back == null ? 0 : 8 + 12 + font.width(back)));
        final int h = Ui.BUTTON_H + 2;
        final int x = PAD;
        final int y = panelY1 + 4;
        final boolean over = Ui.inside(mouseX, mouseY, x, y, w, h);
        final int ty = y + (h - 8) / 2;
        demolirDroite = x + w;
        demolirBas = y + h;
        if (armed)
        {
            Ui.plate(graphics, x, y, x + w, y + h, 0xFFB03A2E, Palette.EDGE, 0xFFD2574A);
        }
        else
        {
            Ui.button(graphics, font, x, y, w, h, "", Ui.ButtonStyle.DANGER, true, over);
        }
        graphics.drawString(font, label, x + 8, ty, armed ? 0xFFFFFFFF : Palette.RED, false);
        if (back != null)
        {
            // What comes back to the treasury, inside the button
            final int cx = x + 8 + font.width(label) + 8;
            Ui.coin(graphics, cx, ty - 1, 10);
            graphics.drawString(font, back, cx + 12, ty, armed ? 0xFFFFFFFF : Palette.GREEN, false);
        }
        buttons.add(new Button(x, y, w, h, () -> {
            if (Util.getMillis() - demolishArmedAt < 4000)
            {
                PacketDistributor.sendToServer(new fr.kodistan.interregne.network.WallDemolishPayload(colony.getID()));
                demolishArmedAt = 0;
                sentAt = Util.getMillis();
            }
            else
            {
                demolishArmedAt = Util.getMillis();
            }
        }));
        if (over && refund > 0)
        {
            graphics.renderTooltip(font, font.split(Component.literal("Remboursé au Trésor."), 200), mouseX, mouseY);
        }
    }

    /** Right and bottom of « Démolir la muraille » as drawn this frame, 0 when it is not. */
    private int demolirDroite;
    private int demolirBas;

    private int stat(final GuiGraphics graphics, final int x, final int y, final int width, final String label, final String value, final int row)
    {
        graphics.drawString(font, label, x, y, Palette.MUTED, false);
        final String shown = Ui.fit(font, value, width - font.width(label) - 6);
        graphics.drawString(font, shown, x + width - font.width(shown), y, Palette.INK, false);
        return y + row;
    }

    private String keys()
    {
        return label(minecraft.options.keyUp) + label(minecraft.options.keyLeft) + label(minecraft.options.keyDown) + label(minecraft.options.keyRight);
    }

    private static String label(final KeyMapping key)
    {
        final String text = key.getTranslatedKeyMessage().getString();
        return text.length() == 1 ? text.toUpperCase(java.util.Locale.ROOT) : text + " ";
    }

    // --- Actions ---

    /**
     * The row of buttons, bottom right. Returns what keeps the main one grey (drawn in plain words just above it), null
     * when it can be pressed.
     */
    @Nullable
    private String renderActions(final GuiGraphics graphics, final int mouseX, final int mouseY)
    {
        final int buttonH = Ui.BUTTON_H + 4;
        final int y = height - PAD - buttonH;
        int right = width - PAD;

        // Main action: the price inside; green when it can be built, grey otherwise with the reason written above
        final boolean creative = maquetteBourse == null && minecraft.player != null && minecraft.player.isCreative();
        final boolean editing = existing != null;
        final fr.kodistan.interregne.network.WallSyncPayload live = maquette ? null : ClientWalls.of(colony);
        // A site cut short by a server stop is already paid: validating its unchanged trace resumes it for free
        final boolean resume = editing && !upgrade && live != null && live.unfinished() && intouchee();
        final boolean offerte = offerte();
        // A first wall is a gift, with its towers and its first gate: only the gates beyond that one are paid
        final int cost = layout == null || creative || resume ? 0 : offerte ? layout.gatesCost(level) : upgrade || !editing ? layout.cost(level)
                                                                            : (int) WallLevels.editCost(layout.cost(level), originalCost, level);
        final long money = maquetteBourse != null ? maquetteBourse
                             : ClientTreasury.of(colony) + (minecraft.player == null ? 0 : Wallet.value(new PlayerMainInvWrapper(minecraft.player.getInventory())));
        final boolean affordable = money >= cost;
        // An unchanged trace is the repair of a wall whose ladders were knocked off or whose blocks (the gravel of the early
        // levels) fell away. The server rebuilds only what is missing, and says whether anything is.
        final boolean repair = editing && !upgrade && intouchee();
        if (repair && !resume && !maquette && !building())
        {
            ClientWalls.rappelerEtat(colony);
        }
        final int manque = repair && !resume ? ClientWalls.manque(colony) : 1;
        final int points = trace.points().size();
        final int[] causes = layout == null ? new int[6] : layout.causes();
        final String raison = live != null && live.building() || Util.getMillis() - sentAt < 2500 ? "Chantier en cours."
                                : points < 2 ? DEUX_TOURS
                                : !trace.done() ? PAS_FINI
                                : upgrade && townHall.getBuildingLevel() < target() ? "Hôtel de ville niveau " + target() + " requis."
                                : causes[WallLayout.TROP_DE_PORTES] > 0 ? "Trop de portes : " + WallLevels.MAX_GATES + " au plus (celles des routes ne comptent pas). À l'étape 2, clic droit sur une porte pour la retirer."
                                : causes[WallLayout.BATIMENT] > 0 ? "Le mur traverse la place " + (fautif != null ? fautif : "d'un bâtiment") + ", en rouge. " + DEPLACER + " pour la contourner."
                                : causes[WallLayout.ROUTE] > 0 ? "Un mur ou une tour coupe une route, en rouge : une route se franchit par une porte. " + DEPLACER + " le long du mur."
                                : causes[WallLayout.RAVIN] > 0 ? "Ravin trop profond sous le mur, en rouge. " + DEPLACER + " pour le contourner."
                                : causes[WallLayout.HORS_VILLE] > 0 ? "Le tracé sort de la limite de ta ville, en orange. " + DEPLACER + ", à l'intérieur."
                                : causes[WallLayout.PORTE] > 0 ? "Une porte ne tient pas à sa place, en rouge. À l'étape 2, glisse-la sur un pan droit, ou clic droit pour la retirer."
                                // Only a wall that closes the town in needs a way through: an open one is walked round
                                : porteManque() ? pans.isEmpty() ? AUCUN_PAN + " : il en faut un tout droit, nord-sud ou est-ouest, de " + panPourPorte() + " blocs, " + ecartDesPans() + "."
                                                       : gateMode ? gateCount() > 0 ? SANS_LA_SIENNE : SANS_PORTE_ICI
                                                       : SANS_PORTE
                                : manque == 0 ? fr.kodistan.interregne.walls.Walls.RIEN_A_REPARER
                                : manque < 0 ? ETAT_INCONNU
                                : !affordable ? offerte ? "Il te manque " + (cost - money) + " Couronnes : à l'étape 2, clic droit sur une porte pour la retirer."
                                                  : "Il te manque " + (cost - money) + " Couronnes (Trésor et bourse comptés)."
                                : null;
        final boolean ready = raison == null;
        // A grey button whose label would be an order is no button: when one click can lift what holds the wall back,
        // the main button offers that click instead (and « Bâtir » comes back after it)
        final String ordre = PAS_FINI.equals(raison) ? "Finir le tracé" : SANS_PORTE.equals(raison) ? "Placer une porte"
                               : raison != null && raison.startsWith(AUCUN_PAN) ? "Reprendre le tracé" : null;
        final Runnable geste = PAS_FINI.equals(raison) ? () -> {
            noter();
            trace.finish();
        } : SANS_PORTE.equals(raison) ? () -> allerAuPas(2) : () -> {
            noter();
            allerAuPas(1);
            trace.undo();
            visee = null;
        };
        // The server's last refusal is shown the same way but holds nothing back: the player may well try again
        if (horsMurs != null && horsMursVersion != trace.version())
        {
            horsMurs = null;
        }
        // Before two towers stand, the reason only says to place them: a word of the planner's own comes first
        // And « a wall needs a gate » does not say where his went
        // Nor which buildings « Entourer ma ville » left out: said before the gate is placed, while the trace is still to judge
        final String dit = avis != null ? avis : horsMurs;
        final boolean mot = dit != null && (points < 2 || !trace.done() || gateMode && avis != null || SANS_PORTE_ICI.equals(raison) || SANS_LA_SIENNE.equals(raison));
        final String ecrit = mot ? dit : raison != null ? raison : refusServeur != null ? refusServeur : dit;
        final boolean plaque = ecrit != null && (mot || !PAS_FINI.equals(raison) && !SANS_PORTE.equals(raison) && !DEUX_TOURS.equals(raison) && !ETAT_INCONNU.equals(raison));
        final String build = ordre != null ? ordre : upgrade ? "Améliorer · niv. " + target() : resume ? "Reprendre le chantier" : repair ? "Réparer" : editing ? "Modifier" : "Bâtir";
        final boolean cadeau = offerte && cost == 0 && !creative;
        final String price = cadeau ? "Offerte" : creative || resume ? "gratuit" : affordable ? Integer.toString(cost) : compact(money) + "/" + compact(cost);
        // No price before there is anything to price
        final boolean showPrice = points >= 2 && ordre == null && manque > 0;
        final boolean coin = showPrice && !cadeau;
        final int buildW = font.width(build) + 14 + (showPrice ? 10 + (coin ? 12 : 0) + font.width(price) : 0);
        final int bx = right - buildW;
        final boolean overBuild = Ui.inside(mouseX, mouseY, bx, y, buildW, buttonH);
        if (ready)
        {
            Ui.plate(graphics, bx, y, bx + buildW, y + buttonH, overBuild ? Palette.GREEN_HOVER : Palette.GREEN, Palette.EDGE, Palette.GREEN_LIGHT);
        }
        else if (ordre != null)
        {
            Ui.plate(graphics, bx, y, bx + buildW, y + buttonH, overBuild ? Palette.LEATHER_LIGHT : Palette.LEATHER, Palette.EDGE, Palette.LEATHER_LIGHT);
        }
        else
        {
            Ui.plate(graphics, bx, y, bx + buildW, y + buttonH, Palette.PAPER_DARK, Palette.EDGE, Palette.PAPER_DARK);
        }
        int cx = bx + 7;
        final int ty = y + (buttonH - 8) / 2;
        graphics.drawString(font, build, cx, ty, ready ? Palette.GREEN_TEXT : ordre != null ? Palette.GOLD_TEXT : Palette.MUTED, false);
        if (showPrice)
        {
            cx += font.width(build) + 10;
            if (coin)
            {
                Ui.coin(graphics, cx, ty - 1, 10);
                cx += 12;
            }
            // Red for the one figure that is short, nothing else
            graphics.drawString(font, price, cx, ty, ready ? Palette.GREEN_TEXT : affordable ? Palette.MUTED : Palette.RED, false);
        }
        fr.kodistan.interregne.client.dev.PlayDriver.seen(build, bx, y, buildW, buttonH, ready || ordre != null);
        buttons.add(new Button(bx, y, buildW, buttonH, ready ? () -> {
            if (!clicRetenu(clicX, clicY))
            {
                build();
            }
        } : ordre != null ? geste : () -> { }));
        Anchors.mark(Anchors.WALL_PLAN_BUILD, bx, y, buildW, buttonH);
        pretTuto = ready;
        verbe = upgrade ? "Améliorer" : build;
        right = bx - 6;

        final String quit = "Quitter";
        final int quitW = font.width(quit) + 16;
        final int qx = right - quitW;
        Ui.button(graphics, font, qx, y, quitW, buttonH, quit, Ui.ButtonStyle.SECONDARY, true, Ui.inside(mouseX, mouseY, qx, y, quitW, buttonH));
        buttons.add(new Button(qx, y, quitW, buttonH, this::onClose));
        right = qx - 6;

        if (existing != null && !building() && levelNumber < WallLevels.MAX)
        {
            final String label = upgrade ? "◀ Retouche" : "Améliorer…";
            final int upW = font.width(label) + 16;
            final int ux = right - upW;
            if (upgrade)
            {
                Ui.plate(graphics, ux, y, ux + upW, y + buttonH, Palette.LEATHER, Palette.EDGE, Palette.LEATHER_LIGHT);
                graphics.drawCenteredString(font, label, ux + upW / 2, y + (buttonH - 8) / 2, Palette.GOLD_TEXT);
            }
            else
            {
                Ui.button(graphics, font, ux, y, upW, buttonH, label, Ui.ButtonStyle.SECONDARY, true, Ui.inside(mouseX, mouseY, ux, y, upW, buttonH));
            }
            buttons.add(new Button(ux, y, upW, buttonH, () -> setUpgrade(!upgrade)));
            right = ux - 6;
        }

        if (!trace.isEmpty() && !building() && !upgrade)
        {
            final String clear = "Effacer";
            final int clearW = font.width(clear) + 16;
            final int ex = right - clearW;
            // Nothing is lost while nothing is built: the danger style waits for a wall that stands
            Ui.button(graphics, font, ex, y, clearW, buttonH, clear, existing == null ? Ui.ButtonStyle.SECONDARY : Ui.ButtonStyle.DANGER, true,
              Ui.inside(mouseX, mouseY, ex, y, clearW, buttonH));
            buttons.add(new Button(ex, y, clearW, buttonH, () -> {
                if (!clicRetenu(clicX, clicY))
                {
                    toutEffacer();
                }
            }));
        }
        else if (existing == null && trace.isEmpty() && !building())
        {
            // A first trace offered ready-made: round every building, inside the limit. Touched up or wiped like any other
            final String around = "Entourer ma ville";
            final int aroundW = font.width(around) + 16;
            final int ax = right - aroundW;
            Ui.button(graphics, font, ax, y, aroundW, buttonH, around, Ui.ButtonStyle.PRIMARY, true, Ui.inside(mouseX, mouseY, ax, y, aroundW, buttonH));
            buttons.add(new Button(ax, y, aroundW, buttonH, this::entourer));
        }

        if (plaque)
        {
            // Just above the main button, in ink; beside the panel when the panel comes down that far
            final List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(ecrit), Math.min(232, width - 2 * PAD) - 19);
            final int rh = 8 + lines.size() * 10;
            final int top = y - 4 - rh;
            final int left = top < panelY1 + 4 ? panelX1 + 6 : PAD;
            final List<net.minecraft.util.FormattedCharSequence> fitted = font.split(Component.literal(ecrit), Math.max(60, Math.min(232, width - PAD - left) - 19));
            int textW = 0;
            for (final net.minecraft.util.FormattedCharSequence line : fitted)
            {
                textW = Math.max(textW, font.width(line));
            }
            final int rw = textW + 19;
            final int fh = 8 + fitted.size() * 10;
            final int rx = width - PAD - rw;
            final int ry = y - 4 - fh;
            // Like the instruction: folded away while the mouse is under it, so it never hides ground one clicks
            if (!Ui.inside(mouseX, mouseY, rx - 3, ry - 3, rw + 6, fh + 6))
            {
                Ui.plate(graphics, rx, ry, rx + rw, ry + fh, Palette.PAPER_LIGHT, Palette.EDGE, Palette.PAPER_LIGHT);
                graphics.fill(rx + 2, ry + 2, rx + 5, ry + fh - 2, Palette.AMBER);
                for (int i = 0; i < fitted.size(); i++)
                {
                    graphics.drawString(font, fitted.get(i), rx + 11, ry + 5 + i * 10, Palette.INK, false);
                }
            }
        }

        if (overBuild && ready && cost > 0)
        {
            final String paye = "Payé avec le Trésor d'abord, puis les couronnes sur toi. Durée : " + seconds() + " s.";
            final String tip = repair ? "Repose les blocs qui manquent. " + paye : paye;
            graphics.renderTooltip(font, font.split(Component.literal(tip), 200), mouseX, mouseY);
        }
        return raison;
    }

    /** How a tower is moved, said wherever a reason asks for it. */
    private static final String DEPLACER = "Clique une tour, puis sa nouvelle place";
    private static final String PAS_FINI = "Tracé pas fini : reclique la dernière tour, ou clique « Finir le tracé ».";
    private static final String SANS_PORTE = "Il manque une porte : va à l'étape 2, puis clique un pan droit.";
    /** Fewer than two towers: nothing to build yet. Never written (the instruction under the thread says it), but keeps the button grey. */
    private static final String DEUX_TOURS = "Pose d'abord deux tours.";
    /** The server has not said yet whether the wall misses anything: a moment, never written. */
    private static final String ETAT_INCONNU = "Un instant.";
    /** At step 2 the instruction under the thread already says where to click: the reason only names what is missing. */
    private static final String SANS_PORTE_ICI = "Une muraille fermée a besoin d'une porte.";
    /** The same with a road's gate standing there in plain sight: why that one does not do. */
    private static final String SANS_LA_SIENNE = "Ajoute ta porte, en plus de celle de la route.";
    private static final String AUCUN_PAN = "Aucun pan assez long pour une porte";

    /** What a stretch for a gate must keep away from: what refuses it on this trace. */
    private String ecartDesPans()
    {
        final boolean[] refus = pansRefuses;
        return !refus[0] ? "à l'écart des bâtiments" : refus[1] ? "à l'écart des bâtiments et de la limite de ta ville" : "à l'écart de la limite de ta ville";
    }

    /**
     * Blocks between two towers for a gate to fit between them: the two half towers and the gatehouse.
     */
    private int panPourPorte()
    {
        return level.towerSize() + 2 * WallLayout.GATE_HALF + 1;
    }

    /**
     * The step the player is at: 1 tracing (or touching the trace up), 2 placing gates, 3 ready to build.
     */
    private int pas()
    {
        return !trace.done() ? 1 : gateMode ? 2 : retouche ? 1 : 3;
    }

    private void allerAuPas(final int pas)
    {
        if (!trace.done())
        {
            return;
        }
        selected = -1;
        gateMode = pas == 2;
        retouche = pas == 1;
        retoucheVoulue = retouche;
    }

    /**
     * The step the thread shows: a tower moved from step 3 opens the trace again, but once it is let go the wall is as ready
     * to build as before.
     */
    private int pasAffiche()
    {
        final int pas = pas();
        return pas == 1 && trace.done() && !retoucheVoulue && selected < 0 && !gesteEnCours() && !porteManque() ? 3 : pas;
    }

    // --- Undo ---

    private Plan plan()
    {
        return new Plan(trace.etat(), List.copyOf(gates));
    }

    /** Just before a gesture that changes the drawing. */
    private void noter()
    {
        crans.push(plan());
        historique.noter(plan());
    }

    /** A tower or a gate is held under the left button: nothing else may touch the drawing meanwhile. */
    private boolean gesteEnCours()
    {
        return pressed >= 0 || dragging >= 0 || heldGate != null;
    }

    private void lacherGestes()
    {
        dragging = -1;
        pressed = -1;
        selected = -1;
        heldGate = null;
        gatesAvant = null;
        rightDown = false;
        visee = null;
    }

    private void annuler(final boolean retablir)
    {
        final Plan autre = gesteEnCours() ? null : retablir ? historique.retablir(plan()) : historique.annuler(plan());
        if (autre == null)
        {
            return;
        }
        if (crans.contains(autre))
        {
            // Back to one of his steps, whichever of the keys brought it
            while (!crans.pop().equals(autre))
            {
            }
        }
        else
        {
            crans.push(plan());
        }
        revenirA(autre);
    }

    /** Another state of the drawing, and the step that goes with it. */
    private void revenirA(final Plan autre)
    {
        final boolean fini = trace.done();
        final boolean manquait = porteManque();
        reprendre(autre);
        if (!trace.done())
        {
            gateMode = false;
            retouche = false;
        }
        else if (porteManque() != manquait || !fini)
        {
            // As when he does it by hand: the wall waits for its gate at step 2, and goes on to step 3 once it has it
            allerAuPas(porteManque() ? 2 : 3);
        }
    }

    /** Puts a drawing back as it was, the gestures under way dropped: the end of its trace is not a new one. */
    private void reprendre(final Plan plan)
    {
        lacherGestes();
        trace.reprendre(plan.trace());
        gates.clear();
        gates.addAll(plan.gates());
        wasDone = trace.done();
        reposeVersion = trace.version();
        reposeTrace = trace.etat();
    }

    private void toutEffacer()
    {
        noter();
        trace.clear();
        gates.clear();
        lacherGestes();
    }

    /** Escape, one notch: false when there is nothing left but to leave. */
    private boolean reculer()
    {
        if (gesteEnCours())
        {
            return true;
        }
        if (selected >= 0)
        {
            selected = -1;
            return true;
        }
        if (building())
        {
            return false;
        }
        if (pas() > 1)
        {
            allerAuPas(pas() - 1);
            return true;
        }
        if (existing == null && !trace.isEmpty())
        {
            toutEffacer();
            return true;
        }
        return false;
    }

    /**
     * Right click ({@link ClicDroit}): on a finished trace, the tower or the gate under the mouse; else the chosen tower is let
     * go of; else the last step (a gate, the end of the trace, a tower) goes; else the catalogue. A standing wall keeps its own
     * steps: only what the player changed since goes back. A road's gate is not the player's to take off.
     */
    private void clicDroit(final double mouseX, final double mouseY)
    {
        if (!building() && trace.done() && viser(mouseX, mouseY))
        {
            return;
        }
        if (!building() && selected >= 0)
        {
            selected = -1;
            return;
        }
        final Plan ici = plan();
        while (!crans.isEmpty() && crans.peek().equals(ici))
        {
            crans.pop();
        }
        switch (ClicDroit.muraille(gesteEnCours(), building(), existing == null ? !trace.isEmpty() : !crans.isEmpty()))
        {
            case RETIRER ->
            {
                if (existing != null)
                {
                    historique.noter(ici);
                    revenirA(crans.pop());
                }
                else
                {
                    retirerLaDerniere();
                }
            }
            case CATALOGUE -> ouvrirCatalogue();
            default ->
            {
            }
        }
    }

    /** Takes off the tower or the gate the mouse is on; false when it is on neither. */
    private boolean viser(final double mouseX, final double mouseY)
    {
        final int tour = towerAt(mouseX, mouseY);
        if (tour < 0)
        {
            final WallTrace.Point sol = WallPlanner.pick(mouseX / width, mouseY / height);
            final WallLayout.Gate visee = sol == null ? null : committed().gateAt(sol);
            final WallTrace.Point porte = sol == null ? null : visee == null ? gateNear(sol) : new WallTrace.Point(visee.x(), visee.z());
            if (porte != null)
            {
                if (gates.contains(porte))
                {
                    noter();
                    gates.remove(porte);
                    selected = -1;
                    attendreLaPorte();
                }
                return true;
            }
            return false;
        }
        noter();
        trace.remove(tour);
        garderLesPortes();
        return true;
    }

    private void retirerLaDerniere()
    {
        noter();
        if (trace.done() && !gates.isEmpty())
        {
            gates.removeLast();
            attendreLaPorte();
        }
        else
        {
            trace.undo();
        }
        garderLesPortes();
    }

    /** A trace no longer finished only keeps the gates that still stand on it. */
    private void garderLesPortes()
    {
        if (!trace.done())
        {
            final List<WallTrace.Point> gardees = WallLayout.portesGardees(trace.points(), existing == null, List.copyOf(gates), level, WallPlanner::probe, this::inColony);
            gates.clear();
            gates.addAll(gardees);
        }
        selected = -1;
        visee = null;
    }

    private void attendreLaPorte()
    {
        if (porteManque())
        {
            allerAuPas(2);
        }
    }

    /**
     * The thread of three steps, top centre, in place of the old « Portes ✔ » switch: the current step in gold, the done
     * ones ticked, each one a click away once the trace is finished. Returns its bottom (top when a site hides it).
     */
    private int renderFil(final GuiGraphics graphics, final int mouseX, final int mouseY, final int barBottom)
    {
        final int top = barBottom > 0 ? barBottom + 4 : PAD;
        if (building())
        {
            return barBottom;
        }
        final String[] names = {"Trace", "Pose une porte", upgrade ? "Améliore" : "Bâtis"};
        final boolean done = trace.done();
        final boolean[] fait = {done, done && gateCount() > 0 && !porteManque(), false};
        final int pas = pasAffiche();
        final int left = panelX1 + 6;
        final int room = Math.max(60, width - PAD - left);
        final int h = Ui.BUTTON_H + 2;
        final String[] marks = new String[3];
        final int[] widths = new int[3];
        boolean compact = false;
        for (int attempt = 0; attempt < 2; attempt++)
        {
            int total = 0;
            for (int i = 0; i < 3; i++)
            {
                marks[i] = fait[i] && pas != i + 1 ? "✔" : Integer.toString(i + 1);
                // When the room is short, only the current step keeps its name
                final boolean named = !compact || pas == i + 1;
                widths[i] = 5 + font.width(marks[i]) + (named ? 3 + font.width(names[i]) : 0) + 5;
                total += widths[i] - (i > 0 ? 1 : 0);
            }
            if (total <= room || compact)
            {
                int x = Math.max(left, Math.min((width - total) / 2, width - PAD - total));
                for (int i = 0; i < 3; i++)
                {
                    final boolean current = pas == i + 1;
                    final boolean clickable = done && !current;
                    final boolean over = clickable && Ui.inside(mouseX, mouseY, x, top, widths[i], h);
                    final boolean named = !compact || current;
                    if (current)
                    {
                        Ui.plate(graphics, x, top, x + widths[i], top + h, Palette.LEATHER, Palette.EDGE, Palette.LEATHER_LIGHT);
                    }
                    else
                    {
                        final int fill = over ? Palette.CARD_HOVER : clickable ? Palette.PAPER_LIGHT : translucent(Palette.PANEL);
                        Ui.plate(graphics, x, top, x + widths[i], top + h, fill, Palette.EDGE, fill);
                    }
                    final int ty = top + (h - 8) / 2;
                    graphics.drawString(font, marks[i], x + 5, ty, current ? Palette.GOLD_TEXT : fait[i] ? Palette.GREEN : Palette.MUTED, false);
                    if (named)
                    {
                        graphics.drawString(font, names[i], x + 5 + font.width(marks[i]) + 3, ty, current ? Palette.GOLD_TEXT : clickable ? Palette.INK : Palette.MUTED, false);
                    }
                    final int step = i + 1;
                    fr.kodistan.interregne.client.dev.PlayDriver.seen(step + " " + names[i], x, top, widths[i], h, clickable);
                    buttons.add(new Button(x, top, widths[i], h, () -> allerAuPas(step)));
                    x += widths[i] - 1;
                }
                break;
            }
            compact = true;
        }
        return top + h;
    }

    /**
     * The line under the thread: what to do right now, when the gesture is not guessed. Empty otherwise.
     */
    private String consigne()
    {
        if (building())
        {
            return "";
        }
        final int points = trace.points().size();
        if (selected >= 0)
        {
            return "Tour choisie : clique sa nouvelle place (Échap : la lâcher).";
        }
        if (!trace.done())
        {
            // The ghost in red through a building's room: said at once, with the building's name
            return points >= 1 && fautif != null ? "Le mur traverse la place " + fautif + ", en rouge : vise ailleurs, ou clic droit pour annuler."
                     : points == 0 ? "Clique au sol pour poser la première tour."
                     : points == 1 ? ""
                         : points == 2 ? "Reclique la dernière tour pour finir."
                             : "Reclique la première tour pour fermer.";
        }
        if (upgrade)
        {
            return "";
        }
        if (gateMode)
        {
            committed();
            return !gates.isEmpty() ? "Glisse une porte pour la déplacer, clic droit pour la retirer."
                     // The reason above the button says why and what to do: no second telling here
                     : pans.isEmpty() ? porteManque() ? "" : "Aucun pan droit assez long pour une porte."
                         : "Clique un pan doré.";
        }
        if (pasAffiche() == 1)
        {
            return "Clique une tour, puis sa nouvelle place (ou glisse-la).";
        }
        return "";
    }

    // --- What the tutorial reads (client/tutorial) ---

    /** The hint plate drawn this frame, {x, y, w, h}, or null. */
    @Nullable
    private int[] hintBox;
    /** « Bâtir » could be pressed at the last frame. */
    private boolean pretTuto;

    /**
     * What the planner draws over the map this frame (its panel, its buttons, the hint): the tutorial's bubble keeps off it.
     */
    public List<int[]> occupied()
    {
        final List<int[]> out = new ArrayList<>();
        out.add(new int[] {PAD, PAD, Math.max(1, panelX1 - PAD), Math.max(1, panelY1 - PAD)});
        for (final Button b : buttons)
        {
            out.add(new int[] {b.x, b.y, b.width, b.height});
        }
        if (hintBox != null)
        {
            out.add(hintBox);
        }
        return out;
    }

    /**
     * Where the trace stands, for the tutorial: {@code chantier} (a site rises), {@code points} (fewer than two points),
     * {@code finir} (to finish), {@code porte} (finished, its gate still to place), {@code pret} (« Bâtir » can be pressed), {@code autre}.
     */
    public String etapeTuto()
    {
        if (building())
        {
            return "chantier";
        }
        if (!trace.done())
        {
            return trace.points().size() < 2 ? "points" : "finir";
        }
        if (pretTuto)
        {
            return "pret";
        }
        return porteManque() ? "porte" : "autre";
    }

    private static String compact(final long amount)
    {
        return amount >= 10_000 ? amount / 1000 + "k" : Long.toString(amount);
    }

    private int seconds()
    {
        return layout == null ? 0 : fr.kodistan.interregne.walls.Walls.seconds(layout);
    }

    /**
     * Sends the trace to the server, which checks it again, charges it and starts the site.
     */
    private void build()
    {
        // The player's drawing and his own gates only: the server lets the roads through itself, as the preview did
        PacketDistributor.sendToServer(new WallBuildPayload(colony.getID(), WallTrace.flat(trace.points()), WallTrace.flat(gates), trace.closed(), target()));
        // During the course's step the planner closes on the game once the site has started (a refusal keeps it open,
        // ClientWalls.refus); otherwise it stays open: the player watches the site from above, and leaves when they like
        fr.kodistan.interregne.client.ui.FermetureEtape.armer(fr.kodistan.interregne.tutorial.Parcours.MURAILLE);
        sentAt = Util.getMillis();
        refusServeur = null;
        pretTuto = false;
        BROUILLONS.remove(cle());
    }

    /**
     * The chosen tower goes where its ghost stands: the drawing and the price on the screen are what « Bâtir » sends. False when
     * a gate lost its place on the way: the player sees it before anything leaves.
     */
    private boolean poserLaTour()
    {
        final List<WallTrace.Point> avant = List.copyOf(gates);
        if (candidate != null)
        {
            noter();
            trace.move(selected, candidate);
        }
        selected = -1;
        if (trace.version() != reposeVersion)
        {
            reposeVersion = trace.version();
            reposerPortes();
        }
        return gates.equals(avant) && !porteManque() && apercu(trace.points(), trace.closed()).blocked() == 0;
    }

    private boolean overUi(final double mouseX, final double mouseY)
    {
        if (mouseX < panelX1 && mouseY < panelY1)
        {
            return true;
        }
        for (final Button button : buttons)
        {
            if (Ui.inside(mouseX, mouseY, button.x, button.y, button.width, button.height))
            {
                return true;
            }
        }
        return false;
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button)
    {
        clicX = mouseX;
        clicY = mouseY;
        for (final Button b : buttons)
        {
            if (button == 0 && Ui.inside(mouseX, mouseY, b.x, b.y, b.width, b.height))
            {
                b.action.run();
                return true;
            }
        }
        if (overUi(mouseX, mouseY))
        {
            return true;
        }
        if (building())
        {
            if (button == 1)
            {
                rightDown = true;
                rightTravel = 0;
            }
            return true;
        }
        if (gateMode)
        {
            final WallTrace.Point at = WallPlanner.pick(mouseX / (double) width, mouseY / (double) height);
            final WallTrace.Point gate = button == 0 && at != null ? gateNear(at) : null;
            if (gate == null)
            {
                // Where the mouse is now, not where it was at the last frame
                sourisX = mouseX;
                sourisY = mouseY;
                aimGate(at);
            }
            if (gate != null)
            {
                noter();
                heldGate = gate;
                heldIndex = gates.indexOf(gate);
                heldTravel = 0;
                gates.remove(gate);
            }
            else if (button == 0 && gateSpot != null && !clicRetenu(mouseX, mouseY))
            {
                noter();
                gates.add(gateSpot);
                if (gates.size() == 1)
                {
                    // The one gate a wall needs is there: on to step 3
                    allerAuPas(3);
                }
            }
            else if (button == 0 && !pans.isEmpty() && !clicRetenu(mouseX, mouseY))
            {
                // The gold lines are drawn for the first gate only
                avis = committed().ownGates() >= WallLevels.MAX_GATES ? "Pas plus de " + WallLevels.MAX_GATES + " portes."
                         : gates.isEmpty() ? "Pas de porte ici : clique un pan doré." : "Pas de porte ici : clique un pan droit.";
                avisKey = shapeKey();
            }
            else if (button == 1)
            {
                rightDown = true;
                rightTravel = 0;
            }
            return true;
        }
        // Where the mouse is now, not where it was at the last frame
        aim((int) mouseX, (int) mouseY);
        final int over = button == 0 ? towerAt(mouseX, mouseY) : -1;
        if (over >= 0)
        {
            // A tower is held: a drag moves it, a plain click (see mouseReleased) chooses it or ends the trace on it.
            // At step 3 this is how the trace is touched up: no trip to step 1 first
            if (trace.done() && !retouche)
            {
                retouche = true;
            }
            pressed = over;
            pressTravel = 0;
            return true;
        }
        if (button == 0 && selected >= 0)
        {
            // The chosen tower goes where the click is (where its ghost stands)
            if (candidate != null)
            {
                noter();
                trace.move(selected, candidate);
            }
            selected = -1;
            return true;
        }
        if (button == 0 && trace.done() && !retouche)
        {
            // Step 3 reads the trace over: the ground takes no click there
            return true;
        }
        if (button == 0 && trace.done())
        {
            final WallTrace.Point at = WallPlanner.pick(mouseX / (double) width, mouseY / (double) height);
            final long now = Util.getMillis();
            if (at != null && lastClickAt != null && now - lastClick < 400 && at.distanceSq(lastClickAt) <= 4)
            {
                insertTower(at);
                lastClick = 0;
                lastClickAt = null;
            }
            else
            {
                lastClick = now;
                lastClickAt = at;
            }
            return true;
        }
        if (button == 0 && candidate != null)
        {
            noter();
            if (closing)
            {
                trace.close();
            }
            else if (finishing)
            {
                trace.finish();
            }
            else
            {
                visee = WallPlanner.pick(mouseX / (double) width, mouseY / (double) height);
                final String ecart = ecartDuClic(visee, candidate);
                trace.add(candidate);
                if (ecart != null)
                {
                    avis = ecart;
                    avisKey = shapeKey();
                }
            }
            return true;
        }
        if (button == 1)
        {
            rightDown = true;
            rightTravel = 0;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY)
    {
        if (button == 1 || button == 2)
        {
            rightTravel += Math.abs(dragX) + Math.abs(dragY);
            if (button == 2 || rightTravel > DRAG_SLOP)
            {
                OrientationVue.tourner(dragX * 0.5, dragY * 0.4);
            }
            return true;
        }
        if (button == 0 && heldGate != null)
        {
            // The held gate follows the mouse as it moves: aimed only at each frame, it was set down where it was taken
            // and the ghost under the mouse read as a second gate to pay (naif-3, 121)
            heldTravel += Math.abs(dragX) + Math.abs(dragY);
            aimGate(WallPlanner.pick(mouseX / (double) width, mouseY / (double) height));
            return true;
        }
        if (button == 0 && pressed >= 0 && pressed < trace.points().size())
        {
            pressTravel += Math.abs(dragX) + Math.abs(dragY);
            if (dragging < 0 && pressTravel > DRAG_SLOP)
            {
                noter();
                dragging = pressed;
                selected = -1;
                gatesAvant = List.copyOf(gates);
            }
            if (dragging >= 0)
            {
                // The tower follows the mouse as it moves, not at the next frame
                final WallTrace.Point at = WallPlanner.pick(mouseX / (double) width, mouseY / (double) height);
                survol = at;
                if (at != null)
                {
                    trace.move(dragging, aimantTour(dragging, at, hasShiftDown()));
                    if (trace.done() && trace.version() != reposeVersion)
                    {
                        reposeVersion = trace.version();
                        reposerPortes();
                    }
                }
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button)
    {
        if (button == 0 && dragging >= 0)
        {
            dragging = -1;
            pressed = -1;
            if (trace.done())
            {
                // The gates settle where the trace now leaves them; one with no place left is taken off, with a word
                reposerPortes();
            }
            gatesAvant = null;
            return true;
        }
        if (button == 0 && pressed >= 0)
        {
            // A plain click on a tower: it ends the trace on its last tower, closes it on its first, chooses any other
            final int index = pressed;
            final int count = trace.points().size();
            pressed = -1;
            clicX = mouseX;
            clicY = mouseY;
            if (!trace.done() && selected < 0 && index == count - 1 && count >= 2)
            {
                noter();
                trace.finish();
            }
            else if (!trace.done() && selected < 0 && index == 0 && count >= 3)
            {
                noter();
                trace.close();
            }
            else
            {
                selected = selected == index ? -1 : index;
            }
            return true;
        }
        if (button == 0 && heldGate != null)
        {
            // Set down where it now snaps, or back where it was. In its own place among the gates: the first is the free one
            aimGate(WallPlanner.pick(mouseX / (double) width, mouseY / (double) height));
            gates.add(Math.min(heldIndex, gates.size()), gateSpot != null && heldTravel > DRAG_SLOP ? gateSpot : heldGate);
            heldGate = null;
            return true;
        }
        if (button == 1 || button == 2)
        {
            OrientationVue.garder();
        }
        if (button == 1 && rightDown)
        {
            rightDown = false;
            // The panels as they are now: the button may come up over one that opened meanwhile
            if (rightTravel <= DRAG_SLOP && !gesteEnCours() && !overUi(mouseX, mouseY))
            {
                clicDroit(mouseX, mouseY);
            }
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
        final GestesVue.Appui appui = touches.appui(keyCode, scanCode, modifiers);
        if (appui != GestesVue.Appui.AUTRE)
        {
            if (appui != GestesVue.Appui.TENUE && !building())
            {
                annuler(appui == GestesVue.Appui.RETABLIR);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && reculer())
        {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB)
        {
            if (!gesteEnCours())
            {
                ouvrirCatalogue();
            }
            return true;
        }
        final int pas = keyCode >= GLFW.GLFW_KEY_KP_1 ? keyCode - GLFW.GLFW_KEY_KP_0 : keyCode - GLFW.GLFW_KEY_0;
        if (pas >= 1 && pas <= 3)
        {
            if (!building() && !gesteEnCours())
            {
                allerAuPas(pas);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
        {
            if (pretTuto && !building() && !gesteEnCours())
            {
                if (selected < 0 || poserLaTour())
                {
                    build();
                }
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(final int keyCode, final int scanCode, final int modifiers)
    {
        touches.relacher(keyCode);
        return super.keyReleased(keyCode, scanCode, modifiers);
    }
}
