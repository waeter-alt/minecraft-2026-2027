package fr.kodistan.interregne.cite.shop;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The vendors of the imperial city. Their ids are frozen (mod/docs/cite-imperiale-architecture.md): a structure places a
 * vendor by id ({@code site.vendor(…, "armurier")}), its catalogue is data/interregne/cite_shops/&lt;id&gt;.json and its skin
 * textures/entity/vendeur/&lt;id&gt;.png, so renaming one breaks the three at once.
 */
public final class Vendors
{
    private static final Map<String, String> NAMES = new LinkedHashMap<>();

    static
    {
        NAMES.put("armurier", "Armurier");
        NAMES.put("mage", "Mage");
        NAMES.put("enchanteur", "Enchanteur");
        NAMES.put("apothicaire", "Apothicaire");
        NAMES.put("marchand_bazar", "Marchand du bazar");
        NAMES.put("joaillier", "Joaillier");
        NAMES.put("aubergiste", "Aubergiste");
        NAMES.put("forgeron", "Forgeron");
        // Behind the stables' counter: the id dates from when he also kept the boxes, and existing worlds hold it
        NAMES.put("palefrenier", "Sellier");
        NAMES.put("garde_ecuries", "Palefrenier");
        NAMES.put("marchand_chevaux", "Marchand de chevaux");
        NAMES.put("commissaire_priseur", "Commissaire-priseur");
        NAMES.put("croupier", "Croupier-changeur");
        NAMES.put("maitre_archer", "Maître archer");
        NAMES.put("portier_portails", "Portier des portails");
        NAMES.put("banquier", "Banquier");
        NAMES.put("crieur_marche", "Crieur du marché");
        NAMES.put("colporteur", "Colporteur");
        // Closed archery range: the game master who starts a round (maitre_archer keeps selling the gear); the Crown Warehouses' clerk
        NAMES.put("maitre_du_tir", "Maître du tir");
        NAMES.put("commis_entrepots", "Commis des Entrepôts");
        // The market's stalls around the fountain (place/Etals): trade names only
        NAMES.put("fruitier", "Fruitier");
        NAMES.put("poissonnier", "Poissonnier");
        NAMES.put("boucher", "Boucher");
        NAMES.put("fromager", "Fromager");
        NAMES.put("boulanger", "Boulanger");
        NAMES.put("maraicher", "Maraîcher");
        NAMES.put("volailler", "Volailler");
        NAMES.put("epicier", "Épicier");
        // Figurants: no shop, they only give the city its crowd (see Figurants)
        NAMES.put("garde_imperial", "Garde impérial");
        // The palace guards: a few short lines (dialogues.json), nothing written above them (ShopkeeperEntity.anonyme)
        NAMES.put("garde_palais", "Garde du palais");
        NAMES.put("passant", "Passant");
        NAMES.put("passante", "Passante");
        NAMES.put("bourgeois", "Bourgeois");
        NAMES.put("ouvrier", "Ouvrier");
        // The crowd's children (FouleSim.ROLE_ENFANT): never placed as an entity, the name only heads their lines
        NAMES.put("enfant", "Enfant");
        NAMES.put("courtisan", "Courtisan");
        NAMES.put("menestrel", "Ménestrel");
        NAMES.put("pretre", "Prêtre");
    }

    /**
     * NPCs with no name drawn above them, whether or not they have lines (the palace guards do, since 2026-12-22).
     */
    public static final java.util.Set<String> MUETS = java.util.Set.of("garde_palais");

    /**
     * The passers-by of the old crowd of entities, now walked by the clients without any entity (cite/foule).
     */
    public static final java.util.Set<String> STROLLERS = java.util.Set.of("passant", "passante", "bourgeois", "ouvrier");

    /**
     * The figurants that stroll about their post (the others stand where they were put): nobody, since the crowd walks on
     * the clients; the strollers again only under the measuring switch ({@link fr.kodistan.interregne.cite.foule.FouleMode}),
     * so a world "before" costs the server what the old crowd cost.
     */
    public static final java.util.Set<String> WALKERS = fr.kodistan.interregne.cite.foule.FouleMode.entites() ? STROLLERS : java.util.Set.of();

    public static final List<String> IDS = List.copyOf(NAMES.keySet());

    /**
     * Vendors that wear another vendor's skin until their own is painted (vendor id → id of the skin worn). Every other
     * vendor has its own textures/entity/vendeur/&lt;id&gt;.png. An entry here is a debt, to be listed in the report, except
     * {@code enfant}: no vendor entity ever bears that id, the crowd's children wear the skins of
     * {@link fr.kodistan.interregne.cite.foule.FouleSim#PEAUX_ENFANTS} (textures/entity/foule/), so its vendor skin is
     * never drawn and only answers the rule that every id has one.
     */
    public static final Map<String, String> SKIN_ALIASES = Map.of("enfant", "passant", "marchand_chevaux", "colporteur", "palefrenier", "forgeron");

    /**
     * The id of the skin this vendor wears: its own, or the one its alias names.
     */
    public static String skin(final String id)
    {
        return SKIN_ALIASES.getOrDefault(id, id);
    }

    private Vendors()
    {
    }

    /**
     * What a vendor offers, in two or three words, for those whose name does not say it: written under the name.
     */
    private static final Map<String, String> VENTES = Map.of(
      "mage", "Bâtons et robes",
      "marchand_bazar", "Sacs à dos et outils",
      "colporteur", "Vivres et lanternes",
      "forgeron", "Outils et réparations",
      "maitre_archer", "Arcs et arbalètes",
      "maitre_du_tir", "Stand de tir",
      "commissaire_priseur", "Hôtel des ventes",
      "commis_entrepots", "Caisses de marchandises",
      "crieur_marche", "Prix des caisses");

    /** The line under the vendor's name, empty when the name is enough. */
    public static String vente(final String id)
    {
        return VENTES.getOrDefault(id, "");
    }

    public static boolean walks(final String id)
    {
        return WALKERS.contains(id);
    }

    public static boolean known(final String id)
    {
        return NAMES.containsKey(id);
    }

    /**
     * The name shown above the vendor's head (a catalogue's "nom" wins over it).
     */
    public static String name(final String id)
    {
        final String name = NAMES.get(id);
        if (name != null)
        {
            return name;
        }
        final String words = id.replace('_', ' ');
        return words.isEmpty() ? "Marchand" : Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }
}
