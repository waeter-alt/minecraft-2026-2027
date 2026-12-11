// [claude-build] Les reglages de l'anguille des conduites (Anguille), sans Minecraft : testes dans AnguilleTest.
package fr.atelier.grappin;

public final class AnguilleLogique {
    private AnguilleLogique() {
    }

    public static final double VIE = 14.0;
    public static final double DEGATS = 5.0;
    /** Apres une morsure, elle file se cacher deux secondes avant de revenir. */
    public static final int REPLI_TICKS = 40;
    /** Sa vitesse de nage : celle d'un gardien (0.5) ; Nage pousse de 0.1 x la vitesse par tick, l'eau freine a 0.9. */
    public static final double VITESSE = 0.55;
}
