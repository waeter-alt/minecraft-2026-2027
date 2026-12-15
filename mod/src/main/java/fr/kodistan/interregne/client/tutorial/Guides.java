package fr.kodistan.interregne.client.tutorial;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.blocks.CropChoiceScreen;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.hut.HutScreen;
import fr.kodistan.interregne.client.tutorial.walk.Walks;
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

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The tutorial's engine: which sub-step to show on the open screen, the card on the HUD outside screens, and where the
 * arrows in the world point. The content of each screen's walkthrough lives in {@code walk/} ({@link Walks}); this class
 * composes it into the course's guides and the first-open guides.
 * <p>
 * Two kinds of sub-steps (conception tutoriel-1b, 2.1), and no timer any more:
 * <ul>
 * <li>an <b>explanation</b>: a lit zone (or none), a bubble and « Suivant ». Done when the player clicks « Suivant »
 * ({@link #next}), and only so;</li>
 * <li>an <b>action</b>: no « Suivant ». Done when the real state says so (a screen, a signal, the build mode, the
 * server).</li>
 * </ul>
 * The course goes before a first-open tutorial: a screen the course guides never gets a first-open guide. No screen is
 * ever opened from here: the player opens each window himself (Duncan's point 4), the course waits for him.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Guides
{
    /** After the build mode closes, how long before a missing site counts as a refused placement (a wait, not a bubble). */
    public static final long PLACE_WAIT_MS = 3000;

    /**
     * One sub-step of a guide.
     *
     * @param screen  the screen it shows on
     * @param anchor  the target lit on that screen ({@link Anchors}), or null for the bubble alone
     * @param text    what it explains or what to do, short and practical
     * @param done    for an action, whether the real state says it is done (unused for an explanation)
     * @param explain an explanation, done by « Suivant » alone; false for an action
     */
    public record GuideStep(Predicate<Screen> screen, @Nullable String anchor, String text, BooleanSupplier done, boolean explain)
    {
        public static GuideStep action(final Predicate<Screen> screen, @Nullable final String anchor, final String text, final BooleanSupplier done)
        {
            return new GuideStep(screen, anchor, text, done, false);
        }

        public static GuideStep explain(final Predicate<Screen> screen, @Nullable final String anchor, final String text)
        {
            return new GuideStep(screen, anchor, text, () -> false, true);
        }

        /**
         * The same sub-step, shown only on the screens that also match {@code also}.
         */
        public GuideStep on(final Predicate<Screen> also)
        {
            return new GuideStep(screen.and(also), anchor, text, done, explain);
        }
    }

    /**
     * A sub-step placed in a guide.
     *
     * @param segment the walk it comes from ({@link Walks} id): with {@code local}, its stable key in the guide, so a
     *                segment dropped once seen does not shift the others' acknowledgements
     * @param local   its position in the segment
     * @param seen    the once-only id ({@code FirstOpen}) sent when the whole segment is done, or null
     */
    public record Part(String segment, int local, @Nullable String seen, GuideStep step)
    {
    }

    /**
     * A guide: its sub-steps in order, and what happens once they are all done.
     *
     * @param id       stable key: {@code parcours:<step>:<part>} or {@code premiere:<id>}
     * @param header   the bubble's first line (« Étape 3/21 », or the system's name)
     * @param parts    the sub-steps
     * @param onFinish called once when every sub-step is done (send a visit, mark a first-open tutorial seen)
     */
    public record Guide(String id, String header, List<Part> parts, Runnable onFinish)
    {
    }

    /**
     * Composes a guide from walks, segment by segment.
     */
    public static final class Builder
    {
        private final String id;
        private final String header;
        private final List<Part> parts = new ArrayList<>();

        public Builder(final String id, final String header)
        {
            this.id = id;
            this.header = header;
        }

        /**
         * Appends a walk's sub-steps under the key {@code segment}; when they are all done, {@code seen} (if not null) is sent
         * to the server once.
         */
        public Builder add(final String segment, @Nullable final String seen, final List<GuideStep> steps)
        {
            for (int i = 0; i < steps.size(); i++)
            {
                parts.add(new Part(segment, i, seen, steps.get(i)));
            }
            return this;
        }

        public Guide build(final Runnable onFinish)
        {
            return new Guide(id, header, List.copyOf(parts), onFinish);
        }
    }

    /**
     * What the overlay draws on the open screen.
     *
     * @param guideId the guide's id
     * @param index   the sub-step's position in the guide
     * @param anchor  the target to light, or null
     * @param text    the bubble's text
     * @param header  the bubble's first line
     * @param explain an explanation: the bubble has « Suivant », and only « Suivant » is clickable
     * @param segment the walk the sub-step comes from
     * @param local   its position in that walk
     */
    public record Shown(String guideId, int index, @Nullable String anchor, String text, String header, boolean explain, String segment, int local)
    {
        /**
         * The 1st version's name of {@link #explain}, kept for the test tools until they move.
         *
         * @deprecated a reading is now an explanation with « Suivant »
         */
        @Deprecated
        public boolean reading()
        {
            return explain;
        }
    }

    /**
     * The HUD card outside screens.
     *
     * @param status a second line on the site (« Chantier en cours… », pose refused), or null
     */
    public record Card(Parcours.Etape etape, String title, ItemStack icon, String action, @Nullable String status)
    {
    }

    private record FirstOpenGuide(String id, String title, Predicate<Screen> trigger, Consumer<Builder> compose, BooleanSupplier keepAlive)
    {
    }

    private static final Map<String, FirstOpenGuide> FIRST_OPEN = new LinkedHashMap<>();

    /** The explanations acknowledged with « Suivant », keyed {@code guide|segment#local}. */
    private static final Walkthrough WALK = new Walkthrough();
    private static final Set<String> finished = new HashSet<>();

    @Nullable
    private static String activeFirstOpen;
    private static boolean wasBuildMode;
    private static long leftBuildModeAt;
    @Nullable
    private static String leftBuildModeFor;
    /** The step whose placement was refused: the line stays until the catalogue opens again, or the step changes. */
    @Nullable
    private static String refusedFor;

    @Nullable
    private static Field hutBuilding;
    private static boolean hutBuildingLooked;

    private Guides()
    {
    }

    // --- Registry of first-open guides ---

    /**
     * Registers the first-open tutorial {@code id} ({@link FirstOpen}): it starts the first time a screen matching
     * {@code trigger} opens while the course has no guide there, and is marked seen once its sub-steps are done or the
     * player leaves (no screen of its sub-steps open, and {@code keepAlive} false: the catalogue's guide lives on in the
     * build mode). A guide without any sub-step (its walk not registered) does not start.
     */
    public static void registerFirstOpen(final String id, final String title, final Predicate<Screen> trigger, final Supplier<List<GuideStep>> steps,
      final BooleanSupplier keepAlive)
    {
        registerFirstOpen(id, title, trigger, b -> b.add(id, null, steps.get()), keepAlive);
    }

    /**
     * Same, the guide composed of several walks (the common visit of a hut's window, then the building's own one), each
     * sending its own « seen » when done.
     */
    public static void registerFirstOpen(final String id, final String title, final Predicate<Screen> trigger, final Consumer<Builder> compose,
      final BooleanSupplier keepAlive)
    {
        FIRST_OPEN.put(id, new FirstOpenGuide(id, title, trigger, compose, keepAlive));
    }

    // --- State ---

    /**
     * The server's state changed: the walkthrough state of a step that is over is dropped.
     */
    static void onState()
    {
        final Parcours.Etape etape = ClientTutorial.current();
        final String prefix = etape == null ? "\0" : "parcours:" + etape.id() + ":";
        WALK.forgetIf(k -> k.startsWith("parcours:") && !k.startsWith(prefix));
        finished.removeIf(k -> k.startsWith("parcours:") && !k.startsWith(prefix));
        if (etape == null || !etape.id().equals(refusedFor))
        {
            refusedFor = null;
        }
    }

    static void reset()
    {
        WALK.clear();
        finished.clear();
        activeFirstOpen = null;
        wasBuildMode = false;
        leftBuildModeAt = 0;
        leftBuildModeFor = null;
        refusedFor = null;
    }

    /**
     * « Suivant » was clicked on this sub-step: an explanation is acknowledged, an action never is.
     *
     * @return whether the walkthrough moved on
     */
    public static boolean next(final Shown shown)
    {
        return WALK.next(walkKey(shown.guideId(), shown.segment()), shown.local(), shown.explain());
    }

    private static String walkKey(final String guideId, final String segment)
    {
        return guideId + "|" + segment;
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
                return shown;
            }
            for (final Part part : course.parts())
            {
                if (part.step().screen().test(screen))
                {
                    // A screen the course guides gets no first-open guide on top, even between two of its sub-steps
                    return null;
                }
            }
        }
        final Guide first = firstOpenGuide(screen);
        return first == null ? null : pick(first, screen);
    }

    @Nullable
    private static Shown pick(final Guide guide, final Screen screen)
    {
        final List<Part> parts = guide.parts();
        final Map<String, Boolean> segmentDone = new HashMap<>();
        Shown found = null;
        boolean all = true;
        for (int i = 0; i < parts.size(); i++)
        {
            final Part part = parts.get(i);
            final boolean done = isDone(guide, part);
            segmentDone.merge(part.segment(), done, Boolean::logicalAnd);
            if (done)
            {
                continue;
            }
            all = false;
            // Undone again (a window reopened before the server took the visit): it may finish, and send, once more
            finished.remove(guide.id());
            if (found == null && part.step().screen().test(screen))
            {
                final GuideStep step = part.step();
                found = new Shown(guide.id(), i, step.anchor(), step.text(), guide.header(), step.explain(), part.segment(), part.local());
            }
        }
        // A once-only walk read to its last bubble is remembered by the server (SEEN), whatever else the guide still asks
        for (final Part part : parts)
        {
            if (part.seen() != null && segmentDone.getOrDefault(part.segment(), false))
            {
                ClientTutorial.markSeen(part.seen());
            }
        }
        if (found != null)
        {
            return found;
        }
        if (all && finished.add(guide.id()))
        {
            guide.onFinish().run();
        }
        return null;
    }

    private static boolean isDone(final Guide guide, final Part part)
    {
        if (part.step().explain())
        {
            return WALK.acknowledged(walkKey(guide.id(), part.segment()), part.local());
        }
        return part.step().done().getAsBoolean();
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
                final Guide built = firstOpen(guide);
                if (built.parts().isEmpty())
                {
                    continue;
                }
                activeFirstOpen = guide.id();
                return built;
            }
        }
        return null;
    }

    private static Guide firstOpen(final FirstOpenGuide guide)
    {
        final Builder builder = new Builder("premiere:" + guide.id(), guide.title());
        guide.compose().accept(builder);
        return builder.build(() -> {
            ClientTutorial.markSeen(guide.id());
            activeFirstOpen = null;
        });
    }

    // --- Whose window is open ---

    /**
     * The building type whose window is open ({@code "warehouse"}, {@code "townhall"} for the hub), or null for any other
     * screen. Our hut window's building is private: read by reflection rather than opening it for the tutorial alone. A
     * MineColonies window kept as it is fires {@link Signals#HUT_TYPE}.
     */
    @Nullable
    public static String hutType(@Nullable final Screen screen)
    {
        if (screen == null)
        {
            return null;
        }
        if (screen instanceof ColonyHubScreen)
        {
            return "townhall";
        }
        if (screen instanceof HutScreen)
        {
            final IBuildingView view = hutBuilding(screen);
            if (view != null && view.getBuildingType() != null)
            {
                return view.getBuildingType().getRegistryName().getPath();
            }
            return null;
        }
        return Signals.current(Signals.HUT_TYPE);
    }

    @Nullable
    private static IBuildingView hutBuilding(final Screen screen)
    {
        if (!hutBuildingLooked)
        {
            hutBuildingLooked = true;
            try
            {
                final Field field = HutScreen.class.getDeclaredField("building");
                field.setAccessible(true);
                hutBuilding = field;
            }
            catch (final ReflectiveOperationException | RuntimeException e)
            {
                InterregneMod.LOGGER.warn("Tutoriel : bâtiment de la fenêtre de hutte illisible, les visites ne la reconnaîtront pas", e);
            }
        }
        if (hutBuilding == null)
        {
            return null;
        }
        try
        {
            return (IBuildingView) hutBuilding.get(screen);
        }
        catch (final ReflectiveOperationException | RuntimeException e)
        {
            return null;
        }
    }

    /**
     * The window of a building of this type, whichever one (a second player opens the habitation he likes).
     */
    public static Predicate<Screen> windowOf(final String buildingType)
    {
        return s -> buildingType.equals(hutType(s));
    }

    // --- The course's guide for the current step ---

    private static final Predicate<Screen> CATALOGUE = s -> s instanceof CatalogueScreen;
    private static final Predicate<Screen> BUILD     = s -> s instanceof BuildModeScreen;
    private static final Predicate<Screen> HUB       = s -> s instanceof ColonyHubScreen;
    private static final Predicate<Screen> DEPOT     = s -> Anchors.present(Anchors.DEPOT_HARVEST);
    private static final Predicate<Screen> DEPOT_BONUS = s -> Anchors.present(Anchors.DEPOT_BONUS);
    private static final Predicate<Screen> MINE_HOME = s -> Anchors.present(Anchors.MINE_PLAY);
    private static final Predicate<Screen> MINE_CASH = s -> Anchors.present(Anchors.MINE_CASH);
    private static final Predicate<Screen> CROPS     = s -> s instanceof CropChoiceScreen;
    private static final Predicate<Screen> ACADEMY   = windowOf("combatacademy");

    /**
     * The guide of the player's current step, or null (nothing to do on a screen now: a site running, the course done).
     */
    @Nullable
    public static Guide courseGuide()
    {
        final Parcours.Etape etape = ClientTutorial.current();
        if (etape == null)
        {
            return null;
        }
        final String header = header(etape);
        final String id = etape.id();
        switch (id)
        {
            case Parcours.HUB -> {
                // Only once the town hall is finished: the player opens the hub himself (Duncan's point 4)
                final IBuildingView townHall = ClientTutorial.building("townhall");
                if (townHall == null || townHall.getBuildingLevel() < 1)
                {
                    return null;
                }
                final Walks.Context ctx = new Walks.Context(etape, "townhall", name(id), false);
                return new Builder(gid(etape, "visite"), header)
                  .add(Walks.HUB, FirstOpen.HUB, restrict(Walks.steps(Walks.HUB, ctx, Guides::hubFallback), HUB))
                  .build(() -> ClientTutorial.visit(Parcours.HUB));
            }
            case Parcours.RECOLTE -> {
                return recolte(etape, header);
            }
            case Parcours.FILONS -> {
                return filons(etape, header);
            }
            case Parcours.HOTEL_DE_VILLE_2 -> {
                if (ClientTutorial.objectiveDone(id) || site(etape) != null)
                {
                    return null;
                }
                final Walks.Context ctx = new Walks.Context(etape, "townhall", name(id), false);
                return new Builder(gid(etape, "action"), header)
                  .add(Walks.HUB_AMELIORER, null, Walks.steps(Walks.HUB_AMELIORER, ctx, () -> List.of(GuideStep.action(HUB, Anchors.HUB_UPGRADE_BUTTON,
                    "Clique sur Améliorer : l'hôtel de ville passe au niveau 2.", () -> false))))
                  .build(() -> {
                  });
            }
            case Parcours.RECRUTEMENT -> {
                return recrutement(etape, header);
            }
            case Parcours.FIN -> {
                // Outside screens the mouse belongs to the game: the end shows on a window the player has open, the
                // Académie just after the recruit, or the hub he opens (conception 0.3)
                // BROUILLON (fiche tutoriel-1) : la seule phrase d'envie, sans rien décrire de la cité
                final List<GuideStep> steps = List.of(GuideStep.explain(ACADEMY.or(HUB), null,
                  "Bravo : ta colonie est lancée, le tuto est fini. Pense à aller visiter la cité impériale."));
                return new Builder(gid(etape, "fin"), header).add("fin", null, steps).build(ClientTutorial::finLue);
            }
            default -> {
            }
        }
        if (etape.kind() != Parcours.Kind.BUILDING || etape.building() == null)
        {
            return null;
        }
        if (!ClientTutorial.objectiveDone(id))
        {
            if (etape.counts())
            {
                // The habitations: placing goes on until the count, sites running or not (Duncan's point 10)
                return ClientTutorial.placed(etape.building()) >= etape.count() ? null : poseGuide(etape, header);
            }
            // Site already running: nothing to place again, the server validates the step when it ends
            return site(etape) != null ? null : poseGuide(etape, header);
        }
        return etape.visit() ? visitGuide(etape, header) : null;
    }

    /**
     * Placing the step's building: the catalogue's visit (first time), its actions, the build mode's visit (first time),
     * then the ground and Valider.
     */
    private static Guide poseGuide(final Parcours.Etape etape, final String header)
    {
        final Walks.Context ctx = new Walks.Context(etape, etape.building(), name(etape.id()), false);
        final Builder builder = new Builder(gid(etape, "pose"), header);
        if (!ClientTutorial.seen(FirstOpen.CATALOGUE))
        {
            builder.add(Walks.CATALOGUE, FirstOpen.CATALOGUE, Walks.steps(Walks.CATALOGUE, ctx, List::of));
        }
        builder.add(Walks.POSE, null, Walks.steps(Walks.POSE, ctx, () -> poseFallback(etape)));
        if (!ClientTutorial.seen(FirstOpen.CONSTRUCTION))
        {
            builder.add(Walks.CONSTRUCTION, FirstOpen.CONSTRUCTION, Walks.steps(Walks.CONSTRUCTION, ctx, List::of));
        }
        builder.add(Walks.POSE_BUILD, null, Walks.steps(Walks.POSE_BUILD, ctx, () -> poseBuildFallback(etape)));
        return builder.build(() -> {
        });
    }

    /**
     * The step's building is there: the player enters, clicks its hut block, and the window's visit plays (the common one
     * of a hut window the first time, then the building's own). Only on a window of the step's type.
     */
    @Nullable
    private static Guide visitGuide(final Parcours.Etape etape, final String header)
    {
        final String type = etape.visitBuilding();
        if (type == null)
        {
            return null;
        }
        final IBuildingView view = ClientTutorial.building(type);
        if (view == null || view.getBuildingLevel() < 1)
        {
            // The habitations: the visit waits for one of the five to be finished
            return null;
        }
        final Predicate<Screen> window = windowOf(type);
        final Walks.Context ctx = new Walks.Context(etape, type, name(etape.id()), ClientTutorial.objectiveDone(etape.id()));
        final Builder builder = new Builder(gid(etape, "visite"), header);
        if (!ClientTutorial.seen(FirstOpen.HUTTE))
        {
            builder.add(Walks.HUTTE, FirstOpen.HUTTE, restrict(Walks.steps(Walks.HUTTE, ctx, List::of), window));
        }
        // The building's own walk is always there: the visit needs at least one bubble on the window, or it would be sent
        // without the window ever opened
        List<GuideStep> own = Walks.steps(Walks.batiment(type), ctx, List::of);
        if (own.isEmpty())
        {
            own = List.of(GuideStep.explain(window, null, "Voici la fenêtre " + of(etape.id()) + "."));
        }
        builder.add(Walks.batiment(type), Walks.seenIdOf(type), restrict(own, window));
        final String id = etape.id();
        return builder.build(() -> ClientTutorial.visit(id));
    }

    @Nullable
    private static Guide recolte(final Parcours.Etape etape, final String header)
    {
        final String text = "Récolter : un petit jeu qui ajoute un bonus. Encaisser : sans jeu, sans bonus.";
        if (ClientTutorial.objectiveDone(Parcours.RECOLTE))
        {
            // Someone of the colony already cashed: this player only gets the guided visit of the button
            return new Builder(gid(etape, "visite"), header).add("recolte", null, List.of(GuideStep.explain(DEPOT, Anchors.DEPOT_HARVEST, text)))
              .build(() -> ClientTutorial.visit(Parcours.RECOLTE));
        }
        // Two sub-steps, like the Filons: the step is validated only when the result is cashed, so its « Encaisser » is
        // shown too; « Retour » on the result leaves without cashing, and the guide goes back to the first one
        final List<GuideStep> steps = List.of(
          GuideStep.action(DEPOT, Anchors.DEPOT_HARVEST, text, () -> Anchors.present(Anchors.DEPOT_BONUS)),
          GuideStep.action(DEPOT_BONUS, Anchors.DEPOT_BONUS, "Encaisse ta récolte, bonus compris : les caisses partent à l'entrepôt.", () -> false));
        return new Builder(gid(etape, "action"), header).add("recolte", null, steps).build(() -> {
        });
    }

    @Nullable
    private static Guide filons(final Parcours.Etape etape, final String header)
    {
        if (ClientTutorial.objectiveDone(Parcours.FILONS))
        {
            return new Builder(gid(etape, "visite"), header).add("filons", null, List.of(GuideStep.explain(MINE_HOME, Anchors.MINE_PLAY,
              "Ramasser lance le jeu des Filons, qui ajoute un bonus à ce que tu ramasses."))).build(() -> ClientTutorial.visit(Parcours.FILONS));
        }
        // Two sub-steps: « Retour » on the result leaves without cashing, and the guide goes back to the first one
        final List<GuideStep> steps = List.of(
          GuideStep.action(MINE_HOME, Anchors.MINE_PLAY, "Clique sur Ramasser : le jeu des Filons ajoute un bonus à ce que tu ramasses.",
            () -> Anchors.present(Anchors.MINE_CASH)),
          GuideStep.action(MINE_CASH, Anchors.MINE_CASH, "Encaisse ton ramassage, bonus compris.", () -> false));
        return new Builder(gid(etape, "action"), header).add("filons", null, steps).build(() -> {
        });
    }

    /**
     * The real recruit at the Académie de combat, validated by the server. A 2nd player (the colony already recruited) is
     * shown the explanations only: he is never made to spend the treasury again.
     */
    private static Guide recrutement(final Parcours.Etape etape, final String header)
    {
        final boolean done = ClientTutorial.objectiveDone(Parcours.RECRUTEMENT);
        final Walks.Context ctx = new Walks.Context(etape, "combatacademy", name(etape.id()), done);
        final List<GuideStep> fallback = List.of(done
          ? GuideStep.explain(ACADEMY, Anchors.GARRISON_RECRUIT, "Ici, on recrute un légionnaire : le prix est dans le bouton.")
          : GuideStep.action(ACADEMY, Anchors.GARRISON_RECRUIT, "Recrute un légionnaire : le prix est dans le bouton.", () -> false));
        List<GuideStep> steps = restrict(Walks.steps(Walks.RECRUTEMENT, ctx, () -> fallback), ACADEMY);
        if (steps.isEmpty())
        {
            steps = fallback;
        }
        return new Builder(gid(etape, done ? "visite" : "action"), header).add(Walks.RECRUTEMENT, null, steps)
          .build(done ? () -> ClientTutorial.visit(Parcours.RECRUTEMENT) : () -> {
          });
    }

    private static List<GuideStep> hubFallback()
    {
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.explain(HUB, Anchors.hubPage("buildings"), "La page Bâtiments : tous les bâtiments de ta colonie."));
        steps.add(GuideStep.explain(HUB, Anchors.hubPage("intendance"), "L'Intendance : ce que réclament tes citoyens."));
        return steps;
    }

    /**
     * The catalogue's actions when no {@link Walks#POSE} is registered: category, card, Placer.
     */
    private static List<GuideStep> poseFallback(final Parcours.Etape etape)
    {
        final String building = etape.building();
        final CatalogueIndex.Need need = CatalogueIndex.Need.of(BuildingUnlocks.groupOf(building));
        final String name = name(etape.id());
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.action(CATALOGUE, Anchors.category(need.name()), "Ouvre la catégorie " + need.label() + ".",
          () -> need.name().equals(Signals.current(Signals.CATALOGUE_CATEGORY)) || Anchors.visible(Anchors.card(building))
                  || building.equals(Signals.current(Signals.CATALOGUE_SELECT)) || BuildMode.active()));
        steps.add(GuideStep.action(CATALOGUE, Anchors.card(building), "Choisis " + name + ". Son prix et la durée du chantier sont sur la carte.",
          () -> building.equals(Signals.current(Signals.CATALOGUE_SELECT)) || BuildMode.active()));
        steps.add(GuideStep.action(CATALOGUE, Anchors.CATALOGUE_PLACE, "Clique sur Placer.", BuildMode::active));
        return steps;
    }

    /**
     * The build mode's actions when no {@link Walks#POSE_BUILD} is registered: ground, Valider, the farm's crop.
     */
    private static List<GuideStep> poseBuildFallback(final Parcours.Etape etape)
    {
        final boolean townHall = Parcours.HOTEL_DE_VILLE.equals(etape.id());
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.action(BUILD, null, townHall ? "Clique sur le sol, là où tu veux fonder ta colonie."
          : "Clique sur le sol pour poser " + name(etape.id()) + ".", () -> Anchors.visible(Anchors.BUILD_CONFIRM)));
        steps.add(GuideStep.action(BUILD, Anchors.BUILD_CONFIRM, "Valider la construction lance le chantier.", () -> false));
        if (Parcours.FERME.equals(etape.id()))
        {
            steps.add(GuideStep.action(CROPS, Anchors.FARM_CROP, "Choisis ce que ta ferme va cultiver.", () -> false));
        }
        return steps;
    }

    private static List<GuideStep> restrict(final List<GuideStep> steps, final Predicate<Screen> screen)
    {
        final List<GuideStep> out = new ArrayList<>(steps.size());
        for (final GuideStep step : steps)
        {
            out.add(step.on(screen));
        }
        return out;
    }

    private static String gid(final Parcours.Etape etape, final String part)
    {
        return "parcours:" + etape.id() + ":" + part;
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
        if (etape == null)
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
        if (etape.kind() == Parcours.Kind.BUILDING && etape.building() != null)
        {
            final boolean reached = ClientTutorial.objectiveDone(id);
            if (etape.counts() && !reached)
            {
                // One counter for the player, the same as the build mode's (Duncan's point 10); a refused placement shows first.
                // No-break spaces: « 0 / 5 » never splits over two lines
                final String status = status(etape);
                return new Card(etape, title, icon, "Pose " + etape.count() + " habitations avec la baguette de construction.",
                  status != null ? status : "Habitations posées\u00a0: " + ClientTutorial.placed(etape.building()) + "\u00a0/\u00a0" + etape.count());
            }
            if (!reached && site(etape) != null)
            {
                return new Card(etape, title, icon, "Le chantier " + of(id) + " avance tout seul : va le voir.", status(etape));
            }
            if (reached && etape.visit())
            {
                final IBuildingView view = ClientTutorial.building(etape.visitBuilding());
                if (view == null && ClientTutorial.colony() != null)
                {
                    // Demolished since: the server holds the visit as done (Parcours.visitWaived) and moves on at its next sync
                    return new Card(etape, title, icon, "Ta colonie n'a plus ce bâtiment : la visite " + of(id) + " est passée, le tuto continue.", null);
                }
                final String action;
                if (view == null || view.getBuildingLevel() < 1)
                {
                    action = etape.counts() ? "Les chantiers des habitations avancent tout seuls : va en voir un."
                      : "Le chantier " + of(id) + " avance tout seul : va le voir.";
                }
                else
                {
                    action = etape.counts() ? "Entre dans une habitation et fais un clic droit sur son bloc de hutte."
                      : "Entre dans " + name(id) + " et fais un clic droit sur son bloc de hutte.";
                }
                return new Card(etape, title, icon, action, null);
            }
        }
        final String action = switch (id)
        {
            case Parcours.HUB -> "Entre dans ton hôtel de ville et fais un clic droit sur son bloc de hutte : c'est le hub de ta colonie.";
            case Parcours.RECOLTE -> ClientTutorial.objectiveDone(Parcours.RECOLTE) ? "Ouvre le Dépôt régional pour voir la Récolte."
              : "Ouvre le Dépôt régional et clique sur Récolter.";
            case Parcours.FILONS -> ClientTutorial.objectiveDone(Parcours.FILONS) ? "Ouvre la Mine à couronnes pour voir les Filons."
              : "Ouvre la Mine à couronnes et clique sur Ramasser.";
            case Parcours.HOTEL_DE_VILLE_2 -> "Ouvre ton hôtel de ville et clique sur Améliorer.";
            case Parcours.HOTEL_DE_VILLE -> "Fonde ta colonie : clic droit avec la baguette de construction.";
            case Parcours.RECRUTEMENT -> ClientTutorial.objectiveDone(Parcours.RECRUTEMENT) ? "Ouvre l'Académie de combat pour voir le recrutement."
              : "Ouvre l'Académie de combat et recrute un légionnaire.";
            case Parcours.FIN -> "Ouvre ton hôtel de ville pour lire la fin du tuto.";
            default -> "Construis " + name(id) + " : clic droit avec la baguette de construction.";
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
        if (site(etape) != null && !etape.counts())
        {
            return "Chantier en cours…";
        }
        final long now = net.minecraft.Util.getMillis();
        if (leftBuildModeAt > 0 && etape.id().equals(leftBuildModeFor) && now - leftBuildModeAt < PLACE_WAIT_MS)
        {
            return "Pose envoyée…";
        }
        if (etape.id().equals(refusedFor))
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
        if (Parcours.RECRUTEMENT.equals(id))
        {
            return position("combatacademy");
        }
        if (etape.kind() == Parcours.Kind.BUILDING)
        {
            if (etape.visit() && ClientTutorial.objectiveDone(id))
            {
                // The visit: the hut block to click (the most advanced of its type, a finished habitation among the five),
                // or nothing when the colony has none left (the server waives the visit)
                return position(etape.visitBuilding());
            }
            final IBuildingView site = site(etape);
            if (site != null && !Parcours.HOTEL_DE_VILLE_2.equals(id))
            {
                return site.getPosition();
            }
        }
        // The hub and the end: the town hall, where the player opens his hub; a step to place: the town hall, the colony's
        // centre
        return position("townhall");
    }

    @Nullable
    private static BlockPos position(@Nullable final String type)
    {
        final IBuildingView view = type == null ? null : ClientTutorial.building(type);
        return view == null ? null : view.getPosition();
    }

    /**
     * The 1st version's end bubble on the HUD. The end is now a bubble with « Suivant » on the window the player has
     * open ({@link #courseGuide()}, step « fin »): nothing shows on the HUD by itself any more.
     *
     * @deprecated no bubble disappears by itself any more (fiche tutoriel-1b)
     */
    @Deprecated
    public static boolean finShowing()
    {
        return false;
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
        final long now = net.minecraft.Util.getMillis();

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
            if (etape != null && etape.id().equals(leftBuildModeFor) && site(etape) == null && !buildMode && !ClientTutorial.objectiveDone(etape.id()))
            {
                refusedFor = etape.id();
            }
            leftBuildModeAt = 0;
            leftBuildModeFor = null;
        }
        // The refused line stays until the player tries again
        if (refusedFor != null && minecraft.screen instanceof CatalogueScreen)
        {
            refusedFor = null;
        }

        // A first-open tutorial the player left without finishing it is seen all the same: it never starts again
        if (activeFirstOpen != null)
        {
            final FirstOpenGuide guide = FIRST_OPEN.get(activeFirstOpen);
            final Screen screen = minecraft.screen;
            boolean still = guide != null && guide.keepAlive().getAsBoolean();
            if (guide != null && !still && screen != null)
            {
                for (final Part part : firstOpen(guide).parts())
                {
                    if (part.step().screen().test(screen))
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
            case Parcours.TAVERNE -> "la Taverne";
            case Parcours.RELAIS -> "le Relais commercial";
            case Parcours.CASERNE -> "la Caserne";
            case Parcours.TOUR_DE_GARDE -> "la Tour de garde";
            case Parcours.ACADEMIE -> "l'Académie de combat";
            case Parcours.RECRUTEMENT -> "le recrutement";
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
            case Parcours.HOTEL_DE_VILLE, Parcours.HOTEL_DE_VILLE_2, Parcours.FIN -> Items.BELL;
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
            case Parcours.TAVERNE -> Items.HONEY_BOTTLE;
            case Parcours.RELAIS -> Items.EMERALD;
            case Parcours.CASERNE -> Items.SHIELD;
            case Parcours.TOUR_DE_GARDE -> Items.BOW;
            case Parcours.ACADEMIE, Parcours.RECRUTEMENT -> Items.IRON_SWORD;
            default -> Items.MAP;
        };
    }
}
