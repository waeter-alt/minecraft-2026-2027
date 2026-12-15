package fr.kodistan.interregne.tutorial;

import java.util.Map;

/**
 * What each step of the course gives its colony, once, the first time it is done there during the tutorial (conception 2.4).
 * Couronnes go to the colony's regional treasury, not to a player's purse, so nobody can farm them; crates go to the
 * warehouse (a waiting list when it refuses them). No Influence and no rare item: those are Duncan's call.
 * <p>
 * Kept small on purpose: the whole course gives about a third of the founding treasury (170 of 500), less than what its
 * buildings and its legionary cost (about 236), and the crates are exactly what keeps it from getting stuck (Récolte on a new
 * Dépôt, crates of the town hall's level 2). The warehouse's starting stock (Duncan's point 7) is paid once, with its step.
 */
public final class TutorialRewards
{
    /**
     * One step's reward.
     *
     * @param couronnes         Couronnes credited to the regional treasury
     * @param caissesRegionDepot crates of the region's type put in the Dépôt's reserve, so the first Récolte has something
     * @param caissesEntrepot   crates (id "bois", "pierre"…) put in the warehouse
     * @param stockMine         Couronnes put in the Mine's stock, so the first Filons collect is worth a bonus
     * @param objetsEntrepot    items (registry id to count) put in the warehouse's racks
     */
    public record Reward(long couronnes, int caissesRegionDepot, Map<String, Integer> caissesEntrepot, long stockMine,
                         Map<String, Integer> objetsEntrepot)
    {
        public Reward
        {
            caissesEntrepot = Map.copyOf(caissesEntrepot);
            objetsEntrepot = Map.copyOf(objetsEntrepot);
        }

        public Reward(final long couronnes, final int caissesRegionDepot, final Map<String, Integer> caissesEntrepot, final long stockMine)
        {
            this(couronnes, caissesRegionDepot, caissesEntrepot, stockMine, Map.of());
        }
    }

    /**
     * A new Dépôt's reserve is empty (one crate every 300 s at level 1): without these the Récolte would find nothing.
     */
    public static final int CAISSES_DEPOT = 3;

    /**
     * A new Mine makes 100 Couronnes an hour at level 1: without this stock the first Filons collect would be 1 or 2 Couronnes.
     */
    public static final long STOCK_MINE = 40;

    /**
     * The warehouse's starting crates (Duncan's point 7): what a new colony would otherwise wait for from its Dépôt and the
     * market, two of each of the two crates every town hall level asks.
     */
    public static final Map<String, Integer> DOTATION_CAISSES = Map.of("bois", 2, "pierre", 2);

    /**
     * The warehouse's starting items (Duncan's point 7): the player arrives with only the build wand, so a set of stone tools
     * for himself (citizens get theirs from {@code AutoTools}), and a little bread to eat before the Restaurant and the Ferme
     * exist. Modest on purpose: no full stack, no iron. To check against the code before the report states why.
     */
    public static final Map<String, Integer> DOTATION_OBJETS = Map.of(
      "minecraft:bread", 16,
      "minecraft:stone_pickaxe", 1,
      "minecraft:stone_axe", 1,
      "minecraft:stone_shovel", 1);

    private static final Reward SMALL = coins(5);
    private static final Reward MEDIUM = coins(10);

    private static final Map<String, Reward> REWARDS = Map.ofEntries(
      // The town hall is free and the founding already gives 500 Couronnes: symbolic
      Map.entry(Parcours.HOTEL_DE_VILLE, SMALL),
      Map.entry(Parcours.HUB, SMALL),
      // About its price (8): the step costs the player nothing; plus the warehouse's starting stock, shown by its visit
      Map.entry(Parcours.ENTREPOT, new Reward(10, 0, DOTATION_CAISSES, 0, DOTATION_OBJETS)),
      Map.entry(Parcours.DEPOT, new Reward(10, CAISSES_DEPOT, Map.of(), 0)),
      Map.entry(Parcours.RECOLTE, MEDIUM),
      Map.entry(Parcours.BANQUE, MEDIUM),
      Map.entry(Parcours.MINE, new Reward(10, 0, Map.of(), STOCK_MINE)),
      Map.entry(Parcours.FILONS, MEDIUM),
      Map.entry(Parcours.RESIDENCE, SMALL),
      Map.entry(Parcours.RESTAURANT, SMALL),
      Map.entry(Parcours.FERME, SMALL),
      Map.entry(Parcours.BUCHERON, SMALL),
      // Exactly the crates the town hall's level 2 asks (cratesLevel2): the Dépôt only makes the region's type, so without
      // them the next step could be stuck for want of a road or a market
      Map.entry(Parcours.POULAILLER, new Reward(5, 0, Map.of("bois", 1, "pierre", 1), 0)),
      Map.entry(Parcours.HOTEL_DE_VILLE_2, coins(25)),
      // The town hall's level 2 buildings cost 8 each, the Caserne three times that (BuildCosts): about their price, so the
      // course stays a net cost once the legionary (60) is paid
      Map.entry(Parcours.TAVERNE, SMALL),
      Map.entry(Parcours.RELAIS, SMALL),
      Map.entry(Parcours.CASERNE, MEDIUM),
      Map.entry(Parcours.TOUR_DE_GARDE, SMALL),
      Map.entry(Parcours.ACADEMIE, SMALL),
      Map.entry(Parcours.RECRUTEMENT, MEDIUM),
      Map.entry(Parcours.FIN, MEDIUM));

    private TutorialRewards()
    {
    }

    private static Reward coins(final long couronnes)
    {
        return new Reward(couronnes, 0, Map.of(), 0);
    }

    /**
     * The step's reward; nothing for an unknown step (a later chapter adds its own).
     */
    public static Reward of(final String stepId)
    {
        return REWARDS.getOrDefault(stepId, coins(0));
    }

    /**
     * Couronnes the whole course credits to the treasury (Mine stock not included).
     */
    public static long totalCouronnes()
    {
        return REWARDS.values().stream().mapToLong(Reward::couronnes).sum();
    }
}
