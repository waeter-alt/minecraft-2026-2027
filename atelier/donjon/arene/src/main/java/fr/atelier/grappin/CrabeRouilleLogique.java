// [claude-build] Les reglages du crabe de rouille (CrabeRouille), sans Minecraft : testes dans CrabeRouilleTest.
package fr.atelier.grappin;

public final class CrabeRouilleLogique {
    private CrabeRouilleLogique() {
    }

    public static final double VIE = 30.0;
    public static final double DEGATS = 6.0;
    /** Le recul de la pince : net (il pousse vers les trous des passerelles) mais pas une ejection. */
    public static final double RECUL = 1.0;

    /** Les degats recus selon d'ou vient le coup ; `cos` = cosinus entre son regard et la direction de l'attaquant (1 : droit devant, -1 : dans le dos). */
    public static double facteur(double cos) {
        if (cos > 0.3) {
            return 0.5;
        }
        return cos < -0.3 ? 1.5 : 1.0;
    }
}
