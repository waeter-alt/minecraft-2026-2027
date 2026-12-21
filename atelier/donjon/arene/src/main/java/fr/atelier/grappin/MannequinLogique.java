// [claude-build] Les regles du Mannequin d'armes (mini-boss du donjon TUTO), sans Minecraft : testees dans MannequinLogiqueTest.
// Au sol il se bat comme un monstre ordinaire. A 75 %, 50 % et 25 % de sa vie il s'enfuit : sur un perchoir (on y monte au grappin, seul
// un coup porte de pres le blesse), puis au fond du bassin (seul qui est dans l'eau le blesse : la cape lestee), puis sur un perchoir.
// Assez de degats la-haut ou la-dessous le font revenir au sol.
package fr.atelier.grappin;

public final class MannequinLogique {
    private MannequinLogique() {
    }

    public static final int SOL = 0, PERCHE = 1, FOND = 2;

    public static final double VIE = 60.0;
    public static final double DEGATS = 5.0;
    public static final double RECUL = 0.6;
    /** Les seuils de fuite, en part de la vie maximale, dans l'ordre. */
    public static final double[] SEUILS = {0.75, 0.5, 0.25};
    /** Les degats a lui faire perche ou au fond pour qu'il redescende au sol. */
    public static final double DEGATS_POUR_REVENIR = 8.0;
    /** Perche : un trait de paille toutes les 2 s. Au fond : un remous toutes les 3 s. */
    public static final int CADENCE_TIR = 40;
    public static final int CADENCE_REMOUS = 60;
    public static final double DEGATS_REMOUS = 3.0;
    public static final double PORTEE_REMOUS = 5.0;

    /** Ou il fuit pour la fuite n (0, 1, 2) : perchoir, fond, perchoir. */
    public static int refuge(int fuite) {
        return fuite == 1 ? FOND : PERCHE;
    }

    /** Vrai si un coup qui le fait passer de `avant` a `apres` franchit le seuil de la fuite n (et qu'il en reste une). */
    public static boolean doitFuir(double avant, double apres, double max, int fuitesFaites) {
        if (fuitesFaites >= SEUILS.length || apres <= 0) {
            return false;
        }
        double seuil = SEUILS[fuitesFaites] * max;
        return avant > seuil && apres <= seuil;
    }

    /** Un coup le blesse-t-il ? `dansEau` : l'attaquant est dans l'eau ; `dePres` : un coup porte de la main (ni fleche ni sort). */
    public static boolean blesse(int etat, boolean dansEau, boolean dePres) {
        return switch (etat) {
            case PERCHE -> dePres;
            case FOND -> dansEau;
            default -> true;
        };
    }

    /** Le perchoir tire au sort (alea dans [0, 1)) parmi n, jamais celui d'ou il vient (-1 : aucun). */
    public static int perchoir(int n, int precedent, double alea) {
        if (n <= 1) {
            return 0;
        }
        int choix = (int) Math.floor(alea * (precedent >= 0 && precedent < n ? n - 1 : n));
        if (precedent >= 0 && precedent < n && choix >= precedent) {
            choix++;
        }
        return Math.min(choix, n - 1);
    }
}
