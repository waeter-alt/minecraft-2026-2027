// [claude-build] Les regles des courants d'eau, sans Minecraft (testables) : qui un courant pousse, et de combien le pertuis de la Tour
// des Souffles ramene un nageur.
package fr.atelier.grappin;

public final class CourantEauCalcul {
    /** Au-dela, en un tick, ce n'est plus de la nage (une teleportation) : on ne le rend pas. */
    private static final double AVANCE_MAX = 3.0;

    private CourantEauCalcul() {
    }

    /** A la Station, seul qui flotte (de l'eau sous les pieds) est pousse ; au pertuis de la Tour, tout le monde sauf qui est leste. */
    public static boolean pousse(boolean pertuis, boolean leste, boolean eauSousLesPieds) {
        return pertuis ? !leste : eauSousLesPieds;
    }

    /** Le recul du pertuis, en blocs : sa vitesse, plus tout ce qui vient d'etre gagne contre lui (`avance` negative = a contre-courant). */
    public static double recul(double avance, double vitesse) {
        return vitesse + Math.min(AVANCE_MAX, Math.max(0, -avance));
    }
}
