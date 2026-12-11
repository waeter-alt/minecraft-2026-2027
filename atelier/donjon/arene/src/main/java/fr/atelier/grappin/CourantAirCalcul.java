// [claude-build] Calculs purs des courants d'air (sans classe Minecraft), pour pouvoir les tester en JUnit : on y verse chaque bloc de
// courant que touche le joueur (sens et force), puis on demande la vitesse verticale d'une paravoile et la poussee de travers.
package fr.atelier.grappin;

public final class CourantAirCalcul {
    /** La force la plus haute rencontree dans chaque sens (0 : aucun courant de ce sens). */
    private int monte, rabat, plusX, moinsX, plusZ, moinsZ;

    /** Un bloc de courant touche : sens (un seul des trois pas vaut -1 ou 1) et force de 1 a 3. */
    public void ajouter(int dx, int dy, int dz, int force) {
        if (dy > 0) {
            monte = Math.max(monte, force);
        } else if (dy < 0) {
            rabat = Math.max(rabat, force);
        } else if (dx > 0) {
            plusX = Math.max(plusX, force);
        } else if (dx < 0) {
            moinsX = Math.max(moinsX, force);
        } else if (dz > 0) {
            plusZ = Math.max(plusZ, force);
        } else if (dz < 0) {
            moinsZ = Math.max(moinsZ, force);
        }
    }

    /** Part de la vitesse reglee que donne une force : la force 2 la donne telle quelle, chaque cran ajoute ou retire `pas`. */
    private static double facteur(int force, double pas) {
        return force == 0 ? 0 : 1 + (force - 2) * pas;
    }

    /** Un courant ascendant ou descendant touche le joueur. */
    public boolean vertical() {
        return monte > 0 || rabat > 0;
    }

    /**
     * Vitesse verticale que vise une paravoile ouverte (blocs par tick, vers le haut) : `sansCourant` hors de tout courant vertical ;
     * sinon le rabattant, qui l'emporte sur la montee.
     */
    public double vitesseVerticale(double sansCourant, double montee, double rabattant, double pas) {
        if (rabat > 0) {
            return -rabattant * facteur(rabat, pas);
        }
        return monte > 0 ? montee * facteur(monte, pas) : sansCourant;
    }

    /**
     * Part de la vitesse de vol que garde la paravoile en avant : `sansCourant` d'ordinaire ; dans un courant qui monte (aucun rabattant)
     * et sans toucher Avancer (`avant` <= 0), seule la part `retenue` en reste : on monte au-dessus de sa place au lieu de traverser le courant.
     * Les pas de cote ne passent pas par ici.
     */
    public double poussee(double sansCourant, double avant, double retenue) {
        return monte > 0 && rabat == 0 && avant <= 0 ? sansCourant * retenue : sansCourant;
    }

    /** Poussee horizontale {x, z} des courants de travers, a la vitesse reglee `vitesse` : deux courants opposes s'annulent. */
    public double[] travers(double vitesse, double pas) {
        return new double[] {vitesse * (facteur(plusX, pas) - facteur(moinsX, pas)), vitesse * (facteur(plusZ, pas) - facteur(moinsZ, pas))};
    }
}
