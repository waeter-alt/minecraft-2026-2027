package fr.kodistan.interregne.terrain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * La brosse de terraformation, 3e version (24/12/2026). Noyau pur, le même chez le client (aperçu sous le curseur) et le
 * serveur (qui rejoue chaque passe sur son monde) : aucune classe Minecraft.
 * <p>
 * Une règle, venue des essais de Duncan : <b>la brosse obéit</b>. Elle change ce qu'elle recouvre, sans limite de hauteur et
 * sans jamais retirer un changement parce qu'il ferait une marche. Seul le bord est fondu, sur quelques colonnes. Les versions
 * d'avant imposaient un talus à 45° sur 40 colonnes et un écart de 12 blocs au sol d'origine : un trou ne se bouchait pas et une
 * montagne faite à la brosse ne se corrigeait plus.
 *
 * <ul>
 *   <li><b>Forme</b> ({@link #distance}) : disque de diamètre impair {@link #MIN} à {@link #MAX}, au bord déformé de ±12 % par
 *   un bruit ancré sur les coordonnées du monde (il ne tremble pas quand le pinceau glisse).</li>
 *   <li><b>Aplanir</b> : tout le disque va exactement à la hauteur du premier clic, d'un coup.
 *   Autour, un anneau de {@link #FONDU_MIN} à {@link #FONDU_MAX} colonnes rejoint le terrain.</li>
 *   <li><b>Élever, Creuser</b> : un dôme. Au-delà de deux blocs de marche il s'élargit, de {@link #JUPE} colonnes au plus.</li>
 *   <li><b>Élever dans un trou</b> ({@link Geste#trou}) : le trou monte jusqu'à son bord et s'y arrête, à fleur.</li>
 *   <li><b>Lisser</b> : chaque colonne va vers la moyenne de son voisinage, jusqu'à trois blocs par passe.</li>
 *   <li><b>Eau et lave</b> : une colonne recouverte devient du sol, comblée ou vidée selon la hauteur. L'eau qui se
 *   retrouverait au-dessus d'un sol creusé devient sa berge ({@link Sol.Nature#DIGUE}).</li>
 *   <li><b>Interdit</b> ({@link Raison}) : ce que l'appelant marque {@link Sol#INTOUCHABLE} ou {@link Sol#BATI}, et rien
 *   d'autre. Chaque colonne interdite dit pourquoi.</li>
 * </ul>
 */
public final class Brosse
{
    public static final int MIN = 3;
    public static final int MAX = 33;
    /** Le sol ne descend ni ne monte au-delà : la roche-mère et le plafond du monde. */
    public static final int BAS = -56;
    public static final int HAUT = 300;
    /** Largeur de l'anneau d'Aplanir, selon la hauteur à rattraper : 45° tant qu'elle tient, plus raide au-delà. */
    public static final int FONDU_MIN = 2;
    public static final int FONDU_MAX = 8;
    /** Élever, Creuser : colonnes hors du disque que l'élargissement du dôme peut toucher. */
    public static final int JUPE = 8;
    /** Marche au-delà de laquelle le dôme s'élargit. */
    private static final int MARCHE = 2;
    /** Blocs dont le pied d'un à-pic se remblaie au plus par passe d'Élever. */
    private static final int REMBLAI = 3;
    /** Blocs par passe au centre : un clic bref déplace exactement un bloc, rester appuyé continue, puis accélère. */
    public static final double FORCE_CLIC = 1.0;
    public static final double FORCE_TENUE = 0.4;
    public static final double FORCE_LONGUE = 0.8;
    private static final int PASSES_LENTES = 8;
    /** Un creux d'au moins cette profondeur sous le curseur est un trou à boucher. */
    public static final int TROU_MIN = 3;
    /** Le bord d'un trou se cherche jusque-là, en colonnes. */
    public static final int TROU_RAYON = 48;
    /** Une eau plus grande que ça n'est pas un trou plein d'eau. */
    private static final int MARE_MAX = 400;
    /**
     * Un creux plus évasé que ça est un vallon : Élever y fait un relief, comme ailleurs. À un sixième, un clic au fond d'un
     * vallon plat dressait une pyramide de 1 500 blocs jusqu'à la hauteur de ses pentes (contre-visite 4).
     */
    private static final double TROU_PENTE = 1 / 3.0;
    /** Une faille (ouverte à ses deux bouts) : ses parois se cherchent jusque-là, et montent d'au moins 0,8 bloc par colonne. */
    private static final int FAILLE_RAYON = 16;
    private static final double FAILLE_PENTE = 0.8;
    /** {@link Geste#visee} hors d'Aplanir et d'un trou, ou avant la première passe. */
    public static final int SANS_VISEE = Integer.MIN_VALUE;

    private static final double DEFORME = 0.12;
    private static final int PAS_BRUIT = 4;
    private static final int SEL_BORD = 0xB205;
    private static final int LISSER_PAR_PASSE = 3;
    private static final int[][] COTES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] HUIT = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    public enum Mode
    {
        /** Vers la hauteur du sol sous le premier clic, gardée tout le geste. */
        APLANIR,
        /** Élever ({@code sens > 0}) ou creuser ({@code sens < 0}). */
        ELEVER,
        LISSER
    }

    /** Pourquoi une colonne ne bouge pas. Portée par {@link Sol.Colonne#drapeaux} ({@link #drapeau}), à côté de l'interdiction. */
    public enum Raison
    {
        AUCUNE, BATIMENT, CHANTIER, CONSTRUCTION, AUTRE_VILLE, HORS_VILLE, CITE, MONDE, ABORDS;

        private static final int BIT = 16;

        /** À ajouter aux drapeaux d'une colonne lue. */
        public int drapeau()
        {
            return ordinal() << BIT;
        }

        public static Raison de(final int drapeaux)
        {
            final int r = drapeaux >>> BIT;
            return r > 0 && r < values().length ? values()[r]
                     : (drapeaux & Sol.INCONNU) != 0 ? MONDE
                         : (drapeaux & Sol.INTOUCHABLE) != 0 ? BATIMENT
                             : (drapeaux & Sol.BATI) != 0 ? CONSTRUCTION : AUCUNE;
        }
    }

    /** D'où le geste lit une colonne, une seule fois ({@code carte::en} pour une {@link Sol.Carte}). */
    @FunctionalInterface
    public interface Lecture
    {
        Sol.Colonne en(int x, int z);

        /** Entre quelles hauteurs un geste peut mener cette colonne, et à quel écart du bâtiment : {bas, haut, écart}, null si rien ne la tient ({@link RegleBrosse#abords}). */
        default int[] abords(final int x, final int z)
        {
            return null;
        }

        /** Cette lecture, tenue par ces bâtiments. */
        static Lecture pres(final Lecture lecture, final List<RegleBrosse.Batiment> batiments)
        {
            return new Lecture()
            {
                @Override
                public Sol.Colonne en(final int x, final int z)
                {
                    return lecture.en(x, z);
                }

                @Override
                public int[] abords(final int x, final int z)
                {
                    return RegleBrosse.abords(batiments, x, z);
                }
            };
        }
    }

    public record Pos(int x, int z)
    {
    }

    /**
     * @param cibles     colonnes à changer maintenant, dans l'ordre z puis x ; {@link Sol.Nature#PLATEFORME} sous le
     *                   pinceau, {@link Sol.Nature#TALUS} dans son bord fondu, {@link Sol.Nature#DIGUE} pour une berge
     * @param bloquees   colonnes arrêtées par le bas ou le haut du monde, ou par une eau qu'on ne peut pas endiguer
     * @param interdites colonnes du masque que la brosse ne touche jamais
     * @param masque     nombre de colonnes sous le pinceau
     * @param raison     la première raison rencontrée quand {@link #bloquee}
     */
    public record Passe(List<Sol.Cible> cibles, List<Pos> bloquees, List<Pos> interdites, int masque, Raison raison)
    {
        /** La passe voulait agir et n'a rien pu changer. */
        public boolean bloquee()
        {
            return cibles.isEmpty() && (!bloquees.isEmpty() || masque > 0 && interdites.size() == masque);
        }
    }

    /**
     * Une colonne du masque : son poids, son sol, et son sol après la passe simulée ({@code cible == sol} : inchangée).
     *
     * @param raison pourquoi la brosse n'y touchera pas, {@link Raison#AUCUNE} si elle y touche
     */
    public record Case(int x, int z, float poids, int sol, int cible, Raison raison)
    {
        public boolean libre()
        {
            return raison == Raison.AUCUNE;
        }
    }

    /**
     * Ce que le contour dessine.
     *
     * @param masque colonnes sous le pinceau, dans l'ordre z puis x
     * @param frange colonnes hors du masque que le bord fondu toucherait
     * @param visee  hauteur visée (Aplanir, ou le bord du trou qu'Élever va boucher), {@link #SANS_VISEE} sinon
     */
    public record Apercu(List<Case> masque, List<Sol.Cible> frange, int visee)
    {
    }

    private Brosse()
    {
    }

    /** Le diamètre ramené à un impair de {@link #MIN} à {@link #MAX}. */
    public static int diametre(final int diametre)
    {
        final int d = Math.max(MIN, Math.min(MAX, diametre));
        return d % 2 == 0 ? d + 1 : d;
    }

    /** Colonnes que le bord fondu peut atteindre au-delà du demi-diamètre. */
    public static int debord()
    {
        return Math.max(FONDU_MAX, JUPE) + 1;
    }

    /**
     * Distance de la colonne (x, z) au bord du pinceau centré en (cx, cz) : négative ou nulle dedans, en colonnes dehors.
     */
    public static double distance(final int cx, final int cz, final int x, final int z, final int diametre)
    {
        final int d = diametre(diametre);
        double rayon = d / 2.0;
        if (d > MIN)
        {
            rayon *= 1 + DEFORME * (2 * bruit(x, z) - 1);
        }
        final double dx = x - cx;
        final double dz = z - cz;
        return Math.sqrt(dx * dx + dz * dz) - rayon;
    }

    /**
     * Poids du dôme d'Élever et force de Lisser : 0 hors du masque, 1 au centre, arrondi jusqu'au bord. Le masque tient
     * toujours dans le carré de côté {@code diametre} : au-delà, le bord fondu.
     */
    public static double poids(final int cx, final int cz, final int x, final int z, final int diametre)
    {
        final int d = diametre(diametre);
        final double e = distance(cx, cz, x, z, d);
        if (e >= 0 || Math.abs(x - cx) > d / 2 || Math.abs(z - cz) > d / 2)
        {
            return 0;
        }
        final double t = Math.min(1, Math.sqrt((double) (x - cx) * (x - cx) + (double) (z - cz) * (z - cz)) / (d / 2.0));
        return Math.max(0.08, Math.cos(t * Math.PI / 2));
    }

    /** L'aperçu avant le clic : la première passe d'un geste neuf, simulée sur la carte lue par l'appelant. */
    public static Apercu apercu(final Sol.Carte carte, final Mode mode, final int sens, final int cx, final int cz, final int diametre)
    {
        return new Geste(mode, sens).apercu(carte::en, cx, cz, diametre);
    }

    /** Le bord du trou où se tient cette colonne, {@link #SANS_VISEE} si ce n'en est pas un : la hauteur à laquelle Élever le bouche. */
    public static int trou(final Lecture lecture, final int x, final int z)
    {
        final Geste g = new Geste(Mode.ELEVER, 1);
        g.lecture = lecture;
        final Col c = g.col(x, z);
        return c.muette ? SANS_VISEE : c.eau ? g.rebordDeMare(c) : g.bordDuTrou(c);
    }

    /** Bruit doux dans [0, 1], propre à la brosse, ancré sur les coordonnées du monde. */
    static double bruit(final int x, final int z)
    {
        final int gx = Math.floorDiv(x, PAS_BRUIT);
        final int gz = Math.floorDiv(z, PAS_BRUIT);
        double tx = Math.floorMod(x, PAS_BRUIT) / (double) PAS_BRUIT;
        double tz = Math.floorMod(z, PAS_BRUIT) / (double) PAS_BRUIT;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        final double a = grain(gx, gz, SEL_BORD);
        final double b = grain(gx + 1, gz, SEL_BORD);
        final double c = grain(gx, gz + 1, SEL_BORD);
        final double d = grain(gx + 1, gz + 1, SEL_BORD);
        final double haut = a + (b - a) * tx;
        final double bas = c + (d - c) * tx;
        final double v = haut + (bas - haut) * tz;
        // Une moyenne de quatre tirages reste près de 0,5 : on l'étire pour que le bord bouge vraiment.
        return Math.max(0, Math.min(1, (v - 0.5) * 1.6 + 0.5));
    }

    private static double grain(final int x, final int z, final int sel)
    {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ sel * 0x165667B19E3779F9L;
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) / (double) (1L << 53);
    }

    private static long cle(final int x, final int z)
    {
        return ((long) x << 32) | (z & 0xFFFFFFFFL);
    }

    /** Une colonne de la carte du geste. */
    private static final class Col
    {
        final int x, z;
        /** Sol au début du geste ; surface d'une eau ou d'une lave. */
        final int s0;
        /** Fond sous l'eau ou la lave. */
        final int lit;
        final boolean modifiable;
        /** Ni connue ni lisible, ou un toit : sa hauteur ne dit rien du terrain. */
        final boolean muette;
        final Raison raison;
        /** Sol actuel, tenu à jour par les passes. */
        int h;
        /** Encore de l'eau ou de la lave en surface. */
        boolean eau;
        boolean arbre;
        /** Distance la plus courte au bord du pinceau, sur toutes les passes. */
        double bord = Double.MAX_VALUE;
        double acc;

        // État de la passe en cours, remis à zéro à la première visite de la colonne dans la passe.
        int vue = -1;
        int avant;
        boolean eauAvant;
        double w;
        /** Rang de l'élargissement : 0 sous le pinceau. */
        int rang;
        boolean listee, bloquee, dessous, digue;
        /** Un bâtiment à côté a arrêté cette colonne pendant la passe. */
        boolean tenue;
        final int bas, haut, ecart;

        Col(final int x, final int z, final Sol.Colonne lue, final int[] abords)
        {
            this.bas = abords == null ? Integer.MIN_VALUE : abords[0];
            this.haut = abords == null ? Integer.MAX_VALUE : abords[1];
            this.ecart = abords == null ? Integer.MAX_VALUE : abords[2];
            this.x = x;
            this.z = z;
            this.s0 = lue.sol();
            this.h = lue.sol();
            this.lit = lue.lit();
            this.eau = lue.a(Sol.EAU) || lue.a(Sol.LAVE);
            this.arbre = lue.a(Sol.ARBRE);
            this.modifiable = (lue.drapeaux() & (Sol.INTOUCHABLE | Sol.INCONNU | Sol.BATI)) == 0;
            this.muette = lue.a(Sol.INCONNU) || lue.a(Sol.BATI);
            this.raison = modifiable ? Raison.AUCUNE : Raison.de(lue.drapeaux());
        }

        Col(final Col c)
        {
            this.bas = c.bas;
            this.haut = c.haut;
            this.ecart = c.ecart;
            this.x = c.x;
            this.z = c.z;
            this.s0 = c.s0;
            this.lit = c.lit;
            this.modifiable = c.modifiable;
            this.muette = c.muette;
            this.raison = c.raison;
            this.h = c.h;
            this.eau = c.eau;
            this.arbre = c.arbre;
            this.bord = c.bord;
            this.acc = c.acc;
        }
    }

    /**
     * Un geste, de l'appui au relâchement. Il tient sa propre carte des hauteurs : une colonne est lue une seule fois, quand
     * il en a besoin, puis tenue à jour par ses propres passes. Pas fait pour deux fils à la fois.
     */
    public static final class Geste
    {
        private final Mode mode;
        private final int sens;
        private final Map<Long, Col> carte = new HashMap<>();
        private int visee = SANS_VISEE;
        /** Élever dans un trou : {@link #visee} est son bord. */
        private boolean trou;
        /** Le sol sous le premier appui. */
        private int depart;
        private int passes;

        private Lecture lecture;
        private boolean essai;
        private List<Col> masque;
        private List<Col> changees;
        private List<Col> bloquees;

        /** @param sens Élever / Creuser : positif élève, négatif creuse ; ignoré sinon */
        public Geste(final Mode mode, final int sens)
        {
            this.mode = mode;
            this.sens = sens < 0 ? -1 : 1;
        }

        /**
         * Le même geste dont la hauteur est déjà connue : l'aperçu d'un geste tenu, où le premier clic l'a fixée.
         *
         * @param visee {@link #SANS_VISEE} pour un Élever hors d'un trou
         */
        public static Geste enCours(final Mode mode, final int sens, final int visee)
        {
            final Geste g = new Geste(mode, sens);
            g.visee = visee;
            g.trou = mode == Mode.ELEVER && visee != SANS_VISEE;
            g.passes = 1;
            return g;
        }

        public Mode mode()
        {
            return mode;
        }

        /** Hauteur visée : le sol sous le premier clic en Aplanir, le bord du trou en Élever. {@link #SANS_VISEE} sinon. */
        public int visee()
        {
            return visee;
        }

        /** Vrai si cet Élever bouche un trou. */
        public boolean trou()
        {
            return trou;
        }

        /** Nombre de passes jouées. */
        public int passes()
        {
            return passes;
        }

        /** Nombre de colonnes lues par le geste jusqu'ici. */
        public int colonnes()
        {
            return carte.size();
        }

        /** La colonne est déjà dans la carte du geste (elle ne sera plus lue). */
        public boolean connue(final int x, final int z)
        {
            return carte.containsKey(cle(x, z));
        }

        /** Le sol que le geste connaît pour cette colonne, {@code defaut} s'il ne l'a pas lue. */
        public int sol(final int x, final int z, final int defaut)
        {
            final Col c = carte.get(cle(x, z));
            return c == null ? defaut : c.h;
        }

        /**
         * Joue une passe centrée en (cx, cz). Les colonnes dont le geste a besoin et qu'il ne connaît pas encore sont
         * lues dans {@code lecture}, une seule fois chacune.
         */
        public Passe passe(final Lecture lecture, final int cx, final int cz, final int diametre)
        {
            jouer(lecture, cx, cz, diametre);
            final List<Sol.Cible> cibles = cibles();
            final List<Pos> bloq = new ArrayList<>();
            final List<Pos> interdites = new ArrayList<>();
            Raison raison = Raison.AUCUNE;
            for (final Col c : bloquees)
            {
                if (c.h == c.avant)
                {
                    bloq.add(new Pos(c.x, c.z));
                    raison = Raison.MONDE;
                }
            }
            for (final Col c : masque)
            {
                if (!c.modifiable)
                {
                    interdites.add(new Pos(c.x, c.z));
                    raison = raison == Raison.AUCUNE ? c.raison : raison;
                }
                else if (c.tenue && c.h == c.avant)
                {
                    bloq.add(new Pos(c.x, c.z));
                    raison = raison == Raison.AUCUNE ? Raison.ABORDS : raison;
                }
            }
            final Passe passe = new Passe(cibles, bloq, interdites, masque.size(), raison);
            oublier();
            return passe;
        }

        /**
         * Simule la prochaine passe sans toucher au geste, avec la force d'un clic (pour que l'aperçu montre toujours
         * ce qui bougera). Rend le masque et le bord fondu.
         */
        public Apercu apercu(final Lecture lecture, final int cx, final int cz, final int diametre)
        {
            final Geste g = new Geste(mode, sens);
            for (final Map.Entry<Long, Col> e : carte.entrySet())
            {
                g.carte.put(e.getKey(), new Col(e.getValue()));
            }
            g.visee = visee;
            g.trou = trou;
            g.depart = depart;
            g.passes = passes;
            g.essai = true;
            g.jouer(lecture, cx, cz, diametre);
            final List<Case> cases = new ArrayList<>(g.masque.size());
            for (final Col c : g.masque)
            {
                final Raison r = !c.modifiable ? c.raison : c.bloquee && c.h == c.avant ? Raison.MONDE
                                     : c.tenue && c.h == c.avant ? Raison.ABORDS : Raison.AUCUNE;
                cases.add(new Case(c.x, c.z, (float) c.w, c.avant, c.h, r));
            }
            final List<Sol.Cible> frange = new ArrayList<>();
            for (final Sol.Cible c : g.cibles())
            {
                if (c.nature() != Sol.Nature.PLATEFORME)
                {
                    frange.add(c);
                }
            }
            return new Apercu(cases, frange, g.visee);
        }

        private void jouer(final Lecture lecture, final int cx, final int cz, final int diametre)
        {
            this.lecture = lecture;
            this.masque = new ArrayList<>();
            this.changees = new ArrayList<>();
            this.bloquees = new ArrayList<>();
            passes++;
            final int d = diametre(diametre);
            if (passes == 1)
            {
                final Col centre = col(cx, cz);
                depart = centre.h;
                if (mode == Mode.APLANIR)
                {
                    visee = solSous(centre, cx, cz, d / 2);
                }
                else if (mode == Mode.ELEVER && sens > 0 && !centre.muette)
                {
                    visee = centre.eau ? rebordDeMare(centre) : bordDuTrou(centre);
                    trou = visee != SANS_VISEE;
                }
            }
            else if (mode == Mode.ELEVER && sens > 0 && !trou && !essai)
            {
                // Appuyé à côté du trou puis glissé dedans : on le bouche, au lieu d'y pousser un pic (contre-visite 5)
                final Col centre = col(cx, cz);
                if (!centre.muette && centre.h <= depart - TROU_MIN)
                {
                    visee = centre.eau ? rebordDeMare(centre) : bordDuTrou(centre);
                    trou = visee != SANS_VISEE;
                }
            }
            final boolean versVisee = mode == Mode.APLANIR || trou;
            final int demi = d / 2 + (versVisee ? FONDU_MAX : 0);
            for (int z = cz - demi; z <= cz + demi; z++)
            {
                for (int x = cx - demi; x <= cx + demi; x++)
                {
                    final double w = poids(cx, cz, x, z, d);
                    if (w > 0)
                    {
                        final Col c = col(x, z);
                        c.w = w;
                        c.rang = 0;
                        c.dessous = true;
                        c.bord = 0;
                        masque.add(c);
                    }
                    else if (versVisee && visee != SANS_VISEE)
                    {
                        final double e = Math.max(0.5, distance(cx, cz, x, z, d));
                        if (e < FONDU_MAX)
                        {
                            final Col c = col(x, z);
                            if (e < c.bord)
                            {
                                c.bord = e;
                            }
                            viser(c);
                        }
                    }
                }
            }
            if (versVisee)
            {
                if (visee != SANS_VISEE)
                {
                    masque.forEach(this::viser);
                }
            }
            else if (mode == Mode.ELEVER)
            {
                elever();
                elargir(d);
            }
            else if (mode == Mode.LISSER)
            {
                lisser(d);
            }
            raboter();
            endiguer();
        }

        /** La passe ne laisse dressée aucune colonne seule, deux blocs ou plus au-dessus de ses quatre voisines. */
        private void raboter()
        {
            for (final Col change : List.copyOf(changees))
            {
                for (int i = -1; i < COTES.length; i++)
                {
                    final Col c = i < 0 ? change : col(change.x + COTES[i][0], change.z + COTES[i][1]);
                    if (!c.modifiable || c.eau)
                    {
                        continue;
                    }
                    int voisin = Integer.MIN_VALUE;
                    boolean inconnu = false;
                    for (final int[] d : COTES)
                    {
                        final Col v = col(c.x + d[0], c.z + d[1]);
                        inconnu |= v.muette;
                        voisin = Math.max(voisin, v.h);
                    }
                    if (!inconnu && c.h >= voisin + 2)
                    {
                        deplacer(c, voisin + 1);
                    }
                }
            }
        }

        /**
         * La colonne à la hauteur visée sous le pinceau, de moins en moins près dans l'anneau autour. D'un seul coup : c'est
         * ce que l'aperçu annonce, et un pinceau qui glisse vite ne laisse aucune colonne à mi-chemin (l'écriture, elle, est
         * étalée par le serveur).
         */
        private void viser(final Col c)
        {
            if (!c.modifiable || trou && c.s0 >= visee && !(c.eau && c.dessous))
            {
                return;
            }
            final int ecart = visee - c.s0;
            int but = visee;
            // La lèvre d'un trou se comble avec lui, sinon une rigole d'un ou deux blocs dessine encore son tour
            if (c.bord > 0 && !(trou && ecart < TROU_MIN))
            {
                final int large = Math.clamp(Math.abs(ecart), FONDU_MIN, FONDU_MAX);
                but = c.s0 + (int) Math.round(ecart * Math.max(0, 1 - c.bord / large));
                if (c.eau && but <= c.h)
                {
                    // La berge fondue ne vide pas l'eau d'à côté : la digue s'en charge là où il en faut une
                    return;
                }
            }
            if (but == c.h && !(c.eau && c.dessous))
            {
                return;
            }
            // Un geste qui repasse ne reprend jamais à une colonne ce qu'il lui a déjà donné
            if (c.bord > 0 && Math.abs(but - c.s0) < Math.abs(c.h - c.s0))
            {
                return;
            }
            deplacer(c, but);
        }

        /** Le sol sous le clic ; sur une route, un mur ou un toit, celui de la colonne libre la plus proche sous le pinceau. */
        private int solSous(final Col centre, final int cx, final int cz, final int rayon)
        {
            if (centre.modifiable)
            {
                return centre.h;
            }
            int proche = Integer.MAX_VALUE;
            int sol = SANS_VISEE;
            for (int dz = -rayon; dz <= rayon; dz++)
            {
                for (int dx = -rayon; dx <= rayon; dx++)
                {
                    final int d2 = dx * dx + dz * dz;
                    if (d2 < proche && d2 <= rayon * rayon && col(cx + dx, cz + dz).modifiable)
                    {
                        proche = d2;
                        sol = col(cx + dx, cz + dz).h;
                    }
                }
            }
            return sol;
        }

        private void elever()
        {
            final double force = essai || passes == 1 ? FORCE_CLIC : passes <= PASSES_LENTES ? FORCE_TENUE : FORCE_LONGUE;
            for (final Col c : masque)
            {
                if (!c.modifiable)
                {
                    continue;
                }
                c.acc += force * c.w;
                // Un clic seul doit faire une bosse, pas un plateau : la moitié du dôme suffit à lever la colonne
                if (c.acc < (passes == 1 || essai ? 0.5 : 1) - 1e-9)
                {
                    continue;
                }
                c.acc -= 1;
                // Creuser dans l'eau la retire d'abord, puis entame le fond
                deplacer(c, c.eau && sens < 0 ? Math.min(c.lit, c.h - 1) : c.h + sens);
            }
        }

        /** Le dôme s'élargit là où il ferait une marche de plus de {@value #MARCHE} blocs, sans jamais rien retirer. */
        private void elargir(final int diametre)
        {
            // Un petit pinceau tenu au bord d'un ravin ne doit pas en remblayer tout le versant
            final int jupe = Math.min(JUPE, diametre + 3);
            final ArrayDeque<Col> file = new ArrayDeque<>(changees);
            while (!file.isEmpty())
            {
                final Col c = file.poll();
                if (c.rang >= jupe)
                {
                    continue;
                }
                for (final int[] d : HUIT)
                {
                    final Col v = col(c.x + d[0], c.z + d[1]);
                    // Sous le pinceau, le poids seul décide, sauf pour remblayer le pied d'un à-pic
                    final boolean remblai = sens > 0 && passes > 1;
                    if (!v.modifiable || v.dessous && !remblai || v.eau && sens < 0)
                    {
                        continue;
                    }
                    final boolean cote = d[0] == 0 || d[1] == 0;
                    final int pente = cote ? MARCHE : MARCHE + 1;
                    int besoin = c.h - sens * Math.max(pente, Math.abs(c.avant - v.avant));
                    if (remblai)
                    {
                        // Au bord d'un à-pic, garder la marche d'origine ferait monter un mur de terre : tenu, le pied se
                        // remblaie de quelques blocs par passe jusqu'à redevenir une pente
                        besoin = Math.max(besoin, Math.min(c.h - pente, v.avant + REMBLAI));
                    }
                    if (sens > 0 ? v.h >= besoin : v.h <= besoin)
                    {
                        continue;
                    }
                    v.rang = Math.min(v.rang, c.rang + 1);
                    final int sol = v.h;
                    deplacer(v, besoin);
                    if (v.h == sol)
                    {
                        continue;
                    }
                    file.add(v);
                }
            }
        }

        /** Vers la moyenne du voisinage, lue avant la passe : le résultat ne dépend pas de l'ordre des colonnes. */
        private void lisser(final int diametre)
        {
            // Trop petit, le voisinage ne voit d'une berge raide qu'un plan incliné, égal à sa propre moyenne : rien ne
            // bougeait. Il grandit donc avec le pinceau, une colonne sur deux quand il est large
            final int saut = diametre >= 17 ? 2 : 1;
            final int rayon = Math.clamp(diametre / 4, 2, 6) / saut * saut;
            final List<int[]> voulus = new ArrayList<>();
            for (int i = 0; i < masque.size(); i++)
            {
                final Col c = masque.get(i);
                if (!c.modifiable || c.eau)
                {
                    continue;
                }
                c.acc = Math.min(1, c.acc + 2 * c.w);
                double somme = 0;
                double poids = 0;
                int rive = Integer.MIN_VALUE;
                for (int dz = -rayon; dz <= rayon; dz += saut)
                {
                    for (int dx = -rayon; dx <= rayon; dx += saut)
                    {
                        final Col v = col(c.x + dx, c.z + dz);
                        if (v.muette)
                        {
                            continue;
                        }
                        final double p = 1.0 / (1 + (dx * dx + dz * dz) * 4.0 / (rayon * rayon));
                        somme += v.avant * p;
                        poids += p;
                    }
                }
                for (final int[] v8 : HUIT)
                {
                    final Col v = col(c.x + v8[0], c.z + v8[1]);
                    rive = v.eau && !v.muette ? Math.max(rive, v.avant) : rive;
                }
                final double ecart = somme / poids - c.avant;
                if (Math.abs(ecart) <= 0.5 || c.acc < 1 - 1e-9)
                {
                    continue;
                }
                c.acc = 0;
                int but = c.avant + Integer.signum((int) Math.signum(ecart)) * Math.clamp(Math.round(Math.abs(ecart)), 1, LISSER_PAR_PASSE);
                if (but < rive)
                {
                    but = Math.max(but, Math.min(c.avant, rive));
                }
                voulus.add(new int[] {i, but});
            }
            for (final int[] v : voulus)
            {
                deplacer(masque.get(v[0]), v[1]);
            }
        }

        /** L'eau restée au-dessus d'un sol que la passe a baissé devient sa berge : elle ne tient pas en l'air. */
        private void endiguer()
        {
            for (final Col c : List.copyOf(changees))
            {
                if (c.eau)
                {
                    continue;
                }
                for (final int[] d : COTES)
                {
                    final Col v = col(c.x + d[0], c.z + d[1]);
                    if (!v.eau || v.h <= c.h)
                    {
                        continue;
                    }
                    if (v.modifiable)
                    {
                        v.digue = true;
                        v.eau = false;
                        if (!v.listee)
                        {
                            v.listee = true;
                            changees.add(v);
                        }
                    }
                    else
                    {
                        c.h = Math.max(c.h, Math.min(c.avant, v.h));
                        bloquer(c);
                    }
                }
            }
        }

        /**
         * Un trou plein d'eau (une étendue de {@value #MARE_MAX} colonnes au plus) : la hauteur de ses rives. Sa surface n'est pas
         * un creux, donc Élever tenu y montait une butte au lieu de s'arrêter au bord. Sur une eau plus grande, une île monte ;
         * dans un trou dont l'eau n'occupe que le fond, c'est le bord du trou.
         */
        private int rebordDeMare(final Col c)
        {
            final int bord = bordDuTrou(c);
            if (bord != SANS_VISEE)
            {
                return bord;
            }
            final int[] compte = new int[TROU_MIN];
            final ArrayDeque<Col> file = new ArrayDeque<>();
            final Set<Col> vues = new HashSet<>();
            file.add(c);
            vues.add(c);
            int nombre = 0;
            while (!file.isEmpty())
            {
                final Col ici = file.poll();
                if (++nombre > MARE_MAX)
                {
                    return SANS_VISEE;
                }
                for (final int[] d : COTES)
                {
                    final Col v = col(ici.x + d[0], ici.z + d[1]);
                    if (v.muette || !vues.add(v))
                    {
                        continue;
                    }
                    if (v.eau)
                    {
                        file.add(v);
                    }
                    else if (v.h >= c.h && v.h - c.h < compte.length)
                    {
                        compte[v.h - c.h]++;
                    }
                }
            }
            int mieux = 0;
            for (int k = 1; k < compte.length; k++)
            {
                mieux = compte[k] > compte[mieux] ? k : mieux;
            }
            return c.h + mieux;
        }

        /**
         * Le bord du trou où se tient cette colonne : la plus petite hauteur qu'il faut passer pour s'en éloigner de
         * {@value #TROU_RAYON} colonnes ; à défaut (une faille ouverte à ses bouts), le plus bas de deux parois raides qui se
         * font face. {@link #SANS_VISEE} si ce n'est pas un trou d'au moins {@value #TROU_MIN} blocs.
         */
        private int bordDuTrou(final Col c)
        {
            final int[] raides = new int[HUIT.length];
            int monte = 0;
            int ouvert = 0;
            for (int i = 0; i < HUIT.length; i++)
            {
                final int[] p = paroi(c, HUIT[i][0], HUIT[i][1]);
                raides[i] = p[1];
                monte += p[0] > 0 ? 1 : 0;
                ouvert += p[0] < 0 ? 1 : 0;
            }
            // Une route ou un toit d'un côté n'empêche pas d'être dans un trou ; deux côtés ouverts, c'est une pente
            if (monte >= 5 && ouvert <= 1)
            {
                final int bord = debordement(c);
                if (bord != SANS_VISEE && bord >= c.h + TROU_MIN)
                {
                    return margelle(c, bord);
                }
            }
            int faille = SANS_VISEE;
            // HUIT va par directions opposées, sauf les diagonales : 4 fait face à 7, 5 à 6
            for (final int[] f : new int[][] {{0, 1}, {2, 3}, {4, 7}, {5, 6}})
            {
                final int bas = Math.min(raides[f[0]], raides[f[1]]);
                if (bas != SANS_VISEE && bas >= c.h + TROU_MIN)
                {
                    faille = Math.max(faille, bas);
                }
            }
            return faille;
        }

        /** {1 si le sol remonte par là, −1 si non, 0 si une construction le cache ; plus haut sol d'une paroi raide}. */
        private int[] paroi(final Col c, final int dx, final int dz)
        {
            boolean monte = false;
            boolean cache = false;
            int raide = SANS_VISEE;
            final double pas = dx != 0 && dz != 0 ? Math.sqrt(2) : 1;
            for (int i = 1; i * pas <= TROU_RAYON && (i * pas <= FAILLE_RAYON || !monte); i += i * pas < FAILLE_RAYON ? 1 : 2)
            {
                final Col v = col(c.x + dx * i, c.z + dz * i);
                if (v.muette)
                {
                    cache = true;
                    continue;
                }
                final int ecart = v.h - c.h;
                monte |= ecart >= TROU_MIN && ecart >= TROU_PENTE * i * pas;
                if (i * pas <= FAILLE_RAYON && ecart >= FAILLE_PENTE * i * pas)
                {
                    raide = Math.max(raide, v.h);
                }
            }
            return new int[] {monte ? 1 : cache ? 0 : -1, raide};
        }

        /**
         * Inondation depuis la colonne, toujours par le plus bas : la plus haute colonne franchie en sortant du rayon. Une
         * colonne sur deux dans chaque sens : 1 800 lectures au plus, et une fente d'un bloc dans le bord ne le vide pas.
         */
        private int debordement(final Col depart)
        {
            final PriorityQueue<Col> file = new PriorityQueue<>(Comparator.<Col>comparingInt(v -> v.h).thenComparingInt(v -> v.z).thenComparingInt(v -> v.x));
            final Set<Col> vues = new HashSet<>();
            file.add(depart);
            vues.add(depart);
            int niveau = depart.h;
            while (!file.isEmpty())
            {
                final Col c = file.poll();
                niveau = Math.max(niveau, c.h);
                final long dx = c.x - depart.x;
                final long dz = c.z - depart.z;
                if (dx * dx + dz * dz >= (long) TROU_RAYON * TROU_RAYON)
                {
                    return niveau;
                }
                for (final int[] d : COTES)
                {
                    final Col v = col(c.x + 2 * d[0], c.z + 2 * d[1]);
                    if (!v.muette && vues.add(v))
                    {
                        file.add(v);
                    }
                }
            }
            return SANS_VISEE;
        }

        /**
         * La hauteur la plus courante du tour de ce trou, à deux blocs près au-dessus de son point de débordement : bouché à ce
         * seul point, un trou dont un côté est un bloc plus bas gardait une marche sur tous les autres.
         */
        private int margelle(final Col depart, final int bord)
        {
            final int[] compte = new int[TROU_MIN];
            final ArrayDeque<Col> file = new ArrayDeque<>();
            final Set<Col> vues = new HashSet<>();
            file.add(depart);
            vues.add(depart);
            while (!file.isEmpty())
            {
                final Col c = file.poll();
                for (final int[] d : COTES)
                {
                    final Col v = col(c.x + 2 * d[0], c.z + 2 * d[1]);
                    if (v.muette || !vues.add(v))
                    {
                        continue;
                    }
                    if (v.h < bord)
                    {
                        file.add(v);
                    }
                    else if (v.h - bord < compte.length)
                    {
                        compte[v.h - bord]++;
                    }
                }
            }
            int mieux = 0;
            for (int k = 1; k < compte.length; k++)
            {
                mieux = compte[k] > compte[mieux] ? k : mieux;
            }
            return bord + mieux;
        }

        private void deplacer(final Col c, final int voulue)
        {
            // Près d'un bâtiment, le sol s'en éloigne à 45° au plus ; s'en rapprocher est toujours permis
            // Élever et Creuser ont plus de marge en s'éloignant ; libérés d'un coup, ils dressaient une aiguille (contre-visite 8)
            final int marge = mode == Mode.ELEVER && c.ecart >= RegleBrosse.ABORDS_ELEVER ? 2 * (c.ecart - RegleBrosse.ABORDS_ELEVER + 1) : 0;
            final int hauteur = c.ecart == Integer.MAX_VALUE ? voulue
                                  : Math.clamp(voulue, Math.min(c.bas - marge, c.h), Math.max(c.haut + marge, c.h));
            if (hauteur != voulue && hauteur == c.h)
            {
                c.tenue = true;
                if (!c.eau)
                {
                    return;
                }
            }
            final int h = Math.clamp(hauteur, Math.min(BAS, c.h), Math.max(HAUT, c.h));
            if (h != hauteur && h == c.h)
            {
                bloquer(c);
                return;
            }
            c.h = h;
            c.eau = false;
            if (!c.listee)
            {
                c.listee = true;
                changees.add(c);
            }
        }

        private void bloquer(final Col c)
        {
            if (!c.bloquee)
            {
                c.bloquee = true;
                bloquees.add(c);
            }
        }

        private Col col(final int x, final int z)
        {
            final long cle = cle(x, z);
            Col c = carte.get(cle);
            if (c == null)
            {
                final Sol.Colonne lue = lecture.en(x, z);
                c = new Col(x, z, lue == null ? Sol.Colonne.HORS : lue, lecture.abords(x, z));
                carte.put(cle, c);
            }
            if (c.vue != passes)
            {
                c.vue = passes;
                c.avant = c.h;
                c.eauAvant = c.eau;
                c.rang = JUPE + 1;
                c.w = 0;
                c.listee = false;
                c.bloquee = false;
                c.tenue = false;
                c.dessous = false;
                c.digue = false;
            }
            return c;
        }

        /** Les changements de la passe, validés dans la carte du geste. */
        private List<Sol.Cible> cibles()
        {
            final List<Sol.Cible> sortie = new ArrayList<>();
            for (final Col c : changees)
            {
                if (c.h == c.avant && c.eau == c.eauAvant)
                {
                    continue;
                }
                final Sol.Nature nature = c.digue ? Sol.Nature.DIGUE : c.dessous ? Sol.Nature.PLATEFORME : Sol.Nature.TALUS;
                sortie.add(new Sol.Cible(c.x, c.z, c.avant, c.h, nature, c.arbre));
                c.arbre = false;
            }
            sortie.sort(Comparator.<Sol.Cible>comparingInt(Sol.Cible::z).thenComparingInt(Sol.Cible::x));
            return sortie;
        }

        private void oublier()
        {
            lecture = null;
            masque = null;
            changees = null;
            bloquees = null;
        }
    }
}
