package fr.kodistan.interregne.cite.place;

import fr.kodistan.interregne.cite.build.Mat;
import fr.kodistan.interregne.cite.decor.Mats;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What each stall around the fountain sells and shows: its vendor (a catalogue data/interregne/cite_shops/&lt;vendeur&gt;.json),
 * its awning and the three crates of goods on its counter, keyed by the lot id of plan-circulation.json
 * (batiments › etals_de_la_fontaine › lots). Red, green and blue awnings alternate in the order of the ring.
 */
public final class Etals
{
    /**
     * {@code auvent}: the colour of the stall's striped awnings (build/Auvent), sloped against the back, flat in front.
     * {@code caisseA} and {@code caisseB} stand at the ends of the counter, {@code caisseC} in its middle, in front of the
     * vendor: the trade's main goods.
     */
    public record Metier(String vendeur, String auvent, Mat caisseA, Mat caisseB, Mat caisseC)
    {
    }

    public static final Map<String, Metier> METIERS;

    static
    {
        final Map<String, Metier> m = new LinkedHashMap<>();
        m.put("etal_fruits", new Metier("fruitier", "rouge", Mats.CAISSE_POMMES, Mats.CAISSE_BAIES, Mats.CAISSE_POMMES));
        m.put("etal_legumes", new Metier("maraicher", "vert", Mats.CAISSE_LEGUMES, Mats.CAISSE_LEGUMES, Mats.CAISSE_LEGUMES));
        m.put("etal_fromages", new Metier("fromager", "bleu", Mats.CAISSE_FROMAGES, Mats.CAISSE_FROMAGES, Mats.CAISSE_FROMAGES));
        m.put("etal_viande", new Metier("boucher", "rouge", Mats.CAISSE_VIANDE, Mats.CAISSE_VIANDE, Mats.CAISSE_VIANDE));
        m.put("etal_volaille", new Metier("volailler", "vert", Mats.CAISSE_OEUFS, Mats.CAISSE_OEUFS, Mats.CAISSE_OEUFS));
        m.put("etal_poissons", new Metier("poissonnier", "bleu", Mats.CAISSE_POISSONS, Mats.CAISSE_POISSONS, Mats.CAISSE_POISSONS));
        m.put("etal_epices", new Metier("epicier", "rouge", Mats.CAISSE_EPICES, Mats.CAISSE_EPICES, Mats.CAISSE_EPICES));
        m.put("etal_pain", new Metier("boulanger", "vert", Mats.CAISSE_PAINS, Mats.CAISSE_GRAIN, Mats.CAISSE_PAINS));
        METIERS = java.util.Collections.unmodifiableMap(m);
    }

    private Etals()
    {
    }
}
