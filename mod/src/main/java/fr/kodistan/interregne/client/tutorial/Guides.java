package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.blocks.CropChoiceScreen;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.colony.BuildingUnlocks;
import fr.kodistan.interregne.tutorial.FirstOpen;
import fr.kodistan.interregne.tutorial.Parcours;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * What to show, screen by screen, to guide the player through his current step: the sub-steps of the course (« ouvre la
 * catégorie Fondamentaux », « choisis l'Entrepôt », « Placer », « Valider la construction »), the card on the HUD outside
 * screens, and where the arrows in the world point.
 * <p>
 * A sub-step is only help: it is done when the real state says so (the screen open, the catalogue's selection, the hub's
 * page, the build mode active…), never by a « Suivant » button. A reading sub-step (a price to look at) is done when the
 * mouse hovers its target, or after {@link #READ_MS}. The step itself is validated by the server alone.
 * <p>
 * The course goes before a first-open tutorial: a screen never has two guides at once. First-open guides are registered
 * by {@link #registerFirstOpen}; this class only runs them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Guides
{
    /** A reading sub-step is done after this long even without hovering its target. */
    public static final long READ_MS = 8000;
    /** After the build mode closes, how long before a missing site counts as a refused placement. */
    public static final long PLACE_WAIT_MS = 3000;
    /** How long the « pose refusée » line stays on the card. */
    public static final long REFUSED_SHOW_MS = 8000;
    /** The end message stays this long, then the last step is validated. */
    public static final long FIN_MS = 10000;

    /**
     * One sub-step of a guide.
     *
     * @param screen  the screen it shows on
     * @param anchor  the target lit on that screen ({@link Anchors}), or null for the bubble alone
     * @param text    what to do, short and practical
     * @param done    whether the real state says it is done
     * @param reading a reading sub-step: done by hovering its target, or after {@link #READ_MS}
     */
    public record GuideStep(Predicate<Screen> screen, @Nullable String anchor, String text, BooleanSupplier done, boolean reading)
    {
        public static GuideStep action(final Predicate<Screen> screen, @Nullable final String anchor, final String text, final BooleanSupplier done)
        {
            return new GuideStep(screen, anchor, text, done, false);
        }

        public static GuideStep reading(final Predicate<Screen> screen, final String anchor, final String text)
        {
            return new GuideStep(screen, anchor, text, () -> false, true);
        }
    }

    /**
     * A guide: its sub-steps in order, and what happens once they are all done.
     *
     * @param id       stable key: {@code parcours:<step>} or {@code premiere:<id>}
     * @param header   the bubble's first line (« Étape 3/15 », or the system's name)
     * @param steps    the sub-steps
     * @param onFinish called once when every sub-step is done (send a visit, mark a first-open tutorial seen)
     */
    public record Guide(String id, String header, List<GuideStep> steps, Runnable onFinish)
    {
    }

    /**
     * What the overlay draws on the open screen.
     *
     * @param anchor the target to light, or null
     * @param text   the bubble's text
     * @param header the bubble's first line
     */
    public record Shown(String guideId, int index, @Nullable String anchor, String text, String header, boolean reading)
    {
    }

    /**
     * The HUD card outside screens.
     *
     * @param status a second line on the site (« Chantier en cours… », pose refused), or null
     */
    public record Card(Parcours.Etape etape, String title, ItemStack icon, String action, @Nullable String status)
    {
    }

    private record FirstOpenGuide(String id, String title, Predicate<Screen> trigger, java.util.function.Supplier<List<GuideStep>> steps,
                                  BooleanSupplier keepAlive)
    {
    }

    private static final Map<String, FirstOpenGuide> FIRST_OPEN = new LinkedHashMap<>();

    /** When each reading sub-step was first shown ({@code guide#index}). */
    private static final Map<String, Long> readingSince = new HashMap<>();
    /** Reading sub-steps whose target was hovered. */
    private static final java.util.Set<String> hovered = new java.util.HashSet<>();
    private static final java.util.Set<String> finished = new java.util.HashSet<>();

    @Nullable
    private static String activeFirstOpen;
    private static boolean wasBuildMode;
    private static long leftBuildModeAt;
    @Nullable
    private static String leftBuildModeFor;
    private static long refusedAt;
    private static long finShownAt;

    private Guides()
    {
    }

    // --- Registry of first-open guides ---

    /**
     * Registers the first-open tutorial {@code id} ({@link FirstOpen}): it starts the first time a screen matching
     * {@code trigger} opens while the course has no guide there, and is marked seen once its sub-steps are done or the
     * player leaves (no screen of its sub-steps open, and {@code keepAlive} false: the catalogue's guide lives on in the
     * build mode).
     */
    public static void registerFirstOpen(final String id, final String title, final Predicate<Screen> trigger,
      final java.util.function.Supplier<List<GuideStep>> steps, final BooleanSupplier keepAlive)
    {
        FIRST_OPEN.put(id, new FirstOpenGuide(id, title, trigger, steps, keepAlive));
    }

    // --- State ---

    /**
     * The server's state changed: transient guide state of a step that is over is dropped.
     */
    static void onState()
    {
        final Parcours.Etape etape = ClientTutorial.current();
        final String prefix = etape == null ? "" : "parcours:" + etape.id();
        readingSince.keySet().removeIf(k -> k.startsWith("parcours:") && !k.startsWith(prefix + "#"));
        hovered.removeIf(k -> k.startsWith("parcours:") && !k.startsWith(prefix + "#"));
        finished.removeIf(k -> k.startsWith("parcours:") && !k.equals(prefix));
        if (etape == null || !Parcours.FIN.equals(etape.id()))
        {
            finShownAt = 0;
        }
    }

    static void reset()
    {
        readingSince.clear();
        hovered.clear();
        finished.clear();
        activeFirstOpen = null;
        wasBuildMode = false;
        leftBuildModeAt = 0;
        leftBuildModeFor = null;
        refusedAt = 0;
        finShownAt = 0;
    }

    /**
     * The overlay saw the mouse over the target of a reading sub-step.
     */
    static void hover(final Shown shown)
    {
        if (shown.reading())
        {
            hovered.add(shown.guideId() + "#" + shown.index());
        }
    }

    // --- The guide on the open screen ---

    /**
     * The sub-step to show on this screen, or null. Called by the overlay after the screen drew (its anchors are marked).
     */
    @Nullable
    public static Shown shown(final Screen screen)
    {
        if (!ClientTutorial.showing())
        {
            return null;
        }
        final Guide course = courseGuide();
        if (course != null)
        {
            final Shown shown = pick(course, screen);
            if (shown != null)
            {
                // The course guides these screens itself: their first-open tutorial never comes on top later
                if (screen instanceof CatalogueScreen || screen instanceof BuildModeScreen)
                {
                    ClientTutorial.markSeen(FirstOpen.CATALOGUE);
                }
                else if (screen instanceof ColonyHubScreen)
                {
                    ClientTutorial.markSeen(FirstOpen.HUB);
                }
                return shown;
            }
            if (screen instanceof ColonyHubScreen && course.id().equals("parcours:" + Parcours.HUB))
            {
                return null;
            }
        }
        final Guide first = firstOpenGuide(screen);
        return first == null ? null : pick(first, screen);
    }

    @Nullable
    private static Shown pick(final Guide guide, final Screen screen)
    {
        final List<GuideStep> steps = guide.steps();
        boolean all = true;
        for (int i = 0; i < steps.size(); i++)
        {
            final GuideStep step = steps.get(i);
            if (isDone(guide, i, step))
            {
                continue;
            }
            all = false;
            // Undone again (the hub reopened before the server took the visit): it may finish, and send, once more
            finished.remove(guide.id());
            if (step.screen().test(screen))
            {
                if (step.reading())
                {
                    readingSince.putIfAbsent(guide.id() + "#" + i, System.currentTimeMillis());
                }
                return new Shown(guide.id(), i, step.anchor(), step.text(), guide.header(), step.reading());
            }
        }
        if (all && finished.add(guide.id()))
        {
            guide.onFinish().run();
        }
        return null;
    }

    private static boolean isDone(final Guide guide, final int index, final GuideStep step)
    {
        if (step.reading())
        {
            final String key = guide.id() + "#" + index;
            final Long since = readingSince.get(key);
            return hovered.contains(key) || since != null && System.currentTimeMillis() - since >= READ_MS;
        }
        return step.done().getAsBoolean();
    }

    @Nullable
    private static Guide firstOpenGuide(final Screen screen)
    {
        if (activeFirstOpen != null)
        {
            final FirstOpenGuide active = FIRST_OPEN.get(activeFirstOpen);
            if (active != null && !ClientTutorial.seen(active.id()))
            {
                return firstOpen(active);
            }
            activeFirstOpen = null;
        }
        for (final FirstOpenGuide guide : FIRST_OPEN.values())
        {
            if (!ClientTutorial.seen(guide.id()) && guide.trigger().test(screen))
            {
                activeFirstOpen = guide.id();
                return firstOpen(guide);
            }
        }
        return null;
    }

    private static Guide firstOpen(final FirstOpenGuide guide)
    {
        return new Guide("premiere:" + guide.id(), guide.title(), guide.steps().get(), () -> {
            ClientTutorial.markSeen(guide.id());
            activeFirstOpen = null;
        });
    }

    // --- The course's guide for the current step ---

    private static final Predicate<Screen> CATALOGUE = s -> s instanceof CatalogueScreen;
    private static final Predicate<Screen> BUILD     = s -> s instanceof BuildModeScreen;
    private static final Predicate<Screen> HUB       = s -> s instanceof ColonyHubScreen;
    private static final Predicate<Screen> DEPOT     = s -> Anchors.present(Anchors.DEPOT_HARVEST);
    private static final Predicate<Screen> MINE_HOME = s -> Anchors.present(Anchors.MINE_PLAY);
    private static final Predicate<Screen> MINE_CASH = s -> Anchors.present(Anchors.MINE_CASH);
    private static final Predicate<Screen> CROPS     = s -> s instanceof CropChoiceScreen;

    /**
     * The guide of the player's current step, or null (nothing known, course done).
     */
    @Nullable
    public static Guide courseGuide()
    {
        final Parcours.Etape etape = ClientTutorial.current();
        if (etape == null)
        {
            return null;
        }
        // The hub opened by the founding itself, town hall under construction (conception 2.6)
        if (Parcours.HOTEL_DE_VILLE.equals(etape.id()) && ClientTutorial.building("townhall") != null
              && !ClientTutorial.visites().contains(Parcours.HUB))
        {
            return hubGuide(header(etape), "Pendant que ton hôtel de ville se construit, découvre le hub. ");
        }
        final String header = header(etape);
        if (Parcours.HUB.equals(etape.id()))
        {
            return hubGuide(header, "");
        }
        if (Parcours.RECOLTE.equals(etape.id()))
        {
            final List<GuideStep> steps = new ArrayList<>();
            final String text = "Récolter : un petit jeu qui ajoute un bonus. Encaisser : sans jeu, sans bonus.";
            if (ClientTutorial.objectiveDone(Parcours.RECOLTE))
            {
                // Someone of the colony already cashed: this player only gets the guided visit of the button
                steps.add(GuideStep.reading(DEPOT, Anchors.DEPOT_HARVEST, text));
                return new Guide(id(etape), header, steps, () -> ClientTutorial.visit(Parcours.RECOLTE));
            }
            steps.add(GuideStep.action(DEPOT, Anchors.DEPOT_HARVEST, text, () -> false));
            return new Guide(id(etape), header, steps, () -> {
            });
        }
        if (Parcours.FILONS.equals(etape.id()))
        {
            final List<GuideStep> steps = new ArrayList<>();
            if (ClientTutorial.objectiveDone(Parcours.FILONS))
            {
                steps.add(GuideStep.reading(MINE_HOME, Anchors.MINE_PLAY, "Ramasser lance le jeu des Filons, qui ajoute un bonus à ce que tu ramasses."));
                return new Guide(id(etape), header, steps, () -> ClientTutorial.visit(Parcours.FILONS));
            }
            // Two sub-steps: « Retour » on the result leaves without cashing, and the guide goes back to the first one
            steps.add(GuideStep.action(MINE_HOME, Anchors.MINE_PLAY, "Clique sur Ramasser : le jeu des Filons ajoute un bonus à ce que tu ramasses.",
              () -> Anchors.present(Anchors.MINE_CASH)));
            steps.add(GuideStep.action(MINE_CASH, Anchors.MINE_CASH, "Encaisse ton ramassage, bonus compris.", () -> false));
            return new Guide(id(etape), header, steps, () -> {
            });
        }
        if (Parcours.HOTEL_DE_VILLE_2.equals(etape.id()))
        {
            final List<GuideStep> steps = new ArrayList<>();
            steps.add(GuideStep.action(HUB, null, "Sur la vue d'ensemble, lance l'amélioration de l'hôtel de ville au niveau 2.", () -> false));
            return new Guide(id(etape), header, steps, () -> {
            });
        }
        if (etape.kind() == Parcours.Kind.BUILDING && etape.building() != null)
        {
            // Site already running: nothing to place again, the server validates the step when it ends
            return site(etape) != null ? null : buildingGuide(etape, header, etape.building());
        }
        return null;
    }

    private static Guide hubGuide(final String header, final String intro)
    {
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.action(HUB, Anchors.hubPage("buildings"), intro + "Ouvre la page Bâtiments : tous les bâtiments de ta colonie.",
          () -> Signals.seen(Signals.HUB_PAGE, "BUILDINGS") || Signals.seen(Signals.HUB_PAGE, "INTENDANCE")));
        steps.add(GuideStep.action(HUB, Anchors.hubPage("intendance"), "Puis l'Intendance : ce que réclament tes citoyens.",
          () -> Signals.seen(Signals.HUB_PAGE, "INTENDANCE")));
        return new Guide("parcours:" + Parcours.HUB, header, steps, () -> ClientTutorial.visit(Parcours.HUB));
    }

    private static Guide buildingGuide(final Parcours.Etape etape, final String header, final String building)
    {
        final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(building));
        final String name = name(etape.id());
        final boolean townHall = Parcours.HOTEL_DE_VILLE.equals(etape.id());
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.action(CATALOGUE, Anchors.category(need.name()), "Ouvre la catégorie " + need.label() + ".",
          () -> need.name().equals(Signals.current(Signals.CATALOGUE_CATEGORY)) || Anchors.visible(Anchors.card(building))
                  || building.equals(Signals.current(Signals.CATALOGUE_SELECT)) || BuildMode.active()));
        steps.add(GuideStep.action(CATALOGUE, Anchors.card(building), "Choisis " + name + ". Son prix et la durée du chantier sont sur la carte.",
          () -> building.equals(Signals.current(Signals.CATALOGUE_SELECT)) || BuildMode.active()));
        steps.add(GuideStep.action(CATALOGUE, Anchors.CATALOGUE_PLACE, "Clique sur Placer.", BuildMode::active));
        steps.add(GuideStep.action(BUILD, null, townHall ? "Clique sur le sol, là où tu veux fonder ta colonie."
          : "Clique sur le sol pour poser " + name + " près de l'hôtel de ville.", () -> Anchors.visible(Anchors.BUILD_CONFIRM)));
        steps.add(GuideStep.action(BUILD, Anchors.BUILD_CONFIRM, "Valider la construction lance le chantier.", () -> false));
        if (Parcours.FERME.equals(etape.id()))
        {
            steps.add(GuideStep.action(CROPS, Anchors.FARM_CROP, "Choisis ce que ta ferme va cultiver.", () -> false));
        }
        return new Guide(id(etape), header, steps, () -> {
        });
    }

    private static String id(final Parcours.Etape etape)
    {
        return "parcours:" + etape.id();
    }

    private static String header(final Parcours.Etape etape)
    {
        return "Étape " + ClientTutorial.number(etape) + "/" + ClientTutorial.total();
    }

    // --- Outside screens: the HUD card and the world arrows ---

    /**
     * The card of the current step, or null when nothing shows.
     */
    @Nullable
    public static Card card()
    {
        if (!ClientTutorial.showing())
        {
            return null;
        }
        final Parcours.Etape etape = ClientTutorial.current();
        if (etape == null || Parcours.FIN.equals(etape.id()))
        {
            return null;
        }
        final String title = title(etape.id());
        final ItemStack icon = new ItemStack(icon(etape.id()));
        final String id = etape.id();
        if (Parcours.HOTEL_DE_VILLE.equals(id) && ClientTutorial.colony() == null)
        {
            return new Card(etape, title, icon, "Fonde ta colonie avec la baguette de construction (clic droit), ou demande à un ami "
              + "de t'ajouter à la sienne (hub, Permissions).", status(etape));
        }
        if (Parcours.HOTEL_DE_VILLE.equals(id) && ClientTutorial.building("townhall") != null && !ClientTutorial.visites().contains(Parcours.HUB))
        {
            return new Card(etape, title, icon, "Pendant le chantier, ouvre ton hôtel de ville (clic droit sur son bloc) pour découvrir le hub.",
              status(etape));
        }
        if (etape.kind() == Parcours.Kind.BUILDING && site(etape) != null)
        {
            return new Card(etape, title, icon, "Le chantier " + of(id) + " avance tout seul : patiente quelques secondes.", status(etape));
        }
        final String action = switch (id)
        {
            case Parcours.HUB -> "Ouvre ton hôtel de ville (clic droit sur son bloc) : c'est le hub de ta colonie.";
            case Parcours.RECOLTE -> ClientTutorial.objectiveDone(Parcours.RECOLTE) ? "Ouvre le Dépôt régional pour voir la Récolte."
              : "Ouvre le Dépôt régional et clique sur Récolter.";
            case Parcours.FILONS -> ClientTutorial.objectiveDone(Parcours.FILONS) ? "Ouvre la Mine à couronnes pour voir les Filons."
              : "Ouvre la Mine à couronnes et clique sur Ramasser.";
            case Parcours.HOTEL_DE_VILLE_2 -> "Ouvre ton hôtel de ville et améliore-le au niveau 2.";
            case Parcours.HOTEL_DE_VILLE -> "Fonde ta colonie : clic droit avec la baguette de construction.";
            default -> "Construis " + name(id) + " près de l'hôtel de ville : clic droit avec la baguette de construction.";
        };
        return new Card(etape, title, icon, action, status(etape));
    }

    /**
     * The site's line: under construction, or the placement refused. Only for building steps.
     */
    @Nullable
    private static String status(final Parcours.Etape etape)
    {
        if (etape.kind() != Parcours.Kind.BUILDING || etape.building() == null)
        {
            return null;
        }
        if (site(etape) != null)
        {
            return "Chantier en cours…";
        }
        final long now = System.currentTimeMillis();
        if (leftBuildModeAt > 0 && etape.id().equals(leftBuildModeFor) && now - leftBuildModeAt < PLACE_WAIT_MS)
        {
            return "Pose envoyée…";
        }
        if (refusedAt > 0 && now - refusedAt < REFUSED_SHOW_MS)
        {
            return "La pose n'a pas été acceptée : le message est dans le chat. Réessaie.";
        }
        return null;
    }

    /**
     * The site of a building step, as the colony view shows it: the building of that type, under construction or already
     * at the level (the server has not validated the step yet). Read from the view, never from the click on « Valider »:
     * the server can refuse a placement by chat alone.
     */
    @Nullable
    private static IBuildingView site(final Parcours.Etape etape)
    {
        final IBuildingView view = etape.building() == null ? null : ClientTutorial.building(etape.building());
        if (view == null)
        {
            return null;
        }
        // A hut at level 0 is no site by itself: InstantBuilder refuses after the hut block is placed (outside the colony,
        // Couronnes, crates, encroachment, farm crop cancelled) and leaves it there. isBuilding() is reliable for our sites:
        // ConstructionManager.siteLevel feeds getCurrentWorkOrderLevel (AbstractBuildingMixin) and the view is resent
        final boolean underWay = view.isBuilding() || view.getBuildingLevel() >= etape.level();
        return underWay ? view : null;
    }

    /**
     * Where the arrow in the world points for the current step, or null.
     */
    @Nullable
    public static BlockPos worldTarget()
    {
        if (!ClientTutorial.showing())
        {
            return null;
        }
        final Parcours.Etape etape = ClientTutorial.current();
        if (etape == null)
        {
            return null;
        }
        final String id = etape.id();
        if (Parcours.FIN.equals(id))
        {
            return null;
        }
        if (Parcours.HOTEL_DE_VILLE.equals(id))
        {
            final IBuildingView townHall = ClientTutorial.building("townhall");
            return townHall == null ? null : townHall.getPosition();
        }
        if (Parcours.RECOLTE.equals(id))
        {
            return position("depot_regional");
        }
        if (Parcours.FILONS.equals(id))
        {
            return position("mine_couronnes");
        }
        if (etape.kind() == Parcours.Kind.BUILDING)
        {
            final IBuildingView site = site(etape);
            if (site != null && !Parcours.HOTEL_DE_VILLE_2.equals(id))
            {
                return site.getPosition();
            }
        }
        return position("townhall");
    }

    @Nullable
    private static BlockPos position(final String type)
    {
        final IBuildingView view = ClientTutorial.building(type);
        return view == null ? null : view.getPosition();
    }

    // --- The end message ---

    /**
     * Whether the end bubble shows now. It starts the first time it is asked for and the player is in the game, stays
     * {@link #FIN_MS}, and closes earlier when a screen opens; either way the last step is validated.
     */
    public static boolean finShowing()
    {
        if (!ClientTutorial.showing())
        {
            return false;
        }
        final Parcours.Etape etape = ClientTutorial.current();
        if (etape == null || !Parcours.FIN.equals(etape.id()))
        {
            return false;
        }
        if (finShownAt == 0)
        {
            if (Minecraft.getInstance().screen != null)
            {
                return false;
            }
            finShownAt = System.currentTimeMillis();
        }
        return System.currentTimeMillis() - finShownAt < FIN_MS;
    }

    // --- Ticks ---

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !ClientTutorial.showing())
        {
            return;
        }
        final Parcours.Etape etape = ClientTutorial.current();
        final long now = System.currentTimeMillis();

        // Leaving the build mode: the site must show in the colony view within 3 s, else the placement was refused
        final boolean buildMode = BuildMode.active();
        if (wasBuildMode && !buildMode && etape != null && etape.kind() == Parcours.Kind.BUILDING)
        {
            leftBuildModeAt = now;
            leftBuildModeFor = etape.id();
        }
        wasBuildMode = buildMode;
        if (leftBuildModeAt > 0 && minecraft.screen instanceof CropChoiceScreen)
        {
            // The farm waits for its crop: the 3 s start once the choice is made (or cancelled)
            leftBuildModeAt = now;
        }
        if (leftBuildModeAt > 0 && now - leftBuildModeAt >= PLACE_WAIT_MS)
        {
            if (etape != null && etape.id().equals(leftBuildModeFor) && site(etape) == null && !buildMode)
            {
                refusedAt = now;
            }
            leftBuildModeAt = 0;
            leftBuildModeFor = null;
        }

        // End message: shown long enough, or closed by a screen
        if (finShownAt > 0 && (now - finShownAt >= FIN_MS || minecraft.screen != null))
        {
            ClientTutorial.finLue();
        }

        // A first-open tutorial the player left without finishing it is seen all the same: it never starts again
        if (activeFirstOpen != null)
        {
            final FirstOpenGuide guide = FIRST_OPEN.get(activeFirstOpen);
            final Screen screen = minecraft.screen;
            boolean still = guide != null && guide.keepAlive().getAsBoolean();
            if (guide != null && !still && screen != null)
            {
                for (final GuideStep step : guide.steps().get())
                {
                    if (step.screen().test(screen))
                    {
                        still = true;
                        break;
                    }
                }
                still = still || guide.trigger().test(screen);
            }
            if (!still)
            {
                if (guide != null)
                {
                    ClientTutorial.markSeen(guide.id());
                }
                activeFirstOpen = null;
            }
        }
    }

    // --- Names and icons ---

    /**
     * The practical name of a course step, as the catalogue and the hub name the buildings.
     */
    public static String name(final String stepId)
    {
        return switch (stepId)
        {
            case Parcours.HOTEL_DE_VILLE -> "l'hôtel de ville";
            case Parcours.HUB -> "le hub";
            case Parcours.ENTREPOT -> "l'Entrepôt";
            case Parcours.DEPOT -> "le Dépôt régional";
            case Parcours.RECOLTE -> "la Récolte";
            case Parcours.BANQUE -> "la Banque";
            case Parcours.MINE -> "la Mine à couronnes";
            case Parcours.FILONS -> "les Filons";
            case Parcours.RESIDENCE -> "l'Habitation";
            case Parcours.RESTAURANT -> "le Restaurant";
            case Parcours.FERME -> "la Ferme";
            case Parcours.BUCHERON -> "le Bûcheron";
            case Parcours.POULAILLER -> "le Poulailler";
            case Parcours.HOTEL_DE_VILLE_2 -> "l'hôtel de ville niveau 2";
            case Parcours.FIN -> "la fin";
            default -> stepId;
        };
    }

    /**
     * « de » and the name, contracted: « du Dépôt régional », « de l'Entrepôt », « de la Banque ».
     */
    static String of(final String stepId)
    {
        final String name = name(stepId);
        return name.startsWith("le ") ? "du " + name.substring(3) : name.startsWith("les ") ? "des " + name.substring(4) : "de " + name;
    }

    /**
     * The card's title: the name without its article, capitalised.
     */
    public static String title(final String stepId)
    {
        final String name = name(stepId);
        final int space = name.startsWith("l'") ? 2 : name.indexOf(' ') + 1;
        final String bare = name.substring(Math.max(0, space));
        return bare.isEmpty() ? name : Character.toUpperCase(bare.charAt(0)) + bare.substring(1);
    }

    private static Item icon(final String stepId)
    {
        return switch (stepId)
        {
            case Parcours.HOTEL_DE_VILLE, Parcours.HOTEL_DE_VILLE_2 -> Items.BELL;
            case Parcours.HUB -> Items.WRITABLE_BOOK;
            case Parcours.ENTREPOT -> Items.CHEST;
            case Parcours.DEPOT, Parcours.RECOLTE -> Items.BARREL;
            case Parcours.BANQUE -> Items.GOLD_INGOT;
            case Parcours.MINE, Parcours.FILONS -> Items.GOLD_NUGGET;
            case Parcours.RESIDENCE -> Items.RED_BED;
            case Parcours.RESTAURANT -> Items.BREAD;
            case Parcours.FERME -> Items.WHEAT;
            case Parcours.BUCHERON -> Items.IRON_AXE;
            case Parcours.POULAILLER -> Items.EGG;
            default -> Items.MAP;
        };
    }
}
