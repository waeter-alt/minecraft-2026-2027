package fr.kodistan.interregne.terrain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * La brosse de terraformation (conception v2, 2.4). Noyau pur, le même chez le client (contour sous le curseur) et le
 * serveur (qui rejoue chaque passe sur son monde) : aucune classe Minecraft.
 *
 * <ul>
 *   <li><b>Forme</b> ({@link #poids}) : disque de diamètre impair {@link #MIN} à {@link #MAX}, dont le rayon est déformé
 *   de ±12 % par un bruit ancré sur les coordonnées du monde (le bord ne tremble pas quand le pinceau glisse), puis
 *   dégradé sur le dernier tiers du rayon. Diamètre 3 : pas de bruit.</li>
 *   <li><b>Geste</b> ({@link Geste}) : de l'appui au relâchement. Il tient sa propre carte des hauteurs : une colonne
 *   est lue une seule fois, quand le geste en a besoin, puis tenue à jour par ses propres passes.</li>
 *   <li><b>Passe</b> ({@link Geste#passe}) : les colonnes à changer maintenant. Le geste suppose qu'elles sont toutes
 *   écrites ; sinon l'appelant le corrige par {@link Geste#poser}.</li>
 *   <li><b>Aucune marche créée</b> : entre deux colonnes voisines (4 côtés, eau et lave comprises à leur surface), l'écart après une passe ne dépasse jamais
 *   {@code max(1, écart d'avant la passe)}. Le talus du geste y ramène les voisines de proche en proche, jusqu'à
 *   {@link #TALUS} colonnes hors du masque ; ce qu'il n'a pas pu faire est retiré par le filet, qui rend à la colonne
 *   sa valeur d'avant la passe (jamais plus ancienne : une colonne ne recule pas pendant un geste).</li>
 *   <li><b>Colonnes laissées</b> : hors de la carte, {@link Sol#INCONNU}, {@link Sol#INTOUCHABLE}, {@link Sol#BATI},
 *   {@link Sol#LAVE}, eau de plus de {@link #EAU_MAX} blocs de fond. Une eau peu profonde peut être comblée, jamais
 *   creusée. Aucune colonne ne descend sous la surface d'une eau voisine.</li>
 * </ul>
 */
public final class Brosse
{
    public static final int MIN = 3;
    public static final int MAX = 21;
    /** Écart maximal au sol d'origine (recommandation de la fiche, A7). */
    public static final int LIMITE = 12;
    /**
     * Portée du talus du geste, en colonnes hors du masque. Sur du plat le talus ne dépasse jamais {@link #LIMITE}
     * colonnes ; cette portée ne compte que sur un versant raide, où un changement doit courir jusqu'au bout de la
     * pente pour n'agrandir aucun écart. Trop courte (12), le filet retirait toute la passe et le pinceau restait
     * sans effet sur un versant de plus de 12 colonnes.
     */
    public static final int TALUS = 40;
    /** Fond d'eau au-delà duquel la colonne est laissée. */
    public static final int EAU_MAX = 2;
    /** Blocs par passe au centre : un clic bref déplace exactement un bloc, rester appuyé continue doucement. */
    public static final double FORCE_CLIC = 1.0;
    public static final double FORCE_TENUE = 0.25;
    /** {@link Geste#visee} hors du mode Aplanir, ou avant la première passe. */
    public static final int SANS_VISEE = Integer.MIN_VALUE;

    private static final double DEFORME = 0.12;
    private static final int PAS_BRUIT = 4;
    private static final int SEL_BORD = 0xB205;
    private static final int SEL_TALUS = 0x7A1B;
    private static final int APLANIR_PAR_PASSE = 2;
    private static final int HORS_TALUS = Integer.MAX_VALUE / 2;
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

    /** Le sol d'avant tout façonnage de la colonne ({@code sol} : son sol actuel). */
    public interface Origine
    {
        int de(int x, int z, int sol);
    }

    /** D'où le geste lit une colonne, une seule fois ({@code carte::en} pour une {@link Sol.Carte}). */
    public interface Lecture
    {
        Sol.Colonne en(int x, int z);
    }

    public record Pos(int x, int z)
    {
    }

    /**
     * @param cibles     colonnes à changer maintenant, dans l'ordre z puis x ; {@link Sol.Nature#PLATEFORME} dans le
     *                   masque, {@link Sol.Nature#TALUS} dans la frange
     * @param bloquees   colonnes arrêtées par la limite, une eau voisine ou le filet pendant cette passe
     * @param interdites colonnes du masque que la brosse ne touche jamais (bâtie, intouchable, eau profonde, lave)
     * @param masque     nombre de colonnes sous le pinceau
     */
    public record Passe(List<Sol.Cible> cibles, List<Pos> bloquees, List<Pos> interdites, int masque)
    {
        /**
         * La passe voulait agir et n'a rien pu changer : arrêtée par la limite, ou un pinceau tout entier sur des colonnes
         * interdites (la cour d'un bâtiment, son emprise au niveau max : partie à la souris, p029, aucun retour avant).
         */
        public boolean bloquee()
        {
            return cibles.isEmpty() && (!bloquees.isEmpty() || masque > 0 && interdites.size() == masque);
        }
    }

    public enum Etat
    {
        LIBRE, BLOQUEE, INTERDITE
    }

    /** Une colonne du masque : son poids, son sol, et son sol après la passe simulée ({@code cible == sol} : inchangée). */
    public record Case(int x, int z, float poids, int sol, int cible, Etat etat)
    {
    }

    /**
     * Ce que le contour dessine.
     *
     * @param masque colonnes sous le pinceau, dans l'ordre z puis x
     * @param frange colonnes hors du masque que le talus de la passe toucherait
     * @param visee  hauteur visée en Aplanir, {@link #SANS_VISEE} sinon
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

    /**
     * Poids de la colonne (x, z) pour un pinceau centré en (cx, cz) : 0 hors du masque, 1 dans le cœur, dégradé au bord.
     * Le masque tient toujours dans le carré de côté {@code diametre}.
     */
    public static double poids(final int cx, final int cz, final int x, final int z, final int diametre)
    {
        final int d = diametre(diametre);
        final int dx = x - cx;
        final int dz = z - cz;
        if (Math.abs(dx) > d / 2 || Math.abs(dz) > d / 2)
        {
            return 0;
        }
        double rayon = d / 2.0;
        if (d > MIN)
        {
            rayon *= 1 + DEFORME * (2 * bruit(x, z) - 1);
        }
        final double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
        if (distance >= rayon)
        {
            return 0;
        }
        final double t = distance / rayon;
        if (t <= 2.0 / 3.0)
        {
            return 1;
        }
        final double u = (t - 2.0 / 3.0) * 3.0;
        return Math.max(0, 1 - u * u * (3 - 2 * u));
    }

    /**
     * Le contour avant le clic : la première passe d'un geste neuf, simulée sur la carte lue par l'appelant.
     */
    public static Apercu apercu(final Sol.Carte carte, final Mode mode, final int sens, final int cx, final int cz,
                                final int diametre, final int limite, final Origine origine)
    {
        return new Geste(mode, sens, limite, origine).apercu(carte::en, cx, cz, diametre);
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
        /** Sol au début du geste, sol d'origine (avant tout façonnage), fond sous l'eau. */
        final int s0, origine, lit;
        final boolean ignoree, modifiable;
        /** Hauteur inconnue (chunk non chargé, hors de la carte) : aucune voisine ne bouge à côté d'elle. */
        final boolean inconnue;
        /** Sol actuel, tenu à jour par les passes. */
        int h;
        /** Encore de l'eau (pas comblée par le geste). */
        boolean eau;
        boolean arbre;
        double wMax, acc;
        /** Sens du premier changement de la colonne dans le geste ; hors Lisser, elle ne bouge plus dans l'autre sens. */
        int dir;

        // État de la passe en cours, remis à zéro à la première visite de la colonne dans la passe.
        int vue = -1;
        int avant;
        int prof;
        double w;
        boolean listee, bloquee, interdite;

        Col(final int x, final int z, final Sol.Colonne lue, final Origine origine)
        {
            this.x = x;
            this.z = z;
            this.s0 = lue.sol();
            this.h = lue.sol();
            this.lit = lue.lit();
            this.eau = lue.a(Sol.EAU);
            this.arbre = lue.a(Sol.ARBRE);
            this.inconnue = lue.a(Sol.INCONNU);
            this.ignoree = inconnue || lue.a(Sol.LAVE);
            this.modifiable = (lue.drapeaux() & (Sol.INTOUCHABLE | Sol.INCONNU | Sol.BATI | Sol.LAVE)) == 0
              && (!eau || lue.sol() - lue.lit() <= EAU_MAX);
            this.origine = ignoree ? lue.sol() : origine.de(x, z, lue.sol());
        }

        Col(final Col c)
        {
            this.x = c.x;
            this.z = c.z;
            this.s0 = c.s0;
            this.origine = c.origine;
            this.lit = c.lit;
            this.ignoree = c.ignoree;
            this.inconnue = c.inconnue;
            this.modifiable = c.modifiable;
            this.h = c.h;
            this.eau = c.eau;
            this.arbre = c.arbre;
            this.wMax = c.wMax;
            this.acc = c.acc;
            this.dir = c.dir;
        }
    }

    /**
     * Un geste, de l'appui au relâchement. Pas fait pour deux fils à la fois.
     */
    public static final class Geste
    {
        private static final int OK = 0, SILENCE = 1, BLOQUE = 2;

        private final Mode mode;
        private final int sens;
        private final int limite;
        private final Origine origine;
        private final Map<Long, Col> carte = new HashMap<>();
        private int visee = SANS_VISEE;
        private int passes;

        private Lecture lecture;
        private boolean essai;
        private List<Col> masque;
        private List<Col> changees;
        private List<Col> bloquees;

        /**
         * @param sens    Élever / Creuser : positif élève, négatif creuse ; ignoré sinon
         * @param limite  écart maximal au sol d'origine ({@link #LIMITE})
         * @param origine le sol d'origine d'une colonne (le sol actuel chez le client, {@code Faconnage} chez le serveur)
         */
        public Geste(final Mode mode, final int sens, final int limite, final Origine origine)
        {
            this.mode = mode;
            this.sens = sens < 0 ? -1 : 1;
            this.limite = Math.max(0, limite);
            this.origine = origine;
        }

        public Mode mode()
        {
            return mode;
        }

        /** Hauteur visée en Aplanir : le sol sous le centre de la première passe. {@link #SANS_VISEE} avant, et ailleurs. */
        public int visee()
        {
            return visee;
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

        /** Corrige la carte du geste quand une cible n'a pas été écrite telle quelle. Sans effet sur une colonne non lue. */
        public void poser(final int x, final int z, final int sol)
        {
            final Col c = carte.get(cle(x, z));
            if (c != null)
            {
                c.h = sol;
            }
        }

        /**
         * Joue une passe centrée en (cx, cz). Les colonnes dont le geste a besoin et qu'il ne connaît pas encore sont
         * lues dans {@code lecture}, une seule fois chacune.
         */
        public Passe passe(final Lecture lecture, final int cx, final int cz, final int diametre)
        {
            jouer(lecture, cx, cz, diametre);
            final Passe passe = new Passe(cibles(), positions(bloquees, false), positions(masque, true), masque.size());
            oublier();
            return passe;
        }

        /**
         * Simule la prochaine passe sans toucher au geste, avec la force d'un clic (pour que le contour montre toujours
         * ce qui bougera). Rend le masque et la frange de talus.
         */
        public Apercu apercu(final Lecture lecture, final int cx, final int cz, final int diametre)
        {
            final Geste g = new Geste(mode, sens, limite, origine);
            for (final Map.Entry<Long, Col> e : carte.entrySet())
            {
                g.carte.put(e.getKey(), new Col(e.getValue()));
            }
            g.visee = visee;
            g.passes = passes;
            g.essai = true;
            g.jouer(lecture, cx, cz, diametre);
            final List<Case> cases = new ArrayList<>(g.masque.size());
            for (final Col c : g.masque)
            {
                final Etat etat = c.interdite ? Etat.INTERDITE : c.bloquee && c.h == c.avant ? Etat.BLOQUEE : Etat.LIBRE;
                cases.add(new Case(c.x, c.z, (float) c.w, c.avant, c.h, etat));
            }
            final List<Sol.Cible> frange = new ArrayList<>();
            for (final Sol.Cible c : g.cibles())
            {
                if (c.nature() == Sol.Nature.TALUS)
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
            final int demi = d / 2;
            for (int z = cz - demi; z <= cz + demi; z++)
            {
                for (int x = cx - demi; x <= cx + demi; x++)
                {
                    final double w = poids(cx, cz, x, z, d);
                    if (w <= 0)
                    {
                        continue;
                    }
                    final Col c = col(x, z);
                    c.w = w;
                    c.prof = 0;
                    c.interdite = !c.modifiable;
                    masque.add(c);
                }
            }
            if (mode == Mode.APLANIR && visee == SANS_VISEE)
            {
                final Col centre = col(cx, cz);
                if (centre.ignoree)
                {
                    return;
                }
                visee = centre.h;
            }
            switch (mode)
            {
                case ELEVER -> elever();
                case APLANIR -> aplanir();
                case LISSER -> lisser();
            }
            if (mode != Mode.LISSER)
            {
                talus();
                filet();
            }
        }

        private void elever()
        {
            final double force = essai || passes == 1 ? FORCE_CLIC : FORCE_TENUE;
            for (final Col c : masque)
            {
                if (!c.modifiable)
                {
                    continue;
                }
                c.acc += force * c.w;
                if (c.acc < 1 - 1e-9)
                {
                    continue;
                }
                c.acc = Math.max(0, c.acc - 1);
                direct(c, c.h + sens);
            }
        }

        private void aplanir()
        {
            for (final Col c : masque)
            {
                if (!c.modifiable)
                {
                    continue;
                }
                c.wMax = Math.max(c.wMax, c.w);
                final int vers = Integer.signum(visee - c.s0);
                int but = c.s0 + (int) Math.round((visee - c.s0) * c.wMax);
                // Partie j2 : entre deux traits, une colonne effleurée par le bord dégradé restait un creux d'un bloc
                // (ou une bosse) au milieu de la place aplanie. Tenue par trois côtés déjà passés devant elle, elle suit.
                if (vers != 0 && but == c.h && c.h != visee && Integer.signum(visee - c.h) == vers && entouree(c, vers))
                {
                    but = c.h + vers;
                }
                // Le talus d'une voisine a pu l'emmener plus loin que son propre but : elle n'en revient pas.
                if (vers == 0 || Integer.signum(but - c.h) != vers)
                {
                    continue;
                }
                direct(c, c.h + vers * Math.min(APLANIR_PAR_PASSE, Math.abs(but - c.h)));
            }
        }

        /** Trois de ses quatre voisines au moins sont déjà plus loin qu'elle dans le sens {@code vers}. */
        private boolean entouree(final Col c, final int vers)
        {
            int n = 0;
            for (final int[] d : COTES)
            {
                final Col v = col(c.x + d[0], c.z + d[1]);
                if (!v.ignoree && (v.h - c.h) * vers >= 1)
                {
                    n++;
                }
            }
            return n >= 3;
        }

        /**
         * Chaque colonne fait un bloc vers la moyenne de ses huit voisines, l'une après l'autre (chacune voit les
         * précédentes déjà déplacées), et seulement si cette moyenne est à plus d'un demi-bloc : chaque déplacement
         * réduit la somme des écarts au carré entre voisines, donc le lissage s'arrête de lui-même, sans oscillation.
         */
        private void lisser()
        {
            for (final Col c : masque)
            {
                if (!c.modifiable)
                {
                    continue;
                }
                c.acc = Math.min(1, c.acc + c.w);
                double somme = 0;
                int poids = 0;
                for (final int[] d : HUIT)
                {
                    final Col v = col(c.x + d[0], c.z + d[1]);
                    if (v.ignoree)
                    {
                        continue;
                    }
                    final int p = d[0] == 0 || d[1] == 0 ? 2 : 1;
                    somme += v.h * p;
                    poids += p;
                }
                if (poids == 0)
                {
                    continue;
                }
                final double moyenne = somme / poids;
                if (Math.abs(moyenne - c.h) <= 0.5 || c.acc < 1 - 1e-9)
                {
                    continue;
                }
                final int voulu = c.h + (moyenne > c.h ? 1 : -1);
                final int refus = refus(c, voulu);
                if (refus == BLOQUE)
                {
                    bloquer(c);
                }
                if (refus != OK || !tenable(c, voulu))
                {
                    continue;
                }
                c.acc = 0;
                deplacer(c, voulu);
            }
        }

        /** Changement voulu par le pinceau lui-même : ramené dans la limite, puis tenté. */
        private void direct(final Col c, final int voulu)
        {
            int v = voulu;
            if (Math.abs(v - c.origine) > limite && Math.abs(v - c.origine) > Math.abs(c.h - c.origine))
            {
                v = v > c.h ? Math.max(c.h, c.origine + limite) : Math.min(c.h, c.origine - limite);
            }
            if (v == c.h)
            {
                bloquer(c);
                return;
            }
            final int refus = refus(c, v);
            if (refus == BLOQUE)
            {
                bloquer(c);
            }
            else if (refus == OK)
            {
                deplacer(c, v);
            }
        }

        /**
         * Talus du geste : autour de chaque colonne changée, les voisines sont ramenées à l'écart permis, de proche en
         * proche. En diagonale l'écart demandé est d'un ou deux blocs selon la position : le pied du talus dessine un
         * rond irrégulier, pas un losange.
         */
        private void talus()
        {
            final ArrayDeque<Col> file = new ArrayDeque<>(changees);
            while (!file.isEmpty())
            {
                final Col c = file.poll();
                final int s = Integer.signum(c.h - c.avant);
                if (s == 0)
                {
                    continue;
                }
                for (final int[] d : HUIT)
                {
                    final Col v = col(c.x + d[0], c.z + d[1]);
                    if (v.ignoree)
                    {
                        continue;
                    }
                    final boolean cote = d[0] == 0 || d[1] == 0;
                    final int pas = cote || grain(v.x, v.z, SEL_TALUS) < 0.5 ? 1 : 2;
                    final int besoin = c.h - s * Math.max(pas, Math.abs(c.avant - v.avant));
                    if (s > 0 ? v.h >= besoin : v.h <= besoin)
                    {
                        continue;
                    }
                    if (Integer.signum(v.h - v.avant) == -s)
                    {
                        continue;
                    }
                    final int prof = v.prof == 0 ? 0 : Math.min(v.prof, c.prof + 1);
                    if (prof > TALUS)
                    {
                        continue;
                    }
                    final int refus = refus(v, besoin);
                    if (refus != OK)
                    {
                        // Une eau profonde ne se remonte pas : le talus s'y arrête, c'est le filet qui retire la passe.
                        if (cote && (refus == BLOQUE || v.eau && !v.modifiable))
                        {
                            bloquer(v);
                        }
                        continue;
                    }
                    v.prof = prof;
                    deplacer(v, besoin);
                    file.add(v);
                }
            }
        }

        /**
         * Filet : un changement de cette passe qui laisse une marche de plus de {@code max(1, écart d'avant la passe)}
         * est retiré, la colonne reprend sa valeur d'avant la passe ; ses voisines changées sont revues.
         */
        private void filet()
        {
            final ArrayDeque<Col> file = new ArrayDeque<>(changees);
            while (!file.isEmpty())
            {
                final Col c = file.poll();
                if (c.h == c.avant || tenable(c, c.h))
                {
                    continue;
                }
                c.h = c.avant;
                bloquer(c);
                for (final int[] d : COTES)
                {
                    final Col v = col(c.x + d[0], c.z + d[1]);
                    if (v.h != v.avant)
                    {
                        file.add(v);
                    }
                }
            }
        }

        /**
         * La colonne à cette hauteur ne fait avec aucune voisine une marche plus grande que {@code max(1, avant)}. Une eau
         * ou une lave compte à sa surface : sans cela, une berge contre un lac profond montait jusqu'à la limite en mur
         * vertical. À côté d'une colonne inconnue, rien ne bouge.
         */
        private boolean tenable(final Col c, final int hauteur)
        {
            for (final int[] d : COTES)
            {
                final Col v = col(c.x + d[0], c.z + d[1]);
                if (v.inconnue)
                {
                    return false;
                }
                if (Math.abs(hauteur - v.h) > Math.max(1, Math.abs(c.avant - v.avant)))
                {
                    return false;
                }
            }
            return true;
        }

        private int refus(final Col c, final int voulu)
        {
            final int s = Integer.signum(voulu - c.h);
            // Lisser n'a pas de sens imposé : c'est la baisse des écarts qui l'arrête, pas un verrou par colonne.
            if (!c.modifiable || s == 0 || c.eau && s < 0 || mode != Mode.LISSER && c.dir != 0 && s != c.dir)
            {
                return SILENCE;
            }
            if (Math.abs(voulu - c.origine) > limite && Math.abs(voulu - c.origine) > Math.abs(c.h - c.origine))
            {
                return BLOQUE;
            }
            if (s < 0)
            {
                for (final int[] d : HUIT)
                {
                    final Col v = col(c.x + d[0], c.z + d[1]);
                    if (v.eau && !v.ignoree && v.h > voulu)
                    {
                        return BLOQUE;
                    }
                }
            }
            return OK;
        }

        private void deplacer(final Col c, final int hauteur)
        {
            c.h = hauteur;
            if (!c.listee)
            {
                c.listee = true;
                changees.add(c);
            }
        }

        private void bloquer(final Col c)
        {
            c.acc = 0;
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
                c = new Col(x, z, lue == null ? Sol.Colonne.HORS : lue, origine);
                carte.put(cle, c);
            }
            if (c.vue != passes)
            {
                c.vue = passes;
                c.avant = c.h;
                c.prof = HORS_TALUS;
                c.w = 0;
                c.listee = false;
                c.bloquee = false;
                c.interdite = false;
            }
            return c;
        }

        /** Les changements de la passe, validés dans la carte du geste. */
        private List<Sol.Cible> cibles()
        {
            final List<Sol.Cible> sortie = new ArrayList<>();
            for (final Col c : changees)
            {
                if (c.h == c.avant)
                {
                    continue;
                }
                sortie.add(new Sol.Cible(c.x, c.z, c.avant, c.h, c.prof == 0 ? Sol.Nature.PLATEFORME : Sol.Nature.TALUS, c.arbre));
                if (c.dir == 0)
                {
                    c.dir = Integer.signum(c.h - c.avant);
                }
                c.arbre = false;
                c.eau = false;
            }
            sortie.sort(Comparator.<Sol.Cible>comparingInt(Sol.Cible::z).thenComparingInt(Sol.Cible::x));
            return sortie;
        }

        private static List<Pos> positions(final List<Col> colonnes, final boolean interdites)
        {
            final List<Pos> sortie = new ArrayList<>();
            for (final Col c : colonnes)
            {
                if (interdites ? c.interdite : c.h == c.avant)
                {
                    sortie.add(new Pos(c.x, c.z));
                }
            }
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
