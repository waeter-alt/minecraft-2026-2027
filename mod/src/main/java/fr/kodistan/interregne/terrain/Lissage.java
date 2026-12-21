package fr.kodistan.interregne.terrain;

/**
 * Lissage léger du premier territoire, à la fondation (conception D, arbitrage 28 à 31). Noyau pur : aucune classe
 * Minecraft, tout passe en tableaux indexés {@code x + largeur * z}.
 *
 * <p>Consigne de Duncan : « pas un truc trop agressif […] mais suffisamment pour simplifier la vie du joueur ». Donc :
 * trous et fentes étroites comblés (8 blocs au plus), puis petites bosses rabotées (flou 3×3 en 2 passes, ±2 au plus).
 * Une pente régulière ne bouge pas, une falaise non plus.
 *
 * <p>Ce que l'appelant (TerritoireLisse) fournit à {@link #cibles(int[], boolean[], boolean[], int[], int[], int, int, int, int)} :
 * <ul>
 *   <li>{@code sol} : Y du plus haut bloc de sol ; sur l'eau, Y de la surface de l'eau.</li>
 *   <li>{@code fixe} : colonnes lues jamais écrites, qui servent de bord : lave, intouchable, emprise des bâtiments
 *   élargie de 10, grotte (air dans les 4 cases sous le sol), chunk non chargé. Les colonnes du bord de la grille sont
 *   toujours fixes.</li>
 *   <li>{@code ancre} (ou {@code null}) : tronc d'un arbre gardé et bloc non naturel. Fixes, élargies de 2 (arbitrage 30).</li>
 *   <li>{@code eau} (ou {@code null}) : Y de la surface de l'eau, {@link #AUCUNE} ailleurs. Une colonne d'eau est fixe ;
 *   une voisine n'a jamais de cible sous la surface + 1, et une berge déjà plus basse n'est jamais abaissée (arbitrage 29).</li>
 *   <li>{@code airFlanc} (ou {@code null}) : Y le plus haut d'une case d'air souterraine (sous le sol de sa propre colonne)
 *   qui touche le flanc de la colonne, {@link #AUCUNE} sinon. Une colonne à combler qui a de l'air à son flanc sous le
 *   niveau du comblement est laissée : c'est une entrée de grotte (arbitrage 28).</li>
 * </ul>
 * Lissage lui-même rend fixes : l'eau, les ancres élargies, un trou plus profond que {@code combleMax} (ravin) et une
 * falaise (écart de 4 ou plus dans le voisinage 3×3 après comblement, élargie d'une colonne).
 */
public final class Lissage
{
    /** Pas d'eau, pas d'air au flanc. */
    public static final int AUCUNE = Integer.MIN_VALUE;

    /** Écart dans le 3×3 à partir duquel c'est une falaise (conception D). */
    static final int FALAISE = 4;
    /** Élargissement autour d'un arbre gardé ou d'un bloc non naturel (arbitrage 30). */
    static final int ELARGI = 2;
    /** Largeur de chaque côté d'un « pont » : une fente de 5 colonnes au plus se comble. */
    private static final int PONT = 3;
    private static final int[][] AXES = { { 1, 0 }, { 0, 1 }, { 1, 1 }, { 1, -1 } };

    private Lissage()
    {
    }

    /** Forme courte : ni ancre, ni eau, ni air au flanc ; comblement 8, écart 2. */
    public static int[] cibles(int[] sol, boolean[] fixe, int largeur, int profondeur)
    {
        return cibles(sol, fixe, null, null, null, largeur, profondeur, 8, 2);
    }

    /**
     * Hauteur cible de chaque colonne (égale à {@code sol} quand rien ne change). Même entrée, même sortie.
     *
     * @param combleMax {@code Config.TERRA_COMBLE_MAX} (8)
     * @param ecartMax  écart maximal à la hauteur après comblement (2)
     */
    public static int[] cibles(int[] sol, boolean[] fixe, boolean[] ancre, int[] eau, int[] airFlanc,
                               int largeur, int profondeur, int combleMax, int ecartMax)
    {
        int n = largeur * profondeur;
        if (sol.length != n || fixe.length != n)
            throw new IllegalArgumentException("Tableaux de taille " + sol.length + "/" + fixe.length + " pour " + n);

        boolean[] bloque = new boolean[n];
        for (int z = 0; z < profondeur; z++)
            for (int x = 0; x < largeur; x++)
            {
                int i = x + largeur * z;
                bloque[i] = fixe[i] || x == 0 || z == 0 || x == largeur - 1 || z == profondeur - 1
                        || (eau != null && eau[i] != AUCUNE);
            }
        if (ancre != null)
            marquerAutour(ancre, bloque, largeur, profondeur, ELARGI);

        // 1. Trous et fentes : le plus haut des 4 ponts (x, z, deux diagonales), si le trou n'est pas un ravin.
        int[] h1 = sol.clone();
        for (int z = 0; z < profondeur; z++)
            for (int x = 0; x < largeur; x++)
            {
                int i = x + largeur * z;
                if (bloque[i])
                    continue;
                int pont = sol[i];
                for (int[] axe : AXES)
                {
                    int a = maxCote(sol, largeur, profondeur, x, z, -axe[0], -axe[1]);
                    int b = maxCote(sol, largeur, profondeur, x, z, axe[0], axe[1]);
                    if (a != AUCUNE && b != AUCUNE)
                        pont = Math.max(pont, Math.min(a, b));
                }
                if (pont == sol[i])
                    continue;
                if (pont - sol[i] > combleMax || (airFlanc != null && airFlanc[i] != AUCUNE && airFlanc[i] < pont))
                    bloque[i] = true;
                else
                    h1[i] = pont;
            }

        // Falaise : jugée après comblement, pour qu'une fente comblée n'en soit plus une.
        boolean[] falaise = new boolean[n];
        for (int z = 0; z < profondeur; z++)
            for (int x = 0; x < largeur; x++)
            {
                int i = x + largeur * z;
                for (int dz = -1; dz <= 1 && !falaise[i]; dz++)
                    for (int dx = -1; dx <= 1; dx++)
                    {
                        int vx = x + dx, vz = z + dz;
                        if (vx < 0 || vz < 0 || vx >= largeur || vz >= profondeur)
                            continue;
                        if (Math.abs(h1[vx + largeur * vz] - h1[i]) >= FALAISE)
                        {
                            falaise[i] = true;
                            break;
                        }
                    }
            }
        marquerAutour(falaise, bloque, largeur, profondeur, 1);

        // 2. Flou 3×3 (poids 4, 2, 1), deux passes ; les colonnes bloquées gardent leur hauteur et servent de bord.
        double[] h = new double[n];
        for (int i = 0; i < n; i++)
            h[i] = bloque[i] ? sol[i] : h1[i];
        for (int passe = 0; passe < 2; passe++)
        {
            double[] suivant = h.clone();
            for (int z = 1; z < profondeur - 1; z++)
                for (int x = 1; x < largeur - 1; x++)
                {
                    int i = x + largeur * z;
                    if (bloque[i])
                        continue;
                    double somme = 0;
                    for (int dz = -1; dz <= 1; dz++)
                        for (int dx = -1; dx <= 1; dx++)
                            somme += h[(x + dx) + largeur * (z + dz)] * poids(dx, dz);
                    suivant[i] = somme / 16.0;
                }
            h = suivant;
        }

        // 3. Arrondi, borné à ±ecartMax autour de h1, puis la règle de la rive.
        int[] cible = sol.clone();
        for (int z = 0; z < profondeur; z++)
            for (int x = 0; x < largeur; x++)
            {
                int i = x + largeur * z;
                if (bloque[i])
                    continue;
                int c = (int) Math.round(h[i]);
                c = Math.max(h1[i] - ecartMax, Math.min(h1[i] + ecartMax, c));
                if (eau != null)
                {
                    int rive = rive(eau, largeur, profondeur, x, z);
                    if (rive != AUCUNE)
                        c = Math.max(c, Math.min(h1[i], rive + 1));
                }
                cible[i] = c;
            }
        sansMarche(sol, cible, largeur, profondeur);
        return cible;
    }

    /**
     * Passe finale : aucune marche de plus d'un bloc qui n'existait pas. Une colonne modifiée dont l'écart avec une de ses
     * 4 voisines dépasserait {@code max(1, écart d'avant)} reprend son sol d'origine ; on recommence jusqu'à ce que plus
     * rien ne change (une colonne remise peut en gêner une autre). Les comblements et rabotages d'une seule colonne restent.
     */
    static void sansMarche(int[] sol, int[] cible, int largeur, int profondeur)
    {
        java.util.ArrayDeque<Integer> file = new java.util.ArrayDeque<>();
        for (int i = 0; i < sol.length; i++)
            if (cible[i] != sol[i])
                file.add(i);
        while (!file.isEmpty())
        {
            int i = file.poll();
            if (cible[i] == sol[i])
                continue;
            int x = i % largeur, z = i / largeur;
            boolean tenable = true;
            for (int[] d : COTES)
            {
                int vx = x + d[0], vz = z + d[1];
                if (vx < 0 || vz < 0 || vx >= largeur || vz >= profondeur)
                    continue;
                int v = vx + largeur * vz;
                if (Math.abs(cible[i] - cible[v]) > Math.max(1, Math.abs(sol[i] - sol[v])))
                {
                    tenable = false;
                    break;
                }
            }
            if (tenable)
                continue;
            cible[i] = sol[i];
            for (int[] d : COTES)
            {
                int vx = x + d[0], vz = z + d[1];
                if (vx >= 0 && vz >= 0 && vx < largeur && vz < profondeur && cible[vx + largeur * vz] != sol[vx + largeur * vz])
                    file.add(vx + largeur * vz);
            }
        }
    }

    private static final int[][] COTES = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };

    /**
     * Arbre gardé ou abattu à la fondation (arbitrage 31) : rasé jusqu'à {@code rase} blocs de l'hôtel de ville, sauf
     * un arbre sur six ; gardé au-delà de {@code bois} ; entre les deux, une lisière progressive dont le rayon ondule de
     * ±6 blocs (grille de 16). Déterministe par position.
     */
    public static boolean arbreGarde(int x, int z, int cx, int cz, int rase, int bois)
    {
        double r = Math.sqrt((double) (x - cx) * (x - cx) + (double) (z - cz) * (z - cz))
                + 6.0 * (2.0 * Bruit.lisse(x, z, 16, SEL_LISIERE) - 1.0);
        float tirage = Bruit.grain(x, z, SEL_ARBRE);
        if (r >= bois)
            return true;
        if (r <= rase)
            return tirage < 1f / 6f;
        return tirage < (r - rase) / (bois - rase);
    }

    private static final int SEL_LISIERE = 0x4C15;
    private static final int SEL_ARBRE = 0xA7B2;

    private static int poids(int dx, int dz)
    {
        return dx == 0 && dz == 0 ? 4 : dx == 0 || dz == 0 ? 2 : 1;
    }

    /** Le plus haut des {@link #PONT} sols d'un côté, {@link #AUCUNE} si ce côté sort de la grille. */
    private static int maxCote(int[] sol, int largeur, int profondeur, int x, int z, int dx, int dz)
    {
        int max = AUCUNE;
        for (int k = 1; k <= PONT; k++)
        {
            int vx = x + dx * k, vz = z + dz * k;
            if (vx < 0 || vz < 0 || vx >= largeur || vz >= profondeur)
                break;
            max = Math.max(max, sol[vx + largeur * vz]);
        }
        return max;
    }

    /** La plus haute surface d'eau dans le voisinage 3×3, {@link #AUCUNE} sinon. */
    private static int rive(int[] eau, int largeur, int profondeur, int x, int z)
    {
        int haut = AUCUNE;
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++)
            {
                int vx = x + dx, vz = z + dz;
                if (vx >= 0 && vz >= 0 && vx < largeur && vz < profondeur)
                    haut = Math.max(haut, eau[vx + largeur * vz]);
            }
        return haut;
    }

    /** Marque dans {@code sortie} chaque colonne à {@code rayon} ou moins (carré) d'une colonne vraie de {@code source}. */
    private static void marquerAutour(boolean[] source, boolean[] sortie, int largeur, int profondeur, int rayon)
    {
        for (int z = 0; z < profondeur; z++)
            for (int x = 0; x < largeur; x++)
            {
                if (!source[x + largeur * z])
                    continue;
                for (int vz = Math.max(0, z - rayon); vz <= Math.min(profondeur - 1, z + rayon); vz++)
                    for (int vx = Math.max(0, x - rayon); vx <= Math.min(largeur - 1, x + rayon); vx++)
                        sortie[vx + largeur * vz] = true;
            }
    }
}
