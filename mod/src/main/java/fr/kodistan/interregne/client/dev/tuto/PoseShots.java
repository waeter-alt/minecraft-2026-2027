package fr.kodistan.interregne.client.dev.tuto;

import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.blocks.CropChoiceScreen;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.dev.SimulatedMouse;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.client.dev.UiScenarios.Expect;
import fr.kodistan.interregne.client.dev.UiScenarios.Setup;
import fr.kodistan.interregne.client.dev.UiScenarios.Tuto;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.tutorial.Guides;
import fr.kodistan.interregne.client.tutorial.Overlay;
import fr.kodistan.interregne.client.tutorial.Signals;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.colony.UniqueHuts;
import fr.kodistan.interregne.network.TutorialSyncPayload;
import fr.kodistan.interregne.tutorial.FirstOpen;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * UiShot {@code tuto} targets of task E1 (chantier tutoriel-1b): the catalogue and the build mode. Only E1 writes here.
 * <ul>
 * <li>{@code tuto:catalogue:visite-*}: the catalogue's sections the first time (STYLE, categories, list, description,
 * price, Placer), opened with nothing chosen;</li>
 * <li>{@code tuto:catalogue:pose-*}: the course's actions at the Bûcheron's step (or the first building the colony lacks):
 * category, card, description lit, Placer. The log says {@code sélection: aucune} at the opening and after the category
 * click (Duncan's point 12);</li>
 * <li>{@code tuto:catalogue:habitation}: the habitations' step, nothing chosen at the opening;</li>
 * <li>{@code tuto:construction:visite-*}: the build mode presented the first time (view, shortcuts, ghost, dock);</li>
 * <li>{@code tuto:pose:unique}: the course done, a unique building the colony lacks really placed (Valider sent to the
 * server): the screen must be closed 3 s later ({@code [none]});</li>
 * <li>{@code tuto:pose:ferme}: the Ferme's step, a farm really placed: the crop choice must still be open 3 s after
 * Valider ({@code [CropChoiceScreen]});</li>
 * <li>{@code tuto:pose:habitation}: the habitations' step, one really placed: the mode still open 3 s after Valider,
 * then the catalogue reopened with nothing chosen (the 2nd habitation).</li>
 * </ul>
 * The {@code pose} targets change the world (real sites, the player teleported onto a free spot of the colony, the town
 * hall raised when the unique building left asks it): run them on a copy of the test world, at one size. Every line of
 * proof goes to {@code latest.log}, prefixed by {@code PoseShots}.
 */
public final class PoseShots
{
    /** When the {@code pose} target sent « Valider », for its report. */
    private static long validAt;
    private static boolean sent;

    private PoseShots()
    {
    }

    public static void add(final UiScenarios.TutoTargets targets)
    {
        final Minecraft mc = Minecraft.getInstance();
        final IColonyView colony = targets.colony();
        final Set<String> present = types(colony);

        // --- The catalogue's sections, first time (CATALOGUE unseen), at a placing step: opened with nothing chosen ---
        final Parcours.Etape step = buildingStep(present);
        final String building = step.building();
        final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(building));
        final Runnable catalogue = () -> CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FUNDAMENTALS);
        final Supplier<TutorialSyncPayload> visit = unseen(UiScenarios.at(colony, step.id(), false), FirstOpen.CATALOGUE);
        final String[][] sections = {
          {"visite-style", Anchors.CATALOGUE_STYLE}, {"visite-categories", Anchors.CATALOGUE_CATEGORIES}, {"visite-liste", Anchors.CATALOGUE_LIST},
          {"visite-description", Anchors.CATALOGUE_DESCRIPTION}, {"visite-prix", Anchors.CATALOGUE_PRICE}, {"visite-placer", Anchors.CATALOGUE_PLACE}};
        for (final String[] section : sections)
        {
            targets.add("catalogue", section[0], 60, catalogue, new Tuto(visit, explained(section[1]), section[1], List.of(log("ouverture " + section[0])),
              Expect.SPOT, null, false));
        }

        // --- The course's actions at the Bûcheron's step: nothing chosen at the opening, nor after the category click ---
        final Supplier<TutorialSyncPayload> atStep = UiScenarios.at(colony, step.id(), false);
        InterregneMod.LOGGER.info("PoseShots : étape des cibles pose-* : {} ({}), {}", step.id(), building,
          present.contains(building) ? "déjà dans la colonie : aucun guide attendu" : "absent de la colonie");
        targets.add("catalogue", "pose-categorie", 60, catalogue,
          new Tuto(atStep, UiScenarios.lit(Anchors.category(need.name())), "catégorie " + need.name(), List.of(log("ouverture, étape " + step.id())),
            Expect.SPOT, null, false));
        targets.add("catalogue", "pose-carte", 60, catalogue,
          new Tuto(atStep, UiScenarios.lit(Anchors.card(building)), "carte " + building, List.of(log("ouverture, étape " + step.id()),
            new Setup(12, () -> click(Anchors.category(need.name()))), log("après le clic sur la catégorie " + need.name())), Expect.SPOT, null, false));
        targets.add("catalogue", "pose-description", 60, catalogue,
          new Tuto(atStep, explained(Anchors.CATALOGUE_DESCRIPTION), "description de " + building, List.of(), Expect.SPOT, null, false));
        targets.add("catalogue", "pose-placer", 60, catalogue,
          new Tuto(atStep, UiScenarios.lit(Anchors.CATALOGUE_PLACE), "Placer", List.of(), Expect.SPOT, null, false));

        // --- The habitations' step (the 2nd when the colony has one): nothing chosen again ---
        final int houses = count(colony, "residence");
        InterregneMod.LOGGER.info("PoseShots : habitations déjà posées dans la colonie : {}", houses);
        targets.add("catalogue", "habitation", 60, catalogue,
          new Tuto(UiScenarios.at(colony, Parcours.RESIDENCE, false), UiScenarios.lit(Anchors.category(CatalogueIndex.Need.FUNDAMENTALS.name())),
            "catégorie Fondamentaux (habitation n° " + (houses + 1) + ")", List.of(log("ouverture, habitation n° " + (houses + 1))), Expect.SPOT, null, false));

        // --- The build mode presented the first time (CONSTRUCTION unseen), reached through the catalogue's actions ---
        final Supplier<TutorialSyncPayload> buildVisit = unseen(atStep, FirstOpen.CONSTRUCTION);
        targets.add("construction", "visite-vue", 60, catalogue,
          new Tuto(buildVisit, bubble("Le mode construction"), "vue d'en haut", List.of(), Expect.BUBBLE, null, false));
        targets.add("construction", "visite-raccourcis", 60, catalogue,
          new Tuto(buildVisit, explained(Anchors.BUILD_KEYS), "raccourcis", List.of(), Expect.SPOT, null, false));
        targets.add("construction", "visite-fantome", 60, catalogue,
          new Tuto(buildVisit, bubble("Le fantôme"), "fantôme et flèche verte", List.of(), Expect.BUBBLE, null, false));
        targets.add("construction", "visite-dock", 60, catalogue,
          new Tuto(buildVisit, explained(Anchors.BUILD_DOCK), "Reprendre / Valider", List.of(), Expect.SPOT, null, false));

        // --- Real placings, each on a spot of the colony still free when it runs (the player is teleported there first) ---
        // A unique building placed outside the course: the mode closes (Duncan's point 3)
        final String unique = absentUnique(present);
        if (unique != null)
        {
            final CatalogueIndex.Need uniqueNeed = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(unique));
            final List<Setup> place = new ArrayList<>(prepare(colony, "pose-unique : " + unique + ", hors parcours"));
            place.add(new Setup(30, () -> unlock(colony, BuildingUnlocks.levelOf(unique))));
            placing(place, unique, uniqueNeed);
            place.add(new Setup(2, () -> report("pose-unique : 3 s après Valider de " + unique)));
            targets.add("pose", "unique", 60, () -> CatalogueScreen.openForUiShot(mc.player.blockPosition(), uniqueNeed),
              new Tuto(courseDone(colony), null, "écran fermé après Valider", place, Expect.NONE, null, false));
        }
        else
        {
            InterregneMod.LOGGER.warn("PoseShots : la colonie a déjà tous les bâtiments uniques, pas de cible pose-unique");
        }

        // The Ferme's step: the crop choice replaces the mode, the deferred closing leaves it alone
        final List<Setup> farm = new ArrayList<>(prepare(colony, "pose-ferme : ferme " + (present.contains("farmer") ? "déjà dans la colonie (aucun guide)" : "absente")));
        placing(farm, "farmer", CatalogueIndex.Need.FOOD);
        farm.add(new Setup(2, () -> report("pose-ferme : après Valider de la ferme")));
        final boolean guided = !present.contains("farmer");
        targets.add("pose", "ferme", 60, () -> CatalogueScreen.openForUiShot(mc.player.blockPosition(), CatalogueIndex.Need.FOOD),
          new Tuto(UiScenarios.at(colony, Parcours.FERME, false), guided ? UiScenarios.lit(Anchors.FARM_CROP) : null, "choix de culture 3 s après Valider", farm,
            guided ? Expect.SPOT : Expect.NONE, "envoie le choix de culture au serveur", false));

        // The habitations' step: one placed for real, the mode stays open (point 10); reopened, nothing chosen again
        final List<Setup> house = new ArrayList<>(prepare(colony, "pose-habitation : habitation n° " + (houses + 1)));
        placing(house, "residence", CatalogueIndex.Need.FUNDAMENTALS);
        house.add(new Setup(2, () -> report("pose-habitation : 3 s après Valider")));
        house.add(new Setup(20, () -> mc.setScreen(null)));
        house.add(new Setup(70, catalogue));
        house.add(new Setup(2, () -> report("pose-habitation : catalogue rouvert, habitations posées " + count(colony, "residence"))));
        targets.add("pose", "habitation", 60, catalogue,
          new Tuto(UiScenarios.at(colony, Parcours.RESIDENCE, false), UiScenarios.lit(Anchors.category(CatalogueIndex.Need.FUNDAMENTALS.name())),
            "catégorie Fondamentaux, catalogue rouvert", house, Expect.SPOT, null, false));
    }

    /** Resets the order sent, logs, and teleports the player onto the free spot. */
    private static List<Setup> prepare(final IColonyView colony, final String what)
    {
        final List<Setup> setups = new ArrayList<>();
        setups.add(new Setup(2, () -> {
            sent = false;
            validAt = 0;
        }));
        setups.add(log(what));
        setups.add(new Setup(30, () -> {
            final int[] spot = freeSpot(colony);
            InterregneMod.LOGGER.info("PoseShots : place libre : {}", spot == null ? "aucune" : spot[0] + " " + spot[1] + " " + spot[2]);
            if (spot != null)
            {
                Minecraft.getInstance().player.connection.sendCommand("tp @s " + spot[0] + " " + spot[1] + " " + spot[2]);
            }
        }));
        return setups;
    }

    /** As many moves as a placing takes (category, card, description, Placer, ground, Valider), then 3 s. */
    private static void placing(final List<Setup> setups, final String building, final CatalogueIndex.Need need)
    {
        for (int i = 0; i < 14; i++)
        {
            setups.add(new Setup(12, () -> step(building, need)));
        }
        setups.add(new Setup(60, () -> {
        }));
    }

    /**
     * Dev only, on a copy of the test world: the town hall raised to this level on the server, so a unique building the
     * colony lacks may be placed (the relais commercial asks level 2).
     */
    private static void unlock(final IColonyView colony, final int level)
    {
        final var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || colony.getTownHall() == null || colony.getTownHall().getBuildingLevel() >= level)
        {
            return;
        }
        server.execute(() -> {
            final var real = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(colony.getID(), server.overworld());
            final var townHall = real == null ? null : real.getBuildingManager().getTownHall();
            if (townHall != null && townHall.getBuildingLevel() < level)
            {
                townHall.setBuildingLevel(level);
                InterregneMod.LOGGER.info("PoseShots : hôtel de ville relevé au niveau {} (copie de monde de test)", level);
            }
        });
    }

    /**
     * A spot of the colony with room for a building: inside its claim on every side, away from every hut. {x, y, z}, or
     * null.
     */
    @Nullable
    private static int[] freeSpot(final IColonyView colony)
    {
        final var level = Minecraft.getInstance().level;
        if (level == null)
        {
            return null;
        }
        final net.minecraft.core.BlockPos centre = colony.getCenter();
        final List<net.minecraft.core.BlockPos> huts = new ArrayList<>();
        for (final IBuildingView view : colony.getBuildings())
        {
            huts.add(view.getPosition());
        }
        for (int r = 20; r <= 90; r += 5)
        {
            for (int a = 0; a < 360; a += 15)
            {
                final int x = centre.getX() + (int) Math.round(r * Math.cos(Math.toRadians(a)));
                final int z = centre.getZ() + (int) Math.round(r * Math.sin(Math.toRadians(a)));
                boolean ok = true;
                for (final net.minecraft.core.BlockPos hut : huts)
                {
                    ok &= Math.abs(hut.getX() - x) > 26 || Math.abs(hut.getZ() - z) > 26;
                }
                for (int dx = -16; ok && dx <= 16; dx += 8)
                {
                    for (int dz = -16; ok && dz <= 16; dz += 8)
                    {
                        ok = colony.isCoordInColony(level, new net.minecraft.core.BlockPos(x + dx, centre.getY(), z + dz));
                    }
                }
                if (ok)
                {
                    final int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    return new int[] {x, Math.max(y, centre.getY()), z};
                }
            }
        }
        return null;
    }

    // --- States ---

    private static Supplier<TutorialSyncPayload> unseen(final Supplier<TutorialSyncPayload> base, final String firstOpenId)
    {
        return () -> {
            final TutorialSyncPayload p = base.get();
            final Set<String> vus = new HashSet<>(p.vus());
            vus.remove(firstOpenId);
            return new TutorialSyncPayload(p.colonyKey(), p.actif(), p.passe(), p.objectifs(), p.visites(), vus, p.accelerated(), p.caisses());
        };
    }

    /** The course done, every first-open walk seen: the catalogue as outside the tutorial. */
    private static Supplier<TutorialSyncPayload> courseDone(final IColonyView colony)
    {
        return UiScenarios.firstOpen(colony, "-");
    }

    /** The Bûcheron's step, or the first placing step whose building the colony lacks (its guide then shows). */
    private static Parcours.Etape buildingStep(final Set<String> present)
    {
        final Parcours.Etape bucheron = Parcours.byId(Parcours.BUCHERON);
        if (!present.contains(bucheron.building()))
        {
            return bucheron;
        }
        for (final Parcours.Etape etape : Parcours.steps(Parcours.Chapitre.COLONIE))
        {
            if (etape.kind() == Parcours.Kind.BUILDING && etape.building() != null && etape.level() <= 1 && !"townhall".equals(etape.building())
                  && !present.contains(etape.building()))
            {
                return etape;
            }
        }
        return bucheron;
    }

    @Nullable
    private static String absentUnique(final Set<String> present)
    {
        for (final String id : List.of("warehouse", "depot_regional", "banque_regionale", "relais_commercial", "barracks"))
        {
            if (UniqueHuts.isUnique(id) && !present.contains(id))
            {
                return id;
            }
        }
        return null;
    }

    private static Set<String> types(final IColonyView colony)
    {
        final Set<String> out = new HashSet<>();
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() != null)
            {
                out.add(view.getBuildingType().getRegistryName().getPath());
            }
        }
        return out;
    }

    private static int count(final IColonyView colony, final String type)
    {
        int n = 0;
        for (final IBuildingView view : colony.getBuildings())
        {
            if (view.getBuildingType() != null && type.equals(view.getBuildingType().getRegistryName().getPath()))
            {
                n++;
            }
        }
        return n;
    }

    // --- Goals ---

    /** An explanation lighting this anchor. */
    private static Predicate<Guides.Shown> explained(final String anchor)
    {
        return s -> s.explain() && anchor.equals(s.anchor());
    }

    /** A bubble without target whose text starts so. */
    private static Predicate<Guides.Shown> bubble(final String start)
    {
        return s -> s.anchor() == null && s.text().startsWith(start);
    }

    // --- Actions, as a player's ---

    private static Setup log(final String when)
    {
        return new Setup(4, () -> report(when));
    }

    /** One line of proof in the log: the screen, the catalogue's choice and whether it waits for a category. */
    private static void report(final String when)
    {
        final Screen screen = Minecraft.getInstance().screen;
        final StringBuilder line = new StringBuilder("PoseShots ").append(when).append(" : écran ")
          .append(screen == null ? "aucun" : screen.getClass().getSimpleName());
        if (screen instanceof CatalogueScreen catalogue)
        {
            line.append(" ; sélection: ").append(catalogue.selectionForUiShot()).append(" ; catégorie ")
              .append(catalogue.freshForUiShot() ? "aucune" : String.valueOf(Signals.current(Signals.CATALOGUE_CATEGORY)));
        }
        if (validAt > 0 && sent)
        {
            line.append(" ; ").append(Util.getMillis() - validAt).append(" ms après Valider");
        }
        InterregneMod.LOGGER.info(line.toString());
    }

    private static void click(final String anchor)
    {
        final Screen screen = Minecraft.getInstance().screen;
        final Anchors.Rect rect = Anchors.get(anchor);
        if (screen == null || rect == null)
        {
            InterregneMod.LOGGER.warn("PoseShots : cible {} absente sur {}", anchor, screen == null ? "aucun écran" : screen.getClass().getSimpleName());
            return;
        }
        if (rect.hidden() != 0)
        {
            // « Fais défiler » : the wheel brings it into its column, the click comes at the next move
            screen.mouseScrolled(rect.centerX(), rect.y(), 0, rect.hidden() > 0 ? -1 : 1);
            return;
        }
        SimulatedMouse.click(screen, rect.centerX(), rect.centerY());
    }

    /** « Clique sur le sol » : the middle of the view is ground. */
    private static void ground()
    {
        if (Minecraft.getInstance().screen instanceof BuildModeScreen screen && !BuildMode.placed())
        {
            SimulatedMouse.click(screen, screen.width / 2.0, screen.height / 2.0);
        }
    }

    private static void valider()
    {
        if (Minecraft.getInstance().screen instanceof BuildModeScreen && BuildMode.placed() && !sent)
        {
            click(Anchors.BUILD_CONFIRM);
            validAt = Util.getMillis();
            sent = true;
            InterregneMod.LOGGER.info("PoseShots : Valider envoyé");
        }
    }

    /**
     * One move toward « Valider » for this building, as a player: the guide's lit target or its « Suivant » when one
     * shows, else the plan (category, card, Placer, ground, Valider). Nothing once sent.
     */
    private static void step(final String building, final CatalogueIndex.Need need)
    {
        final Screen screen = Minecraft.getInstance().screen;
        if (sent || screen == null || screen instanceof CropChoiceScreen)
        {
            return;
        }
        final Guides.Shown shown = Guides.shown(screen);
        if (shown != null && shown.explain())
        {
            final var next = Overlay.lastFrame(screen).next();
            if (next != null)
            {
                SimulatedMouse.click(screen, next.x() + next.width() / 2.0, next.y() + next.height() / 2.0);
                return;
            }
        }
        if (screen instanceof CatalogueScreen)
        {
            if (shown != null && shown.anchor() != null)
            {
                click(shown.anchor());
            }
            else if (building.equals(Signals.current(Signals.CATALOGUE_SELECT)))
            {
                click(Anchors.CATALOGUE_PLACE);
            }
            else if (Anchors.visible(Anchors.card(building)))
            {
                click(Anchors.card(building));
            }
            else if (Anchors.get(Anchors.card(building)) != null)
            {
                // Scrolled away: the wheel brings it into its column
                final Anchors.Rect rect = Anchors.get(Anchors.card(building));
                screen.mouseScrolled(rect.centerX(), rect.y(), 0, rect.hidden() > 0 ? -1 : 1);
            }
            else
            {
                click(Anchors.category(need.name()));
            }
            return;
        }
        if (screen instanceof BuildModeScreen)
        {
            if (!BuildMode.placed())
            {
                ground();
            }
            else
            {
                valider();
            }
        }
    }
}
