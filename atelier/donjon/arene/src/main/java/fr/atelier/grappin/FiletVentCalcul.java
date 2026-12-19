// [claude-build] Les filets de vent des courants d'air (FiletVent, CourantAir.animateTick), sans Minecraft pour pouvoir les tester : combien,
// a quelle vitesse et de quelle longueur selon la force du courant, et comment chacun apparait, ondule et s'efface.
package fr.atelier.grappin;

public final class FiletVentCalcul {
    /** Un filet n'est jamais opaque : on doit voir au travers, comme de l'air qui bouge (mais il doit se voir : Luca, 12/12). */
    public static final float OPACITE_MAX = 0.8f;

    private FiletVentCalcul() {
    }

    /** La probabilite qu'un appel d'animateTick sur un bloc de courant lance un filet. */
    public static double chance(int force) {
        return force >= 3 ? 1.0 : force == 2 ? 0.85 : 0.6;
    }

    /** En blocs par tick. */
    public static double vitesse(int force) {
        return 0.15 + 0.1 * force;
    }

    /** En blocs. */
    public static double longueur(int force) {
        return 1.6 + 0.4 * force;
    }

    /** La longueur d'un filet qui file a `vitesse` blocs par tick : celle de la force qui donne cette vitesse. */
    public static double longueurA(double vitesse) {
        return 1.6 + 4 * (vitesse - 0.15);
    }

    /** Fondu d'entree sur les 20 premiers % de la vie, plein jusqu'a 60 %, puis fondu de sortie. */
    public static float opacite(float age, int vie) {
        float t = age / vie;
        if (t <= 0 || t >= 1) {
            return 0;
        }
        if (t < 0.2f) {
            return OPACITE_MAX * t / 0.2f;
        }
        if (t > 0.6f) {
            return OPACITE_MAX * (1 - t) / 0.4f;
        }
        return OPACITE_MAX;
    }

    /** Le decalage de cote, en blocs : une ondulation lente, differente d'un filet a l'autre (phase). */
    public static float ecart(float age, float phase) {
        return 0.15f * (float) Math.sin(age * 0.35f + phase);
    }
}
