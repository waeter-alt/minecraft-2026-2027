// [claude-build] Les decisions chiffrees du combat du Seraphin, sans aucune dependance a Minecraft pour pouvoir etre testees (SeraphinLogiqueTest).
package fr.atelier.grappin;

public final class SeraphinLogique {
    private SeraphinLogique() {
    }

    /** 1 tant qu'il a plus de la moitie de sa vie, 2 ensuite. */
    public static int phase(float vie, float vieMax) {
        return vie <= vieMax / 2 ? 2 : 1;
    }

    /** Facteur applique aux degats recus : plein quand l'oeil est ouvert, reduit quand les ailes sont fermees. */
    public static double facteurDegats(boolean oeilOuvert, double facteurAilesFermees) {
        return oeilOuvert ? 1.0 : facteurAilesFermees;
    }

    /**
     * Le Siege (Tour des Souffles) : seul un coup porte en l'air par un joueur sur l'oeil ouvert le blesse, d'une part fixe quelle que soit l'arme
     * (`parPhase` plongeons par moitie de vie ; le millieme en plus evite qu'un reste d'arrondi demande un coup de trop).
     */
    public static float degatsSiege(boolean coupDeJoueur, boolean enLAir, boolean oeilOuvert, float vieMax, int parPhase) {
        return coupDeJoueur && enLAir && oeilOuvert ? vieMax / (2 * parPhase) + 0.001F : 0;
    }

    /** Le point {x, y, z} le plus proche dans son arene : un cylindre de centre (cx, cz) et de rayon `rayon`, ferme en haut par `plafond`. */
    public static double[] dansLArene(double x, double y, double z, double cx, double cz, double rayon, double plafond) {
        double dx = x - cx, dz = z - cz, d = Math.hypot(dx, dz);
        double f = d > rayon ? rayon / d : 1;
        return new double[] {f == 1 ? x : cx + dx * f, Math.min(y, plafond), f == 1 ? z : cz + dz * f};
    }

    public static int nombreRayons(int phase) {
        return phase >= 2 ? 2 : 1;
    }

    /** Delai entre deux attaques, en ticks : un tiers plus court en phase 2. */
    public static int recharge(int phase, int baseTicks) {
        return phase >= 2 ? baseTicks * 2 / 3 : baseTicks;
    }

    /** `n` angles en degres, symetriques autour de 0, de -ouverture/2 a +ouverture/2. */
    public static double[] anglesEventail(int n, double ouvertureDegres) {
        if (n <= 0) {
            return new double[0];
        }
        double[] angles = new double[n];
        if (n == 1) {
            return angles;
        }
        for (int i = 0; i < n; i++) {
            angles[i] = -ouvertureDegres / 2 + ouvertureDegres * i / (n - 1);
        }
        return angles;
    }
}
