package fr.kodistan.interregne.ecurie;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The eight breeds of the stables, with the numbers and the texts Duncan validated on the mock-up. {@code type} is the breed
 * of Icy's Better Horses ({@code icys-better-horses:<type>_horse}) and the coats are that mod's ids, default first.
 */
public enum Race
{
    ISLANDAIS("icelandic", "Islandais", "Islandais", "Robuste", 0xFF6CC3EE, "Petit, solide, increvable : parfait pour débuter.", 10, 2.8, 15, 27, 500, "Pied sûr",
      List.of("Rien ne l'englue, il grimpe deux blocs et se soigne tout seul.", "Ni lui ni toi ne gelez.", "Aucun effet négatif ne le touche."),
      "palomino:Palomino", "brown:Brun", "brown_and_white:Brun et blanc", "black:Noir", "black_pinto:Pie noir", "white:Blanc", "silver_dapple:Argent pommelé", "blue_dun:Souris"),
    APPALOOSA("appaloosa", "Appaloosa", "Appaloosa", "Polyvalent", 0xFF7FC97A, "Le compagnon de tous les jours, à l'aise partout.", 11.4, 3.1, 13, 27, 1100, "Œil de nuit",
      List.of("En selle, tu vois dans le noir, et il file sur les chemins.", "Le bétail proche te suit.", "Il nourrit le bétail avec ses sacoches."),
      "brown:Brun", "black:Noir", "gray:Gris", "white:Blanc", "palomino:Palomino"),
    BELGE("belgian", "Belge", "Belge", "Transport", 0xFFE0935A, "Lent, mais il porte deux fois plus que les autres.", 8.9, 2.2, 25, 54, 1500, "Force tranquille",
      List.of("Presque rien ne le fait reculer, et un ami peut monter derrière toi."),
      "flaxen_sorrel:Alezan crins lavés", "dark_sorrel:Alezan foncé", "dapple_sorrel:Alezan pommelé", "mealy_sorrel:Alezan clair", "mahogany_bay:Bai acajou", "bay_roan:Bai rouan",
      "sabino:Sabino", "black:Noir", "smoky_black:Noir fumé"),
    QUARTER("quarter", "Quarter Horse", "Quarter", "Sprint", 0xFFF0705C, "À l'arrêt, puis déjà loin : personne ne part plus vite.", 12.2, 4, 10, 27, 1800, "Départ arrêté",
      List.of("Après un arrêt, il repart 30 % plus vite pendant 5 s.", "Le départ passe à +45 %.", "Il est prêt à repartir plus tôt."),
      "sorrel:Alezan", "brown:Brun", "brown_with_socks:Brun à balzanes", "light_brown:Brun clair", "liver_chestnut:Alezan brûlé", "red_dun:Louvet roux", "grullo:Souris",
      "dapple_grey:Gris pommelé"),
    ARABE("arabian", "Arabe", "Arabe", "Voyage", 0xFFF5B24A, "Jamais fatigué : plus la route est longue, plus il file.", 12.6, 4.4, 10, 27, 2200, "Endurance",
      List.of("Plus il court, plus il accélère : jusqu'à +10 %.", "Jusqu'à +20 %.", "Il atteint sa vitesse bien plus tôt."),
      "silver_grey:Gris argenté", "wild_bay:Bai sauvage", "brown:Brun", "chestnut:Alezan", "sabino_chestnut:Alezan sabino", "rabicano:Rabicano", "bloody_shoulder:Gris truité rouge",
      "black:Noir"),
    ANDALOU("andalusian", "Andalou", "Andalou", "Guerre", 0xFFE9C84E, "Un cheval de bataille qui te protège avant lui-même.", 11.8, 4.9, 18, 27, 2800, "Garde du cavalier",
      List.of("En selle, tu subis moins de dégâts.", "Encore moins de dégâts.", "Seconde chance : il encaisse le coup mortel à ta place."),
      "gray:Gris", "white:Blanc", "pearl:Perle", "rose_grey:Gris rosé", "bay:Bai", "dark_bay:Bai foncé", "flaxen_chestnut:Alezan crins lavés", "azabache:Noir de jais"),
    PURSANG("thoroughbred", "Pur-sang", "Pur-sang", "Vitesse", 0xFFC9E04A, "Le plus rapide de tous, mais fragile.", 14.2, 5.4, 9, 27, 3500, "Pointe de vitesse",
      List.of("Au galop sur terrain plat, des pointes à +35 %.", "Les pointes passent à +50 %.", "Elles durent 5 s au lieu de 3."),
      "blood_bay:Bai cerise", "brown:Brun", "dark_brown:Brun foncé", "red:Roux", "chestnut_chrome:Alezan cuivré", "steel_grey:Gris acier", "jet_black:Noir de jais"),
    FRISON("friesian", "Frison", "Frison", "Prestige", 0xFFB58CF0, "Noir, immense, superbe : tout le monde s'écarte.", 12.2, 4.4, 20, 27, 5000, "Présence",
      List.of("Il calme les créatures en colère autour de toi.", "Même les monstres t'oublient.", "En se cabrant, il repousse ceux d'en face."),
      "jet_black:Noir de jais", "black:Noir", "star:Noir étoilé", "jet_black_blaze:Noir à liste", "brown_black:Noir pangaré", "chocolate:Chocolat");

    public record Robe(String id, String nom)
    {
    }

    public final String       type;
    public final String       nom;
    public final String       court;
    public final String       role;
    public final int          couleur;
    public final String       phrase;
    /** Gallop, in blocks per second. */
    public final double       vitesse;
    /** Jump height, in blocks. */
    public final double       saut;
    public final int          coeurs;
    public final int          coffre;
    public final int          prix;
    public final String       capacite;
    /** What the bond brings: from the purchase, at 40, at 100. */
    public final List<String> lien;
    public final List<Robe>   robes;

    Race(final String type, final String nom, final String court, final String role, final int couleur, final String phrase, final double vitesse, final double saut,
      final int coeurs, final int coffre, final int prix, final String capacite, final List<String> lien, final String... robes)
    {
        this.type = type;
        this.nom = nom;
        this.court = court;
        this.role = role;
        this.couleur = couleur;
        this.phrase = phrase;
        this.vitesse = vitesse;
        this.saut = saut;
        this.coeurs = coeurs;
        this.coffre = coffre;
        this.prix = prix;
        this.capacite = capacite;
        this.lien = lien;
        this.robes = java.util.Arrays.stream(robes).map(r -> new Robe(r.substring(0, r.indexOf(':')), r.substring(r.indexOf(':') + 1))).toList();
    }

    public String entite()
    {
        return "icys-better-horses:" + type + "_horse";
    }

    @Nullable
    public Robe robe(final String id)
    {
        return robes.stream().filter(r -> r.id().equals(id)).findFirst().orElse(null);
    }

    @Nullable
    public static Race de(final String name)
    {
        for (final Race race : values())
        {
            if (race.name().equals(name))
            {
                return race;
            }
        }
        return null;
    }
}
