package fr.kodistan.interregne.tutorial;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The tutorial's objectives (conception tuto-refonte, section 2) and the pure rules of where a player stands. No MineColonies
 * class here, so JUnit tests every rule.
 * <p>
 * An objective has one to three tasks: BATIR (the town has a building), ACTION (the town did something once) and OUVRIR (this
 * player opened a window of that building himself). BATIR and ACTION belong to the town, shared by its members; OUVRIR
 * belongs to each player. The order is free: an objective is open once those it comes after are done, and one reached early
 * is simply done. Nothing is ever refused.
 * <p>
 * The town's part of an objective (its BATIR and ACTION tasks) is paid once, the first time it is met ({@link Etat#payes});
 * from then on it stays met even if a building is demolished. An objective with only OUVRIR tasks is paid when the first
 * player opens. A window whose building is gone is not asked any more (dispense).
 */
public final class Parcours
{
    public enum Acte
    {
        FONDER, NIVEAU_2, DEFENDRE, GUERRE, DECOUVRIR
    }

    /**
     * One task.
     *
     * @param type   what it asks
     * @param cle    MineColonies building id ({@code warehouse}…) for BATIR and OUVRIR (or {@link #CARTE}), action id for ACTION
     * @param niveau level to reach for BATIR with {@code nombre == 1}; ignored otherwise
     * @param nombre buildings asked for BATIR; above 1 they only need to be placed (site finished or not)
     * @param texte  the task as the card writes it
     */
    public record Tache(Type type, String cle, int niveau, int nombre, String texte)
    {
        public enum Type
        {
            BATIR, ACTION, OUVRIR
        }

        /**
         * Whether the task belongs to the town (BATIR, ACTION) rather than to each player (OUVRIR).
         */
        public boolean deVille()
        {
            return type != Type.OUVRIR;
        }
    }

    /**
     * One objective.
     *
     * @param raison     the pale line under the task on the card, or empty for none
     * @param apres      the objectives it comes after (open once they are all done)
     * @param facultatif an « À découvrir » objective, outside the main course
     */
    public record Objectif(String id, Acte acte, String titre, String raison, List<Tache> taches, List<String> apres, boolean facultatif)
    {
        public Objectif
        {
            taches = List.copyOf(taches);
            apres = List.copyOf(apres);
        }

        /**
         * Whether the objective has town tasks (BATIR or ACTION).
         */
        public boolean aDesTachesDeVille()
        {
            return taches.stream().anyMatch(Tache::deVille);
        }
    }

    /**
     * Where a player and his town stand: everything the rules need, read from the town and the saved data.
     *
     * @param batiments the town's buildings, type id to their levels (sites not finished yet at 0)
     * @param actions   the town's actions done once ({@code recolte}, {@code filons}, {@code recrutement}, {@code fin})
     * @param ouverts   building types whose window this player opened
     * @param payes     objectives whose town part is reached and paid (once per town)
     * @param vus       first-open tips this player has seen
     * @param passe     this player skipped the tutorial
     * @param fini      the town finished the main course
     */
    public record Etat(Map<String, List<Integer>> batiments, Set<String> actions, Set<String> ouverts, Set<String> payes, Set<String> vus,
                       boolean passe, boolean fini)
    {
        public static final Etat VIDE = new Etat(Map.of(), Set.of(), Set.of(), Set.of(), Set.of(), false, false);

        public Etat
        {
            final Map<String, List<Integer>> copy = new LinkedHashMap<>();
            batiments.forEach((type, levels) -> copy.put(type, List.copyOf(levels)));
            batiments = Map.copyOf(copy);
            actions = Set.copyOf(actions);
            ouverts = Set.copyOf(ouverts);
            payes = Set.copyOf(payes);
            vus = Set.copyOf(vus);
        }

        /**
         * Buildings of this type placed, sites included.
         */
        public int poses(final String type)
        {
            final List<Integer> levels = batiments.get(type);
            return levels == null ? 0 : levels.size();
        }

        /**
         * The best level among the town's buildings of this type, 0 without one.
         */
        public int niveau(final String type)
        {
            final List<Integer> levels = batiments.get(type);
            return levels == null ? 0 : levels.stream().mapToInt(Integer::intValue).max().orElse(0);
        }
    }

    // --- Ids ---
    public static final String FONDER    = "fonder";
    public static final String DIRIGER   = "diriger";
    public static final String STOCK     = "stock";
    public static final String BINOME    = "binome";
    public static final String LOGER     = "loger";
    public static final String OR        = "or";
    public static final String NOURRIR   = "nourrir";
    public static final String CAISSES   = "caisses";
    public static final String NIVEAU2   = "niveau2";
    /** The kingdom map, both an objective and the « window » of its OUVRIR task: opened by its key or from the town hall. */
    public static final String CARTE     = "carte";
    public static final String CHEMINS   = "chemins";
    public static final String TERRAFORMATION = "terraformation";
    public static final String AMELIORER = "ameliorer";
    public static final String DOLEANCES = "doleances";
    public static final String GARNISON  = "garnison";
    public static final String MURAILLES = "murailles";
    public static final String DECORATION = "decoration";
    public static final String DEFENSE   = "defense";
    public static final String VENGEANCE = "vengeance";
    public static final String FIN       = "fin";
    public static final String FERME     = "ferme";
    public static final String BUCHERON  = "bucheron";
    public static final String TOUR      = "tour_de_garde";
    public static final String TAVERNE   = "taverne";
    /** Open from the town hall's level that unlocks the kitchen ({@code colony.BuildingUnlocks}). */
    public static final String CUISINE   = "cuisine";
    public static final int NIVEAU_CUISINE = 3;
    public static final String RELAIS    = "relais";
    public static final String ROUTE_IMPERIALE = "route_imperiale";
    /** The three trades of the Relais, each both an objective and its action: met when the caravan leaves, never undone after. */
    public static final String ACHAT_CAISSE = "achat_caisse";
    public static final String VENTE_CAISSE = "vente_caisse";
    public static final String VENTE_OBJET  = "vente_objet";

    /** Action ids. */
    public static final String RECOLTE     = "recolte";
    public static final String FILONS      = "filons";
    public static final String RECRUTEMENT = "recrutement";
    /** An invitation sent, « Je joue seul », or a town already of two (objective {@link #BINOME}). */
    public static final String INVITATION  = "binome";
    public static final String CHEMIN      = "chemin";
    /** A first gesture of the terraforming tool (Aménagements), whatever its mode. */
    public static final String TERRASSEMENT = "terrassement";
    /** A sick citizen cured at the Intendance, paid for. */
    public static final String SOIN        = "soin";
    public static final String MURAILLE    = "muraille";
    /** The road to the Empire opened from the Relais commercial. */
    public static final String ROUTE       = "route";
    /**
     * No road to the Empire can be opened from this town (too far, or no way found): {@link #ROUTE_IMPERIALE} is closed, and
     * the trades after it, until a new attempt starts. Not a task: outside the objectives, like {@link #AMELIORATION_LACHEE}.
     */
    public static final String ROUTE_IMPOSSIBLE = "route.impossible";
    /** A first caravan of the town left, whatever it carries (the page « Les caravanes »). Not a task. */
    public static final String CARAVANE    = "caravane";
    /** A first dish lit in the kitchen (the arrow after its page). */
    public static final String PLAT        = "plat";
    public static final String DECORE      = "decoration";
    /** The rival town's assault repelled (objective {@link #DEFENSE}). */
    public static final String REPOUSSE    = "repousse";
    /** The player's troops sent against the rival town. */
    public static final String ATTAQUE     = "attaque";
    /** The rival town's town hall taken. */
    public static final String CONQUETE    = "conquete";
    /** « Améliore une habitation » let go: the town spent what {@link Amelioration} topped up, too many times. */
    public static final String AMELIORATION_LACHEE = "ameliorer.lachee";
    /** The end card was read (also the action of {@link #FIN}). */
    public static final String LUE         = "fin";
    /** Told to the client only, never kept: the recap of the last war is still to open, the end card waits for it. */
    public static final String BILAN_ATTENDU = "bilan_attendu";

    /** Habitations the « loger » objective asks, placed. */
    public static final int HABITATIONS = 5;
    /** Soldiers of {@link #RECRUTEMENT}, of either kind: the first is paid, the others are free (Duncan, 2026-12-24). */
    public static final int RECRUES = 3;

    private static final List<Objectif> OBJECTIFS = new ArrayList<>();
    private static final Map<String, Objectif> BY_ID = new LinkedHashMap<>();

    static
    {
        add(new Objectif(FONDER, Acte.FONDER, "Fonde ta ville", "Choisis son style et son emplacement.",
          List.of(batir("townhall", 1, 1, "Pose ton hôtel de ville")), List.of(), false));
        add(new Objectif(DIRIGER, Acte.FONDER, "Ouvre ton hôtel de ville", "",
          List.of(ouvrir("townhall", "Ouvre ton hôtel de ville")), List.of(FONDER), false));
        // Opened with « diriger » (conception 8.6): the card follows whichever the player moves first
        add(new Objectif(STOCK, Acte.NIVEAU_2, "Construis un entrepôt", "",
          List.of(batir("warehouse", 1, 1, "Construis un entrepôt"), ouvrir("warehouse", "Ouvre ton entrepôt")), List.of(FONDER), false));
        // Listed before « loger » so that, the warehouse done, the card follows it first (first of the six)
        add(new Objectif(BINOME, Acte.NIVEAU_2, "Invite ton binôme", "À deux, vous dirigez la même ville.",
          List.of(action(INVITATION, "Invite ton binôme")), List.of(DIRIGER), false));
        add(new Objectif(LOGER, Acte.NIVEAU_2, "Loge tes habitants", "",
          List.of(batir("residence", 1, HABITATIONS, "Construis 5 habitations")), List.of(STOCK), false));
        // Right after the houses and just before the path (terraformation v2, E1): the ground is shaped before a path is laid
        // on it, on the same page of the catalogue. Any of the tool's modes does (the tool costs nothing)
        add(new Objectif(TERRAFORMATION, Acte.NIVEAU_2, "Aplanis une zone", "",
          List.of(action(TERRASSEMENT, "Aplanis une zone")), List.of(LOGER), false));
        // Before level 2 (2026-12-20): a town lays its paths as it rises. The end never waits for it, as for the rest of
        // act 2, which the card does not come back to once level 2 is reached
        add(new Objectif(CHEMINS, Acte.NIVEAU_2, "Trace un chemin", "Même court, il compte.",
          List.of(action(CHEMIN, "Trace un chemin")), List.of(TERRAFORMATION), false));
        // The bank first: the Mine's Ramasser is greyed without one
        add(new Objectif(OR, Acte.NIVEAU_2, "Gagne des couronnes", "",
          List.of(batir("banque_regionale", 1, 1, "Construis la banque"), batir("mine_couronnes", 1, 1, "Construis la mine"),
            action(FILONS, "Ramasse les couronnes")), List.of(STOCK), false));
        add(new Objectif(NOURRIR, Acte.NIVEAU_2, "Nourris tes habitants", "",
          List.of(batir("chickenherder", 1, 1, "Construis le poulailler"), batir("cook", 1, 1, "Construis le restaurant")), List.of(STOCK), false));
        // Doable as soon as the crates are there; listed after the three, so the card proposes it last
        add(new Objectif(NIVEAU2, Acte.NIVEAU_2, "Passe ta ville au niveau 2", "",
          List.of(batir("townhall", 2, 1, "Améliore l'hôtel de ville")), List.of(STOCK), false));
        // Level 2 has just unlocked it. Nothing comes after it: neither the war nor the end waits for it
        add(new Objectif(CARTE, Acte.DEFENDRE, "Ouvre la carte", "",
          List.of(ouvrir(CARTE, "Ouvre la carte")), List.of(NIVEAU2), false));
        // The town hall has just shown what upgrading is: the same gesture on another building, before anything else. Any
        // building does (bati); « niveau2 » brings what it costs, and Amelioration what was spent elsewhere
        add(new Objectif(AMELIORER, Acte.DEFENDRE, "Améliore une habitation", "Un lit de plus !",
          List.of(batir("residence", 2, 1, "Améliore une habitation")), List.of(NIVEAU2), false));
        // Doleance keeps one citizen sick, and the cure payable, as long as it is open
        add(new Objectif(DOLEANCES, Acte.DEFENDRE, "Règle une doléance", "Un habitant est malade.",
          List.of(action(SOIN, "Règle une doléance")), List.of(NIVEAU2), false));
        add(new Objectif(GARNISON, Acte.DEFENDRE, "Défends ta ville", "",
          List.of(batir("barracks", 1, 1, "Construis la caserne"), batir("combatacademy", 1, 1, "Construis l'académie"),
            action(RECRUTEMENT, "Recrute " + RECRUES + " soldats")), List.of(NIVEAU2), false));
        // The town's first trace is free (wall, towers and first gate, walls.WallRegistry): said before he traces, so that
        // he surrounds his whole town instead of the shortest wall that passes (critique B8)
        add(new Objectif(MURAILLES, Acte.DEFENDRE, "Dresse une muraille", "Offerte, quelle que soit sa taille : entoure toute ta ville.",
          List.of(action(MURAILLE, "Trace une muraille")), List.of(NIVEAU2), false));
        // After level 2 (tour 1, T3): level 2's crates come from « loger » and « nourrir »; done earlier, it still counts
        add(new Objectif(CAISSES, Acte.DEFENDRE, "Produis des caisses", "Ton dépôt fabrique les caisses de ta région. Les autres s'échangent avec tes alliés ou s'achètent à l'Empire, au Relais commercial.",
          List.of(batir("depot_regional", 1, 1, "Construis le dépôt"), action(RECOLTE, "Récolte les caisses")), List.of(NIVEAU2), false));
        add(new Objectif(DECORATION, Acte.DEFENDRE, "Décore ta ville", "Choisis celle qui te plaît.",
          List.of(action(DECORE, "Construis une décoration")), List.of(NIVEAU2), false));
        // Tuto n°2 (tutoriel-2): a rival town attacks once the town can defend itself, then the player takes revenge
        add(new Objectif(DEFENSE, Acte.GUERRE, "Repousse l'attaque", "Une ville rivale attaque la tienne.",
          List.of(action(REPOUSSE, "Repousse l'attaque")), List.of(AMELIORER, DOLEANCES, GARNISON, MURAILLES, CAISSES, DECORATION), false));
        add(new Objectif(VENGEANCE, Acte.GUERRE, "Venge-toi", "Des renforts t'attendent.",
          List.of(action(ATTAQUE, "Attaque la ville rivale"), action(CONQUETE, "Prends son hôtel de ville")),
          List.of(DEFENSE), false));
        add(new Objectif(FIN, Acte.DEFENDRE, "Et maintenant ?", "Ta ville tient debout !",
          List.of(action(LUE, "Lis la suite")), List.of(VENGEANCE), false));
        // The Relais and its road first (Duncan). After the wall: the road to the Empire starts at its gate (walls, then Relais, then road)
        add(new Objectif(RELAIS, Acte.DECOUVRIR, "Construis un relais commercial", "",
          List.of(batir("relais_commercial", 1, 1, "Construis un relais")), List.of(MURAILLES), true));
        add(new Objectif(ROUTE_IMPERIALE, Acte.DECOUVRIR, "Ouvre la route impériale",
          "Depuis ton Relais commercial : tes caravanes vendent et achètent des caisses à l'Empire.",
          List.of(action(ROUTE, "Ouvre la route impériale")), List.of(RELAIS), true));
        add(new Objectif(ACHAT_CAISSE, Acte.DECOUVRIR, "Achète une caisse", "L'Empire t'offre la première.",
          List.of(action(ACHAT_CAISSE, "Achète une caisse")), List.of(ROUTE_IMPERIALE), true));
        add(new Objectif(VENTE_CAISSE, Acte.DECOUVRIR, "Vends une caisse", "",
          List.of(action(VENTE_CAISSE, "Vends une caisse")), List.of(ACHAT_CAISSE), true));
        add(new Objectif(VENTE_OBJET, Acte.DECOUVRIR, "Vends un objet", "Choisis dans ton entrepôt.",
          List.of(action(VENTE_OBJET, "Vends un objet")), List.of(VENTE_CAISSE), true));
        // Before the other optional ones: level 3 has just unlocked it, it was proposed four buildings later
        add(new Objectif(CUISINE, Acte.DECOUVRIR, "Cuisine un plat", "",
          List.of(batir("kitchen", 1, 1, "Construis une cuisine"), action(PLAT, "Active un plat")), List.of(NIVEAU2), true));
        add(new Objectif(FERME, Acte.DECOUVRIR, "Construis une ferme", "",
          List.of(batir("farmer", 1, 1, "Construis une ferme")), List.of(STOCK), true));
        add(new Objectif(BUCHERON, Acte.DECOUVRIR, "Construis un bûcheron", "",
          List.of(batir("lumberjack", 1, 1, "Construis un bûcheron")), List.of(STOCK), true));
        add(new Objectif(TOUR, Acte.DECOUVRIR, "Construis une tour de garde", "",
          List.of(batir("guardtower", 1, 1, "Construis une tour")), List.of(NIVEAU2), true));
        add(new Objectif(TAVERNE, Acte.DECOUVRIR, "Construis une taverne", "",
          List.of(batir("tavern", 1, 1, "Construis une taverne")), List.of(NIVEAU2), true));
    }

    private Parcours()
    {
    }

    private static Tache batir(final String type, final int niveau, final int nombre, final String texte)
    {
        return new Tache(Tache.Type.BATIR, type, niveau, nombre, texte);
    }

    private static Tache action(final String id, final String texte)
    {
        return new Tache(Tache.Type.ACTION, id, 0, 1, texte);
    }

    private static Tache ouvrir(final String type, final String texte)
    {
        return new Tache(Tache.Type.OUVRIR, type, 0, 1, texte);
    }

    private static void add(final Objectif objectif)
    {
        if (BY_ID.putIfAbsent(objectif.id(), objectif) != null)
        {
            throw new IllegalStateException("Objectif du tutoriel en double : " + objectif.id());
        }
        OBJECTIFS.add(objectif);
    }

    // --- The table ---

    /**
     * Every objective, in the table's order (the main course, then the optional ones).
     */
    public static List<Objectif> objectifs()
    {
        return List.copyOf(OBJECTIFS);
    }

    @Nullable
    public static Objectif byId(@Nullable final String id)
    {
        return id == null ? null : BY_ID.get(id);
    }

    /**
     * The page of the Relais where one of its objectives is done (the card's « où » line), or null for any other objective.
     */
    @Nullable
    public static String ou(final String objectifId)
    {
        return switch (objectifId)
        {
            case ROUTE_IMPERIALE, ACHAT_CAISSE, VENTE_CAISSE -> "Relais commercial › Empire";
            case VENTE_OBJET -> "Relais commercial › Ventes";
            default -> null;
        };
    }

    /**
     * The building types an OUVRIR task asks: the only windows the server records.
     */
    public static Set<String> fenetres()
    {
        final Set<String> types = new LinkedHashSet<>();
        for (final Objectif objectif : OBJECTIFS)
        {
            objectif.taches().stream().filter(t -> t.type() == Tache.Type.OUVRIR).forEach(t -> types.add(t.cle()));
        }
        return types;
    }

    /**
     * The action ids of the course.
     */
    public static Set<String> actionsConnues()
    {
        final Set<String> ids = new LinkedHashSet<>();
        for (final Objectif objectif : OBJECTIFS)
        {
            objectif.taches().stream().filter(t -> t.type() == Tache.Type.ACTION).forEach(t -> ids.add(t.cle()));
        }
        return ids;
    }

    // --- Tasks ---

    /** An upgrade other than the town hall's: any building but the town hall meets it, the one named is only the one shown. */
    public static boolean ameliorer(final Tache tache)
    {
        return tache.type() == Tache.Type.BATIR && tache.nombre() == 1 && tache.niveau() > 1 && !tache.cle().equals("townhall");
    }

    /**
     * Whether the town's buildings meet a BATIR task right now: a building at the level, or enough placed for a count.
     */
    static boolean bati(final Tache tache, final Map<String, ? extends Collection<Integer>> batiments)
    {
        if (ameliorer(tache))
        {
            return batiments.entrySet().stream().anyMatch(e -> !e.getKey().equals("townhall") && e.getValue().stream().anyMatch(level -> level >= tache.niveau()));
        }
        final Collection<Integer> levels = batiments.get(tache.cle());
        if (levels == null)
        {
            return false;
        }
        if (tache.nombre() > 1)
        {
            return levels.size() >= tache.nombre();
        }
        return levels.stream().anyMatch(level -> level >= Math.max(1, tache.niveau()));
    }

    /**
     * Whether the town part of an objective is met: paid already, or all its town tasks met now.
     */
    public static boolean villeAtteinte(final Objectif objectif, final Etat etat)
    {
        if (etat.payes().contains(objectif.id()))
        {
            return true;
        }
        for (final Tache tache : objectif.taches())
        {
            if (tache.deVille() && !tacheDeVilleFaite(tache, etat))
            {
                return false;
            }
        }
        return true;
    }

    private static boolean tacheDeVilleFaite(final Tache tache, final Etat etat)
    {
        return switch (tache.type())
        {
            case BATIR -> bati(tache, etat.batiments()) || ameliorer(tache) && etat.actions().contains(AMELIORATION_LACHEE);
            case ACTION -> etat.actions().contains(tache.cle());
            case OUVRIR -> false;
        };
    }

    /**
     * Whether a task is done for this player. A town task of an objective already paid stays done; an OUVRIR task is done
     * when the player opened such a window, or waived when the town has no building of that type left once the objective's
     * town part is met (demolished).
     */
    public static boolean tacheFaite(final Tache tache, final Etat etat)
    {
        final Objectif objectif = objectifDe(tache);
        if (tache.type() == Tache.Type.OUVRIR)
        {
            if (etat.ouverts().contains(tache.cle()))
            {
                return true;
            }
            return objectif != null && etat.poses(tache.cle()) == 0 && objectif.aDesTachesDeVille() && villeAtteinte(objectif, etat);
        }
        return objectif != null && etat.payes().contains(objectif.id()) || tacheDeVilleFaite(tache, etat);
    }

    /** The town's action its {@code n}-th recruit of the tutorial ticks: the last one is the task itself. */
    public static String recrue(final int n)
    {
        return n >= RECRUES ? RECRUTEMENT : RECRUTEMENT + "." + n;
    }

    /** Recruits of the tutorial so far, dead or alive, {@link #RECRUES} at most. */
    public static int recrues(final Set<String> actions)
    {
        for (int n = RECRUES; n > 0; n--)
        {
            if (actions.contains(recrue(n)))
            {
                return n;
            }
        }
        return 0;
    }

    /**
     * How far a task is, out of {@link Tache#nombre()}: buildings placed for a count, else 0 or 1.
     */
    public static int avancement(final Tache tache, final Etat etat)
    {
        if (tacheFaite(tache, etat))
        {
            return tache.nombre();
        }
        if (tache.type() == Tache.Type.BATIR && tache.nombre() > 1)
        {
            return Math.min(tache.nombre(), etat.poses(tache.cle()));
        }
        return 0;
    }

    @Nullable
    private static Objectif objectifDe(final Tache tache)
    {
        for (final Objectif objectif : OBJECTIFS)
        {
            for (final Tache other : objectif.taches())
            {
                if (other.equals(tache))
                {
                    return objectif;
                }
            }
        }
        return null;
    }

    // --- Objectives ---

    /**
     * Whether an objective is done for this player: every task done.
     */
    public static boolean fait(final Objectif objectif, final Etat etat)
    {
        return objectif.taches().stream().allMatch(t -> tacheFaite(t, etat));
    }

    /**
     * The objectives done for this player, in the table's order.
     */
    public static List<Objectif> faits(final Etat etat)
    {
        return OBJECTIFS.stream().filter(o -> fait(o, etat)).toList();
    }

    /**
     * Whether an objective is open: not done, and those it comes after done (by this player, or paid for his town). The road
     * to the Empire is not while none is possible, nor the kitchen while it is locked: the card would hold the player on a
     * step he cannot do.
     */
    public static boolean ouvert(final Objectif objectif, final Etat etat)
    {
        if (fait(objectif, etat) || ROUTE_IMPERIALE.equals(objectif.id()) && etat.actions().contains(ROUTE_IMPOSSIBLE)
              || CUISINE.equals(objectif.id()) && etat.niveau("townhall") < NIVEAU_CUISINE
              // Never opened by the time the rival attacks: the card has better to say from then on
              || CARTE.equals(objectif.id()) && (ouvert(BY_ID.get(DEFENSE), etat) || fait(BY_ID.get(DEFENSE), etat)))
        {
            return false;
        }
        for (final String id : objectif.apres())
        {
            final Objectif before = BY_ID.get(id);
            if (before != null && !fait(before, etat) && !etat.payes().contains(id))
            {
                return false;
            }
        }
        return true;
    }

    /**
     * The open objectives, in the table's order.
     */
    public static List<Objectif> ouverts(final Etat etat)
    {
        return OBJECTIFS.stream().filter(o -> ouvert(o, etat)).toList();
    }

    /**
     * The objective the card details: the last one the player (or his town) moved, while it is still open; else the first
     * open one of the main course in the table's order; else the first open optional one; the end card only once nothing
     * else is open. Null once nothing is open.
     */
    @Nullable
    public static Objectif suivi(final Etat etat, @Nullable final String dernierAvance)
    {
        return suivi(etat, dernierAvance, false);
    }

    /**
     * What « niveau2 » waits for before it is followed (decision 9.6: binôme, path, gold, and the step that comes right
     * before the path); it stays payable all along.
     */
    public static final List<String> AVANT_NIVEAU2 = List.of(BINOME, TERRAFORMATION, CHEMINS, OR);

    /**
     * The objective followed. « niveau2 » leads as soon as the town has what its level 2 costs (crates and Couronnes, read
     * by the client) AND the binôme, the terraforming, the path and the gold are done (decision 9.6): followed earlier, the single line of
     * the card hid them and the player never knew they existed (critique B2). The upgrade is never refused meanwhile.
     */
    @Nullable
    public static Objectif suivi(final Etat etat, @Nullable final String dernierAvance, final boolean niveau2Pret)
    {
        final Objectif niveau2 = BY_ID.get(NIVEAU2);
        if (niveau2Pret && ouvert(niveau2, etat) && AVANT_NIVEAU2.stream().allMatch(id -> fait(BY_ID.get(id), etat)))
        {
            return niveau2;
        }
        // The rival beaten, the course is over: the end card says so at once, the optional ones come after it (T7)
        final Objectif fin = BY_ID.get(FIN);
        if (fin != null && ouvert(fin, etat))
        {
            return fin;
        }
        // The rival does not wait: its act is never hidden by a path or a binôme left undone
        final List<Objectif> ouverts = ouverts(etat);
        for (final Objectif objectif : ouverts)
        {
            if (objectif.acte() == Acte.GUERRE)
            {
                return objectif;
            }
        }
        // Level 2 bought early: what is left of act 2 stays on the card (G14), save the binôme: a player alone may leave it
        final boolean apresNiveau2 = niveau2 != null && fait(niveau2, etat);
        final Objectif dernier = byId(dernierAvance);
        if (dernier != null && ouvert(dernier, etat) && !(apresNiveau2 && dernier.id().equals(BINOME)))
        {
            return dernier;
        }
        for (final Objectif objectif : ouverts)
        {
            if (!objectif.facultatif() && !(apresNiveau2 && objectif.id().equals(BINOME)))
            {
                return objectif;
            }
        }
        for (final Objectif objectif : ouverts)
        {
            if (objectif.facultatif())
            {
                return objectif;
            }
        }
        return ouverts.isEmpty() ? null : ouverts.get(0);
    }

    /** The trade with the Empire, step by step. */
    private static final List<String> COMMERCE = List.of(RELAIS, ROUTE_IMPERIALE, ACHAT_CAISSE, VENTE_CAISSE, VENTE_OBJET);

    /**
     * What the card follows once this step of the trade with the Empire is done: the next one, even while the main course is
     * unfinished (a Relais built early). Null out of the trade, at its end, or while the town cannot pay the road.
     */
    @Nullable
    public static Objectif suiteCommerce(@Nullable final Objectif fini, final Etat etat, final boolean routePayable)
    {
        if (fini == null || !COMMERCE.contains(fini.id()) || !fait(fini, etat))
        {
            return null;
        }
        for (final String id : COMMERCE)
        {
            final Objectif suite = BY_ID.get(id);
            if (ouvert(suite, etat))
            {
                return id.equals(ROUTE_IMPERIALE) && !routePayable ? null : suite;
            }
        }
        return null;
    }

    /**
     * The first task not done of an objective, or null.
     */
    @Nullable
    public static Tache tache(@Nullable final Objectif objectif, final Etat etat)
    {
        if (objectif == null)
        {
            return null;
        }
        for (final Tache tache : objectif.taches())
        {
            if (!tacheFaite(tache, etat))
            {
                return tache;
            }
        }
        return null;
    }

    /**
     * Objectives whose reward is due now: town part met (with an OUVRIR done for one with no town task) and not paid yet.
     * The caller pays them and adds them to {@link Etat#payes}.
     */
    public static List<Objectif> aPayer(final Etat etat)
    {
        final List<Objectif> due = new ArrayList<>();
        for (final Objectif objectif : OBJECTIFS)
        {
            if (etat.payes().contains(objectif.id()))
            {
                continue;
            }
            final boolean met = objectif.aDesTachesDeVille() ? villeAtteinte(objectif, etat) : fait(objectif, etat);
            if (met)
            {
                due.add(objectif);
            }
        }
        return due;
    }

    /**
     * Whether the main course is done for the town: the end objective paid.
     */
    public static boolean termine(final Set<String> payes)
    {
        return payes.contains(FIN);
    }

    /**
     * The objectives whose state differs between two moments, for the « last moved » objective: a task newly done, or a
     * count that went up.
     */
    public static List<Objectif> avances(final Etat avant, final Etat apres)
    {
        final List<Objectif> moved = new ArrayList<>();
        for (final Objectif objectif : OBJECTIFS)
        {
            for (final Tache tache : objectif.taches())
            {
                if (avancement(tache, apres) > avancement(tache, avant))
                {
                    moved.add(objectif);
                    break;
                }
            }
        }
        return moved;
    }

    // --- Speed ---

    /**
     * Whether a site of this type to this level is sped up: a BATIR task of an objective, optional ones included, whose town
     * part is not paid yet. A second warehouse once « stock » is paid, or a warehouse at level 2, is not.
     */
    public static boolean isAccelerated(final Etat etat, final String type, final int niveau)
    {
        for (final Objectif objectif : OBJECTIFS)
        {
            if (etat.payes().contains(objectif.id()))
            {
                continue;
            }
            for (final Tache tache : objectif.taches())
            {
                if (tache.type() == Tache.Type.BATIR && tache.cle().equals(type) && Math.max(1, tache.niveau()) == niveau)
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The building types the followed objective still asks (the catalogue's full gold stars; the other open objectives'
     * get a pale one, T5).
     */
    public static Set<String> demandes(final Etat etat, @Nullable final Objectif suivi)
    {
        final Set<String> types = new LinkedHashSet<>();
        if (suivi == null || !ouvert(suivi, etat))
        {
            return types;
        }
        for (final Tache tache : suivi.taches())
        {
            if (tache.type() == Tache.Type.BATIR && !tacheFaite(tache, etat) && etat.poses(tache.cle()) < tache.nombre())
            {
                types.add(tache.cle());
            }
        }
        return types;
    }

    /**
     * The building types the open objectives still ask and the town has not placed in the number wanted (catalogue stars).
     */
    public static Set<String> demandes(final Etat etat)
    {
        final Set<String> types = new LinkedHashSet<>();
        // The optional ones only once the end is reached: before, their stars sent the player off the course
        final boolean finAtteinte = termine(etat.payes()) || ouvert(byId(FIN), etat);
        for (final Objectif objectif : ouverts(etat))
        {
            if (objectif.facultatif() && !finAtteinte)
            {
                continue;
            }
            for (final Tache tache : objectif.taches())
            {
                if (tache.type() == Tache.Type.BATIR && !tacheFaite(tache, etat) && etat.poses(tache.cle()) < tache.nombre())
                {
                    types.add(tache.cle());
                }
            }
        }
        return types;
    }
}
