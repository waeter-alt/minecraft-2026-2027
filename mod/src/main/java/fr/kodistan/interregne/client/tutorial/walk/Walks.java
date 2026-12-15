package fr.kodistan.interregne.client.tutorial.walk;

import fr.kodistan.interregne.client.tutorial.Guides.GuideStep;
import fr.kodistan.interregne.tutorial.FirstOpen;
import fr.kodistan.interregne.tutorial.Parcours;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The registry of the walkthroughs, screen by screen (conception tutoriel-1b, 2.4). The content lives in one class per
 * screen of this package ({@code CatalogueWalk}, {@code HutWalk}, {@code WarehouseWalk}…); the engine ({@code Guides})
 * only asks this registry for the sub-steps and composes them into the course's guides and the first-open guides.
 * <p>
 * <b>How a walk class registers.</b> In its own {@code @EventBusSubscriber(bus = MOD, value = CLIENT)} handler of
 * {@code FMLClientSetupEvent}: {@code Walks.register(Walks.ENTREPOT_ID, ctx -> …)}. No shared file is touched. A later
 * registration replaces an earlier one. A walk not registered falls back to the engine's own short version.
 * <p>
 * <b>What each id is asked for</b> (the engine composes them in this order):
 * <ul>
 * <li>a building step of the course, before its objective: {@link #CATALOGUE} (the catalogue's sections, first time),
 * {@link #POSE} (category, card, description, Placer), {@link #CONSTRUCTION} (the build mode, first time),
 * {@link #POSE_BUILD} (ground, Valider, the farm's crop);</li>
 * <li>a building step once its objective is reached: the player opens the building's window himself (clic on its hut
 * block), then {@link #HUTTE} (any hut's window, first time) and {@link #batiment(String)} for the building's type;</li>
 * <li>step « hub »: {@link #HUB}; step « hôtel de ville niveau 2 »: {@link #HUB_AMELIORER}; step « recrutement »:
 * {@link #RECRUTEMENT}; the skill tree, the Hôtel des ventes and the shops: {@link #ARBRE}, {@link #HDV},
 * {@link #BOUTIQUE}.</li>
 * </ul>
 * The engine restricts the course's visit to the window of the right building type: a walk's own screen predicate may
 * stay broad ({@code s instanceof HutScreen}).
 * <p>
 * <b>Sub-steps.</b> {@link GuideStep#explain} (a lit zone or none, a bubble and « Suivant ») or {@link GuideStep#action}
 * (validated by the real state, no « Suivant »). A walk that happens once is remembered by the server: the engine sends
 * {@code SEEN <id>} when its last bubble is read ({@link #seenIdOf}), the ids being in {@link FirstOpen#ALL}.
 */
public final class Walks
{
    /** The catalogue's sections, first time: STYLE, categories, list, description, price, Placer. */
    public static final String CATALOGUE    = FirstOpen.CATALOGUE;
    /** The course's actions in the catalogue for the step's building: category, card, description, Placer. */
    public static final String POSE         = "pose";
    /** The build mode, first time: controls, the ghost and its green door arrow, Reprendre / Valider. */
    public static final String CONSTRUCTION = FirstOpen.CONSTRUCTION;
    /** The course's actions in the build mode: ground, Valider (and the farm's crop). */
    public static final String POSE_BUILD   = "pose_construction";
    /** Any hut's window, first time: pages, body, level column, « Réparer, démolir… », tools. */
    public static final String HUTTE        = FirstOpen.HUTTE;
    /** The town hall's hub, its real visit (Duncan's point 5). */
    public static final String HUB          = FirstOpen.HUB;
    /** Step « hôtel de ville niveau 2 »: the action on « Améliorer » in the hub. */
    public static final String HUB_AMELIORER = "hub_ameliorer";
    /** Step « recrutement », on the Académie de combat's window: places, price, then « Recruter un légionnaire ». */
    public static final String RECRUTEMENT  = "recrutement";
    public static final String ARBRE        = FirstOpen.ARBRE;
    public static final String HDV          = FirstOpen.HDV;
    public static final String BOUTIQUE     = FirstOpen.BOUTIQUE;

    /**
     * What a walk is built for.
     *
     * @param etape      the course's step it is shown for, or null outside the course (first-open)
     * @param building   the building type concerned ({@code "warehouse"}), or null
     * @param name       its practical name with article (« l'Entrepôt »), or empty
     * @param actionDone the colony already did the step's action (a 2nd player): a walk then shows its explanations only,
     *                   never the action (he is never made to recruit again from the treasury)
     */
    public record Context(@Nullable Parcours.Etape etape, @Nullable String building, String name, boolean actionDone)
    {
        public static final Context NONE = new Context(null, null, "", false);

        public static Context of(@Nullable final String building)
        {
            return new Context(null, building, "", false);
        }
    }

    /**
     * A walk: its sub-steps for this context, in order. Called every frame: keep it cheap.
     */
    @FunctionalInterface
    public interface Walk
    {
        List<GuideStep> steps(Context context);
    }

    private static final Map<String, Walk> WALKS = new ConcurrentHashMap<>();

    private Walks()
    {
    }

    public static void register(final String id, final Walk walk)
    {
        WALKS.put(id, walk);
    }

    public static void register(final String id, final Supplier<List<GuideStep>> steps)
    {
        WALKS.put(id, context -> steps.get());
    }

    /**
     * The walk of a building's own window: {@code batiment:<type>}.
     */
    public static String batiment(final String buildingType)
    {
        return "batiment:" + buildingType;
    }

    public static boolean has(final String id)
    {
        return WALKS.containsKey(id);
    }

    /**
     * The registered walk's sub-steps, or null when nothing is registered under this id.
     */
    @Nullable
    public static List<GuideStep> steps(final String id, final Context context)
    {
        final Walk walk = WALKS.get(id);
        return walk == null ? null : walk.steps(context);
    }

    /**
     * The registered walk's sub-steps, or the engine's fallback.
     */
    public static List<GuideStep> steps(final String id, final Context context, final Supplier<List<GuideStep>> fallback)
    {
        final List<GuideStep> steps = steps(id, context);
        return steps != null ? steps : fallback.get();
    }

    /**
     * The once-only id ({@link FirstOpen}) of a building's own walk, or null when the building has none.
     */
    @Nullable
    public static String seenIdOf(final String buildingType)
    {
        return switch (buildingType)
        {
            case "warehouse" -> FirstOpen.ENTREPOT;
            case "depot_regional" -> FirstOpen.DEPOT;
            case "mine_couronnes" -> FirstOpen.MINE;
            case "banque_regionale" -> FirstOpen.BANQUE;
            case "relais_commercial" -> FirstOpen.RELAIS;
            case "barracks" -> FirstOpen.CASERNE;
            case "guardtower" -> FirstOpen.TOUR;
            case "tavern" -> FirstOpen.TAVERNE;
            case "combatacademy" -> FirstOpen.GARNISON;
            default -> null;
        };
    }

    /**
     * The building types whose window has a first-open walk of its own ({@link #seenIdOf} not null).
     */
    public static final List<String> OWN_WALKS = List.of("warehouse", "depot_regional", "mine_couronnes", "banque_regionale", "relais_commercial",
      "barracks", "guardtower", "tavern", "combatacademy");
}
