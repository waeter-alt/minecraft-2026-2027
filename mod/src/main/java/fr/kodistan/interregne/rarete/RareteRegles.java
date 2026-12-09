package fr.kodistan.interregne.rarete;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Règles de rareté, sans rien du jeu : reprises de build_data.py (maquette des boutiques) avec deux corrections
 * (conception B2c §4.2). Le générateur s'en sert pour écrire la data map et la table de relecture, d'où la règle
 * appliquée et les marqueurs « douteux » et « à classer » dans le résultat.
 */
public final class RareteRegles {
    private RareteRegles() {
    }

    public static final double SEUIL_PEU_COMMUN = 400;
    public static final double SEUIL_RARE = 1500;

    /** Espaces de noms des objets propres au projet : leur classement revient à Duncan, sauf correction explicite. */
    public static final Set<String> A_CLASSER = Set.of("interregne", "donjon");

    public static final Set<String> TRESORS = Set.of("minecraft:mending", "minecraft:infinity", "minecraft:silk_touch",
            "minecraft:swift_sneak", "minecraft:soul_speed", "minecraft:frost_walker");

    /** Mot-clé de matériau ; materiau = racine des lingots, pépites, blocs… (null pour une tenue, qui n'en a pas). */
    private record MotCle(String mot, Rarete rarete, @Nullable String materiau) {
    }

    // L'ordre compte : premier mot-clé trouvé, comme dans la maquette.
    private static final List<MotCle> MOTS_CLES = List.of(
            new MotCle("aether", Rarete.LEGENDAIRE, "aether"),
            new MotCle("aeternium", Rarete.LEGENDAIRE, "aeternium"),
            new MotCle("netherite", Rarete.EPIQUE, "netherite"),
            new MotCle("ruby", Rarete.RARE, "ruby"),
            new MotCle("diamond", Rarete.RARE, "diamond"),
            new MotCle("berserker", Rarete.RARE, null),
            new MotCle("assassin", Rarete.RARE, null),
            new MotCle("crusader", Rarete.RARE, null),
            new MotCle("ranger", Rarete.RARE, null),
            new MotCle("prior", Rarete.RARE, null),
            new MotCle("arcane", Rarete.RARE, null),
            new MotCle("fire_robe", Rarete.RARE, null),
            new MotCle("frost", Rarete.RARE, null),
            new MotCle("royal", Rarete.RARE, null),
            new MotCle("golden", Rarete.PEU_COMMUN, "gold"),
            new MotCle("gold_", Rarete.PEU_COMMUN, "gold"),
            new MotCle("iron", Rarete.PEU_COMMUN, "iron"),
            new MotCle("warrior", Rarete.PEU_COMMUN, null),
            new MotCle("rogue", Rarete.PEU_COMMUN, null),
            new MotCle("paladin_armor", Rarete.PEU_COMMUN, null),
            new MotCle("archer_armor", Rarete.PEU_COMMUN, null),
            new MotCle("wizard_robe", Rarete.PEU_COMMUN, null),
            new MotCle("priest_robe", Rarete.PEU_COMMUN, null));

    private static final List<String> FORMES_MATERIAU = List.of("%s", "%s_ingot", "%s_nugget", "%s_block", "%s_gem",
            "%s_scrap", "raw_%s", "raw_%s_block");

    /**
     * @param regle    pourquoi l'objet a cette rareté (colonne de la table)
     * @param douteux  un mot-clé a tranché pour un objet qui n'est ni un équipement ni le matériau lui-même, ou les
     *                 règles le classent sous la rareté que lui donne le jeu (étoile du Nether « commun »…)
     * @param aClasser objet propre au projet sans correction : décision réservée à Duncan
     */
    public record Resultat(Rarete rarete, String regle, boolean douteux, boolean aClasser) {
    }

    /**
     * @param id              identifiant complet de l'objet ("minecraft:iron_sword")
     * @param equipement      l'objet s'abîme ou porte des modificateurs d'attributs
     * @param prixUnitaireMin prix unitaire le plus bas parmi les offres des cite_shops, null s'il n'est vendu nulle part
     * @param corrections     corrections à la main (corrections.json), qui gagnent toujours
     */
    public static Resultat classer(String id, boolean equipement, @Nullable Double prixUnitaireMin,
                                   Map<String, Rarete> corrections) {
        return classer(id, equipement, prixUnitaireMin, null, corrections);
    }

    /**
     * @param natif rareté que le jeu (ou le mod) donne à l'objet, déjà traduite en {@link Rarete} ; null ou commun = rien à
     *              signaler. Elle ne change jamais le classement : un objet classé en dessous est seulement marqué douteux,
     *              pour que Duncan tranche (prendre la rareté du jeu comme plancher serait une règle nouvelle, à lui de la décider).
     */
    public static Resultat classer(String id, boolean equipement, @Nullable Double prixUnitaireMin, @Nullable Rarete natif,
                                   Map<String, Rarete> corrections) {
        final Resultat r = classerSansNatif(id, equipement, prixUnitaireMin, corrections);
        if (r.regle.equals("correction") || natif == null || r.rarete.ordinal() >= natif.ordinal()) return r;
        return new Resultat(r.rarete, r.regle + " (rareté du jeu : " + natif.id() + ")", true, r.aClasser);
    }

    private static Resultat classerSansNatif(String id, boolean equipement, @Nullable Double prixUnitaireMin,
                                             Map<String, Rarete> corrections) {
        final Rarete corrige = corrections.get(id);
        if (corrige != null) return new Resultat(corrige, "correction", false, false);

        final int deuxPoints = id.indexOf(':');
        final String ns = deuxPoints < 0 ? "minecraft" : id.substring(0, deuxPoints);
        final String chemin = deuxPoints < 0 ? id : id.substring(deuxPoints + 1);
        final boolean vanilla = ns.equals("minecraft");
        final boolean aClasser = A_CLASSER.contains(ns);

        for (final MotCle m : MOTS_CLES) {
            if (vanilla ? !chemin.startsWith(m.mot) : !chemin.contains(m.mot)) continue;
            final boolean materiau = m.materiau != null && estMateriau(chemin, m.materiau);
            final boolean sur = equipement || materiau;
            final String regle = "mot-clé " + m.mot + (equipement ? " (équipement)" : materiau ? " (matériau)" : " (douteux)");
            return new Resultat(m.rarete, regle, !sur, aClasser);
        }

        final Rarete parPrix = parPrix(prixUnitaireMin);
        final String regle = prixUnitaireMin == null ? "non vendu"
                : "prix " + formatPrix(prixUnitaireMin) + (parPrix == Rarete.RARE ? " ≥ 1500"
                : parPrix == Rarete.PEU_COMMUN ? " ≥ 400" : " < 400");
        return new Resultat(parPrix, regle, false, aClasser);
    }

    static boolean estMateriau(String chemin, String racine) {
        for (final String forme : FORMES_MATERIAU) {
            if (chemin.equals(forme.formatted(racine))) return true;
        }
        return false;
    }

    public static Rarete parPrix(@Nullable Double prixUnitaireMin) {
        if (prixUnitaireMin == null) return Rarete.COMMUN;
        if (prixUnitaireMin >= SEUIL_RARE) return Rarete.RARE;
        if (prixUnitaireMin >= SEUIL_PEU_COMMUN) return Rarete.PEU_COMMUN;
        return Rarete.COMMUN;
    }

    public static double prixUnitaire(int prix, int quantite) {
        return (double) prix / Math.max(1, quantite);
    }

    /**
     * Rareté d'un enchantement stocké dans un livre.
     *
     * @param enchantement identifiant ("minecraft:mending" ; sans espace de noms = minecraft)
     * @param niveauMax    niveau maximum lu dans le registre (couvre les enchantements des mods)
     */
    public static Rarete livre(String enchantement, int niveau, int niveauMax) {
        final String id = enchantement.indexOf(':') < 0 ? "minecraft:" + enchantement : enchantement;
        if (TRESORS.contains(id) || (niveau >= niveauMax && niveauMax >= 3)) return Rarete.EPIQUE;
        if (niveau >= niveauMax - 1) return Rarete.RARE;
        return Rarete.PEU_COMMUN;
    }

    /** Lit corrections.json : {"id": "rareté", …}. Une valeur inconnue est une erreur, pas un silence. */
    public static Map<String, Rarete> lireCorrections(Reader reader) {
        final JsonObject racine = JsonParser.parseReader(reader).getAsJsonObject();
        final Map<String, Rarete> corrections = new LinkedHashMap<>();
        for (final Map.Entry<String, JsonElement> e : racine.entrySet()) {
            final String valeur = e.getValue().getAsString();
            final Rarete r = Rarete.parId(valeur);
            if (r == null) throw new IllegalArgumentException("corrections.json : rareté inconnue « " + valeur + " » pour " + e.getKey());
            corrections.put(e.getKey(), r);
        }
        return corrections;
    }

    private static String formatPrix(double prix) {
        return prix == Math.rint(prix) ? Long.toString((long) prix) : String.format(java.util.Locale.ROOT, "%.2f", prix);
    }
}
