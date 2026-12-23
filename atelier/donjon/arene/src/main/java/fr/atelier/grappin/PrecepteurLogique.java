// [claude-build] Les regles du Precepteur (boss du donjon TUTO), sans Minecraft : testees dans PrecepteurLogiqueTest.
// Trois phases, une par lecon, chacune sur son poste : 1 au sommet d'un pilier (on y monte au grappin, un coup porte de pres le blesse),
// 2 au fond du puits (seul qui est dans l'eau le blesse : la cape lestee), 3 en l'air au-dessus des courants (seul qui est en l'air le
// blesse, de pres : la paravoile). Un coup ne fait jamais sauter une phase : la vie s'arrete au seuil.
package fr.atelier.grappin;

public final class PrecepteurLogique {
    private PrecepteurLogique() {
    }

    public static final double VIE = 150.0;
    /** Sans armure : l'armure reduirait les coups apres le bornage et la vie n'atteindrait jamais le seuil d'une phase. */
    public static final double ARMURE = 0.0;
    /** Racines : une volee de crocs toutes les 3 s ; eaux : un remous toutes les 2,5 s ; vents : une rafale toutes les 2 s. */
    public static final int CADENCE_RACINES = 60;
    public static final int CADENCE_REMOUS = 50;
    public static final int CADENCE_RAFALE = 40;
    public static final double DEGATS_REMOUS = 4.0;
    public static final double PORTEE_REMOUS = 7.0;
    public static final double PORTEE_ATTAQUES = 28.0;

    /** La phase (1, 2, 3) pour une vie donnee. */
    public static int phase(double vie, double max) {
        if (vie > max * 2.0 / 3.0) {
            return 1;
        }
        return vie > max / 3.0 ? 2 : 3;
    }

    /** La vie ou s'arrete la phase en cours (0 pour la derniere). */
    public static double plancher(int phase, double max) {
        return switch (phase) {
            case 1 -> max * 2.0 / 3.0;
            case 2 -> max / 3.0;
            default -> 0.0;
        };
    }

    /** Les degats vraiment pris : un coup ne descend pas sous le plancher de la phase en cours. */
    public static double borner(double vie, double degats, double max) {
        double plancher = plancher(phase(vie, max), max);
        return plancher > 0 ? Math.min(degats, Math.max(0.0, vie - plancher)) : degats;
    }

    /** Un coup le blesse-t-il ? `dansEau` / `auSol` : l'attaquant ; `dePres` : un coup porte de la main (ni fleche ni sort). */
    public static boolean blesse(int phase, boolean dansEau, boolean auSol, boolean dePres) {
        return switch (phase) {
            case 1 -> dePres;
            case 2 -> dansEau;
            default -> dePres && !auSol && !dansEau;
        };
    }
}
