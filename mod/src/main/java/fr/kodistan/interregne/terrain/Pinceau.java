package fr.kodistan.interregne.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * Un geste de l'outil de terraformation (conception C3, C4 ; arbitrage 25 à 27). Noyau pur, le même chez le client
 * (aperçu) et le serveur (qui recalcule tout sur son monde).
 *
 * <ul>
 *   <li>Zone travaillée : la réunion des carrés de côté {@code cote} centrés sur chaque centre ({@link #MAX_ZONES} au
 *   plus, les suivants sont ignorés), sans double compte.</li>
 *   <li>Colonnes laissées (ni rendues ni comptées) : hors de la carte, {@link Sol#INTOUCHABLE}, {@link Sol#INCONNU},
 *   {@link Sol#BATI}, {@link Sol#EAU}, {@link Sol#LAVE}, et toute colonne dont une voisine (3×3) est une eau plus haute
 *   que sa cible.</li>
 *   <li>Chaque cible est ramenée dans {@code origine ± limite} ({@code origine} : le sol actuel chez le client, le sol
 *   d'avant tout façonnage chez le serveur).</li>
 *   <li>Une colonne modifiée qui porte un arbre est rendue avec {@code abattage}. Nature : toujours
 *   {@link Sol.Nature#PLATEFORME}.</li>
 * </ul>
 */
public final class Pinceau
{
    public static final int MAX_ZONES = 16;

    public enum Mode
    {
        /** {@code valeur} = Y visé, verrouillé pour tout le geste. */
        APLANIR,
        /** Moyenne pondérée 3×3 (4, 2, 1), deux passes, les colonnes hors zone servant de bord ; {@code valeur} ignorée. */
        LISSER,
        /** {@code valeur} = pas, de −4 à +4 ; 0 ne fait rien. */
        ELEVER
    }

    /** Le sol d'avant tout façonnage de la colonne. */
    public interface Origine
    {
        int de(int x, int z, int sol);
    }

    private Pinceau()
    {
    }

    /** Les colonnes modifiées par le geste, dans l'ordre z puis x. */
    public static List<Sol.Cible> geste(final Sol.Carte carte, final List<int[]> centres, final int cote, final Mode mode,
                                        final int valeur, final int limite, final Origine origine)
    {
        final List<Sol.Cible> sortie = new ArrayList<>();
        if (centres.isEmpty() || cote <= 0 || mode == Mode.ELEVER && valeur == 0)
        {
            return sortie;
        }
        final int n = Math.min(MAX_ZONES, centres.size());
        final int avant = cote / 2;
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int k = 0; k < n; k++)
        {
            final int[] c = centres.get(k);
            minX = Math.min(minX, c[0] - avant);
            minZ = Math.min(minZ, c[1] - avant);
            maxX = Math.max(maxX, c[0] - avant + cote - 1);
            maxZ = Math.max(maxZ, c[1] - avant + cote - 1);
        }
        final int largeur = maxX - minX + 1;
        final int profondeur = maxZ - minZ + 1;
        final boolean[] zone = new boolean[largeur * profondeur];
        for (int k = 0; k < n; k++)
        {
            final int[] c = centres.get(k);
            for (int z = c[1] - avant; z < c[1] - avant + cote; z++)
            {
                for (int x = c[0] - avant; x < c[0] - avant + cote; x++)
                {
                    if (touchable(carte, x, z))
                    {
                        zone[(x - minX) + largeur * (z - minZ)] = true;
                    }
                }
            }
        }

        final double[] lisse = mode == Mode.LISSER ? lisser(carte, zone, minX, minZ, largeur, profondeur) : null;
        for (int z = minZ; z <= maxZ; z++)
        {
            for (int x = minX; x <= maxX; x++)
            {
                final int i = (x - minX) + largeur * (z - minZ);
                if (!zone[i])
                {
                    continue;
                }
                final Sol.Colonne c = carte.en(x, z);
                int cible = switch (mode)
                {
                    case APLANIR -> valeur;
                    case ELEVER -> c.sol() + valeur;
                    case LISSER -> (int) Math.round(lisse[i]);
                };
                final int o = origine.de(x, z, c.sol());
                cible = Math.max(o - limite, Math.min(o + limite, cible));
                if (cible == c.sol() || eauPlusHaute(carte, x, z, cible))
                {
                    continue;
                }
                sortie.add(new Sol.Cible(x, z, c.sol(), cible, Sol.Nature.PLATEFORME, c.a(Sol.ARBRE)));
            }
        }
        return sortie;
    }

    /** Blocs de sol déplacés : la somme des écarts entre sol et cible (arbres non comptés). */
    public static int blocs(final List<Sol.Cible> cibles)
    {
        int n = 0;
        for (final Sol.Cible c : cibles)
        {
            n += Math.abs(c.cible() - c.sol());
        }
        return n;
    }

    private static boolean touchable(final Sol.Carte carte, final int x, final int z)
    {
        return carte.contient(x, z)
          && (carte.en(x, z).drapeaux() & (Sol.INTOUCHABLE | Sol.INCONNU | Sol.BATI | Sol.EAU | Sol.LAVE)) == 0;
    }

    private static boolean eauPlusHaute(final Sol.Carte carte, final int x, final int z, final int cible)
    {
        for (int dz = -1; dz <= 1; dz++)
        {
            for (int dx = -1; dx <= 1; dx++)
            {
                final Sol.Colonne v = carte.en(x + dx, z + dz);
                if (v.a(Sol.EAU) && !v.a(Sol.INCONNU) && v.sol() > cible)
                {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Deux passes de moyenne pondérée sur les colonnes de la zone. Les autres gardent leur sol et servent de bord ; une
     * voisine hors de la carte ou inconnue ne compte pas (poids renormalisés).
     */
    private static double[] lisser(final Sol.Carte carte, final boolean[] zone, final int minX, final int minZ,
                                   final int largeur, final int profondeur)
    {
        double[] h = new double[zone.length];
        for (int z = 0; z < profondeur; z++)
        {
            for (int x = 0; x < largeur; x++)
            {
                h[x + largeur * z] = carte.en(minX + x, minZ + z).sol();
            }
        }
        for (int passe = 0; passe < 2; passe++)
        {
            final double[] suivant = h.clone();
            for (int z = 0; z < profondeur; z++)
            {
                for (int x = 0; x < largeur; x++)
                {
                    final int i = x + largeur * z;
                    if (!zone[i])
                    {
                        continue;
                    }
                    double somme = 0;
                    int poids = 0;
                    for (int dz = -1; dz <= 1; dz++)
                    {
                        for (int dx = -1; dx <= 1; dx++)
                        {
                            final int vx = x + dx, vz = z + dz;
                            final double valeur;
                            if (vx >= 0 && vz >= 0 && vx < largeur && vz < profondeur)
                            {
                                if (carte.en(minX + vx, minZ + vz).a(Sol.INCONNU))
                                {
                                    continue;
                                }
                                valeur = h[vx + largeur * vz];
                            }
                            else
                            {
                                // Hors du rectangle de la zone : toujours un bord fixe, lu dans la carte.
                                final Sol.Colonne c = carte.en(minX + vx, minZ + vz);
                                if (c.a(Sol.INCONNU))
                                {
                                    continue;
                                }
                                valeur = c.sol();
                            }
                            final int w = dx == 0 && dz == 0 ? 4 : dx == 0 || dz == 0 ? 2 : 1;
                            somme += valeur * w;
                            poids += w;
                        }
                    }
                    suivant[i] = somme / poids;
                }
            }
            h = suivant;
        }
        return h;
    }
}
