package fr.kodistan.interregne.terrain;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Comparator;
import java.util.PriorityQueue;

/**
 * Le terrain d'une ville qu'on fonde. Noyau pur : des hauteurs en entrée, des hauteurs en sortie, aucune classe Minecraft.
 * <p>
 * Demande de Duncan (24/12/2026) : « on devait faire place nette », trous bouchés, terrain plat. Donc :
 * <ol>
 *   <li>autour de l'hôtel de ville, un disque entièrement plat, à sa hauteur ;</li>
 *   <li>tout creux sec est bouché jusqu'à son bord, une mare de moins de {@link #MARE} colonnes aussi ;</li>
 *   <li>une crevasse, sèche ou noyée, est comblée même si elle s'écoule quelque part ({@link #crevasses}, {@link #lacs}) ;
 *   celle qui continue hors du territoire y redescend en rampe ;</li>
 *   <li>au-delà du disque, le relief est ramené dans un cône doux ({@link #pente}), puis rejoint le terrain d'origine au bout
 *   du territoire ;</li>
 *   <li>un lac, une rivière, la mer restent, et aucune berge ne passe sous leur surface ; là où le sol monte, il descend
 *   vers l'eau en pente ({@link #berges}), même dans le disque plat.</li>
 * </ol>
 * Ne bouge jamais : ce que l'appelant marque {@link Grille#fixe}.
 */
public final class Lissage
{
    /** Une étendue d'eau plus petite que ça, d'un seul tenant, est une mare : bouchée. */
    public static final int MARE = 150;
    /** Un creux plus vaste que ça est une vallée : seul le cône la rattrape. */
    private static final int VALLEE = 2500;
    /** Largeur de la fin du territoire, où le terrain d'origine revient. */
    private static final int RACCORD = 22;
    private static final double PENTE = 0.35;
    /** Autour d'une construction qui reste (un village), le sol la rejoint à 45° au plus sur cette distance. */
    private static final int ABORDS = 12;
    /** Et reprend peu à peu la pente du monde sur celle-ci. */
    private static final int REPRISE = 16;
    /** Colonnes où, au-delà de {@link #SOCLE}, la pente du monde reprend ses droits près d'une construction. */
    private static final int DOUX = 12;
    /** Demi-largeur du sol de l'hôtel de ville. */
    private static final int SOCLE = 14;
    private static final int PIED = 8;
    /** Une berge monte d'un bloc par colonne au bord de l'eau, puis de plus en plus vite : à cette distance, de trois. */
    private static final double BERGE = 30;
    /** Ce que le lissage remonte ou creuse ne dépasse jamais sa voisine de plus que ça : pas de paroi fabriquée. */
    static final int PAROI = 2;
    /** Demi-largeur d'une crevasse : une vallée de 12 colonnes de large ou moins, à fond sec, est comblée. */
    private static final int CREVASSE = 6;
    /** Une eau où ce demi-carré ne tient nulle part est étroite ; encaissée d'au moins {@link #ENCAISSEE}, c'est une crevasse. */
    private static final int ETROITE = 4;
    private static final int ENCAISSEE = 3;
    private static final int COTE_LARGE = 2 * ETROITE + 1;
    /** Un bras plus petit n'est qu'un recoin de la rive. */
    private static final int BRAS = 30;
    private static final int RECOIN = 3;
    /** Les deux bouts d'un cours d'eau sont plus loin l'un de l'autre que cela. */
    private static final int ISSUE = 8;
    /** Longueur de la rampe où une crevasse comblée rejoint son fond, hors du territoire lissé. */
    private static final int RAMPE = 12;
    private static final int[][] COTES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /**
     * Une grille de colonnes, rangée par z puis x.
     *
     * @param sol       hauteur du sol, ou de la surface de l'eau
     * @param lit       fond sous l'eau, égal au sol ailleurs
     * @param eau       eau ou lave en surface
     * @param fixe      colonne qui ne bougera pas
     * @param construit parmi les fixes, celles d'une construction : le sol autour la rejoint
     * @param marais    eau peu profonde d'un marais
     */
    public record Grille(int largeur, int profondeur, int[] sol, int[] lit, boolean[] eau, boolean[] fixe, boolean[] construit, boolean[] marais)
    {
        public Grille(final int largeur, final int profondeur)
        {
            this(largeur, profondeur, new int[largeur * profondeur], new int[largeur * profondeur], new boolean[largeur * profondeur],
              new boolean[largeur * profondeur], new boolean[largeur * profondeur], new boolean[largeur * profondeur]);
        }
    }

    private Lissage()
    {
    }

    /** Écart permis à la hauteur de l'hôtel de ville, à cette distance de lui. */
    static double pente(final double distance, final int plat, final int rayon)
    {
        if (distance <= plat)
        {
            return 0;
        }
        final double fin = Math.max(0, distance - (rayon - RACCORD));
        return PENTE * (distance - plat) + 0.12 * fin * fin;
    }

    /**
     * Les hauteurs voulues.
     *
     * @param cx,cz   le centre, dans la grille
     * @param hauteur celle du sol de l'hôtel de ville
     * @param plat    rayon du disque plat
     * @param rayon   au-delà, plus rien ne bouge
     */
    public static int[] cibles(final Grille g, final int cx, final int cz, final int hauteur, final int plat, final int rayon)
    {
        final int largeur = g.largeur();
        final int n = g.sol().length;
        final boolean[] lac = lacs(g, cx, cz, hauteur, plat);
        final int[] plein = crevasses(g, boucher(g, lac));
        final double[] but = new double[n];
        final boolean[] libre = new boolean[n];
        final boolean[] rampe = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            final double d = Math.hypot(i % largeur - cx, i / largeur - cz);
            libre[i] = d <= rayon && !g.fixe()[i] && !lac[i];
            final double p = pente(d, plat, rayon);
            but[i] = libre[i] ? Math.clamp(plein[i], hauteur - p, hauteur + p) : g.sol()[i];
            if (d > rayon && d < rayon + RAMPE && !g.fixe()[i] && !lac[i] && plein[i] - g.sol()[i] >= ENCAISSEE)
            {
                rampe[i] = true;
                but[i] = plein[i] - (plein[i] - g.sol()[i]) * (d - rayon) / RAMPE;
            }
        }
        abords(g, but, libre, plein, cx, cz);
        for (int passe = 0; passe < 3; passe++)
        {
            adoucir(g, but, libre, cx, cz, plat);
        }
        berges(g, but, libre, lac);
        final boolean[] mobile = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            mobile[i] = libre[i] || rampe[i];
        }
        parois(g, but, mobile, 1);
        parois(g, but, mobile, -1);
        final int[] out = new int[n];
        for (int i = 0; i < n; i++)
        {
            out[i] = libre[i] || rampe[i] ? (int) Math.round(but[i]) : g.sol()[i];
        }
        for (int i = 0; i < n; i++)
        {
            for (final int[] c : libre[i] ? COTES : new int[0][])
            {
                final int v = voisine(g, i, c);
                if (v >= 0 && g.eau()[v] && !libre[v])
                {
                    out[i] = Math.max(out[i], g.sol()[v]);
                }
            }
        }
        // Une colonne seule plus haute ou plus basse que ses quatre voisines : elle les rejoint
        for (int i = 0; i < n; i++)
        {
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            boolean rive = false;
            for (final int[] c : COTES)
            {
                final int v = voisine(g, i, c);
                if (v >= 0)
                {
                    min = Math.min(min, out[v]);
                    max = Math.max(max, out[v]);
                    rive |= g.eau()[v] && !libre[v];
                }
            }
            if (libre[i] && !rive && max != Integer.MIN_VALUE)
            {
                out[i] = Math.clamp(out[i], min, max);
            }
        }
        return out;
    }

    /**
     * Le terrain, vallées étroites comblées (fermeture : chaque colonne monte au plus bas des sommets de toutes les fenêtres
     * qui la contiennent). Une pente régulière ou un creux large ne bougent pas. Une crevasse sèche se vidait dans l'eau de
     * son autre bout, donc {@link #boucher} n'y voyait pas de trou (contre-visite 2 du 24/12, 250 -1250).
     */
    static int[] crevasses(final Grille g, final int[] plein)
    {
        final int[] ferme = glisser(g, glisser(g, plein, true), false);
        final int[] out = plein.clone();
        for (int i = 0; i < out.length; i++)
        {
            if (ferme[i] - plein[i] >= 2)
            {
                out[i] = ferme[i];
            }
        }
        return out;
    }

    /** Le plus haut (ou le plus bas) de chaque carré de {@code 2 × CREVASSE + 1}, bords de la grille compris. */
    private static int[] glisser(final Grille g, final int[] h, final boolean haut)
    {
        int[] de = h;
        for (int axe = 0; axe < 2; axe++)
        {
            final int[] vers = new int[h.length];
            for (int i = 0; i < h.length; i++)
            {
                int v = de[i];
                for (int k = -CREVASSE; k <= CREVASSE; k++)
                {
                    final int j = voisine(g, i, axe == 0 ? new int[] {k, 0} : new int[] {0, k});
                    if (j >= 0)
                    {
                        v = haut ? Math.max(v, de[j]) : Math.min(v, de[j]);
                    }
                }
                vers[i] = v;
            }
            de = vers;
        }
        return de;
    }

    /** Vrai si cette étendue d'eau est le fond d'une crevasse : étroite partout, et ses rives bien au-dessus d'elle. */
    private static boolean crevasse(final Grille g, final int[] eau, final int nombre)
    {
        int hautes = 0;
        int rives = 0;
        for (int k = 0; k < nombre; k++)
        {
            boolean large = true;
            for (int dz = -ETROITE; dz <= ETROITE; dz++)
            {
                for (int dx = -ETROITE; dx <= ETROITE; dx++)
                {
                    final int v = voisine(g, eau[k], new int[] {dx, dz});
                    large &= v >= 0 && g.eau()[v];
                    if (v >= 0 && !g.eau()[v] && Math.max(Math.abs(dx), Math.abs(dz)) == ETROITE)
                    {
                        rives++;
                        hautes += g.sol()[v] - g.sol()[eau[k]] >= ENCAISSEE ? 1 : 0;
                    }
                }
            }
            if (large)
            {
                return false;
            }
        }
        return 2 * hautes > rives;
    }

    /**
     * Les eaux qui restent : d'au moins {@link #MARE} colonnes, ou qui sortent de la grille, sauf le fond d'une crevasse. Un lac
     * n'a qu'un niveau : une rivière qui tombe dans un gouffre le faisait passer pour du lac, et il restait ouvert. */
    static boolean[] lacs(final Grille g)
    {
        final int n = g.sol().length;
        final boolean[] lac = new boolean[n];
        final boolean[] vue = new boolean[n];
        for (int depart = 0; depart < n; depart++)
        {
            if (!g.eau()[depart] || vue[depart])
            {
                continue;
            }
            final int[] file = new int[n];
            int fin = 0;
            boolean sort = false;
            file[fin++] = depart;
            vue[depart] = true;
            for (int k = 0; k < fin; k++)
            {
                for (final int[] c : COTES)
                {
                    final int v = voisine(g, file[k], c);
                    sort |= v < 0;
                    if (v >= 0 && g.eau()[v] && !vue[v] && g.sol()[v] == g.sol()[depart])
                    {
                        vue[v] = true;
                        file[fin++] = v;
                    }
                }
            }
            final boolean reste = (sort || fin >= MARE) && !crevasse(g, file, fin);
            for (int k = 0; k < fin && reste; k++)
            {
                lac[file[k]] = true;
            }
        }
        bras(g, lac);
        return lac;
    }

    /**
     * {@link #lacs(Grille)}, moins ce qu'il faut d'eau autour de l'hôtel de ville pour qu'une rive en pente en descende :
     * fondé au bord d'un lac, il finissait sur un mur de neuf blocs qui plongeait dans l'eau. Et moins les flaques d'un marais
     * jusqu'à une fois et demie le disque plat : le sol restait mité, on n'y bâtissait rien (contre-visite 5).
     */
    static boolean[] lacs(final Grille g, final int cx, final int cz, final int hauteur, final int plat)
    {
        final boolean[] lac = lacs(g);
        final int largeur = g.largeur();
        final java.util.List<Integer> socle = new java.util.ArrayList<>();
        for (int i = 0; i < lac.length; i++)
        {
            if (g.fixe()[i] && !g.construit()[i] && !g.eau()[i] && g.sol()[i] == hauteur && Math.hypot(i % largeur - cx, i / largeur - cz) <= plat)
            {
                socle.add(i);
            }
        }
        anses(g, lac, cx, cz, plat);
        for (int i = 0; i < lac.length; i++)
        {
            if (g.marais()[i] && !g.fixe()[i] && Math.hypot(i % largeur - cx, i / largeur - cz) <= 1.5 * plat)
            {
                lac[i] = false;
            }
            if (!lac[i] || g.fixe()[i] || g.sol()[i] >= hauteur || Math.hypot(i % largeur - cx, i / largeur - cz) > 2.0 * plat)
            {
                continue;
            }
            double d = Double.MAX_VALUE;
            for (final int s : socle)
            {
                d = Math.min(d, Math.hypot(i % largeur - s % largeur, i / largeur - s / largeur));
            }
            // La largeur où la pente de berges() a rattrapé l'hôtel de ville
            final double avant = d - 2;
            lac[i] = avant > 0 && avant + avant * avant / BERGE >= hauteur - g.sol()[i];
        }
        return lac;
    }

    /**
     * Une anse de moins de cinq blocs de large, sans issue, au milieu du plat, se comble : une flaque restait devant l'hôtel de
     * ville (contre-visite 7). Un cours d'eau qui passe garde ses deux bouts, donc son lit.
     */
    private static void anses(final Grille g, final boolean[] lac, final int cx, final int cz, final int plat)
    {
        final int n = lac.length;
        final int largeur = g.largeur();
        final boolean[] large = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            boolean eau = lac[i];
            for (int k = 0; eau && k < 25; k++)
            {
                final int v = voisine(g, i, new int[] {k % 5 - 2, k / 5 - 2});
                eau = v < 0 || lac[v];
            }
            for (int k = 0; eau && k < 25; k++)
            {
                final int v = voisine(g, i, new int[] {k % 5 - 2, k / 5 - 2});
                if (v >= 0)
                {
                    large[v] = true;
                }
            }
        }
        final boolean[] vue = new boolean[n];
        for (int depart = 0; depart < n; depart++)
        {
            if (!lac[depart] || large[depart] || vue[depart] || Math.hypot(depart % largeur - cx, depart / largeur - cz) > plat)
            {
                continue;
            }
            final java.util.List<Integer> anse = new java.util.ArrayList<>(java.util.List.of(depart));
            vue[depart] = true;
            int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
            for (int k = 0; k < anse.size(); k++)
            {
                for (final int[] c : COTES)
                {
                    final int v = voisine(g, anse.get(k), c);
                    if (v < 0 || !lac[v] || vue[v])
                    {
                        continue;
                    }
                    if (large[v] || Math.hypot(v % largeur - cx, v / largeur - cz) > plat)
                    {
                        x0 = Math.min(x0, v % largeur);
                        x1 = Math.max(x1, v % largeur);
                        z0 = Math.min(z0, v / largeur);
                        z1 = Math.max(z1, v / largeur);
                        continue;
                    }
                    vue[v] = true;
                    anse.add(v);
                }
            }
            if (x0 > x1 || x1 - x0 <= ISSUE && z1 - z0 <= ISSUE)
            {
                anse.forEach(i -> lac[i] = false);
            }
        }
    }

    /**
     * Un bras étroit entre des rives hautes, dont toutes les issues donnent sur la même eau, n'est pas du lac : c'est une
     * faille où la mer est entrée, elle restait ouverte à dix blocs de l'hôtel de ville (contre-visite 4). Une rivière, qui
     * relie deux eaux ou sort de la carte, continue de passer.
     */
    private static void bras(final Grille g, final boolean[] lac)
    {
        final int n = lac.length;
        final boolean[] large = new boolean[n];
        for (int i = 0; i < n; i++)
        {
            boolean eau = lac[i];
            for (int k = 0; eau && k < COTE_LARGE * COTE_LARGE; k++)
            {
                final int v = voisine(g, i, new int[] {k % COTE_LARGE - ETROITE, k / COTE_LARGE - ETROITE});
                eau = v < 0 || lac[v];
            }
            for (int k = 0; eau && k < COTE_LARGE * COTE_LARGE; k++)
            {
                final int v = voisine(g, i, new int[] {k % COTE_LARGE - ETROITE, k / COTE_LARGE - ETROITE});
                if (v >= 0)
                {
                    large[v] = true;
                }
            }
        }
        // Les recoins de la rive tiennent à l'eau large : sinon ils se touchent tout le long de la côte, et le bras a cent issues
        for (int pas = 0; pas < RECOIN; pas++)
        {
            final boolean[] avant = large.clone();
            for (int i = 0; i < n; i++)
            {
                for (final int[] c : lac[i] && !avant[i] ? COTES : new int[0][])
                {
                    final int v = voisine(g, i, c);
                    large[i] |= v >= 0 && avant[v];
                }
            }
        }
        final boolean[] vue = new boolean[n];
        for (int depart = 0; depart < n; depart++)
        {
            if (!lac[depart] || large[depart] || vue[depart])
            {
                continue;
            }
            final int[] file = new int[n];
            int fin = 0;
            file[fin++] = depart;
            vue[depart] = true;
            final ArrayDeque<Integer> issues = new ArrayDeque<>();
            for (int k = 0; k < fin; k++)
            {
                boolean issue = false;
                for (final int[] c : COTES)
                {
                    final int v = voisine(g, file[k], c);
                    issue |= v < 0 || large[v];
                    if (v >= 0 && lac[v] && !large[v] && !vue[v])
                    {
                        vue[v] = true;
                        file[fin++] = v;
                    }
                }
                if (issue)
                {
                    issues.add(file[k]);
                }
            }
            // Sans aucune issue, c'est un fossé : bouché même entre des rives basses
            if (!issues.isEmpty() && (fin < BRAS || !uneSeule(g, issues) && !memeEau(g, issues, large) || !crevasse(g, file, fin)))
            {
                continue;
            }
            for (int k = 0; k < fin; k++)
            {
                lac[file[k]] = false;
            }
        }
    }

    /** Vrai si ces issues donnent toutes, sans passer par le bras, sur une seule étendue d'eau large. */
    private static boolean memeEau(final Grille g, final ArrayDeque<Integer> issues, final boolean[] large)
    {
        final java.util.Set<Integer> reste = new java.util.HashSet<>();
        for (final int i : issues)
        {
            for (final int[] c : COTES)
            {
                final int v = voisine(g, i, c);
                if (v < 0)
                {
                    return false;
                }
                if (large[v])
                {
                    reste.add(v);
                }
            }
        }
        final boolean[] vue = new boolean[large.length];
        final ArrayDeque<Integer> file = new ArrayDeque<>();
        file.add(reste.iterator().next());
        vue[file.peek()] = true;
        while (!file.isEmpty() && !reste.isEmpty())
        {
            final int i = file.poll();
            reste.remove(i);
            for (final int[] c : COTES)
            {
                final int v = voisine(g, i, c);
                if (v >= 0 && large[v] && !vue[v])
                {
                    vue[v] = true;
                    file.add(v);
                }
            }
        }
        return reste.isEmpty();
    }

    /** Vrai si ces colonnes se touchent toutes de proche en proche, à une colonne d'écart près. */
    private static boolean uneSeule(final Grille g, final ArrayDeque<Integer> colonnes)
    {
        final java.util.Set<Integer> reste = new java.util.HashSet<>(colonnes);
        final ArrayDeque<Integer> file = new ArrayDeque<>();
        if (!colonnes.isEmpty())
        {
            file.add(colonnes.peek());
            reste.remove(colonnes.peek());
        }
        while (!file.isEmpty())
        {
            final int i = file.poll();
            for (int k = 0; k < 25; k++)
            {
                final int v = voisine(g, i, new int[] {k % 5 - 2, k / 5 - 2});
                if (v >= 0 && reste.remove(v))
                {
                    file.add(v);
                }
            }
        }
        return reste.isEmpty();
    }

    /** Le terrain, creux et mares remplis jusqu'à leur bord (inondation depuis le tour de la grille et les lacs). */
    static int[] boucher(final Grille g, final boolean[] lac)
    {
        final int n = g.sol().length;
        final int[] plein = new int[n];
        final boolean[] vue = new boolean[n];
        final PriorityQueue<int[]> file = new PriorityQueue<>(Comparator.<int[]>comparingInt(a -> a[1]).thenComparingInt(a -> a[0]));
        for (int i = 0; i < n; i++)
        {
            final int x = i % g.largeur();
            final int z = i / g.largeur();
            if (lac[i] || x == 0 || z == 0 || x == g.largeur() - 1 || z == g.profondeur() - 1)
            {
                vue[i] = true;
                plein[i] = g.sol()[i];
                file.add(new int[] {i, plein[i]});
            }
        }
        while (!file.isEmpty())
        {
            final int[] c = file.poll();
            for (final int[] d : COTES)
            {
                final int v = voisine(g, c[0], d);
                if (v >= 0 && !vue[v])
                {
                    vue[v] = true;
                    plein[v] = Math.max(g.sol()[v], c[1]);
                    file.add(new int[] {v, plein[v]});
                }
            }
        }
        // Une vallée fermée par la grille n'est pas un trou
        final boolean[] faite = new boolean[n];
        for (int depart = 0; depart < n; depart++)
        {
            if (faite[depart] || plein[depart] == g.sol()[depart])
            {
                continue;
            }
            final ArrayDeque<Integer> a = new ArrayDeque<>();
            final ArrayDeque<Integer> creux = new ArrayDeque<>();
            a.add(depart);
            faite[depart] = true;
            while (!a.isEmpty())
            {
                final int i = a.poll();
                creux.add(i);
                for (final int[] d : COTES)
                {
                    final int v = voisine(g, i, d);
                    if (v >= 0 && !faite[v] && plein[v] != g.sol()[v])
                    {
                        faite[v] = true;
                        a.add(v);
                    }
                }
            }
            if (creux.size() > VALLEE)
            {
                creux.forEach(i -> plein[i] = g.sol()[i]);
            }
        }
        return plein;
    }

    /**
     * Près d'une construction qui reste, le sol monte ou descend vers elle d'un bloc par colonne au plus, et reprend peu à peu
     * sa pente d'origine : remblayé autour d'elles, les tentes d'un avant-poste finissaient au fond d'une fosse (contre-visite
     * 6). Au pied de l'hôtel de ville, son sol à lui l'emporte.
     */
    private static void abords(final Grille g, final double[] but, final boolean[] libre, final int[] plein, final int cx, final int cz)
    {
        final int n = but.length;
        final int[] pas = new int[n];
        final int[] vers = new int[n];
        Arrays.fill(pas, -1);
        final ArrayDeque<Integer> file = new ArrayDeque<>();
        for (int i = 0; i < n; i++)
        {
            if (g.construit()[i])
            {
                pas[i] = 0;
                vers[i] = g.sol()[i];
                file.add(i);
            }
        }
        while (!file.isEmpty())
        {
            final int i = file.poll();
            if (pas[i] >= REPRISE)
            {
                continue;
            }
            for (final int[] c : COTES)
            {
                final int v = voisine(g, i, c);
                if (v >= 0 && pas[v] < 0)
                {
                    pas[v] = pas[i] + 1;
                    vers[v] = vers[i];
                    if (libre[v])
                    {
                        final double loin = Math.min(1, pas[v] / (double) REPRISE);
                        final double hotel = Math.clamp((Math.hypot(v % g.largeur() - cx, v / g.largeur() - cz) - SOCLE) / DOUX, 0, 1);
                        // Le monde plus bas que la construction ne creuse pas un fossé devant elle
                        final double monde = Math.max(plein[v], Math.min(but[v], vers[v]));
                        // Tout près d'elle, la pente du monde l'emporte jusqu'au pied de l'hôtel de ville
                        final double pres = Math.clamp((pas[v] - 3) / 7.0, 0, 1);
                        final double socle = Math.clamp((Math.max(Math.abs(v % g.largeur() - cx), Math.abs(v / g.largeur() - cz)) - PIED) / 3.0, 0, 1);
                        but[v] += (monde - but[v]) * Math.max((1 - loin * loin * (3 - 2 * loin)) * hotel, (1 - pres * pres * (3 - 2 * pres)) * socle);
                        if (pas[v] <= ABORDS)
                        {
                            but[v] = Math.clamp(but[v], vers[v] - (pas[v] - 1), vers[v] + (pas[v] - 1));
                        }
                    }
                    file.add(v);
                }
            }
        }
    }

    /**
     * Au bord d'une eau qui reste, le sol monte doucement en s'en éloignant : rehaussé d'un coup, il finissait en mur de
     * terre de quinze blocs au-dessus de la rivière (contre-visite du 24/12). Une berge que le monde avait déjà plus haute
     * garde sa hauteur. La limite n'a pas de fin : arrêtée net à quarante colonnes, elle taillait un gouffre à parois droites
     * à côté de l'hôtel de ville (contre-visite 3).
     */
    private static void berges(final Grille g, final double[] but, final boolean[] libre, final boolean[] lac)
    {
        final int n = but.length;
        final double[] cap = new double[n];
        final int[] rive = new int[n];
        Arrays.fill(cap, Double.MAX_VALUE);
        final PriorityQueue<double[]> file = new PriorityQueue<>(Comparator.<double[]>comparingDouble(a -> a[1]).thenComparingDouble(a -> a[0]));
        for (int i = 0; i < n; i++)
        {
            if (lac[i])
            {
                cap[i] = g.sol()[i];
                rive[i] = i;
                file.add(new double[] {i, cap[i]});
            }
        }
        final int largeur = g.largeur();
        while (!file.isEmpty())
        {
            final double[] tete = file.poll();
            final int i = (int) tete[0];
            if (tete[1] > cap[i])
            {
                continue;
            }
            for (int k = 0; k < 9; k++)
            {
                final int v = voisine(g, i, new int[] {k % 3 - 1, k / 3 - 1});
                if (v < 0 || lac[v])
                {
                    continue;
                }
                final double d = Math.hypot(v % largeur - rive[i] % largeur, v / largeur - rive[i] / largeur);
                final double c = g.sol()[rive[i]] + d + d * d / BERGE;
                if (c < cap[v])
                {
                    cap[v] = c;
                    rive[v] = rive[i];
                    file.add(new double[] {v, c});
                }
            }
        }
        for (int i = 0; i < n; i++)
        {
            if (libre[i])
            {
                but[i] = Math.min(but[i], Math.max(cap[i], g.sol()[i]));
            }
        }
    }

    /**
     * Aucune paroi fabriquée : une colonne remontée (sens 1) ne dépasse sa voisine que de {@link #PAROI}, une colonne creusée
     * (sens -1) n'est sous elle que d'autant. Les falaises du monde restent.
     */
    private static void parois(final Grille g, final double[] but, final boolean[] mobile, final int sens)
    {
        final PriorityQueue<double[]> file = new PriorityQueue<>(Comparator.<double[]>comparingDouble(a -> a[1]).thenComparingDouble(a -> a[0]));
        for (int i = 0; i < but.length; i++)
        {
            file.add(new double[] {i, sens * but[i]});
        }
        while (!file.isEmpty())
        {
            final double[] tete = file.poll();
            final int i = (int) tete[0];
            if (tete[1] > sens * but[i])
            {
                continue;
            }
            for (final int[] c : COTES)
            {
                final int v = voisine(g, i, c);
                final double max = tete[1] + PAROI;
                if (v >= 0 && mobile[v] && sens * but[v] > max && sens * but[v] > sens * g.sol()[v])
                {
                    but[v] = sens * Math.max(max, sens * g.sol()[v]);
                    file.add(new double[] {v, sens * but[v]});
                }
            }
        }
    }

    private static void adoucir(final Grille g, final double[] but, final boolean[] libre, final int cx, final int cz, final int plat)
    {
        final double[] avant = but.clone();
        for (int i = 0; i < but.length; i++)
        {
            final int x = i % g.largeur();
            final int z = i / g.largeur();
            if (!libre[i] || Math.hypot(x - cx, z - cz) <= plat)
            {
                continue;
            }
            double somme = 0;
            int nombre = 0;
            boolean pres = false;
            for (int dz = -1; dz <= 1; dz++)
            {
                for (int dx = -1; dx <= 1; dx++)
                {
                    if (x + dx < 0 || z + dz < 0 || x + dx >= g.largeur() || z + dz >= g.profondeur())
                    {
                        continue;
                    }
                    final int v = i + dx + g.largeur() * dz;
                    pres |= g.construit()[v];
                    somme += avant[v];
                    nombre++;
                }
            }
            if (!pres)
            {
                but[i] = somme / nombre;
            }
        }
    }

    private static int voisine(final Grille g, final int i, final int[] c)
    {
        final int x = i % g.largeur() + c[0];
        final int z = i / g.largeur() + c[1];
        return x < 0 || z < 0 || x >= g.largeur() || z >= g.profondeur() ? -1 : x + g.largeur() * z;
    }

    /** Vrai si l'arbre dont le pied est là reste : au-delà du rayon, dont le bord ondule pour ne pas dessiner un cercle. */
    public static boolean arbreGarde(final int x, final int z, final int cx, final int cz, final int rayon)
    {
        return Math.hypot(x - cx, z - cz) > rayon + 6 * (2 * Bruit.lisse(x, z, 9, 0xA4B) - 1);
    }
}
