package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.build.BuildMode;
import fr.kodistan.interregne.client.build.BuildModeScreen;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import fr.kodistan.interregne.client.catalogue.CatalogueScreen;
import fr.kodistan.interregne.client.cite.ServiceScreen;
import fr.kodistan.interregne.client.cite.ShopScreen;
import fr.kodistan.interregne.client.hut.ColonyHubScreen;
import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.client.tutorial.walk.Walks;
import fr.kodistan.interregne.tutorial.FirstOpen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * The first-open tutorials ({@link FirstOpen}): the first time a player opens the catalogue, the build mode, the hub, a
 * hut's window, the skill tree, the Hôtel des ventes or a shop outside the course, a short walkthrough shows how it works,
 * with the course's engine ({@link Guides}). The content is the walk registered in {@link Walks} for that screen; the
 * versions below are the engine's fallbacks while a walk is not registered.
 * <p>
 * Explanations advance with « Suivant », actions with what the player really does. A guide is « seen » once its last
 * sub-step is done, or as soon as the player leaves it ({@link Guides} does both), and never starts again. The course
 * always goes first: a screen it guides gets no first-open guide.
 */
public final class FirstOpenGuides
{
    private static final Predicate<Screen> CATALOGUE = s -> s instanceof CatalogueScreen;
    private static final Predicate<Screen> BUILD     = s -> s instanceof BuildModeScreen;
    private static final Predicate<Screen> HUB       = s -> s instanceof ColonyHubScreen;
    private static final Predicate<Screen> SKILLS    = SkillsTreeProbe::isSkillsScreen;
    private static final Predicate<Screen> HDV       = s -> s instanceof ServiceScreen service && service.isAuction();
    private static final Predicate<Screen> HDV_SELL  = s -> s instanceof ServiceScreen service && service.sellingTab();
    private static final Predicate<Screen> SHOP      = s -> s instanceof ShopScreen;
    /** A hut's window, the hub apart (it has its own walk). */
    private static final Predicate<Screen> HUT       = s -> {
        final String type = Guides.hutType(s);
        return type != null && !"townhall".equals(type);
    };

    /**
     * What a screen's state was when it opened, to tell a real change (the player clicked another category) from the
     * screen's own first value. Keyed by signal; a value may be null (the screen fired nothing yet).
     */
    private static WeakReference<Screen> baselineScreen = new WeakReference<>(null);
    private static final Map<String, String> baseline = new HashMap<>();
    private static WeakReference<Screen> cardPickScreen = new WeakReference<>(null);
    private static CardPick cardPick = new CardPick();

    private FirstOpenGuides()
    {
    }

    public static void register()
    {
        Guides.registerFirstOpen(FirstOpen.CATALOGUE, "Catalogue de construction", CATALOGUE,
          () -> Walks.steps(Walks.CATALOGUE, Walks.Context.NONE, FirstOpenGuides::catalogue), BuildMode::active);
        Guides.registerFirstOpen(FirstOpen.CONSTRUCTION, "Mode construction", BUILD,
          () -> Walks.steps(Walks.CONSTRUCTION, Walks.Context.NONE, List::of), () -> false);
        Guides.registerFirstOpen(FirstOpen.HUB, "Hub de l'hôtel de ville", HUB, () -> Walks.steps(Walks.HUB, Walks.Context.of("townhall"), FirstOpenGuides::hub),
          () -> false);
        Guides.registerFirstOpen(FirstOpen.ARBRE, "Arbre de compétences", SKILLS, () -> Walks.steps(Walks.ARBRE, Walks.Context.NONE, FirstOpenGuides::arbre),
          () -> false);
        Guides.registerFirstOpen(FirstOpen.HDV, "Hôtel des ventes", HDV, () -> Walks.steps(Walks.HDV, Walks.Context.NONE, FirstOpenGuides::hdv), () -> false);
        Guides.registerFirstOpen(FirstOpen.BOUTIQUE, "Boutique", SHOP, () -> Walks.steps(Walks.BOUTIQUE, Walks.Context.NONE, FirstOpenGuides::boutique),
          () -> false);
        // Our buildings' windows: the common visit of a hut window the first time, then the building's own walk
        for (final String type : Walks.OWN_WALKS)
        {
            final String id = Walks.seenIdOf(type);
            final Predicate<Screen> window = Guides.windowOf(type);
            Guides.registerFirstOpen(id, "Fenêtre du bâtiment", window, b -> {
                if (!ClientTutorial.seen(FirstOpen.HUTTE))
                {
                    b.add(Walks.HUTTE, FirstOpen.HUTTE, on(Walks.steps(Walks.HUTTE, Walks.Context.of(type), List::of), window));
                }
                b.add(Walks.batiment(type), id, on(Walks.steps(Walks.batiment(type), Walks.Context.of(type), List::of), window));
            }, () -> false);
        }
        // Any other hut window (not the hub): the common visit alone
        Guides.registerFirstOpen(FirstOpen.HUTTE, "Fenêtre du bâtiment", HUT,
          b -> b.add(Walks.HUTTE, null, on(Walks.steps(Walks.HUTTE, Walks.Context.NONE, List::of), HUT)), () -> false);
    }

    private static List<GuideStep> on(final List<GuideStep> steps, final Predicate<Screen> screen)
    {
        return steps.stream().map(s -> s.on(screen)).toList();
    }

    // --- Catalogue, down to placing the building ---

    private static List<GuideStep> catalogue()
    {
        final Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof CatalogueScreen)
        {
            touch(screen, Signals.CATALOGUE_CATEGORY);
        }
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.action(CATALOGUE, otherCategory(), "Les bâtiments sont rangés par catégorie. Ouvre une autre catégorie.",
          () -> changed(Signals.CATALOGUE_CATEGORY) || BuildMode.active()));
        steps.add(GuideStep.action(CATALOGUE, someCard(), "Clique sur une carte pour choisir ce bâtiment.",
          () -> cardPicked() || BuildMode.active()));
        final String selected = Signals.current(Signals.CATALOGUE_SELECT);
        steps.add(GuideStep.explain(CATALOGUE, selected == null ? null : Anchors.card(selected),
          "Sur la carte : son prix et la durée du chantier."));
        steps.add(GuideStep.action(CATALOGUE, Anchors.CATALOGUE_PLACE, "Clique sur Placer pour passer en mode construction.", BuildMode::active));
        // The ghost really set down, not just its plan loaded: « Reprendre » takes the player back to this sub-step
        steps.add(GuideStep.action(BUILD, null, "Clique sur le sol, là où tu veux poser le bâtiment.",
          () -> BuildMode.placed() || BuildMode.ordered()));
        // Ends on « Valider la construction » (the order sent), or by leaving the build mode: the guide is then seen
        steps.add(GuideStep.action(BUILD, Anchors.BUILD_CONFIRM, "Valider la construction lance le chantier. Annuler pour sortir sans rien poser.",
          () -> !BuildMode.active() || BuildMode.ordered()));
        return steps;
    }

    /**
     * A category tab that is not the one shown: clicking it really changes the page. Without a known current category
     * the first tab is skipped, as it is the one a catalogue opens on.
     */
    @Nullable
    private static String otherCategory()
    {
        String current = Signals.current(Signals.CATALOGUE_CATEGORY);
        if (current == null)
        {
            current = baseline.get(Signals.CATALOGUE_CATEGORY);
        }
        boolean first = true;
        for (final CatalogueIndex.Need need : CatalogueIndex.Need.values())
        {
            final String id = Anchors.category(need.name());
            final boolean skip = current == null ? first : need.name().equals(current);
            first = false;
            if (!skip && Anchors.visible(id))
            {
                return id;
            }
        }
        return null;
    }

    /**
     * The card shown highest on the screen, other than the one already selected.
     */
    @Nullable
    private static String someCard()
    {
        final String selected = Signals.current(Signals.CATALOGUE_SELECT);
        return Anchors.all().entrySet().stream()
          .filter(e -> e.getKey().startsWith(Anchors.CATALOGUE_CARD) && e.getValue().hidden() == 0)
          .filter(e -> selected == null || !e.getKey().equals(Anchors.card(selected)))
          .min(Comparator.comparingInt((Map.Entry<String, Anchors.Rect> e) -> e.getValue().y()).thenComparingInt(e -> e.getValue().x()))
          .map(Map.Entry::getKey)
          .orElse(null);
    }

    /**
     * Whether the player clicked a card. A category click, and the catalogue's late loading, select the first card by
     * themselves: the selection is then taken again as the new start, so only a click on another card counts.
     */
    private static boolean cardPicked()
    {
        final Screen screen = Minecraft.getInstance().screen;
        if (!(screen instanceof CatalogueScreen))
        {
            return false;
        }
        if (cardPickScreen.get() != screen)
        {
            cardPickScreen = new WeakReference<>(screen);
            cardPick = new CardPick();
        }
        return cardPick.update(Signals.current(Signals.CATALOGUE_CATEGORY), Signals.current(Signals.CATALOGUE_SELECT));
    }

    /**
     * The card-click rule, apart from the screen: fed the catalogue's category and selection at every check.
     */
    static final class CardPick
    {
        private boolean started;
        @Nullable
        private String category;
        @Nullable
        private String start;
        private boolean picked;

        boolean update(@Nullable final String currentCategory, @Nullable final String selection)
        {
            if (picked)
            {
                return true;
            }
            // First look, a category change (its first card selected by the screen), or a selection still unknown
            if (!started || !Objects.equals(currentCategory, category) || start == null)
            {
                started = true;
                category = currentCategory;
                start = selection;
                return false;
            }
            picked = selection != null && !selection.equals(start);
            return picked;
        }
    }

    // --- Town hall hub ---

    private static List<GuideStep> hub()
    {
        // No « recherche » step: there is no research menu on main (conception 0.1)
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.action(HUB, Anchors.hubPage("buildings"), "Les onglets à gauche changent de page. Ouvre Bâtiments : tous les bâtiments de ta colonie.",
          () -> Signals.seen(Signals.HUB_PAGE, "BUILDINGS")));
        steps.add(GuideStep.action(HUB, Anchors.hubPage("intendance"), "Puis l'Intendance : ce que réclament tes citoyens.",
          () -> Signals.seen(Signals.HUB_PAGE, "INTENDANCE")));
        steps.add(GuideStep.explain(HUB, Anchors.HUB_TOOL_TUTORIAL, "L'outil Tutoriel : ton avancement, et de quoi passer ou rejouer les visites guidées."));
        return steps;
    }

    // --- Skill tree (key K) ---

    private static List<GuideStep> arbre()
    {
        final Screen screen = Minecraft.getInstance().screen;
        final boolean readable = SkillsTreeProbe.isSkillsScreen(screen) && SkillsTreeProbe.available(screen);
        final List<GuideStep> steps = new ArrayList<>();
        final String tabs = "Chaque onglet est un arbre : les classes, puis les armes. Change d'onglet.";
        if (readable && SkillsTreeProbe.categoryCount(screen) > 1)
        {
            steps.add(GuideStep.action(SKILLS, Anchors.SKILLS_TABS, tabs, () -> {
                final Screen open = Minecraft.getInstance().screen;
                return open != null && SkillsTreeProbe.categoryChanged(open);
            }));
        }
        else if (!readable)
        {
            // Puffish Skills unreadable: the tab change cannot be seen, the bubble alone explains it
            steps.add(GuideStep.explain(SKILLS, null, tabs));
        }
        final boolean inClasses = readable && SkillsTreeProbe.CLASS_CATEGORY.equals(SkillsTreeProbe.category(screen));
        // Class names: docs/arene-pvp-et-progression.md §7 (Skill Tree RPGs, read in its jar)
        steps.add(GuideStep.explain(SKILLS, null, (inClasses ? "Dans cet arbre" : "Dans l'arbre des classes")
          + ", chaque racine est une classe : arcane, feu, givre, archer, paladin, prêtre, voleur, guerrier. En choisir une ferme les autres."));
        // Vrai sur main et sur feature/rpg-sorts-xp : la source puffish_skills:kill_entity reste (conception 2.13)
        steps.add(GuideStep.explain(SKILLS, readable ? Anchors.SKILLS_POINTS : null,
          "Ici, tes points à dépenser et ta barre d'XP. Chaque niveau gagné rapporte des points. L'XP vient des créatures que tu bats et des progrès de ta colonie : constructions, routes, sièges gagnés."));
        return steps;
    }

    // --- Hôtel des ventes ---

    private static List<GuideStep> hdv()
    {
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.explain(HDV, Anchors.HDV_BUY, "Choisis un article : son prix est dans le bouton d'achat, vert si ta bourse suffit, grisé sinon."));
        steps.add(GuideStep.action(HDV, Anchors.HDV_TAB_SELL, "Ouvre l'onglet Vendre à l'Empire.",
          () -> Signals.seen(Signals.SERVICE_TAB, "vendre") || Minecraft.getInstance().screen instanceof ServiceScreen s && s.sellingTab()));
        steps.add(GuideStep.explain(HDV_SELL, null, "Ici, ce que l'Empire t'achète dans ton sac, au prix écrit dans le bouton."));
        return steps;
    }

    // --- Shops of the city ---

    private static List<GuideStep> boutique()
    {
        final Screen screen = Minecraft.getInstance().screen;
        final List<GuideStep> steps = new ArrayList<>();
        steps.add(GuideStep.explain(SHOP, Anchors.SHOP_BUY, "Choisis un article : son prix est dans le bouton d'achat, vert si ta bourse suffit, grisé sinon."));
        if (screen instanceof ShopScreen shop && (shop.hasCategories() || shop.hasBuyback()))
        {
            final String text = shop.hasCategories() && shop.hasBuyback() ? "Trie par catégorie, ou ouvre Revendre : ce que ce marchand te rachète."
              : shop.hasCategories() ? "Choisis une catégorie pour trier les articles." : "Ouvre Revendre : ce que ce marchand te rachète.";
            steps.add(GuideStep.action(SHOP, Anchors.SHOP_CATEGORY, text, () -> Signals.current(Signals.SHOP_CATEGORY) != null));
        }
        return steps;
    }

    // --- Baselines ---

    private static void touch(final Screen screen, final String... keys)
    {
        if (baselineScreen.get() != screen)
        {
            baselineScreen = new WeakReference<>(screen);
            baseline.clear();
        }
        for (final String key : keys)
        {
            if (!baseline.containsKey(key))
            {
                baseline.put(key, Signals.current(key));
            }
        }
    }

    /**
     * Whether the open screen's signal moved away from what it was when the guide first saw this screen.
     */
    private static boolean changed(final String key)
    {
        final Screen screen = Minecraft.getInstance().screen;
        final String current = Signals.current(key);
        return current != null && baselineScreen.get() == screen && baseline.containsKey(key) && !Objects.equals(current, baseline.get(key));
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Setup
    {
        private Setup()
        {
        }

        @SubscribeEvent
        public static void onClientSetup(final FMLClientSetupEvent event)
        {
            register();
        }
    }
}
