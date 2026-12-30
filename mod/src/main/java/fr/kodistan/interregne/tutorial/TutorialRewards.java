package fr.kodistan.interregne.tutorial;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What each objective pays its town, once (conception tuto-refonte, section 2): 170 Couronnes, 3 crates of wood and 3 of
 * stone in all, no Influence and no rare item. The Mine keeps its 40 Couronnes of stock, the Dépôt its 3 crates.
 */
public final class TutorialRewards
{
    /**
     * One objective's reward.
     *
     * @param couronnes          to the town's treasury
     * @param caissesRegionDepot crates of the region's type into the Dépôt's reserve
     * @param caissesEntrepot    crate id ({@code bois}, {@code pierre}) to count, into the warehouse
     * @param stockMine          Couronnes into the Mine's stock
     * @param objetsEntrepot     item id to count, into the warehouse
     */
    public record Reward(long couronnes, int caissesRegionDepot, Map<String, Integer> caissesEntrepot, long stockMine,
                         Map<String, Integer> objetsEntrepot)
    {
        public Reward
        {
            caissesEntrepot = Map.copyOf(caissesEntrepot);
            objetsEntrepot = Map.copyOf(objetsEntrepot);
        }
    }

    /** Crates of the region's type put into the Dépôt's reserve as soon as it is built during « caisses » (Tutorial.onBuilt). */
    public static final int CAISSES_DEPOT = 3;

    /** Couronnes put into the Mine's stock as soon as it is built during « or » (Tutorial.onBuilt). */
    public static final long STOCK_MINE = 40;

    /** The warehouse's starting items (« stock »): bread and stone tools. */
    public static final Map<String, Integer> DOTATION_OBJETS = Map.of(
      "minecraft:bread", 16,
      "minecraft:stone_pickaxe", 1,
      "minecraft:stone_axe", 1,
      "minecraft:stone_shovel", 1);

    private static final Map<String, Reward> REWARDS = new LinkedHashMap<>();

    static
    {
        REWARDS.put(Parcours.FONDER, coins(5));
        REWARDS.put(Parcours.DIRIGER, coins(5));
        REWARDS.put(Parcours.STOCK, new Reward(10, 0, Map.of(), 0, DOTATION_OBJETS));
        // « loger » and « nourrir » bring exactly the two crates the town hall's level 2 asks (BuildCosts), whatever the order:
        // the Dépôt only makes the region's type
        REWARDS.put(Parcours.LOGER, new Reward(15, 0, Map.of("bois", 1), 0, Map.of()));
        // « binome », « chemins », « murailles » and « decoration » (block B) were taken from « or », « niveau2 », « garnison »
        // and « fin »: the course gave 170 Couronnes in all, 175 with « terraformation »
        REWARDS.put(Parcours.BINOME, coins(0));
        REWARDS.put(Parcours.OR, coins(15));
        REWARDS.put(Parcours.NOURRIR, new Reward(15, 0, Map.of("pierre", 1), 0, Map.of()));
        REWARDS.put(Parcours.CAISSES, coins(10));
        REWARDS.put(Parcours.NIVEAU2, new Reward(20, 0, Map.of("bois", 2, "pierre", 2), 0, Map.of()));
        // One key to press: nothing to pay for
        REWARDS.put(Parcours.CARTE, coins(0));
        // Nothing: « niveau2 » has just brought its price, and the course stays at its ceiling (TutorialRewardsTest)
        REWARDS.put(Parcours.AMELIORER, coins(0));
        REWARDS.put(Parcours.CHEMINS, coins(5));
        // As the path (decision 9.6), on top of the 170
        REWARDS.put(Parcours.TERRAFORMATION, coins(5));
        // Paid by the player on purpose: nothing given back (level 2 has just brought the 20 Couronnes the cure costs)
        REWARDS.put(Parcours.DOLEANCES, coins(0));
        REWARDS.put(Parcours.GARNISON, coins(15));
        REWARDS.put(Parcours.MURAILLES, coins(10));
        REWARDS.put(Parcours.DECORATION, coins(5));
        // Tuto n°2: the war act, on top of the 175
        REWARDS.put(Parcours.DEFENSE, coins(5));
        REWARDS.put(Parcours.VENGEANCE, coins(5));
        REWARDS.put(Parcours.FIN, coins(5));
        REWARDS.put(Parcours.FERME, coins(5));
        REWARDS.put(Parcours.BUCHERON, coins(5));
        REWARDS.put(Parcours.TOUR, coins(5));
        REWARDS.put(Parcours.TAVERNE, coins(5));
        REWARDS.put(Parcours.RELAIS, coins(5));
    }

    private TutorialRewards()
    {
    }

    private static Reward coins(final long couronnes)
    {
        return new Reward(couronnes, 0, Map.of(), 0, Map.of());
    }

    public static Reward of(final String objectifId)
    {
        return REWARDS.getOrDefault(objectifId, coins(0));
    }

    public static long totalCouronnes()
    {
        return REWARDS.values().stream().mapToLong(Reward::couronnes).sum();
    }

    /**
     * Crates of each type put into the warehouse by all the objectives.
     */
    public static Map<String, Integer> totalCaisses()
    {
        final Map<String, Integer> total = new LinkedHashMap<>();
        REWARDS.values().forEach(r -> r.caissesEntrepot().forEach((id, n) -> total.merge(id, n, Integer::sum)));
        return total;
    }

    /**
     * The banner line under an objective's title: « +15 Couronnes, +1 caisse de bois à l'entrepôt ».
     */
    public static String ligne(final String objectifId)
    {
        return ligne(objectifId, true);
    }

    /**
     * @param entrepot whether the town has a warehouse: without one its crates wait for it, and the line says so (T15: « +1
     *                 caisse de bois », then the town hall still asked for it)
     */
    public static String ligne(final String objectifId, final boolean entrepot)
    {
        final Reward reward = of(objectifId);
        final StringBuilder text = new StringBuilder();
        if (reward.couronnes() > 0)
        {
            add(text, "+" + reward.couronnes() + " Couronnes");
        }
        reward.caissesEntrepot().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e ->
          add(text, "+" + e.getValue() + (e.getValue() > 1 ? " caisses de " : " caisse de ") + e.getKey()));
        if (!reward.caissesEntrepot().isEmpty())
        {
            text.append(entrepot ? " à l'entrepôt" : " (à l'entrepôt, une fois bâti)");
        }
        if (reward.caissesRegionDepot() > 0)
        {
            add(text, "+" + reward.caissesRegionDepot() + " caisses au dépôt");
        }
        if (reward.stockMine() > 0)
        {
            add(text, "+" + reward.stockMine() + " Couronnes dans la mine");
        }
        if (!reward.objetsEntrepot().isEmpty())
        {
            add(text, "pain et outils à l'entrepôt");
        }
        return text.toString();
    }

    /**
     * The line of « fonder »: its Couronnes and the treasury the town was founded with, as one figure (the same treasury
     * received both).
     */
    public static String ligneFondation(final long tresor)
    {
        return "+" + (of(Parcours.FONDER).couronnes() + Math.max(0, tresor)) + " Couronnes";
    }

    private static void add(final StringBuilder text, final String part)
    {
        if (!text.isEmpty())
        {
            text.append(", ");
        }
        text.append(part);
    }
}
