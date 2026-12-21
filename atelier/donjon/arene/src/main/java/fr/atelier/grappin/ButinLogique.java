// [claude-build] Les quatre raretes du butin des coffres vides (Butin), sans Minecraft (ButinLogiqueTest) : leurs chances, leurs couleurs, et le
// tirage de la rarete. Les chances ont ete choisies par Luca le 2026-12-18 (commun 60 %, rare 25 %, epique 12 %, legendaire 3 %).
package fr.atelier.grappin;

import java.util.List;
import java.util.function.IntPredicate;

public final class ButinLogique {
    public enum Rarete {
        COMMUN("commun", 60, 0x4FD14F),
        RARE("rare", 25, 0x3F8CFF),
        EPIQUE("epique", 12, 0xA855F7),
        LEGENDAIRE("legendaire", 3, 0xFFC93C);

        public final String nom;
        public final int chances;          // sur 100
        public final int couleur;          // RGB

        Rarete(String nom, int chances, int couleur) {
            this.nom = nom;
            this.chances = chances;
            this.couleur = couleur;
        }
    }

    public static final List<Rarete> RARETES = List.of(Rarete.values());

    /** La roue (ButinRoueEcran) : la premiere ligne s'arrete apres DUREE secondes, puis une ligne toutes les ECART secondes. */
    public static final float DUREE = 4.5F, ECART = 0.8F;

    private ButinLogique() {
    }

    /** La fin du defilement de la ligne i, en secondes (la 5e : 4,5 + 4 x 0,8 = 7,7 s). */
    public static float arret(int i) {
        return DUREE + ECART * i;
    }

    /** Le tick ou l'objet de la ligne i arrive dans l'inventaire : quand sa ligne s'arrete a l'ecran (Luca, 2026-12-21 : « j'avais l'item
     *  dans l'inventaire avant meme que la cinematique du gacha se termine »). */
    public static int tickLivraison(int i) {
        return Math.round(arret(i) * 20);
    }

    /** La rarete d'un tirage de 0 a 99. */
    public static Rarete rarete(int tirage) {
        int cumul = 0;
        for (Rarete r : RARETES) {
            cumul += r.chances;
            if (tirage < cumul) {
                return r;
            }
        }
        return Rarete.COMMUN;
    }

    /** Si la rarete tiree n'a aucun objet (mods absents), on descend vers la plus proche moins rare, puis on remonte ; null si tout est vide. */
    public static Rarete disponible(Rarete voulue, IntPredicate aDesObjets) {
        for (int i = voulue.ordinal(); i >= 0; i--) {
            if (aDesObjets.test(i)) {
                return RARETES.get(i);
            }
        }
        for (int i = voulue.ordinal() + 1; i < RARETES.size(); i++) {
            if (aDesObjets.test(i)) {
                return RARETES.get(i);
            }
        }
        return null;
    }

    /** Le poids d'un objet dans la roue : la chance de sa rarete partagee entre ses objets (au moins 1). */
    public static int poids(Rarete r, int nombreObjets) {
        return Math.max(1, Math.round(r.chances * 1000.0F / Math.max(1, nombreObjets)));
    }
}
