// [claude-build] Le deroule de la trouvaille (TrouvailleLogiqueTest), sans Minecraft : a quel tick le couvercle s'ouvre, le joueur leve l'objet,
// et la scene se termine. Une trouvaille dure un peu moins de cinq secondes, comme dans les jeux qui l'ont inspiree.
package fr.atelier.grappin;

public final class TrouvailleLogique {
    /** Le couvercle se souleve (le joueur s'est arrete devant le coffre, la vue est passee derriere lui). */
    public static final int OUVERTURE = 10;
    /** Le joueur se retourne vers la camera et leve l'objet au-dessus de sa tete ; la fanfare joue. */
    public static final int LEVER = 45;
    /** L'objet part dans l'inventaire, le joueur est rendu. */
    public static final int FIN = 100;

    public enum Etape { APPROCHE, OUVERTURE, LEVER, FIN }

    private TrouvailleLogique() {
    }

    public static Etape etape(int tick) {
        if (tick >= FIN) {
            return Etape.FIN;
        }
        if (tick >= LEVER) {
            return Etape.LEVER;
        }
        return tick >= OUVERTURE ? Etape.OUVERTURE : Etape.APPROCHE;
    }

    /** Hauteur de la lumiere qui sort du coffre (en blocs au-dessus du couvercle) : elle monte pendant l'ouverture, puis reste. */
    public static double hauteurLumiere(int tick) {
        if (tick < OUVERTURE) {
            return 0;
        }
        return Math.min(2.5, (tick - OUVERTURE) * 2.5 / (LEVER - OUVERTURE));
    }

    /** Le lacet du joueur quand il leve l'objet : dos au coffre, face a la camera. */
    public static float dosAuCoffre(float lacetVersCoffre) {
        float l = lacetVersCoffre + 180.0F;
        return l >= 180.0F ? l - 360.0F : l;
    }
}
