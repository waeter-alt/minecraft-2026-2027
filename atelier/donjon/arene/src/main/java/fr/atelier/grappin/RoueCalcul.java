// [claude-build] La duree de rotation d'une roue a aubes lancee par le tourbillon, sans Minecraft (testable).
package fr.atelier.grappin;

public final class RoueCalcul {
    /** Secondes pendant lesquelles une roue tourne apres un tourbillon. */
    public static final int DUREE = 25;
    /** Ticks entre deux images de la roue (un diviseur de 20 : une seule image par seconde decompte). */
    public static final int PERIODE = 4;

    private RoueCalcul() {
    }

    public static boolean tourne(int elan, boolean fixee) {
        return fixee || elan > 0;
    }

    /** L'elan (secondes) qui reste apres l'image du temps de jeu `temps` ; une roue fixee ne decompte plus. */
    public static int apres(int elan, boolean fixee, long temps) {
        return fixee || elan == 0 || Math.floorMod(temps, 20L) >= PERIODE ? elan : elan - 1;
    }
}
