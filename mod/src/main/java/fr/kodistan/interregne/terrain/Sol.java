package fr.kodistan.interregne.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Sol automatique sous un bâtiment : le noyau pur (aucune classe Minecraft), calculé à l'identique par le client
 * (aperçu du fantôme) et par le serveur (terrassement). Conception : {@code docs/oneshot/terraformation-v2-conception.md}
 * 2.2.
 *
 * <h2>Forme</h2>
 * <ul>
 *   <li><b>Plateforme</b> : l'emprise, la colonne qui la touche, et un tablier irrégulier d'une à trois colonnes, mis à P,
 *   ou au haut du relief que le plan pose lui-même sur sa colonne de bord la plus proche ({@link Bords}, butte de La Comté) ;
 *   le talus part de cette même hauteur.
 *   Le tablier est rempli jusqu'à {@link #remblaiTablier} (la profondeur d'une faille), le reste de la marge jusqu'à
 *   {@code ravinProfondeur} seulement.</li>
 *   <li><b>Talus</b> : autour, une colonne n'est touchée que si son sol sort de {@code [P − e, P + e]}, où l'écart {@code e}
 *   croît avec la distance (comptée sur un rectangle aux coins arrondis, plus un bruit ; sur pente forte, comptée pas à
 *   pas à un coût irrégulier, voir {@link #AVANCEE}) à raison de {@code pente} blocs
 *   par colonne. Deux colonnes voisines n'ont jamais plus d'un bloc d'écart permis de différence. Une marche que ce
 *   rapprochement laisse entre deux colonnes du talus (replat au pied d'une falaise à portée, ou au bord d'une chute) est
 *   raccordée en rampe ({@code rampe}) : le replat monte à la rencontre de la falaise rabotée, ou descend vers la chute
 *   remblayée. Le talus ne fait que des marches d'un bloc.</li>
 *   <li><b>Marge et pente</b> : tirées du relief de la marge, pas de l'emprise. La marge grandit par paliers de
 *   {@link #PALIER} jusqu'à {@code margeMax} : on garde le premier palier dont l'anneau extérieur (ses deux dernières
 *   colonnes) est au repos à 95 % avec la pente douce ; si aucun ne suffit, la plus grande marge et la plus petite pente
 *   (par pas de 0,05, 1 bloc par colonne au plus) qui met cet anneau au repos.</li>
 *   <li><b>Hors d'atteinte</b> : ce qui dépasse encore dans l'anneau extérieur, et tout creux de la marge à remonter de plus
 *   de {@code ravinProfondeur}, est laissé tel quel. Le talus s'arrête contre ces colonnes comme contre un obstacle
 *   (intouchable, {@link #BATI}, eau, inconnue) : la colonne haute d'une marche de 2 ou plus ainsi créée est
 *   {@link Nature#SOUTENEMENT}, un escarpement que le terrassier habille. Plus aucun refus pour le relief.</li>
 * </ul>
 *
 * <h2>Drapeaux d'une colonne</h2>
 * <ul>
 *   <li>{@link #INTOUCHABLE} : dur. Jamais écrite, nulle part, et ignorée des statistiques. C'est ce que dit
 *   {@link SondeSol.Intouchable} (hors de la ville, ou dans la boîte au niveau max d'un AUTRE bâtiment élargie d'un bloc,
 *   voir {@link RegleSol}), plus toute colonne sans sol (vide jusqu'au bas du monde).</li>
 *   <li>{@link #BATI} : le bloc de sol n'est pas naturel (bloc de joueur, chemin, route). Ignorée des statistiques ; à la
 *   pose, sous le bâtiment et la colonne qui le touche ({@code distance ≤ 1}), elle est NIVELÉE à P comme le reste ;
 *   partout ailleurs (tablier, talus) c'est un obstacle, jamais touché. À l'entretien elle n'est touchée nulle part.</li>
 *   <li>{@link #EAU} : {@code sol} = surface de l'eau, {@code lit} = premier bloc solide dessous. Sous le bâtiment
 *   ({@code distance ≤ 1}) : comblée jusqu'à P, comptée depuis {@code lit}. Ailleurs : intacte, sauf {@link Nature#DIGUE}.</li>
 *   <li>{@link #LAVE} : refus sous le bâtiment, intacte ailleurs.</li>
 *   <li>{@link #ARBRE} : un tronc naturel se dresse sur ce sol.</li>
 *   <li>{@link #INCONNU} : chunk non chargé (client seulement : le serveur charge avant de lire). Dans l'emprise + 6 :
 *   verdict {@link Verdict#INCONNU} ; plus loin : un obstacle, et le plan est {@link Plan#partiel}.</li>
 * </ul>
 *
 * <h2>Idempotence</h2>
 * {@link Mode#ENTRETIEN} (un bâtiment existe déjà ici) ne recalcule jamais le talus. En {@link Mode#POSE}, le plan est
 * rejoué sur son propre résultat jusqu'à ne plus rien changer ({@link #TOURS} fois au plus) : le rejouer sur le terrain
 * terrassé rend {@code blocs == 0}. Limite connue : une flaque d'une seule colonne comblée en digue redevient de la
 * terre ordinaire, qu'un second plan peut raboter.
 */
public final class Sol
{
    public static final int EAU = 1;
    public static final int LAVE = 2;
    public static final int INTOUCHABLE = 4;
    public static final int ARBRE = 8;
    public static final int INCONNU = 16;
    public static final int BATI = 32;

    /** Plus grande largeur du talus, en colonnes (borne haute du réglage {@code margeMax}). */
    public static final int MARGE_MAX = 36;
    /** La marge grandit par paliers de cette largeur ; la carte lue couvre l'emprise + le palier + 1. */
    public static final int PALIER = 6;
    /** Un arbre dont le tronc est à cette distance de l'emprise ou moins est abattu (sa couronne passe au-dessus). */
    public static final int ABATTAGE = 3;
    /** Écart à la médiane en deçà duquel la hauteur se cale sur le plateau d'un bâtiment voisin. */
    public static final int AIMANT = 2;
    /** Rendu par {@link #hauteurConseillee} quand l'emprise n'a aucune colonne libre : garder la hauteur visée. */
    public static final int SANS_HAUTEUR = Integer.MIN_VALUE;
    /** Une eau de plus de ce fond est « profonde » : elle compte pour le refus, l'eau moins profonde est comblée sans compter. */
    public static final int EAU_PROFONDE = 2;
    /** Une colonne inconnue à cette distance de l'emprise ou moins fait attendre ({@link Verdict#INCONNU}). */
    public static final int ATTENTE = 6;
    /** Le plan est rejoué sur son résultat au plus ce nombre de fois. */
    static final int TOURS = 4;

    private static final int SEL_TALUS = 0x5017A1;
    private static final int SEL_GRAIN = 0x5017A2;
    private static final int SEL_TABLIER = 0x5017A3;
    private static final int SEL_BORD = 0x5017A4;
    private static final int PAS_TALUS = 16;
    private static final int PAS_GRAIN = 5;
    private static final int PAS_TABLIER = 6;
    private static final int SEL_ONDULE = 0x5017A5;
    /** Les lignes de niveau du talus ondulent de ±{@code ONDULE / 2} colonnes, sur une longueur d'onde de {@link #PAS_ONDULE}. */
    private static final int PAS_ONDULE = 20;
    private static final double ONDULE = 5.0;
    /** L'ondulation monte de 0 à pleine amplitude sur ces premières colonnes du talus (le tablier garde son bord). */
    private static final double MONTEE_ONDULE = 8.0;
    /** Plus grande variation de l'ondulation entre deux colonnes voisines. */
    private static final double PENTE_ONDULE = ONDULE / PAS_ONDULE + ONDULE / 2 / MONTEE_ONDULE;
    private static final int SEL_AVANCEE = 0x5017A6;
    /**
     * Sur une pente forte, l'ondulation ne peut plus agir (elle ferait des marches de 2) : la distance du talus y est
     * comptée pas à pas, chaque colonne coûtant de 1 à {@code 1 − AVANCEE} selon un bruit de longueur d'onde
     * {@link #PAS_AVANCEE}. Là où elle coûte moins, la marche est plus large : le replat avance, les lignes de niveau se
     * courbent, et deux voisines restent à un bloc d'écart au plus (un pas ne coûte jamais plus d'une colonne).
     */
    private static final double AVANCEE = 0.6;
    private static final int PAS_AVANCEE = 6;
    /**
     * L'avancée la plus grande, en colonnes : au-delà, la distance irrégulière suit la droite à ce retard près. Le bord
     * extérieur du talus reste ainsi à la même distance partout (la pente retenue le rejoint sur chaque rangée) ; seules
     * les premières lignes de niveau, celles qu'on voit devant le bâtiment, se courbent.
     */
    private static final double AVANCEE_MAX = 4;
    private static final int SEL_VAGUE = 0x5017A7;
    /**
     * Sur une pente forte, les lignes de niveau ne peuvent plus onduler (elles feraient des marches de 2) ni prendre du
     * retard (le talus ne rejoindrait plus le relief) : elles longeaient le bâtiment en gradins droits jusqu'au bout (partie
     * j3). La distance du talus part donc du bord de la plateforme avec une avance ou un retard, tirée d'un
     * bruit de longueur d'onde {@link #PAS_VAGUE} le long du bord : une distance comptée pas à pas depuis un départ
     * irrégulier garde la pente d'un bloc par colonne au plus, mais chaque ligne de niveau est une courbe décalée de ce
     * départ, qui ondule sur toute la largeur du talus (de −{@code VAGUE / 2} à +{@code VAGUE / 2} colonnes).
     */
    private static final double VAGUE = 6;
    /**
     * Retard du talus à son pied, en colonnes : la pente y démarre à {@code 1 − EPAULE / EPAULE_LONGUEUR} de la pente retenue
     * et l'atteint au bout de quelques fois {@link #EPAULE_LONGUEUR} colonnes. La marge et la pente sont tirées de l'écart avec
     * l'épaule : le talus rejoint toujours le relief, un peu plus loin.
     */
    private static final double EPAULE = 2.5;
    private static final double EPAULE_LONGUEUR = 4;
    private static final int PAS_VAGUE = 9;
    /** Rayon des coins arrondis du rectangle sur lequel le talus compte ses distances (plafonné au demi petit côté). */
    private static final double ARRONDI = 8;
    /** Part de l'anneau extérieur qui peut ne pas être au repos, en pour cent. */
    private static final int HORS_REPOS = 5;

    private Sol()
    {
    }

    /**
     * Une colonne du monde.
     *
     * @param sol      Y du plus haut bloc de sol (surface de l'eau sur l'eau)
     * @param lit      Y du fond sous l'eau ({@code = sol} à sec)
     * @param drapeaux combinaison de {@link #EAU}, {@link #LAVE}, {@link #INTOUCHABLE}, {@link #ARBRE}, {@link #INCONNU},
     *                 {@link #BATI}
     */
    public record Colonne(int sol, int lit, int drapeaux)
    {
        /** Ce que rend {@link Carte#en} hors de la carte. */
        public static final Colonne HORS = new Colonne(0, 0, INCONNU);

        public boolean a(final int drapeau)
        {
            return (drapeaux & drapeau) != 0;
        }

        /** Terre naturelle, ni eau ni lave, ni intouchable, ni bâtie, connue. */
        boolean terre()
        {
            return (drapeaux & (EAU | LAVE | INTOUCHABLE | INCONNU | BATI)) == 0;
        }

        /** Comptée dans la médiane, le dénivelé, la part d'eau et le repos de la marge. */
        boolean libre()
        {
            return (drapeaux & (INTOUCHABLE | INCONNU | BATI)) == 0;
        }

        boolean fixe()
        {
            return (drapeaux & (INTOUCHABLE | INCONNU)) != 0;
        }
    }

    /**
     * Les colonnes lues, rangées {@code (x − minX) + largeur × (z − minZ)}.
     */
    public record Carte(int minX, int minZ, int largeur, int profondeur, Colonne[] colonnes)
    {
        public Carte
        {
            if (largeur < 0 || profondeur < 0 || colonnes.length != largeur * profondeur)
            {
                throw new IllegalArgumentException("carte " + largeur + " × " + profondeur + " pour " + colonnes.length + " colonnes");
            }
        }

        public boolean contient(final int x, final int z)
        {
            return x >= minX && z >= minZ && x < minX + largeur && z < minZ + profondeur;
        }

        /** La colonne en (x, z), ou {@link Colonne#HORS} hors de la carte. */
        public Colonne en(final int x, final int z)
        {
            return contient(x, z) ? colonnes[(x - minX) + largeur * (z - minZ)] : Colonne.HORS;
        }
    }

    /**
     * Le rectangle XZ du plan au niveau max, bornes comprises.
     */
    public record Emprise(int minX, int minZ, int maxX, int maxZ)
    {
        public boolean contient(final int x, final int z)
        {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        /** Distance euclidienne de la colonne au rectangle (0 dedans). */
        public double distance(final int x, final int z)
        {
            final int dx = Math.max(Math.max(minX - x, 0), x - maxX);
            final int dz = Math.max(Math.max(minZ - z, 0), z - maxZ);
            return Math.sqrt((double) dx * dx + (double) dz * dz);
        }
    }

    /**
     * Le haut du sol que le PLAN pose lui-même sur ses colonnes, au-dessus de sa couche de sol (la butte d'une maison de La
     * Comté, toit d'herbe et flancs de terre) : Y absolu, ou {@link #SANS_HAUTEUR}. Lu du plan par {@link RegleSol#bords}, le
     * même chez le client et le serveur. Autour de l'emprise, le talus part de ce haut, pas de P : sans lui, la colonne qui
     * touche l'emprise était creusée à P au pied de la butte (le fossé de la partie j3).
     */
    public record Bords(int minX, int minZ, int largeur, int profondeur, int[] haut)
    {
        public static final Bords AUCUN = new Bords(0, 0, 0, 0, new int[0]);

        public int en(final int x, final int z)
        {
            return x >= minX && z >= minZ && x < minX + largeur && z < minZ + profondeur ? haut[(x - minX) + largeur * (z - minZ)] : SANS_HAUTEUR;
        }
    }

    /**
     * @param penteCentiemes      pente douce du talus, en centièmes de bloc par colonne
     * @param ravinProfondeur     une colonne de la marge à remonter de plus que cela est laissée
     * @param margeMax            plus grande largeur du talus ({@link #MARGE_MAX} au plus)
     * @param eauProfondePourCent part de l'emprise en eau profonde au-delà de laquelle le bâtiment est refusé
     * @param failleProfondeur    une colonne de l'emprise à plus que cela sous P est « profonde »
     * @param faillePourCent      part de colonnes profondes au-delà de laquelle le bâtiment est refusé
     */
    public record Reglages(int penteCentiemes, int ravinProfondeur, int margeMax, int eauProfondePourCent, int failleProfondeur, int faillePourCent)
    {
        public static final Reglages DEFAUT = new Reglages(40, 12, MARGE_MAX, 50, 32, 25);

        /** Les valeurs de {@code Config} (type SERVER, synchronisées : les mêmes chez le client). */
        public static Reglages config()
        {
            return new Reglages(fr.kodistan.interregne.Config.TERRA_PENTE_CENTIEMES.get(), fr.kodistan.interregne.Config.TERRA_RAVIN_PROFONDEUR.get(),
              fr.kodistan.interregne.Config.TERRA_MARGE_MAX.get(), fr.kodistan.interregne.Config.TERRA_EAU_PROFONDE_POURCENT.get(),
              fr.kodistan.interregne.Config.TERRA_FAILLE_PROFONDEUR.get(), fr.kodistan.interregne.Config.TERRA_FAILLE_POURCENT.get());
        }
    }

    /**
     * {@link #SOUTENEMENT} : la colonne haute d'un escarpement, là où le talus est coupé par un obstacle ou par un relief
     * hors d'atteinte (le nom date du mur de la v1).
     */
    public enum Nature
    {
        PLATEFORME, TALUS, SOUTENEMENT, DIGUE
    }

    /**
     * {@link #POSE} : première pose, plateforme et talus. {@link #ENTRETIEN} : un bâtiment existe déjà ici (amélioration,
     * reconstruction) ; seules les colonnes libres de la plateforme qui ne sont plus à P y sont remises, le talus n'est
     * jamais recalculé.
     */
    public enum Mode
    {
        POSE, ENTRETIEN
    }

    /**
     * Une colonne du plan. {@code sol} = sol actuel ; {@code cible} = Y du nouveau sol. Une colonne d'eau comblée
     * ({@link Nature#DIGUE}, ou plateforme sur l'eau) se remplit depuis son lit ; une colonne {@link Nature#SOUTENEMENT}
     * peut avoir {@code cible == sol} (seule sa face change).
     */
    public record Cible(int x, int z, int sol, int cible, Nature nature, boolean abattage)
    {
    }

    public record Point(int x, int z)
    {
    }

    public enum Verdict
    {
        OK, APLANIR, REFUS, INCONNU
    }

    /**
     * @param raison   texte du refus (vide sinon)
     * @param hauteur  P, le Y de la couche de sol du plan
     * @param denivele relief total q95 − q5 des colonnes libres de l'emprise
     * @param blocs    blocs de sol déplacés (le N affiché) ; arbres et habillage non comptés
     * @param cibles   colonnes modifiées, abattues ou en escarpement, dans l'ordre z puis x
     * @param partiel  une colonne de la marge utile est inconnue : le plan peut grossir une fois le terrain chargé
     * @param marge    largeur du talus retenue, en colonnes
     * @param pente    pente retenue, en centièmes de bloc par colonne
     * @param aLire    0, ou la marge qu'il faudrait avoir lue pour décider ({@link #margeALire})
     * @param fautives colonnes qui causent le refus (vide sinon)
     */
    public record Plan(Verdict verdict, String raison, int hauteur, int denivele, int blocs, List<Cible> cibles, boolean partiel, int marge,
                       int pente, int aLire, List<Point> fautives)
    {
        public Plan(final Verdict verdict, final String raison, final int hauteur, final int denivele, final int blocs, final List<Cible> cibles)
        {
            this(verdict, raison, hauteur, denivele, blocs, cibles, false, 0, 0, 0, List.of());
        }

        public boolean refus()
        {
            return verdict == Verdict.REFUS;
        }

        /**
         * Ce plan sans son talus, sauf à {@code lisere} colonnes de la plateforme : pour l'hôtel de ville qu'on fonde, dont la
         * place nette refait tout le tour. Le talus passait avant elle, et changeait en piliers de terre les racines des
         * palétuviers. Un arbre du talus est encore abattu.
         */
        public List<Cible> socle(final int lisere)
        {
            int minX = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (final Cible c : cibles)
            {
                if (c.nature() == Nature.PLATEFORME)
                {
                    minX = Math.min(minX, c.x() - lisere);
                    minZ = Math.min(minZ, c.z() - lisere);
                    maxX = Math.max(maxX, c.x() + lisere);
                    maxZ = Math.max(maxZ, c.z() + lisere);
                }
            }
            final List<Cible> out = new ArrayList<>();
            for (final Cible c : cibles)
            {
                if (c.nature() == Nature.DIGUE || c.x() >= minX && c.x() <= maxX && c.z() >= minZ && c.z() <= maxZ)
                {
                    out.add(c);
                }
                else if (c.abattage())
                {
                    out.add(new Cible(c.x(), c.z(), c.sol(), c.sol(), Nature.TALUS, true));
                }
            }
            return out;
        }
    }

    /**
     * La hauteur qui déplace le moins de terre : la médiane basse des {@code sol} des colonnes libres de l'emprise.
     * Si le plateau d'un bâtiment voisin en est à {@link #AIMANT} blocs ou moins, c'est lui (le plus proche ; à égalité
     * le plus bas) : deux voisins sur une pente douce finissent au même niveau, sans muret entre eux.
     *
     * @param plateauxVoisins les P des bâtiments voisins (peut être vide ou null)
     * @return {@link #SANS_HAUTEUR} si l'emprise n'a aucune colonne libre
     */
    public static int hauteurConseillee(final Carte carte, final Emprise emprise, final int[] plateauxVoisins)
    {
        final int[] sols = sols(carte, emprise);
        if (sols.length == 0)
        {
            return SANS_HAUTEUR;
        }
        Arrays.sort(sols);
        final int mediane = sols[(sols.length - 1) / 2];
        int choisi = mediane;
        int ecart = Integer.MAX_VALUE;
        if (plateauxVoisins != null)
        {
            for (final int p : plateauxVoisins)
            {
                final int e = Math.abs(p - mediane);
                if (e <= AIMANT && (e < ecart || e == ecart && p < choisi))
                {
                    choisi = p;
                    ecart = e;
                }
            }
        }
        return choisi;
    }

    /** Un bâtiment voisin : son emprise au niveau max et son plateau P. */
    public record Voisin(Emprise emprise, int plateau)
    {
        /** Colonnes entre les deux emprises (0 si elles se touchent). */
        int ecart(final Emprise e)
        {
            final int dx = Math.max(emprise.minX() - e.maxX(), e.minX() - emprise.maxX());
            final int dz = Math.max(emprise.minZ() - e.maxZ(), e.minZ() - emprise.maxZ());
            return Math.max(0, Math.max(dx, dz) - 1);
        }
    }

    /**
     * La même hauteur, tenue assez près du plateau de chaque voisin pour que le sol le rejoigne à 45° au plus, deux colonnes
     * plates devant lui : la terrasse d'un hôpital dressait un mur de cinq blocs devant la porte de la banque, à deux
     * colonnes d'elle (contre-visite 2 du 24/12). Des voisins qui se contredisent : le plus proche gagne.
     */
    public static int hauteurConseillee(final Carte carte, final Emprise emprise, final List<Voisin> voisins)
    {
        final int seule = hauteurConseillee(carte, emprise, voisins.stream().mapToInt(Voisin::plateau).toArray());
        if (seule == SANS_HAUTEUR)
        {
            return seule;
        }
        int bas = Integer.MIN_VALUE;
        int haut = Integer.MAX_VALUE;
        final List<Voisin> proches = new ArrayList<>(voisins);
        proches.sort(java.util.Comparator.<Voisin>comparingInt(v -> v.ecart(emprise)).thenComparingInt(Voisin::plateau));
        for (final Voisin v : proches)
        {
            final int permis = Math.max(0, v.ecart(emprise) - 2);
            bas = Math.max(bas, Math.min(haut, v.plateau() - permis));
            haut = Math.min(haut, Math.max(bas, v.plateau() + permis));
        }
        return Math.max(bas, Math.min(haut, seule));
    }

    /**
     * La marge qu'il faut avoir lue pour décider du talus : 0 si la carte suffit, sinon le palier suivant (la carte doit
     * alors couvrir l'emprise + ce palier + 1, voir {@link SondeSol#lireParPaliers}). Le client et le serveur lisent par les
     * mêmes paliers, donc trouvent le même plan ; une pose sur du plat ne lit que l'emprise + {@link #PALIER} + 1.
     */
    public static int margeALire(final Carte carte, final Emprise emprise, final int hauteur, final Reglages reglages)
    {
        return margeALire(carte, emprise, hauteur, reglages, Bords.AUCUN);
    }

    public static int margeALire(final Carte carte, final Emprise emprise, final int hauteur, final Reglages reglages, final Bords bords)
    {
        return plan(carte, emprise, hauteur, reglages, Mode.POSE, bords).aLire();
    }

    /**
     * Le plan de terrassement pour poser le bâtiment avec sa couche de sol à {@code hauteur} (P), en {@link Mode#POSE}.
     */
    public static Plan plan(final Carte carte, final Emprise emprise, final int hauteur, final Reglages reglages)
    {
        return plan(carte, emprise, hauteur, reglages, Mode.POSE);
    }

    public static Plan plan(final Carte carte, final Emprise emprise, final int hauteur, final Reglages reglages, final Mode mode)
    {
        return plan(carte, emprise, hauteur, reglages, mode, Bords.AUCUN);
    }

    /**
     * @param bords le relief que le plan pose lui-même ({@link Bords}) : autour de l'emprise, le sol part du haut de la
     *              colonne de bord la plus proche quand il dépasse P
     */
    public static Plan plan(final Carte carte, final Emprise emprise, final int hauteur, final Reglages reglages, final Mode mode, final Bords bords)
    {
        final int p = hauteur;
        for (int z = emprise.minZ() - ATTENTE; z <= emprise.maxZ() + ATTENTE; z++)
        {
            for (int x = emprise.minX() - ATTENTE; x <= emprise.maxX() + ATTENTE; x++)
            {
                // Hors de la carte : ce que l'appelant n'a pas lu ne fait attendre que dans l'emprise
                if ((emprise.contient(x, z) || carte.contient(x, z)) && carte.en(x, z).a(INCONNU))
                {
                    return new Plan(Verdict.INCONNU, "", p, 0, 0, List.of());
                }
            }
        }

        final int[] sols = sols(carte, emprise);
        if (sols.length == 0)
        {
            return new Plan(Verdict.OK, "", p, 0, 0, List.of());
        }
        Arrays.sort(sols);
        final int libres = sols.length;
        final int i95 = 95 * (libres - 1) / 100;
        final int denivele = sols[i95] - sols[libres - 1 - i95];

        final int w = carte.largeur();
        final int h = carte.profondeur();
        final int n = w * h;
        final Forme f = new Forme(carte, emprise);
        final int[] base = base(carte, emprise, p, bords);

        // Refus : seulement ce qu'aucun terrassement ne règle. L'eau peu profonde est comblée ; la faille se mesure depuis la
        // surface (un lac profond sous l'emprise relève de la règle de l'eau)
        final List<Point> eaux = new ArrayList<>();
        final List<Point> failles = new ArrayList<>();
        for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
        {
            for (int x = emprise.minX(); x <= emprise.maxX(); x++)
            {
                final Colonne c = carte.en(x, z);
                if (c.libre() && c.a(EAU) && c.sol() - c.lit() > EAU_PROFONDE)
                {
                    eaux.add(new Point(x, z));
                }
                if (c.libre() && p - c.sol() > reglages.failleProfondeur())
                {
                    failles.add(new Point(x, z));
                }
            }
        }
        if (eaux.size() * 100L > (long) reglages.eauProfondePourCent() * libres)
        {
            return refus("Trop d'eau profonde sous le bâtiment", p, denivele, eaux);
        }
        final List<Point> laves = new ArrayList<>();
        for (int i = 0; i < n; i++)
        {
            final Colonne c = carte.colonnes()[i];
            if (f.dist[i] <= 1 && !c.fixe() && c.a(LAVE))
            {
                laves.add(new Point(carte.minX() + i % w, carte.minZ() + i / w));
            }
        }
        if (!laves.isEmpty())
        {
            return refus("De la lave sous le bâtiment", p, denivele, laves);
        }
        if (failles.size() * 100L > (long) reglages.faillePourCent() * libres)
        {
            return refus("Faille trop profonde sous le bâtiment", p, denivele, failles);
        }

        // Le plan, rejoué sur son propre résultat jusqu'à ne plus bouger
        final Colonne[] cols = carte.colonnes().clone();
        final int[] cible = new int[n];
        final boolean[] comble = new boolean[n];
        final boolean[] digue = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            cible[i] = cols[i].sol();
        }
        Passe premiere = null;
        for (int tour = 0; tour < TOURS; tour++)
        {
            final Passe passe = passe(cols, digue, carte, emprise, f, base, reglages, mode);
            if (premiere == null)
            {
                premiere = passe;
            }
            boolean bouge = false;
            for (int i = 0; i < n; i++)
            {
                if (!passe.modifie[i])
                {
                    continue;
                }
                bouge = true;
                if (cols[i].a(EAU))
                {
                    comble[i] = true;
                    digue[i] = f.dist[i] > 1;
                }
                cible[i] = passe.cible[i];
                cols[i] = new Colonne(cible[i], cible[i], cols[i].drapeaux() & ~EAU);
            }
            if (!bouge)
            {
                break;
            }
        }

        final boolean[] modifie = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            modifie[i] = comble[i] || cible[i] != carte.colonnes()[i].sol();
        }

        // Escarpement : la colonne haute d'une marche de 2 ou plus créée par le plan. Jamais contre une colonne inconnue.
        final boolean[] soutient = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            final Colonne c = carte.colonnes()[i];
            if (digue[i] || !(modifie[i] || premiere.talus[i] || f.dist[i] <= 1 && !c.fixe()))
            {
                continue;
            }
            final int x = i % w;
            final int z = i / w;
            for (final int[] d : COTES)
            {
                final int nx = x + d[0];
                final int nz = z + d[1];
                if (nx >= 0 && nz >= 0 && nx < w && nz < h)
                {
                    final int j = nx + w * nz;
                    if (!carte.colonnes()[j].a(INCONNU) && (modifie[i] || modifie[j]) && cible[i] - cible[j] >= 2)
                    {
                        soutient[i] = true;
                    }
                }
            }
        }

        final int utile = Math.max(premiere.marge, ATTENTE) + 1;
        boolean partiel = false;
        final List<Cible> cibles = new ArrayList<>();
        int blocs = 0;
        for (int i = 0; i < n; i++)
        {
            final Colonne c = carte.colonnes()[i];
            partiel |= c.a(INCONNU) && f.dist[i] <= utile;
            final boolean abattage = c.a(ARBRE) && !c.fixe() && !c.a(BATI) && (f.dist[i] <= ABATTAGE || modifie[i]);
            if (!modifie[i] && !soutient[i] && !abattage)
            {
                continue;
            }
            if (modifie[i])
            {
                blocs += Math.abs(cible[i] - (c.a(EAU) ? c.lit() : c.sol()));
            }
            final Nature nature = soutient[i] ? Nature.SOUTENEMENT
                                    : digue[i] ? Nature.DIGUE
                                        : f.dist[i] <= 1 || f.tablier[i] && cible[i] == base[i] ? Nature.PLATEFORME : Nature.TALUS;
            cibles.add(new Cible(carte.minX() + i % w, carte.minZ() + i / w, c.sol(), cible[i], nature, abattage));
        }
        return new Plan(blocs == 0 ? Verdict.OK : Verdict.APLANIR, "", p, denivele, blocs, List.copyOf(cibles), partiel, premiere.marge,
          premiere.pente, premiere.aLire, List.of());
    }

    private static final int[][] COTES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /**
     * La hauteur d'où part le sol de chaque colonne : P dans l'emprise ; dehors, le haut que le plan pose sur la colonne de
     * bord la plus proche s'il dépasse P (butte de La Comté), sinon P. La plateforme, le tablier et l'écart permis du talus
     * se comptent depuis elle : jamais de colonne creusée sous le bord du plan voisin.
     */
    private static int[] base(final Carte carte, final Emprise emprise, final int p, final Bords bords)
    {
        final int w = carte.largeur();
        final int[] base = new int[w * carte.profondeur()];
        for (int i = 0; i < base.length; i++)
        {
            final int x = carte.minX() + i % w;
            final int z = carte.minZ() + i / w;
            final int bord = emprise.contient(x, z) ? SANS_HAUTEUR
                               : bords.en(Math.max(emprise.minX(), Math.min(emprise.maxX(), x)), Math.max(emprise.minZ(), Math.min(emprise.maxZ(), z)));
            base[i] = bord == SANS_HAUTEUR ? p : Math.max(p, bord);
        }
        return base;
    }
    /** Plus grand puits de la marge comblé quand le plan l'entoure de partout ({@link #comblePuits}). */
    private static final int PUITS = 9;

    /** Le plus grand remblai d'une colonne du tablier (ailleurs dans la marge : {@code ravinProfondeur}). */
    public static int remblaiTablier(final Reglages reglages)
    {
        return Math.max(reglages.ravinProfondeur(), reglages.failleProfondeur());
    }

    /** La colonne est-elle dans le tablier irrégulier (ou plus près) de cette emprise : le même calcul que le plan. */
    public static boolean dansLeTablier(final Emprise emprise, final int x, final int z)
    {
        return emprise.distance(x, z) <= 1 + 2.0 * Bruit.lisse(x, z, PAS_TABLIER, SEL_TABLIER);
    }

    /**
     * Ce qui ne dépend que de la place : distances, écart permis avant la pente, tablier. Calculé une fois par plan.
     */
    private static final class Forme
    {
        /** Distance euclidienne à l'emprise. */
        final double[] dist;
        /** Distance au rectangle arrondi, comptée à partir de la colonne qui touche l'emprise : ce que la pente multiplie. */
        final double[] loin;
        /** Comme {@link #loin}, mais comptée pas à pas avec le coût irrégulier de {@link #AVANCEE}. */
        final double[] avance;
        /** Le coût d'un pas de {@link #avance} sur cette colonne, de {@code 1 − AVANCEE} à 1. */
        final double[] cout;
        /** Distance pas à pas au coût 1, depuis le bord de la plateforme avec l'avance irrégulière de {@link #VAGUE}. */
        final double[] vague;
        /** Décalage des lignes de niveau, en colonnes, avant dosage par la pente. */
        final double[] ondule;
        /** Bruit centré de l'écart permis, en blocs pour une pente nulle : il s'efface à mesure que la pente monte. */
        final double[] bruit;
        /** Dans le tablier irrégulier (ou plus près). */
        final boolean[] tablier;
        /** De 0 à 2 colonnes : de combien le bord extérieur du talus recule ici. */
        final double[] bord;
        /** Les colonnes, de la plus proche de l'emprise à la plus lointaine. */
        final Integer[] ordre;

        Forme(final Carte carte, final Emprise emprise)
        {
            final int w = carte.largeur();
            final int n = w * carte.profondeur();
            dist = new double[n];
            loin = new double[n];
            ondule = new double[n];
            bruit = new double[n];
            tablier = new boolean[n];
            bord = new double[n];
            ordre = new Integer[n];
            final double r = Math.min(ARRONDI, Math.min((emprise.maxX() - emprise.minX()) / 2.0, (emprise.maxZ() - emprise.minZ()) / 2.0));
            for (int i = 0; i < n; i++)
            {
                final int x = carte.minX() + i % w;
                final int z = carte.minZ() + i / w;
                dist[i] = emprise.distance(x, z);
                final double dx = Math.max(Math.max(emprise.minX() + r - x, 0), x - (emprise.maxX() - r));
                final double dz = Math.max(Math.max(emprise.minZ() + r - z, 0), z - (emprise.maxZ() - r));
                loin[i] = Math.max(0, Math.sqrt(dx * dx + dz * dz) - r - 1);
                ondule[i] = Math.min(1, loin[i] / MONTEE_ONDULE) * ONDULE * (Bruit.lisse(x, z, PAS_ONDULE, SEL_ONDULE) - 0.5);
                // Deux octaves. Entre deux colonnes voisines ce bruit change de moins de 0,61 (3 / 16 + 1,2 / 5 + 2,1 / 12) : avec
                // une pente k il est dosé à (1 − k), l'écart permis change donc de moins d'un bloc, et le talus garde ses marches
                // d'un bloc.
                bruit[i] = Math.min(1, loin[i] / 12) * (3.0 * (Bruit.lisse(x, z, PAS_TALUS, SEL_TALUS) - 0.5)
                                                          + 1.2 * (Bruit.lisse(x, z, PAS_GRAIN, SEL_GRAIN) - 0.5));
                tablier[i] = dist[i] <= 1 + 2.0 * Bruit.lisse(x, z, PAS_TABLIER, SEL_TABLIER);
                bord[i] = 2.0 * Bruit.lisse(x, z, PAS_TABLIER, SEL_BORD);
                ordre[i] = i;
            }
            Arrays.sort(ordre, (a, b) -> Double.compare(dist[a], dist[b]));
            cout = new double[n];
            final double[] depart = new double[n];
            final double[] un = new double[n];
            for (int i = 0; i < n; i++)
            {
                final int x = carte.minX() + i % w;
                final int z = carte.minZ() + i / w;
                final float b = Bruit.lisse(x, z, PAS_AVANCEE, SEL_AVANCEE);
                cout[i] = 1 - AVANCEE * Math.max(0, Math.min(1, 2 * b - 0.4));
                depart[i] = loin[i] <= 0 ? VAGUE * (Bruit.lisse(x, z, PAS_VAGUE, SEL_VAGUE) - 0.5) : Double.POSITIVE_INFINITY;
                un[i] = 1;
            }
            avance = pasAPas(carte, depart, cout);
            vague = pasAPas(carte, depart, un);
        }

        /** Distance pas à pas (huit voisines), au coût {@code cout}, depuis les colonnes de départ fini (leur valeur de départ). */
        private static double[] pasAPas(final Carte carte, final double[] depart, final double[] cout)
        {
            final int w = carte.largeur();
            final int h = carte.profondeur();
            final int n = w * h;
            final double[] d = depart.clone();
            final java.util.PriorityQueue<double[]> file = new java.util.PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
            for (int i = 0; i < n; i++)
            {
                if (d[i] != Double.POSITIVE_INFINITY)
                {
                    file.add(new double[] {d[i], i});
                }
            }
            while (!file.isEmpty())
            {
                final double[] t = file.poll();
                final int i = (int) t[1];
                if (t[0] > d[i])
                {
                    continue;
                }
                for (int dz = -1; dz <= 1; dz++)
                {
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        final int nx = i % w + dx;
                        final int nz = i / w + dz;
                        if (dx == 0 && dz == 0 || nx < 0 || nz < 0 || nx >= w || nz >= h)
                        {
                            continue;
                        }
                        final int j = nx + w * nz;
                        final double v = d[i] + (dx != 0 && dz != 0 ? Math.sqrt(2) : 1) * (cout[i] + cout[j]) / 2;
                        if (v < d[j])
                        {
                            d[j] = v;
                            file.add(new double[] {v, j});
                        }
                    }
                }
            }
            return d;
        }

        /** Part de l'ondulation (et de la distance droite) pour cette pente ; le reste va à la distance irrégulière. */
        static double dosage(final int pente)
        {
            final double k = Math.max(0.01, pente / 100.0);
            return Math.max(0, Math.min(1, (0.38 - 0.39 * k) / (k * PENTE_ONDULE)));
        }

        /** Combien l'écart permis gagne, par colonne de distance, en allant de i à sa voisine j : ce que la rampe doit suivre. */
        double pas(final double dosage, final int i, final int j)
        {
            return dosage + (1 - dosage) * (cout[i] + cout[j]) / 2;
        }

        /** L'écart à P permis à cette colonne pour cette pente, jamais plus que son nombre de pas jusqu'à la plateforme. */
        int ecart(final int[] pas, final int i, final int pente)
        {
            // Sans l'ondulation, les lignes de niveau longent le rectangle arrondi : de longs gradins droits parallèles au
            // bâtiment. Elle est dosée pour qu'entre deux voisines l'écart change de moins d'un bloc :
            // k (1 + f × PENTE_ONDULE) + 0,61 (1 − k) ≤ 0,99, donc pleine sur une pente douce, nulle vers un bloc par colonne.
            final double f = dosage(pente);
            // Ce que l'ondulation ne peut plus faire, la distance irrégulière le fait : même pente entre voisines (au plus 1)
            final double l0 = Math.max(0, f * loin[i] + (1 - f) * Math.max(avance[i], vague[i] - AVANCEE_MAX) + f * ondule[i]);
            // L'épaule : sur une pente forte, les premières colonnes montent moins vite, le talus s'arrondit au pied de la
            // plateforme au lieu d'y partir en marches d'un bloc par colonne (partie j3). Une pente douce n'en a pas besoin
            final double l = l0 - (1 - f) * EPAULE * (1 - Math.exp(-l0 / EPAULE_LONGUEUR));
            final int e = (int) Math.floor((pente * l + (100 - pente) * bruit[i]) / 100.0);
            return Math.max(0, Math.min(pas[i], e));
        }
    }

    /**
     * Un passage du plan sur les colonnes telles qu'elles sont.
     *
     * @param talus les colonnes de marge que le talus pouvait toucher (laissées comprises)
     */
    private record Passe(int[] cible, boolean[] modifie, boolean[] talus, int marge, int pente, int aLire)
    {
    }

    private static Passe passe(final Colonne[] cols, final boolean[] digues, final Carte carte, final Emprise emprise, final Forme f,
      final int[] base, final Reglages reglages, final Mode mode)
    {
        final int w = carte.largeur();
        final int h = carte.profondeur();
        final int n = w * h;
        final int[] cible = new int[n];
        final boolean[] modifie = new boolean[n];
        final boolean[] plate = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            final Colonne c = cols[i];
            cible[i] = c.sol();
            if (f.dist[i] <= 1)
            {
                plate[i] = true;
                if (!c.fixe() && (mode == Mode.POSE || !c.a(BATI)))
                {
                    cible[i] = base[i];
                    modifie[i] = base[i] != c.sol() || c.a(EAU);
                }
            }
            // Le tablier est rempli jusqu'à la profondeur d'une faille, pas seulement d'un ravin : un bâtiment au bord d'un trou
            // garde une à trois colonnes de sol devant sa façade au lieu d'une paroi à son pied (creux24 de T9)
            else if (f.tablier[i] && c.terre() && !digues[i] && base[i] - c.sol() <= remblaiTablier(reglages) && !rive(cols, w, h, i))
            {
                plate[i] = true;
                cible[i] = base[i];
                modifie[i] = base[i] != c.sol();
            }
        }

        final boolean[] talus = new boolean[n];
        int marge = 0;
        int pente = Math.min(100, reglages.penteCentiemes());
        int aLire = 0;
        if (mode == Mode.POSE)
        {
            final int[] pas = pas(plate, w, h);
            final int couverture = Math.min(Math.min(emprise.minX() - carte.minX(), carte.minX() + w - 1 - emprise.maxX()),
              Math.min(emprise.minZ() - carte.minZ(), carte.minZ() + h - 1 - emprise.maxZ()));
            final int max = Math.min(Math.min(reglages.margeMax(), MARGE_MAX), couverture - 1);
            boolean repos = max < 1;
            for (int m = PALIER; !repos && m < max; m += PALIER)
            {
                marge = m;
                repos = repos(cols, f, pas, base, m, pente, reglages.ravinProfondeur());
            }
            if (!repos)
            {
                marge = max;
                repos = repos(cols, f, pas, base, max, pente, reglages.ravinProfondeur());
                if (!repos && max < Math.min(reglages.margeMax(), MARGE_MAX))
                {
                    aLire = Math.min(Math.min(reglages.margeMax(), MARGE_MAX), (max / PALIER + 1) * PALIER);
                }
                while (!repos && pente < 100)
                {
                    pente = Math.min(100, pente + 5);
                    repos = repos(cols, f, pas, base, max, pente, reglages.ravinProfondeur());
                }
            }
            marge = Math.max(0, marge);

            final boolean[] laisse = new boolean[n];
            for (int i = 0; i < n; i++)
            {
                final Colonne c = cols[i];
                if (plate[i] || f.dist[i] > marge || !c.terre() || digues[i] || rive(cols, w, h, i))
                {
                    continue;
                }
                talus[i] = true;
                final int e = f.ecart(pas, i, pente);
                cible[i] = Math.max(base[i] - e, Math.min(base[i] + e, c.sol()));
                // Un creux trop profond n'est pas comblé ; ce qui dépasse encore au bord extérieur est hors d'atteinte
                laisse[i] = cible[i] - c.sol() > reglages.ravinProfondeur() || cible[i] != c.sol() && f.dist[i] > marge - 2 - f.bord[i];
            }
            comblePuits(cols, plate, talus, laisse, cible, base, reglages.ravinProfondeur(), remblaiTablier(reglages), w, h);
            levresGardees(cols, plate, talus, laisse, cible, reglages.ravinProfondeur(), w, h);
            // Une face que la rampe ne peut pas raccorder (trop près de l'anneau extérieur) est hors d'atteinte : laissée, et
            // tout est refait sans elle
            final int[] serre = cible.clone();
            for (int essai = 0; essai < 8; essai++)
            {
                boolean change = true;
                for (int tour = 0; change && tour < 16; tour++)
                {
                    change = false;
                    // L'ombre : du plus près au plus loin de l'emprise, une colonne derrière une laissée est laissée
                    for (final int i : f.ordre)
                    {
                        if (talus[i] && !laisse[i] && parentLaisse(carte, emprise, laisse, i))
                        {
                            laisse[i] = true;
                            change = true;
                        }
                    }
                    // Les îlots : une colonne que trois laissées entourent ne reste pas seule debout
                    for (final int i : f.ordre)
                    {
                        if (!talus[i] || laisse[i])
                        {
                            continue;
                        }
                        int autour = 0;
                        for (final int[] d : COTES)
                        {
                            final int nx = i % w + d[0];
                            final int nz = i / w + d[1];
                            if (nx >= 0 && nz >= 0 && nx < w && nz < h && laisse[nx + w * nz])
                            {
                                autour++;
                            }
                        }
                        if (autour >= 3)
                        {
                            laisse[i] = true;
                            change = true;
                        }
                    }
                }
                for (int i = 0; i < n; i++)
                {
                    if (talus[i])
                    {
                        cible[i] = laisse[i] ? cols[i].sol() : serre[i];
                    }
                }
                if (!rampe(cols, f, pas, cible, talus, laisse, marge, base, pente, reglages.ravinProfondeur(), w, h))
                {
                    break;
                }
            }
            for (int i = 0; i < n; i++)
            {
                if (talus[i])
                {
                    if (laisse[i])
                    {
                        cible[i] = cols[i].sol();
                    }
                    modifie[i] = cible[i] != cols[i].sol();
                }
            }
            remonteVersObstacles(cols, talus, plate, cible, modifie, w, h);
            descendVersObstacles(cols, f, cible, modifie, w, h);
            combleCuvettes(cols, talus, laisse, cible, modifie, w, h);
        }

        // Digues : une eau de la marge (ou juste au-delà) qui borde un déblai plus bas que sa surface est comblée
        final int portee = Math.max(marge, ABATTAGE) + 1;
        final List<Integer> comblees = new ArrayList<>();
        for (int i = 0; i < n; i++)
        {
            final Colonne c = cols[i];
            if (f.dist[i] <= 1 || f.dist[i] > portee || c.fixe() || !c.a(EAU))
            {
                continue;
            }
            final int x = i % w;
            final int z = i / w;
            for (final int[] d : COTES)
            {
                final int nx = x + d[0];
                final int nz = z + d[1];
                if (nx >= 0 && nz >= 0 && nx < w && nz < h)
                {
                    final int j = nx + w * nz;
                    if (modifie[j] && !cols[j].a(EAU) && cible[j] < c.sol())
                    {
                        comblees.add(i);
                        break;
                    }
                }
            }
        }
        for (final int i : comblees)
        {
            modifie[i] = true;
        }
        return new Passe(cible, modifie, talus, marge, pente, aLire);
    }

    /**
     * Le tablier comble l'essentiel d'un trou au pied de la plateforme, mais les quelques colonnes du trou qui tombent dans
     * la marge, trop profondes pour elle, restaient un puits de 15 à 20 blocs au milieu du talus (partie j1 : l'Entrepôt au
     * bord du creux de {@code Terrain_accidente}). Un groupe de {@value #PUITS} colonnes au plus, laissées pour leur seule
     * profondeur et entourées de partout de colonnes que le plan garde ou comble, est comblé comme le tablier : jusqu'au plus
     * bas de son pourtour, dans l'écart que le talus permet à chaque colonne.
     */
    private static void comblePuits(final Colonne[] cols, final boolean[] plate, final boolean[] talus, final boolean[] laisse, final int[] cible,
      final int[] base, final int ravin, final int remblai, final int w, final int h)
    {
        final int n = w * h;
        final boolean[] profond = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            profond[i] = talus[i] && laisse[i] && cible[i] - cols[i].sol() > ravin;
        }
        final boolean[] vu = new boolean[n];
        final int[] file = new int[n];
        for (int i = 0; i < n; i++)
        {
            if (!profond[i] || vu[i])
            {
                continue;
            }
            vu[i] = true;
            file[0] = i;
            int lus = 0;
            int taille = 1;
            boolean ferme = true;
            int pourtour = Integer.MAX_VALUE;
            while (lus < taille)
            {
                final int k = file[lus++];
                if (cible[k] - cols[k].sol() > remblai)
                {
                    ferme = false;
                }
                for (final int[] d : COTES)
                {
                    final int nx = k % w + d[0];
                    final int nz = k / w + d[1];
                    if (nx < 0 || nz < 0 || nx >= w || nz >= h)
                    {
                        ferme = false;
                        continue;
                    }
                    final int j = nx + w * nz;
                    if (profond[j])
                    {
                        if (!vu[j])
                        {
                            vu[j] = true;
                            file[taille++] = j;
                        }
                    }
                    else if (!plate[j] && !(talus[j] && !laisse[j]))
                    {
                        ferme = false;
                    }
                    else
                    {
                        pourtour = Math.min(pourtour, cible[j]);
                    }
                }
            }
            if (ferme && taille <= PUITS)
            {
                for (int t = 0; t < taille; t++)
                {
                    final int k = file[t];
                    laisse[k] = false;
                    // cible[k] vaut ici P − e (le creux est sous l'écart permis) : on monte au pourtour, sans passer P + e
                    cible[k] = Math.max(cible[k], Math.min(pourtour, 2 * base[k] - cible[k]));
                }
            }
        }
    }

    /**
     * La lèvre d'une chute n'est jamais remblayée : une colonne du talus à remonter qui borde un creux laissé pour sa
     * profondeur, déjà plus bas qu'elle de 2 ou plus, garde son sol. Sinon chaque remblai (jusqu'à {@code ravin} blocs, et
     * ceux de plusieurs bâtiments s'additionnent) grandit la paroi du ravin (raide16 : de 30 à 48 blocs). La marche que le
     * talus garde alors contre la lèvre est dans nos colonnes, un escarpement habillé.
     */
    private static void levresGardees(final Colonne[] cols, final boolean[] plate, final boolean[] talus, final boolean[] laisse, final int[] cible,
      final int ravin, final int w, final int h)
    {
        final boolean[] levre = new boolean[w * h];
        for (int i = 0; i < w * h; i++)
        {
            if (!talus[i] || laisse[i] || cible[i] <= cols[i].sol())
            {
                continue;
            }
            for (final int[] d : COTES)
            {
                final int nx = i % w + d[0];
                final int nz = i / w + d[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h)
                {
                    continue;
                }
                final int j = nx + w * nz;
                if (!plate[j] && talus[j] && laisse[j] && cible[j] - cols[j].sol() > ravin && cols[j].sol() <= cols[i].sol() - 2)
                {
                    levre[i] = true;
                    break;
                }
            }
        }
        for (int i = 0; i < w * h; i++)
        {
            if (levre[i])
            {
                laisse[i] = true;
            }
        }
    }

    /**
     * Une colonne du talus que le plan laisse plus basse que ses quatre voisines (le bruit du talus) : un trou d'un bloc,
     * noir vu d'en haut (partie j1, au coin de la cour de l'Habitation). Elle est remontée à la plus basse de ses voisines.
     */
    private static void combleCuvettes(final Colonne[] cols, final boolean[] talus, final boolean[] laisse, final int[] cible, final boolean[] modifie,
      final int w, final int h)
    {
        for (int i = 0; i < w * h; i++)
        {
            if (!talus[i] || laisse[i])
            {
                continue;
            }
            int bas = Integer.MAX_VALUE;
            boolean cause = false;
            boolean entouree = true;
            for (final int[] d : COTES)
            {
                final int nx = i % w + d[0];
                final int nz = i / w + d[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h || !cols[nx + w * nz].terre())
                {
                    entouree = false;
                    break;
                }
                final int j = nx + w * nz;
                bas = Math.min(bas, cible[j]);
                cause |= modifie[j];
            }
            if (entouree && cause && bas > cible[i])
            {
                cible[i] = bas;
                modifie[i] = cible[i] != cols[i].sol();
            }
        }
    }

    /**
     * Un déblai qui bute sur un obstacle plus haut (bâtiment voisin, chemin, bord de ville) met à nu la face de l'obstacle,
     * que le terrassier n'a pas le droit d'habiller : un mur de terre droit au pied du voisin. Le déblai remonte donc vers
     * l'obstacle, d'un bloc par colonne, sans jamais dépasser le sol d'origine ; ce qui reste de marche est dans nos
     * colonnes, où il devient un escarpement habillé.
     */
    private static void remonteVersObstacles(final Colonne[] cols, final boolean[] talus, final boolean[] plate, final int[] cible, final boolean[] modifie,
      final int w, final int h)
    {
        final boolean[] remonte = new boolean[w * h];
        boolean change = true;
        for (int tour = 0; change && tour < 32; tour++)
        {
            change = false;
            for (int i = 0; i < w * h; i++)
            {
                if (!talus[i] || plate[i] || cible[i] >= cols[i].sol())
                {
                    continue;
                }
                int besoin = cible[i];
                for (final int[] d : COTES)
                {
                    final int nx = i % w + d[0];
                    final int nz = i / w + d[1];
                    if (nx < 0 || nz < 0 || nx >= w || nz >= h)
                    {
                        continue;
                    }
                    final int j = nx + w * nz;
                    final Colonne v = cols[j];
                    if (!plate[j] && (v.fixe() || v.a(BATI)) && !v.a(INCONNU) && !v.a(EAU))
                    {
                        besoin = Math.max(besoin, v.sol() - 1);
                    }
                    else if (remonte[j])
                    {
                        besoin = Math.max(besoin, cible[j] - 1);
                    }
                }
                besoin = Math.min(besoin, cols[i].sol());
                if (besoin > cible[i])
                {
                    cible[i] = besoin;
                    modifie[i] = cible[i] != cols[i].sol();
                    remonte[i] = true;
                    change = true;
                }
            }
        }
    }

    /**
     * L'inverse pour un remblai : près du sol plus bas d'un voisin (l'anneau d'une colonne autour de lui, qu'on ne touche
     * pas), le remblai, tablier compris, descend jusqu'à lui d'un bloc par colonne, sans passer sous le sol d'origine. Sans
     * ça il s'arrêtait net contre l'anneau : un mur devant la porte du voisin.
     */
    private static void descendVersObstacles(final Colonne[] cols, final Forme f, final int[] cible, final boolean[] modifie, final int w, final int h)
    {
        final int n = w * h;
        final int[] plafond = new int[n];
        Arrays.fill(plafond, Integer.MAX_VALUE);
        final java.util.PriorityQueue<int[]> file = new java.util.PriorityQueue<>(java.util.Comparator.<int[]>comparingInt(a -> a[1]).thenComparingInt(a -> a[0]));
        // Seules partent les colonnes remblayées contre un obstacle : le fond d'un gouffre, au milieu du lot d'à côté,
        // retenait sinon tout le remblai à cinquante blocs à la ronde
        for (int i = 0; i < n; i++)
        {
            if (f.dist[i] <= 1 || cols[i].fixe() || cols[i].a(EAU) || cible[i] <= cols[i].sol())
            {
                continue;
            }
            for (final int[] d : COTES)
            {
                final int nx = i % w + d[0];
                final int nz = i / w + d[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h)
                {
                    continue;
                }
                final Colonne o = cols[nx + w * nz];
                if (o.a(INTOUCHABLE) && !o.a(BATI) && !o.a(INCONNU) && !o.a(EAU))
                {
                    plafond[i] = Math.min(plafond[i], Math.max(o.sol(), cols[i].sol()));
                }
            }
            if (plafond[i] != Integer.MAX_VALUE)
            {
                file.add(new int[] {i, plafond[i]});
            }
        }
        while (!file.isEmpty())
        {
            final int[] c = file.poll();
            if (c[1] > plafond[c[0]])
            {
                continue;
            }
            for (final int[] d : COTES)
            {
                final int nx = c[0] % w + d[0];
                final int nz = c[0] / w + d[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h)
                {
                    continue;
                }
                final int j = nx + w * nz;
                if (f.dist[j] > 1 && !cols[j].fixe() && c[1] + 1 < plafond[j])
                {
                    plafond[j] = c[1] + 1;
                    file.add(new int[] {j, plafond[j]});
                }
            }
        }
        for (int i = 0; i < n; i++)
        {
            if (f.dist[i] > 1 && !cols[i].fixe() && cible[i] > cols[i].sol() && !cols[i].a(EAU) && plafond[i] < cible[i])
            {
                cible[i] = Math.max(cols[i].sol(), plafond[i]);
                modifie[i] = cible[i] != cols[i].sol();
            }
        }
    }

    /**
     * Raccorde en rampe les marches que le seul rapprochement vers P laisse dans le talus. Au pied d'une falaise rabotée,
     * le replat qui la précède monte à sa rencontre ; au bord d'une chute remblayée, il descend. La rampe part de la face
     * créée et s'en éloigne à la pente retenue ({@code pente} centièmes par colonne), jamais au-delà de l'écart permis ni
     * d'un remblai de {@code ravin} blocs, et elle s'efface à la même pente devant l'anneau extérieur gardé : elle n'y crée
     * aucune marche (près de la plateforme, l'écart permis suffit à l'effacer). Les colonnes laissées, l'anneau extérieur et les obstacles ne bougent
     * jamais ; une falaise naturelle que le plan ne touche pas ne fait pas de rampe.
     *
     * @return vrai si une face (une colonne déjà rabotée ou remblayée avant la rampe) reste à 2 ou plus de sa voisine du
     *         talus : elle est alors marquée laissée, à l'appelant de refaire l'ombre et la rampe sans elle
     */
    private static boolean rampe(final Colonne[] cols, final Forme f, final int[] pas, final int[] cible, final boolean[] talus, final boolean[] laisse, final int marge, final int[] base, final int pente, final int ravin, final int w, final int h)
    {
        final int n = w * h;
        final boolean[] mobile = new boolean[n];
        final double[] plafond = new double[n];
        final double[] plancher = new double[n];
        final double[] monte = new double[n];
        final double[] descend = new double[n];
        Arrays.fill(plafond, Double.POSITIVE_INFINITY);
        Arrays.fill(plancher, Double.NEGATIVE_INFINITY);
        Arrays.fill(monte, Double.NEGATIVE_INFINITY);
        Arrays.fill(descend, Double.POSITIVE_INFINITY);
        boolean face = false;
        for (int i = 0; i < n; i++)
        {
            if (talus[i] && !laisse[i])
            {
                // L'anneau extérieur ne bouge pas : c'est lui qui décide de la marge et de la pente au tour suivant
                mobile[i] = f.dist[i] <= marge - 2 - f.bord[i];
            }
            if (talus[i] && !laisse[i] && !mobile[i])
            {
                plafond[i] = cible[i];
                plancher[i] = cible[i];
            }
        }
        for (int i = 0; i < n; i++)
        {
            if (!mobile[i] || cible[i] == cols[i].sol())
            {
                continue;
            }
            for (final int[] d : COTES)
            {
                final int nx = i % w + d[0];
                final int nz = i / w + d[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h || !mobile[nx + w * nz])
                {
                    continue;
                }
                final int j = nx + w * nz;
                if (cible[i] < cols[i].sol() && cible[i] - cible[j] >= 2)
                {
                    monte[i] = cible[i];
                    face = true;
                }
                if (cible[i] > cols[i].sol() && cible[j] - cible[i] >= 2)
                {
                    descend[i] = cible[i];
                    face = true;
                }
            }
        }
        if (!face)
        {
            return false;
        }
        final int[] serre = cible.clone();
        final double k = pente / 100.0;
        final double kd = k * Math.sqrt(2);
        final double dosage = Forme.dosage(pente);
        boolean change = true;
        for (int tour = 0; change && tour < 4 * MARGE_MAX; tour++)
        {
            change = false;
            for (int s = 0; s < n; s++)
            {
                final int i = tour % 2 == 0 ? f.ordre[s] : f.ordre[n - 1 - s];
                if (!mobile[i])
                {
                    continue;
                }
                for (int dz = -1; dz <= 1; dz++)
                {
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        final int nx = i % w + dx;
                        final int nz = i / w + dz;
                        if (dx == 0 && dz == 0 || nx < 0 || nz < 0 || nx >= w || nz >= h)
                        {
                            continue;
                        }
                        final int j = nx + w * nz;
                        // La rampe suit la pente de l'écart permis, distance irrégulière comprise : sinon l'écart la coupe
                        final double pas1 = (dx != 0 && dz != 0 ? kd : k) * f.pas(dosage, i, j);
                        if (plafond[j] + pas1 < plafond[i])
                        {
                            plafond[i] = plafond[j] + pas1;
                            change = true;
                        }
                        if (plancher[j] - pas1 > plancher[i])
                        {
                            plancher[i] = plancher[j] - pas1;
                            change = true;
                        }
                        if (mobile[j] && monte[j] - pas1 > monte[i])
                        {
                            monte[i] = monte[j] - pas1;
                            change = true;
                        }
                        if (mobile[j] && descend[j] + pas1 < descend[i])
                        {
                            descend[i] = descend[j] + pas1;
                            change = true;
                        }
                    }
                }
            }
        }
        for (int i = 0; i < n; i++)
        {
            if (!mobile[i])
            {
                continue;
            }
            final int e = f.ecart(pas, i, pente);
            final int haut = (int) Math.min(Math.min(base[i] + e, cols[i].sol() + ravin), Math.floor(Math.min(plafond[i], monte[i]) + 1e-9));
            if (haut > cible[i])
            {
                cible[i] = haut;
                continue;
            }
            final int bas = (int) Math.max(base[i] - e, Math.ceil(Math.max(plancher[i], descend[i]) - 1e-9));
            if (bas < cible[i])
            {
                cible[i] = bas;
            }
        }
        boolean reste = false;
        for (int i = 0; i < n; i++)
        {
            if (!mobile[i] || serre[i] == cols[i].sol())
            {
                continue;
            }
            for (final int[] d : COTES)
            {
                final int nx = i % w + d[0];
                final int nz = i / w + d[1];
                if (nx >= 0 && nz >= 0 && nx < w && nz < h && mobile[nx + w * nz])
                {
                    final int ecart = cible[i] - cible[nx + w * nz];
                    if (serre[i] < cols[i].sol() ? ecart >= 2 : ecart <= -2)
                    {
                        laisse[i] = true;
                        reste = true;
                    }
                }
            }
        }
        return reste;
    }

    /** Nombre de pas (quatre côtés) de chaque colonne jusqu'à la plateforme. */
    private static int[] pas(final boolean[] plate, final int w, final int h)
    {
        final int n = w * h;
        final int[] pas = new int[n];
        final int[] file = new int[n];
        int fin = 0;
        for (int i = 0; i < n; i++)
        {
            pas[i] = plate[i] ? 0 : Integer.MAX_VALUE;
            if (plate[i])
            {
                file[fin++] = i;
            }
        }
        for (int tete = 0; tete < fin; tete++)
        {
            final int i = file[tete];
            for (final int[] d : COTES)
            {
                final int nx = i % w + d[0];
                final int nz = i / w + d[1];
                if (nx >= 0 && nz >= 0 && nx < w && nz < h && pas[nx + w * nz] == Integer.MAX_VALUE)
                {
                    pas[nx + w * nz] = pas[i] + 1;
                    file[fin++] = nx + w * nz;
                }
            }
        }
        return pas;
    }

    /**
     * L'anneau extérieur d'une marge (ses deux dernières colonnes) est-il au repos : au plus {@link #HORS_REPOS} % de ses
     * colonnes libres sortent de l'écart permis. Sans colonne libre, il l'est.
     */
    private static boolean repos(final Colonne[] cols, final Forme f, final int[] pas, final int[] base, final int marge, final int pente,
      final int ravin)
    {
        int total = 0;
        int hors = 0;
        for (int i = 0; i < cols.length; i++)
        {
            if (f.dist[i] <= marge - 2 || f.dist[i] > marge || pas[i] == 0 || !cols[i].libre())
            {
                continue;
            }
            final int e = f.ecart(pas, i, pente);
            // Un ravin trop profond pour être comblé reste tel quel à toute marge : il ne doit ni étirer la marge jusqu'à son
            // bord ni raidir la pente (raide16, partie talus-fosse : le talus finissait par rehausser la lèvre du ravin)
            if (base[i] - e - cols[i].sol() > ravin)
            {
                continue;
            }
            total++;
            if (Math.abs(cols[i].sol() - base[i]) > e)
            {
                hors++;
            }
        }
        return hors * 100L <= (long) HORS_REPOS * total;
    }

    /** La ou les colonnes voisines par où l'on vient de l'emprise (vers son point le plus proche) : l'une est-elle laissée ? */
    private static boolean parentLaisse(final Carte carte, final Emprise emprise, final boolean[] laisse, final int i)
    {
        final int w = carte.largeur();
        final int x = carte.minX() + i % w;
        final int z = carte.minZ() + i / w;
        final int ex = x - Math.max(emprise.minX(), Math.min(emprise.maxX(), x));
        final int ez = z - Math.max(emprise.minZ(), Math.min(emprise.maxZ(), z));
        if (ex != 0 && 2 * Math.abs(ex) >= Math.abs(ez) && carte.contient(x - Integer.signum(ex), z)
              && laisse[(x - Integer.signum(ex) - carte.minX()) + w * (z - carte.minZ())])
        {
            return true;
        }
        return ez != 0 && 2 * Math.abs(ez) >= Math.abs(ex) && carte.contient(x, z - Integer.signum(ez))
                 && laisse[(x - carte.minX()) + w * (z - Integer.signum(ez) - carte.minZ())];
    }

    private static Plan refus(final String raison, final int p, final int denivele, final List<Point> fautives)
    {
        return new Plan(Verdict.REFUS, raison, p, denivele, 0, List.of(), false, 0, 0, 0, List.copyOf(fautives));
    }

    /** Terre au niveau d'une eau voisine ou dessous : ni le tablier ni le talus n'y touchent, l'eau ne doit pas passer. */
    private static boolean rive(final Colonne[] cols, final int w, final int h, final int i)
    {
        final Colonne c = cols[i];
        for (final int[] d : COTES)
        {
            final int nx = i % w + d[0];
            final int nz = i / w + d[1];
            if (nx < 0 || nz < 0 || nx >= w || nz >= h)
            {
                continue;
            }
            final Colonne v = cols[nx + w * nz];
            if (v.a(EAU) && !v.fixe() && v.sol() >= c.sol())
            {
                return true;
            }
        }
        return false;
    }

    private static int[] sols(final Carte carte, final Emprise emprise)
    {
        final int[] tous = new int[(emprise.maxX() - emprise.minX() + 1) * (emprise.maxZ() - emprise.minZ() + 1)];
        int n = 0;
        for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
        {
            for (int x = emprise.minX(); x <= emprise.maxX(); x++)
            {
                final Colonne c = carte.en(x, z);
                if (c.libre())
                {
                    tous[n++] = c.sol();
                }
            }
        }
        return Arrays.copyOf(tous, n);
    }
}
