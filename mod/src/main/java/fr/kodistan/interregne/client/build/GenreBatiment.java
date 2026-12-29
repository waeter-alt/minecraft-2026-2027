package fr.kodistan.interregne.client.build;

import java.util.Set;

/**
 * Le genre du nom de chaque bâtiment, tel que le catalogue l'écrit, pour accorder « Habitation déplacée ». Un type absent des deux
 * listes est accordé au masculin ; GenreBatimentTest refuse qu'il en manque un.
 */
public final class GenreBatiment
{
    private static final Set<String> FEMININS = Set.of(
      "residence", "tavern", "farmer", "kitchen", "baker", "plantation", "miner", "simplequarry", "mediumquarry", "largequarry",
      "netherworker", "sawmill", "smeltery", "postbox", "stash", "guardtower", "barracks", "barrackstower", "archery", "combatacademy",
      "school", "library", "university", "builder", "deliveryman", "banque_regionale", "mine_couronnes", "ecurie");

    private static final Set<String> MASCULINS = Set.of(
      "townhall", "hospital", "graveyard", "chickenherder", "cowboy", "shepherd", "swineherder", "rabbithutch", "fisherman", "beekeeper",
      "cook", "lumberjack", "crusher", "sifter", "stonemason", "blacksmith", "fletcher", "stonesmeltery", "glassblower", "concretemixer",
      "dyer", "mechanic", "composter", "florist", "alchemist", "enchanter", "warehouse", "mysticalsite", "relais_commercial",
      "depot_regional");

    private GenreBatiment()
    {
    }

    static boolean classe(final String type)
    {
        return FEMININS.contains(type) != MASCULINS.contains(type);
    }

    static boolean feminin(final String type)
    {
        return FEMININS.contains(type);
    }

    /**
     * @param nom le nom du catalogue, pas celui que le joueur a donné : c'est lui dont on connaît le genre
     */
    static String bandeau(final String type, final String nom)
    {
        return nom + (feminin(type) ? " déplacée" : " déplacé");
    }
}
