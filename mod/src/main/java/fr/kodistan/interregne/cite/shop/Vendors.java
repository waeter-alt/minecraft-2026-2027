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
        NAMES.put("palefrenier", "Palefrenier");
        NAMES.put("commissaire_priseur", "Commissaire-priseur");
        NAMES.put("croupier", "Croupier-changeur");
        NAMES.put("maitre_archer", "Maître archer");
        NAMES.put("portier_portails", "Portier des portails");
        NAMES.put("banquier", "Banquier");
        NAMES.put("crieur_marche", "Crieur du marché");
        NAMES.put("colporteur", "Colporteur");
        // Figurants: no shop, they only give the city its crowd (see Figurants)
        NAMES.put("garde_imperial", "Garde impérial");
        NAMES.put("passant", "Passant");
        NAMES.put("passante", "Passante");
        NAMES.put("bourgeois", "Bourgeois");
        NAMES.put("ouvrier", "Ouvrier");
        NAMES.put("courtisan", "Courtisan");
        NAMES.put("menestrel", "Ménestrel");
        NAMES.put("pretre", "Prêtre");
    }

    /**
     * The figurants that stroll about their post (the others stand where they were put).
     */
    public static final java.util.Set<String> WALKERS = java.util.Set.of("passant", "passante", "bourgeois", "ouvrier");

    public static final List<String> IDS = List.copyOf(NAMES.keySet());

    private Vendors()
    {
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
