package fr.kodistan.interregne.client.tutorial;

import fr.kodistan.interregne.InterregneMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Where the tutorial's targets are on screen this frame. The mod's screens draw in immediate mode (their {@code Hit}s are
 * rebuilt every frame), so there is no widget to point at: a screen calls {@link #mark} on the same line, with the same
 * values, as the {@code Hit} of the button. Cleared before each screen render, read by the tutorial's bubbles after it.
 * <p>
 * Ids are a closed list (the constants and builders below): a typo in a screen would otherwise leave a guide without its
 * spotlight and nobody would notice. Unknown ids are dropped with a log line.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class Anchors
{
    // --- Catalogue and build mode ---
    /** Prefix of a catalogue category: {@link #category(String)}. */
    public static final String CATALOGUE_CATEGORY = "catalogue.categorie.";
    /** Prefix of a catalogue card: {@link #card(String)}. */
    public static final String CATALOGUE_CARD     = "catalogue.carte.";
    public static final String CATALOGUE_PLACE    = "catalogue.placer";
    /** « Ouvrir », under the card of a type the town already built. */
    public static final String CATALOGUE_OPEN     = "catalogue.ouvrir";
    /** The STYLE button. */
    public static final String CATALOGUE_STYLE    = "catalogue.style";
    /** The whole column of categories (large zone: its core is the first tabs). */
    public static final String CATALOGUE_CATEGORIES = "catalogue.categories";
    /** The grid of cards (large zone: its core is the first row). */
    public static final String CATALOGUE_LIST     = "catalogue.liste";
    /** The right column: name and text of the selected building. */
    public static final String CATALOGUE_DESCRIPTION = "catalogue.description";
    /** The PRICE block: Couronnes and duration. */
    public static final String CATALOGUE_PRICE    = "catalogue.prix";
    public static final String BUILD_CONFIRM      = "construction.valider";
    /** The hand-traced path's card, at the head of the amenities. */
    public static final String CATALOGUE_PATH     = "catalogue.chemin";
    /** The terraforming tool's card, beside the path's. */
    public static final String CATALOGUE_TERRA    = "catalogue.terraformation";
    /** « Tracer la muraille » in the catalogue's Murailles category, while it can be pressed. */
    public static final String CATALOGUE_WALL_TRACE = "catalogue.muraille.tracer";
    /** The path dock's hint while fewer than two points are set. */
    public static final String BUILD_PATH_HINT    = "construction.chemin.consigne";
    /** The path dock's « Valider le chemin », once two points are set. */
    public static final String BUILD_PATH_CONFIRM = "construction.chemin.valider";
    /** The terraforming dock's validation (« Aplanir », « Lisser »), once a zone is set. */
    public static final String BUILD_TERRA_CONFIRM = "construction.terra.valider";
    /** The walls planner's main button (« Bâtir » and its price, or the reason it waits). */
    public static final String WALL_PLAN_BUILD    = "muraille.construire";
    /** The key card on the left of the build mode. */
    public static final String BUILD_KEYS         = "construction.commandes";
    /** The Reprendre / Valider dock. */
    public static final String BUILD_DOCK         = "construction.dock";
    /** The build mode's Catalogue button: stays clickable during the course's placing. */
    public static final String BUILD_CATALOGUE    = "construction.catalogue";
    /** The ghost and its green door arrow, projected on screen (large zone: its core is the ghost without its margin). */
    public static final String BUILD_GHOST        = "construction.fantome";
    // --- Huts ---
    public static final String FARM_CROP          = "ferme.culture";
    public static final String DEPOT_HARVEST      = "depot.recolter";
    public static final String DEPOT_RESERVE      = "depot.reserve";
    public static final String DEPOT_CASH         = "depot.encaisser";
    /** The first button of the Récolte game's result, which cashes with the bonus. */
    public static final String DEPOT_BONUS        = "depot.encaisser-bonus";
    /** The Mine's big « Ramasser » button, which starts the Filons game. */
    public static final String MINE_PLAY          = "mine.jouer";
    /** The first button of the Filons' result screen, which cashes with the bonus. */
    public static final String MINE_CASH          = "mine.encaisser";
    /** A hut window's left column: its pages. */
    public static final String HUT_NAV            = "hut.nav";
    /** A hut window's tools: Coffre, Aide, Colonie, Carte. */
    public static final String HUT_TOOLS          = "hut.outils";
    /** A hut window's « Passer au niveau n » column. */
    public static final String HUT_LEVEL          = "hut.niveau";
    /** The « Améliorer » button of that column. */
    public static final String HUT_UPGRADE        = "hut.ameliorer";
    /** A hut window's « Réparer, démolir… ». */
    public static final String HUT_REPAIR         = "hut.reparer";
    /** A hut window's middle column (large zone: its core is the title and the first line). */
    public static final String HUT_BODY           = "hut.corps";
    /** The warehouse's « Rechercher… » field: a text field, typing passes while it is the target. */
    public static final String WAREHOUSE_SEARCH   = "entrepot.recherche";
    public static final String WAREHOUSE_STORE    = "entrepot.ranger";
    /** The warehouse's racks (large zone: its core is the first rack). */
    public static final String WAREHOUSE_LIST     = "entrepot.liste";
    /** The Académie de combat's line of places. */
    public static final String GARRISON_PLACES    = "garnison.places";
    /** The Académie de combat's « Recruter un légionnaire » button. */
    public static final String GARRISON_RECRUIT   = "garnison.recruter";
    // --- Hub ---
    /** Prefix of a hub page: {@link #hubPage(String)}. */
    public static final String HUB_PAGE           = "hub.page.";
    public static final String HUB_TOOL_TUTORIAL  = "hub.outil.tutoriel";
    /** The treasury's Couronnes in the hub's header. */
    public static final String HUB_TREASURY       = "hub.entete.tresor";
    /** The « Niveau n » button of the hub's header. */
    public static final String HUB_LEVEL          = "hub.niveau";
    /** The « À régler » banner, only when it shows. */
    public static final String HUB_SETTLE         = "hub.aregler";
    /** The « Passer au niveau n » block. */
    public static final String HUB_UPGRADE        = "hub.amelioration";
    /** The « Améliorer » button (Duncan's point 13). */
    public static final String HUB_UPGRADE_BUTTON = "hub.ameliorer";
    /** The tiles Citoyens, Bonheur… */
    public static final String HUB_TILES          = "hub.tuiles";
    /** The tools at the bottom of the hub's column. */
    public static final String HUB_TOOLS          = "hub.outils";
    /** The « Membres » tool of the hub's column. */
    public static final String HUB_TOOL_MEMBERS   = "hub.outil.membres";
    /** The « Carte » tool of the hub's column. */
    public static final String HUB_TOOL_CARTE     = "hub.outil.carte";
    /** « Tout régler » of the Intendance page's grievances, while it can be paid. */
    public static final String HUB_GRIEVANCES_PAY = "hub.doleances.regler";
    /** « Tout reconstruire » on the hub's overview, while the town has ruins. */
    public static final String HUB_REBUILD        = "hub.reconstruire";
    /** « Attaquer » on the rival town's card of the diplomacy page (tuto n°2). */
    public static final String DIPLO_ATTAQUER     = "diplomatie.attaquer";
    /** The button that sends the troops, on the window « Attaquer » against the rival town. */
    public static final String ATTAQUER_VALIDER   = "attaquer.valider";
    /** « Inviter un joueur » on the members' page, while the town has a free place. */
    public static final String MEMBERS_INVITE     = "membres.inviter";
    // --- City ---
    public static final String HDV_BUY            = "hdv.acheter";
    public static final String HDV_TAB_SELL       = "hdv.onglet.vendre";
    public static final String SHOP_BUY           = "boutique.acheter";
    public static final String SHOP_CATEGORY      = "boutique.categorie";
    // --- Skill tree (computed by reflection on Puffish Skills) ---
    public static final String SKILLS_TABS        = "arbre.onglets";
    public static final String SKILLS_POINTS      = "arbre.points";
    /**
     * The tree, lit by its centre around the start node only: the probe marks the whole area with that centre as its
     * core, and {@link #LIT_CORE} keeps the core (the whole area left no room for the bubble off it).
     */
    public static final String SKILLS_ZONE        = "arbre.zone";
    // --- Our buildings' own windows, under these reserved prefixes ---
    public static final String PREFIX_BANQUE      = "banque.";
    public static final String PREFIX_RELAIS      = "relais.";
    public static final String PREFIX_CASERNE     = "caserne.";
    public static final String PREFIX_TOUR        = "tour.";
    public static final String PREFIX_TAVERNE     = "taverne.";
    public static final String PREFIX_CUISINE     = "cuisine.";
    /** The bank's hero card: the town's treasury against the bank's cap. */
    public static final String BANQUE_TRESOR      = PREFIX_BANQUE + "tresor";
    /** The bank's « Verser mes … au trésor » button. */
    public static final String BANQUE_VERSER      = PREFIX_BANQUE + "verser";
    /** The Relais' hero card: the contracts under way against its capacity. */
    public static final String RELAIS_CONTRATS    = PREFIX_RELAIS + "contrats";
    /** « Ouvrir la route impériale » on the Relais' Empire tab ({@code RelaisBody.ANCHOR_ROUTE}). */
    public static final String RELAIS_ROUTE       = PREFIX_RELAIS + "route";
    /** The Relais' « Carte du royaume » button. */
    public static final String RELAIS_CARTE       = PREFIX_RELAIS + "carte";
    /** The Relais' Empire and Ventes tabs, in the window's left column. */
    public static final String RELAIS_ONGLET_EMPIRE = PREFIX_RELAIS + "onglet.empire";
    public static final String RELAIS_ONGLET_VENTES = PREFIX_RELAIS + "onglet.ventes";
    /** The Empire tab's « Acheter » and « Vendre » panes. */
    public static final String RELAIS_VOLET_ACHETER = PREFIX_RELAIS + "volet.acheter";
    public static final String RELAIS_VOLET_VENDRE  = PREFIX_RELAIS + "volet.vendre";
    /** The button that sends the caravan (« Acheter · Offerte », a sale's), only while it can be pressed. */
    public static final String RELAIS_ENVOYER     = PREFIX_RELAIS + "envoyer";
    /** An item to pick on the Ventes tab. */
    public static final String RELAIS_OBJET       = PREFIX_RELAIS + "objet";
    /** « Vendre la cargaison », only while it can be pressed. */
    public static final String RELAIS_CARGAISON   = PREFIX_RELAIS + "cargaison";
    /** The dish the kitchen's recipes page proposes, then its « Activer » button. */
    public static final String CUISINE_PLAT       = PREFIX_CUISINE + "plat";
    public static final String CUISINE_ACTIVER    = PREFIX_CUISINE + "activer";
    // --- Style gallery and the town's name (founding) ---
    /** The style gallery's pictures, as one zone. */
    public static final String STYLE_CARDS        = "style.cartes";
    /** The gallery's « Choisir ce style » button. */
    public static final String STYLE_CHOOSE       = "style.choisir";
    /** The name field of our founding window. */
    public static final String TOWN_NAME_FIELD    = "ville.nom";
    /** The second button of a pair whose main one is a target (« Rejouer »): only there for the arrows to avoid it. */
    public static final String PAIR_SECOND        = "paire.second";
    /** The « Fonder la ville » button. */
    public static final String TOWN_NAME_CONFIRM  = "ville.fonder";

    private static final Set<String> FIXED = Set.of(CATALOGUE_PLACE, CATALOGUE_OPEN, CATALOGUE_STYLE, CATALOGUE_CATEGORIES, CATALOGUE_LIST, CATALOGUE_DESCRIPTION,
      CATALOGUE_PRICE, BUILD_CONFIRM, BUILD_KEYS, BUILD_DOCK, BUILD_CATALOGUE, BUILD_GHOST, FARM_CROP, DEPOT_HARVEST, DEPOT_RESERVE, DEPOT_CASH, DEPOT_BONUS,
      MINE_PLAY, MINE_CASH, HUT_NAV, HUT_TOOLS, HUT_LEVEL, HUT_UPGRADE, HUT_REPAIR, HUT_BODY, WAREHOUSE_SEARCH, WAREHOUSE_STORE, WAREHOUSE_LIST,
      GARRISON_PLACES, GARRISON_RECRUIT, HUB_TOOL_TUTORIAL, HUB_TREASURY, HUB_LEVEL, HUB_SETTLE, HUB_UPGRADE, HUB_UPGRADE_BUTTON, HUB_TILES,
      HUB_TOOLS, HDV_BUY, HDV_TAB_SELL, SHOP_BUY, SHOP_CATEGORY, SKILLS_TABS, SKILLS_POINTS, SKILLS_ZONE, STYLE_CARDS, STYLE_CHOOSE, TOWN_NAME_FIELD,
      TOWN_NAME_CONFIRM, PAIR_SECOND, HUB_TOOL_MEMBERS, HUB_TOOL_CARTE, HUB_GRIEVANCES_PAY, MEMBERS_INVITE, CATALOGUE_PATH, CATALOGUE_TERRA, CATALOGUE_WALL_TRACE, BUILD_PATH_HINT,
      BUILD_PATH_CONFIRM, BUILD_TERRA_CONFIRM, WALL_PLAN_BUILD, HUB_REBUILD, DIPLO_ATTAQUER, ATTAQUER_VALIDER);
    /** The counters top right, during their visit ({@code InterregneHud.Compteur} name follows). */
    public static final String PREFIX_COMPTEUR = "compteur.";
    /** What an arrow must not cover, though nothing ever points at it. */
    public static final String PREFIX_VOISIN = "voisin.";
    private static final Set<String> PREFIXES = Set.of(PREFIX_COMPTEUR, PREFIX_VOISIN, CATALOGUE_CATEGORY, CATALOGUE_CARD, HUB_PAGE, PREFIX_BANQUE, PREFIX_RELAIS, PREFIX_CASERNE,
      PREFIX_TOUR, PREFIX_TAVERNE, PREFIX_CUISINE);
    /** Targets that are text fields: keys reach the screen while one of them is the target of an action. */
    private static final Set<String> TYPING = Set.of(WAREHOUSE_SEARCH, TOWN_NAME_FIELD);

    /**
     * The default core of each large zone, from the zone itself, when the screen does not mark one: the part that must
     * stay visible for the bubble to make sense (conception 2.3). Fixed here once, before the screens' tasks.
     */
    private static final Map<String, java.util.function.UnaryOperator<Rect>> CORES = Map.of(
      CATALOGUE_CATEGORIES, r -> top(r, 36),
      CATALOGUE_LIST, r -> top(r, 44),
      CATALOGUE_DESCRIPTION, r -> top(r, 28),
      HUT_BODY, r -> top(r, 28),
      WAREHOUSE_LIST, r -> top(r, 30),
      BUILD_GHOST, r -> centre(r, 0.5));

    /**
     * A target on screen, in GUI units.
     *
     * @param hidden -1 when the target is scrolled above its clip area, 1 below, 0 when it shows
     */
    public record Rect(int x, int y, int width, int height, int hidden)
    {
        public boolean contains(final double mx, final double my)
        {
            return hidden == 0 && mx >= x && mx < x + width && my >= y && my < y + height;
        }

        public int centerX()
        {
            return x + width / 2;
        }

        public int centerY()
        {
            return y + height / 2;
        }
    }

    /**
     * Large zones of which only the core is lit: the zone covers nearly the whole screen, so a bubble kept off it has no
     * room and one kept off its core still sits on what it presents (default n° 10 of tutoriel-1b: light a smaller zone).
     */
    private static final Set<String> LIT_CORE = Set.of(SKILLS_ZONE);

    private static final Map<String, Rect> FRAME = new HashMap<>();
    /** Cores marked by the screens this frame, over the defaults of {@link #CORES}. */
    private static final Map<String, Rect> CORE_FRAME = new HashMap<>();
    private static final Set<String> warned = new java.util.HashSet<>();
    /** What a target is called (« l'entrepôt »), told by its screen: a bubble that sends to it out of sight names it. */
    private static final Map<String, String> NOMS = new HashMap<>();

    public static void nommer(final String id, final String nom)
    {
        NOMS.put(id, nom);
    }

    @Nullable
    public static String nom(@Nullable final String id)
    {
        return id == null ? null : NOMS.get(id);
    }

    private Anchors()
    {
    }

    public static String category(final String need)
    {
        return CATALOGUE_CATEGORY + need.toLowerCase(Locale.ROOT);
    }

    public static String card(final String buildingId)
    {
        return CATALOGUE_CARD + buildingId;
    }

    public static String hubPage(final String page)
    {
        return HUB_PAGE + page.toLowerCase(Locale.ROOT);
    }

    /**
     * The target {@code id} is drawn at this rectangle this frame, fully on screen.
     */
    public static void mark(final String id, final int x, final int y, final int width, final int height)
    {
        if (known(id))
        {
            FRAME.put(id, new Rect(x, y, width, height, 0));
            CORE_FRAME.remove(id);
        }
    }

    /**
     * The target {@code id} is drawn inside a scrolled area whose visible band is {@code clipTop..clipBottom}: it only
     * counts as shown if it is wholly inside, otherwise the overlay points at the edge with « Fais défiler ».
     */
    public static void mark(final String id, final int x, final int y, final int width, final int height, final int clipTop, final int clipBottom)
    {
        if (!known(id))
        {
            return;
        }
        CORE_FRAME.remove(id);
        final int hidden = y < clipTop ? -1 : y + height > clipBottom ? 1 : 0;
        FRAME.put(id, hidden == 0 ? new Rect(x, y, width, height, 0)
          : new Rect(x, hidden < 0 ? clipTop : clipBottom - 1, width, 1, hidden));
    }

    /**
     * The large zone {@code id} is drawn at this rectangle, and the part that must stay visible under the bubble (its core)
     * at {@code core}: the bubble may cover the rest of the zone, never the core (conception 2.3).
     */
    public static void mark(final String id, final int x, final int y, final int width, final int height, final int coreX, final int coreY,
      final int coreWidth, final int coreHeight)
    {
        if (!known(id))
        {
            return;
        }
        final Rect core = new Rect(coreX, coreY, coreWidth, coreHeight, 0);
        if (LIT_CORE.contains(id))
        {
            FRAME.put(id, core);
            CORE_FRAME.remove(id);
            return;
        }
        FRAME.put(id, new Rect(x, y, width, height, 0));
        CORE_FRAME.put(id, core);
    }

    /**
     * The core of a large zone marked this frame: the one the screen marked, else the default of its id, else null (a
     * target without core: the bubble keeps off the whole of it).
     */
    @Nullable
    public static Rect core(final String id)
    {
        final Rect marked = CORE_FRAME.get(id);
        if (marked != null)
        {
            return marked;
        }
        final Rect rect = FRAME.get(id);
        final java.util.function.UnaryOperator<Rect> rule = CORES.get(id);
        return rect == null || rule == null || rect.hidden() != 0 ? null : rule.apply(rect);
    }

    /**
     * Whether this target is a text field: keys reach the screen while it is the target of an action.
     */
    public static boolean typing(@Nullable final String id)
    {
        return id != null && TYPING.contains(id);
    }

    static Rect top(final Rect r, final int height)
    {
        return new Rect(r.x(), r.y(), r.width(), Math.min(r.height(), height), 0);
    }

    static Rect centre(final Rect r, final double share)
    {
        final int w = Math.max(1, (int) Math.round(r.width() * share));
        final int h = Math.max(1, (int) Math.round(r.height() * share));
        return new Rect(r.x() + (r.width() - w) / 2, r.y() + (r.height() - h) / 2, w, h, 0);
    }

    /**
     * The target as marked during this frame's render, or null. Read after the screen drew (the overlay, the guides).
     */
    @Nullable
    public static Rect get(final String id)
    {
        return FRAME.get(id);
    }

    /**
     * Whether the target shows on screen, not scrolled away.
     */
    public static boolean visible(final String id)
    {
        final Rect rect = FRAME.get(id);
        return rect != null && rect.hidden() == 0;
    }

    /**
     * Whether the target was marked this frame at all, shown or scrolled away: the screen that holds it is open.
     */
    public static boolean present(final String id)
    {
        return FRAME.containsKey(id);
    }

    /**
     * Every target marked this frame (UiShot reports them).
     */
    public static Map<String, Rect> all()
    {
        return Map.copyOf(FRAME);
    }

    public static boolean known(final String id)
    {
        if (FIXED.contains(id))
        {
            return true;
        }
        for (final String prefix : PREFIXES)
        {
            if (id.startsWith(prefix) && id.length() > prefix.length())
            {
                return true;
            }
        }
        if (warned.add(id))
        {
            InterregneMod.LOGGER.warn("Tutoriel : ancre inconnue « {} », ignorée", id);
        }
        return false;
    }

    // Before every listener: the screen's render marks this frame's targets after it
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderPre(final ScreenEvent.Render.Pre event)
    {
        FRAME.clear();
        CORE_FRAME.clear();
    }

    @SubscribeEvent
    public static void onClosing(final ScreenEvent.Closing event)
    {
        FRAME.clear();
        CORE_FRAME.clear();
    }
}
