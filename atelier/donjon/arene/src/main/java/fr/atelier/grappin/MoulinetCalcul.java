// [claude-build] Le mouvement d'un moulinet de la chambre des rotors (RotorVentRendu), sans Minecraft pour pouvoir le tester : il prend le vent
// en douceur, tourne au gre de rafales lentes propres a chacun, et quand le souffle s'en va il finit sur sa lancee au lieu de s'arreter net.
package fr.atelier.grappin;

public final class MoulinetCalcul {
    /** Degres par tick a plein vent : un peu plus d'un tour par seconde. */
    public static final float VITESSE = 16F;
    /** Par tick, la part de l'ecart a la vitesse du vent que le moulinet rattrape : environ une seconde et demie pour la prendre. */
    private static final float PRISE = 0.045F;
    /** Sans vent : le frottement de l'axe (une part de la vitesse) et un freinage constant, qui l'arrete en trois secondes environ. */
    private static final float FROTTEMENT = 0.035F;
    private static final float FREIN = 0.15F;

    public float angle;
    /** L'angle parcouru depuis le debut, sans le ramener a un tour (pour les tests). */
    public float angleTotal;
    public float vitesse;
    private final float phase;
    private float dernierTemps = Float.NaN;

    /** `graine` : la position du bloc, pour que deux moulinets voisins n'aient pas les memes rafales. */
    public MoulinetCalcul(long graine) {
        phase = (float) (((graine * 0x9E3779B97F4A7C15L) >>> 40) % 6283) / 1000F;
    }

    /** Appele a chaque image ; t en ticks (partiel compris). */
    public void avancer(float t, boolean vent) {
        if (Float.isNaN(dernierTemps)) {                     // on le decouvre : s'il est au vent, il tourne deja
            dernierTemps = t;
            vitesse = vent ? rafale(t) : 0;
            return;
        }
        float dt = Math.max(0, Math.min(5, t - dernierTemps));
        dernierTemps = t;
        if (vent) {
            vitesse += (rafale(t) - vitesse) * (1 - (float) Math.pow(1 - PRISE, dt));
        } else {
            vitesse = Math.max(0, vitesse * (float) Math.pow(1 - FROTTEMENT, dt) - FREIN * dt);
        }
        float pas = vitesse * dt;
        angleTotal += pas;
        angle = (angle + pas) % 360;
    }

    /** La vitesse que le vent donne a l'instant t : deux houles lentes, l'une de 7 secondes, l'autre de 2,5. */
    private float rafale(float t) {
        return VITESSE * (1 + 0.16F * (float) Math.sin(t * 0.045F + phase) + 0.07F * (float) Math.sin(t * 0.13F + 2 * phase));
    }
}
