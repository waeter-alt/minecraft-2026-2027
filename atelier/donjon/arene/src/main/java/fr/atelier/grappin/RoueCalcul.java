// [claude-build] La duree de rotation d'une roue a aubes lancee par le tourbillon, sans Minecraft (testable).
package fr.atelier.grappin;

public final class RoueCalcul {
    /** Secondes pendant lesquelles une roue tourne apres un tourbillon. */
    public static final int DUREE = 25;
    /** Ticks entre deux images de la roue (un diviseur de 20 : une seule image par seconde decompte). */
    public static final int PERIODE = 4;
    /** Portee du clic droit sur une roue, en blocs : les roues des soufflets sont a pres de 9 blocs du bord de leur bassin. */
    public static final double PORTEE_CLIC = 10.0;

    private RoueCalcul() {
    }

    /** Distance, le long du regard (unitaire), jusqu'a la roue du bloc (x, y, z) telle qu'on la voit : 1,8 de cote et 2 de haut, centree
     *  sur son bloc. -1 si le regard la manque ou si elle est au-dela de la portee. */
    static double viser(double ox, double oy, double oz, double dx, double dy, double dz, int x, int y, int z) {
        double[] oeil = {ox, oy, oz}, regard = {dx, dy, dz}, min = {x - 0.4, y, z - 0.4}, max = {x + 1.4, y + 2, z + 1.4};
        double entree = 0, sortie = PORTEE_CLIC;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(regard[i]) < 1e-9) {
                if (oeil[i] < min[i] || oeil[i] > max[i]) {
                    return -1;
                }
                continue;
            }
            double a = (min[i] - oeil[i]) / regard[i], b = (max[i] - oeil[i]) / regard[i];
            entree = Math.max(entree, Math.min(a, b));
            sortie = Math.min(sortie, Math.max(a, b));
        }
        return entree <= sortie ? entree : -1;
    }

    public static boolean tourne(int elan, boolean fixee) {
        return fixee || elan > 0;
    }

    /** L'elan (secondes) qui reste apres l'image du temps de jeu `temps` ; une roue fixee ne decompte plus. */
    public static int apres(int elan, boolean fixee, long temps) {
        return fixee || elan == 0 || Math.floorMod(temps, 20L) >= PERIODE ? elan : elan - 1;
    }
}
