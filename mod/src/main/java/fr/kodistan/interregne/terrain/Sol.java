package fr.kodistan.interregne.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Sol automatique sous un bâtiment : le noyau pur (aucune classe Minecraft), calculé à l'identique par le client
 * (aperçu du fantôme) et par le serveur (terrassement). Conception : {@code .claude/oneshot/terraformation/conception.md}
 * A1 à A3, corrigée par {@code arbitrage.md}.
 *
 * <h2>Drapeaux d'une colonne (pour T2 et T3)</h2>
 * <ul>
 *   <li>{@link #INTOUCHABLE} : dur. Jamais écrite, nulle part, et ignorée des statistiques (médiane, dénivelé, part
 *   d'eau). C'est ce que dit {@link SondeSol.Intouchable} (hors de la ville, ou dans la boîte au niveau max d'un AUTRE
 *   bâtiment élargie d'un bloc, voir {@link RegleSol}), plus toute colonne sans sol (vide jusqu'au bas du monde).</li>
 *   <li>{@link #BATI} : le bloc de sol n'est pas naturel (bloc de joueur, chemin, route, mur de soutènement nu).
 *   Ignorée des statistiques ; dans la plateforme ({@code distance ≤ 1}) elle est NIVELÉE à P comme le reste ; dans le
 *   talus elle n'est pas touchée.</li>
 *   <li>{@link #EAU} : {@code sol} = surface de l'eau, {@code lit} = premier bloc solide dessous. Dans la plateforme :
 *   comblée jusqu'à P, comptée depuis {@code lit}. Dans la marge : intacte, sauf {@link Nature#DIGUE}.</li>
 *   <li>{@link #LAVE} : refus dans la plateforme, intacte ailleurs.</li>
 *   <li>{@link #ARBRE} : un tronc naturel se dresse sur ce sol.</li>
 *   <li>{@link #INCONNU} : chunk non chargé (client seulement : le serveur charge avant de lire). Dans l'emprise :
 *   verdict {@link Verdict#INCONNU} ; dans la marge : traitée comme intouchable.</li>
 * </ul>
 *
 * <h2>Idempotence</h2>
 * Rejouer {@link #plan} sur le terrain terrassé, à la même place, rend {@code blocs == 0}. L'emprise terrassée est
 * plate, donc son dénivelé est nul et le mur de soutènement ne se déduirait plus du dénivelé : quand toute la
 * plateforme est déjà à P, la hauteur du mur {@code m} est relevée au plus petit mur dans lequel tient déjà le talus
 * (plafonné à {@code murMax − talusMax}). Les colonnes de rive (terre au niveau d'une eau voisine ou dessous) ne sont
 * jamais touchées par le talus : une digue comblée reste une rive au tour suivant.
 */
public final class Sol
{
    public static final int EAU = 1;
    public static final int LAVE = 2;
    public static final int INTOUCHABLE = 4;
    public static final int ARBRE = 8;
    public static final int INCONNU = 16;
    public static final int BATI = 32;

    /** Largeur du talus autour de l'emprise, en colonnes (la carte lue couvre l'emprise + MARGE + 1). */
    public static final int MARGE = 9;
    /** Un arbre dont le tronc est à cette distance de l'emprise ou moins est abattu (sa couronne passe au-dessus). */
    public static final int ABATTAGE = 3;
    /** Écart à la médiane en deçà duquel la hauteur se cale sur le plateau d'un bâtiment voisin. */
    public static final int AIMANT = 2;
    /** Rendu par {@link #hauteurConseillee} quand l'emprise n'a aucune colonne libre : garder la hauteur visée. */
    public static final int SANS_HAUTEUR = Integer.MIN_VALUE;
    /** Part des colonnes libres de l'emprise trop profondes (plus de remblaiMax) au-delà de laquelle le bâtiment est refusé. */
    public static final int FAILLE_POUR_CENT = 5;

    private static final int SEL_TALUS = 0x5017A1;
    private static final int PAS_TALUS = 16;
    /** Rayon des coins arrondis du rectangle sur lequel le talus compte ses distances. */
    private static final double ARRONDI = 3;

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

        /** Comptée dans la médiane, le dénivelé et la part d'eau. */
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

    public record Reglages(int talusMax, int murMax, int eauPourCent, int remblaiMax)
    {
        public static final Reglages DEFAUT = new Reglages(6, 10, 33, 16);

        /** Les valeurs de {@code Config} (type SERVER, synchronisées : les mêmes chez le client). */
        public static Reglages config()
        {
            return new Reglages(fr.kodistan.interregne.Config.TERRA_TALUS_MAX.get(), fr.kodistan.interregne.Config.TERRA_MUR_MAX.get(),
              fr.kodistan.interregne.Config.TERRA_EAU_POURCENT.get(), fr.kodistan.interregne.Config.TERRA_REMBLAI_MAX.get());
        }
    }

    public enum Nature
    {
        PLATEFORME, TALUS, SOUTENEMENT, DIGUE
    }

    /**
     * Une colonne du plan. {@code sol} = sol actuel ; {@code cible} = Y du nouveau sol. Une colonne d'eau comblée
     * ({@link Nature#DIGUE}, ou plateforme sur l'eau) se remplit depuis son lit ; une colonne {@link Nature#SOUTENEMENT}
     * peut avoir {@code cible == sol} (seule sa face change).
     */
    public record Cible(int x, int z, int sol, int cible, Nature nature, boolean abattage)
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
     * @param blocs    blocs de sol déplacés (le N affiché) ; arbres, parement et semelle non comptés
     * @param cibles   colonnes modifiées, abattues ou en soutènement, dans l'ordre z puis x
     */
    public record Plan(Verdict verdict, String raison, int hauteur, int denivele, int blocs, List<Cible> cibles)
    {
        public boolean refus()
        {
            return verdict == Verdict.REFUS;
        }
    }

    /**
     * La hauteur qui déplace le moins de terre : la médiane basse des {@code sol} des colonnes libres de l'emprise.
     * Si le plateau d'un bâtiment voisin en est à {@link #AIMANT} blocs ou moins, c'est lui (le plus proche ; à égalité
     * le plus bas) : deux voisins sur une pente douce finissent au même niveau, sans muret entre eux.
     *
     * @param plateauxVoisins les P des bâtiments dont la boîte est à moins de {@link #MARGE} (peut être vide ou null)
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

    /**
     * Le plan de terrassement pour poser le bâtiment avec sa couche de sol à {@code hauteur} (P).
     */
    public static Plan plan(final Carte carte, final Emprise emprise, final int hauteur, final Reglages reglages)
    {
        final int p = hauteur;
        for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
        {
            for (int x = emprise.minX(); x <= emprise.maxX(); x++)
            {
                if (carte.en(x, z).a(INCONNU))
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
        final int n = sols.length;
        final int i95 = 95 * (n - 1) / 100;
        final int denivele = sols[i95] - sols[n - 1 - i95];
        if (denivele > reglages.murMax())
        {
            return refus("Terrain trop raide : " + denivele + " blocs de dénivelé, " + reglages.murMax() + " au plus", p, denivele);
        }

        int eau = 0;
        for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
        {
            for (int x = emprise.minX(); x <= emprise.maxX(); x++)
            {
                final Colonne c = carte.en(x, z);
                if (c.libre() && c.a(EAU))
                {
                    eau++;
                }
            }
        }
        if (eau * 100L > (long) reglages.eauPourCent() * n)
        {
            return refus("Trop d'eau : plus du tiers du bâtiment", p, denivele);
        }

        final int w = carte.largeur();
        final int h = carte.profondeur();
        final double[] dist = new double[w * h];
        for (int i = 0; i < w * h; i++)
        {
            dist[i] = emprise.distance(carte.minX() + i % w, carte.minZ() + i / w);
        }
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            if (dist[i] <= 1 && !c.fixe() && c.a(LAVE))
            {
                return refus("De la lave sous le bâtiment", p, denivele);
            }
        }
        // Faille : seulement quand plus de FAILLE_POUR_CENT des colonnes libres sont à combler de plus de remblaiMax ; un puits
        // isolé est comblé jusqu'en bas. L'eau se mesure depuis sa surface (un lac profond sous l'emprise se comble).
        int profondes = 0;
        for (int z = emprise.minZ(); z <= emprise.maxZ(); z++)
        {
            for (int x = emprise.minX(); x <= emprise.maxX(); x++)
            {
                final Colonne c = carte.en(x, z);
                if (c.libre() && p - c.sol() > reglages.remblaiMax())
                {
                    profondes++;
                }
            }
        }
        if (profondes * 100L > (long) FAILLE_POUR_CENT * n)
        {
            return refus("Faille trop profonde sous le bâtiment", p, denivele);
        }

        // Talus : quelles colonnes il peut toucher, et l'écart que le bruit et la distance y permettent
        final boolean[] talus = new boolean[w * h];
        final int[] pente = new int[w * h];
        boolean plat = true;
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            final int x = carte.minX() + i % w;
            final int z = carte.minZ() + i / w;
            if (dist[i] <= 1)
            {
                if (!c.fixe() && (c.a(EAU) || c.sol() != p))
                {
                    plat = false;
                }
            }
            else if (dist[i] <= MARGE && c.terre() && !rive(carte, x, z, c))
            {
                talus[i] = true;
                pente[i] = pente(emprise, x, z);
            }
        }
        final Integer[] ordre = new Integer[w * h];
        for (int i = 0; i < w * h; i++)
        {
            ordre[i] = i;
        }
        Arrays.sort(ordre, (a, b) -> Double.compare(dist[a], dist[b]));
        final int murPossible = Math.max(0, reglages.murMax() - reglages.talusMax());
        final int mur = Math.max(0, denivele - reglages.talusMax());
        Talus t = talus(carte, emprise, talus, pente, ordre, p, mur, reglages.talusMax());
        if (plat)
        {
            // Déjà terrassé (ou plat de nature) : l'emprise plate n'a plus de dénivelé, le talus garde le plus petit mur dans
            // lequel il tient déjà (sans lui, rejouer le plan raboterait le talus d'un mur qui n'existe plus)
            for (int m = mur; m <= murPossible; m++)
            {
                final Talus essai = talus(carte, emprise, talus, pente, ordre, p, m, reglages.talusMax());
                if (!essai.bouge())
                {
                    t = essai;
                    break;
                }
            }
        }

        final int[] cible = new int[w * h];
        final boolean[] modifie = new boolean[w * h];
        final Nature[] nature = new Nature[w * h];
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            cible[i] = c.sol();
            nature[i] = dist[i] <= 1 ? Nature.PLATEFORME : Nature.TALUS;
            if (dist[i] <= 1 && !c.fixe())
            {
                cible[i] = p;
                modifie[i] = p != c.sol() || c.a(EAU);
            }
            else if (t.modifie()[i])
            {
                cible[i] = t.cible()[i];
                modifie[i] = true;
            }
        }

        // Digues : une eau de la marge (ou juste au-delà) qui bord un déblai plus bas que sa surface est comblée
        final boolean[] digue = new boolean[w * h];
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            if (dist[i] <= 1 || dist[i] > MARGE + 1 || c.fixe() || !c.a(EAU))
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
                    if (modifie[j] && !carte.colonnes()[j].a(EAU) && cible[j] < c.sol())
                    {
                        digue[i] = true;
                    }
                }
            }
        }
        for (int i = 0; i < w * h; i++)
        {
            if (digue[i])
            {
                modifie[i] = true;
                nature[i] = Nature.DIGUE;
            }
        }

        // Aucune marche créée par la plateforme (emprise et marge plate) ne dépasse murMax, contre la terre comme contre une
        // surface d'eau : au-delà, la pose est refusée (partie j1 : mur de 10 à 12 blocs dressé hors d'un lac)
        int marche = 0;
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            if (dist[i] > 1 || c.fixe())
            {
                continue;
            }
            final int x = i % w;
            final int z = i / w;
            for (final int[] d : COTES)
            {
                final int nx = x + d[0];
                final int nz = z + d[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= h)
                {
                    continue;
                }
                final int j = nx + w * nz;
                final Colonne v = carte.colonnes()[j];
                if (dist[j] <= 1 || v.fixe() || !modifie[i] && !modifie[j])
                {
                    continue;
                }
                final int apres = Math.abs(cible[i] - cible[j]);
                if (apres > Math.abs(c.sol() - v.sol()))
                {
                    marche = Math.max(marche, apres);
                }
            }
        }
        if (marche > reglages.murMax())
        {
            return refus("Terrain trop raide : " + marche + " blocs de dénivelé, " + reglages.murMax() + " au plus", p, marche);
        }

        // Soutènement : la colonne haute d'une marche de 2 ou plus créée par le plan
        final boolean[] soutient = new boolean[w * h];
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            if (digue[i] || !(modifie[i] || talus[i] || dist[i] <= 1 && !c.fixe()))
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

        final List<Cible> cibles = new ArrayList<>();
        int blocs = 0;
        for (int i = 0; i < w * h; i++)
        {
            final Colonne c = carte.colonnes()[i];
            final boolean abattage = c.a(ARBRE) && !c.fixe() && !c.a(BATI) && (dist[i] <= ABATTAGE || modifie[i]);
            if (!modifie[i] && !soutient[i] && !abattage)
            {
                continue;
            }
            if (modifie[i])
            {
                blocs += Math.abs(cible[i] - (c.a(EAU) ? c.lit() : c.sol()));
            }
            cibles.add(new Cible(carte.minX() + i % w, carte.minZ() + i / w, c.sol(), cible[i],
              soutient[i] ? Nature.SOUTENEMENT : nature[i], abattage));
        }
        return new Plan(blocs == 0 ? Verdict.OK : Verdict.APLANIR, "", p, denivele, blocs, List.copyOf(cibles));
    }

    private static final int[][] COTES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /**
     * Le talus pour un mur {@code mur} : la cible de chaque colonne de marge, ou la colonne laissée. Une colonne qu'il faudrait
     * remonter de plus de {@code talusMax} n'est pas touchée (un ravin, une falaise : partie j1, ravin en partie
     * bouché par un pilier), ni celles qu'elle cache vue de l'emprise, ni une colonne qui resterait seule entre des laissées.
     */
    private record Talus(int[] cible, boolean[] modifie)
    {
        boolean bouge()
        {
            for (final boolean m : modifie)
            {
                if (m)
                {
                    return true;
                }
            }
            return false;
        }
    }

    private static Talus talus(final Carte carte, final Emprise emprise, final boolean[] talus, final int[] pente, final Integer[] ordre, final int p,
      final int mur, final int talusMax)
    {
        final int w = carte.largeur();
        final int h = carte.profondeur();
        final int n = w * h;
        final int[] cible = new int[n];
        final boolean[] laisse = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            final Colonne c = carte.colonnes()[i];
            cible[i] = c.sol();
            if (talus[i])
            {
                final int e = mur + pente[i];
                cible[i] = Math.max(p - e, Math.min(p + e, c.sol()));
                // Seulement à remonter (ravin, trou) : une colline de la marge se rabote en pente comme avant
                laisse[i] = cible[i] - c.sol() > talusMax;
            }
        }
        boolean change = true;
        for (int passe = 0; change && passe < 16; passe++)
        {
            change = false;
            // L'ombre : du plus près au plus loin de l'emprise, une colonne derrière une laissée est laissée
            for (final int i : ordre)
            {
                if (talus[i] && !laisse[i] && parentLaisse(carte, emprise, laisse, i))
                {
                    laisse[i] = true;
                    change = true;
                }
            }
            // Les îlots : une colonne que trois laissées entourent ne reste pas seule debout
            for (final int i : ordre)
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
        final boolean[] modifie = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            if (laisse[i])
            {
                cible[i] = carte.colonnes()[i].sol();
            }
            modifie[i] = talus[i] && !laisse[i] && cible[i] != carte.colonnes()[i].sol();
        }
        return new Talus(cible, modifie);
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

    /**
     * L'écart au plan que le talus permet à cette colonne, en plus du mur : 0,72 bloc par colonne d'éloignement, compté sur un
     * rectangle aux coins arrondis, plus un bruit lent de ±1,1 bloc qui croît avec la distance. Les lignes de niveau ne
     * suivent plus l'angle droit du bâtiment (partie j1 : anneaux rectangulaires de l'entrepôt). Entre deux colonnes voisines
     * la valeur continue change de moins d'un bloc (0,72 + 2,2 / 16 + 1,1 / 8 < 1) : le talus garde ses marches d'un bloc.
     */
    static int pente(final Emprise emprise, final int x, final int z)
    {
        final double r = Math.min(ARRONDI, Math.min((emprise.maxX() - emprise.minX()) / 2.0, (emprise.maxZ() - emprise.minZ()) / 2.0));
        final double dx = Math.max(Math.max(emprise.minX() + r - x, 0), x - (emprise.maxX() - r));
        final double dz = Math.max(Math.max(emprise.minZ() + r - z, 0), z - (emprise.maxZ() - r));
        final double d = Math.sqrt(dx * dx + dz * dz) - r;
        final double poids = Math.max(0, Math.min(1, (d - 1) / 8));
        final double f = 0.72 * (d - 1) + 2.2 * (Bruit.lisse(x, z, PAS_TALUS, SEL_TALUS) - 0.5) * poids;
        return Math.max(0, (int) Math.floor(f));
    }

    private static Plan refus(final String raison, final int p, final int denivele)
    {
        return new Plan(Verdict.REFUS, raison, p, denivele, 0, List.of());
    }

    private static int base(final Colonne c)
    {
        return c.a(EAU) ? c.lit() : c.sol();
    }

    /** Terre au niveau d'une eau voisine ou dessous : le talus n'y touche pas, l'eau ne doit pas passer. */
    private static boolean rive(final Carte carte, final int x, final int z, final Colonne c)
    {
        for (final int[] d : COTES)
        {
            final Colonne v = carte.en(x + d[0], z + d[1]);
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
