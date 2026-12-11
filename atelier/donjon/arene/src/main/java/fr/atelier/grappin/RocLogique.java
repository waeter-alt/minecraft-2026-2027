// [claude-build] Les decisions chiffrees du combat du Roc des Souffles, sans aucune dependance a Minecraft pour pouvoir etre testees
// (RocLogiqueTest). Un mat = le centre de son ancrage {x + 0.5, y du bloc, z + 0.5} ; sa hune se foule a y - 2.
package fr.atelier.grappin;

public final class RocLogique {
    public enum Attaque { PIQUE, RAFALE, PLUMES, TROMBE }

    public static final int TETE = 0, AILE_G_INT = 1, AILE_G_EXT = 2, AILE_D_INT = 3, AILE_D_EXT = 4, QUEUE = 5;

    private static final double[] POIDS = {0.35, 0.25, 0.20, 0.20};      // dans l'ordre de Attaque
    private static final double RECUL_PERCHOIR = 1.5;      // le corps, de l'autre cote de l'axe du mat
    private static final double ARRIVEE_GRAPPIN = 1.2;     // Reglages.ARRIVEE par defaut : le grappin s'arrete a cette distance de l'ancrage
    private static final double HAUTEUR_HUNE = 2.0;        // le dessus de la hune, sous l'ancrage

    // {lateral (+ = sa gauche), bas de la piece au-dessus de ses pieds, vers l'avant, largeur, hauteur} : ailes depliees, puis repliees
    private static final double[][] DEPLIEES = {
            {0, 1.0, 3.6, 1.8, 1.8},                // tete
            {3.75, 1.4, -0.3, 3.5, 1.0},            // aile gauche, du corps au poignet
            {7.25, 1.6, -0.6, 3.5, 1.0},            // aile gauche, la main et ses grandes plumes (bout a 9 blocs)
            {-3.75, 1.4, -0.3, 3.5, 1.0},
            {-7.25, 1.6, -0.6, 3.5, 1.0},
            {0, 1.0, -4.0, 2.5, 0.8}};              // queue
    private static final double[][] REPLIEES = {
            {0, 1.0, 3.6, 1.8, 1.8},
            {2.0, 1.2, -0.5, 1.5, 1.5},
            {2.0, 1.2, -2.0, 1.5, 1.5},
            {-2.0, 1.2, -0.5, 1.5, 1.5},
            {-2.0, 1.2, -2.0, 1.5, 1.5},
            {0, 1.0, -4.0, 2.5, 0.8}};

    private RocLogique() {
    }

    /**
     * L'attaque suivante pour u dans [0, 1[ (poids 0,35 / 0,25 / 0,20 / 0,20). Jamais deux rafales ni deux trombes de suite : la precedente
     * sort alors du tirage, les autres gardent leurs proportions.
     */
    public static Attaque attaque(double u, Attaque precedente) {
        Attaque exclue = precedente == Attaque.RAFALE || precedente == Attaque.TROMBE ? precedente : null;
        double total = 0;
        for (Attaque a : Attaque.values()) {
            total += a == exclue ? 0 : POIDS[a.ordinal()];
        }
        double cumul = 0;
        Attaque derniere = Attaque.PIQUE;
        for (Attaque a : Attaque.values()) {
            if (a == exclue) {
                continue;
            }
            cumul += POIDS[a.ordinal()] / total;
            derniere = a;
            if (u < cumul) {
                return a;
            }
        }
        return derniere;
    }

    /** Il va reprendre son souffle sur un mat : a 5 attaques, ou a 4 une fois sur deux. */
    public static boolean souffle(int attaquesDepuisSouffle, double u) {
        return attaquesDepuisSouffle >= 5 || (attaquesDepuisSouffle >= 4 && u < 0.5);
    }

    /** L'indice du mat le plus loin (a l'horizontale) du point (x, z). */
    public static int matLePlusLoin(double[][] mats, double x, double z) {
        int loin = 0;
        for (int i = 1; i < mats.length; i++) {
            if (Math.hypot(mats[i][0] - x, mats[i][2] - z) > Math.hypot(mats[loin][0] - x, mats[loin][2] - z)) {
                loin = i;
            }
        }
        return loin;
    }

    /** {x, z} unitaire de l'axe du mat vers (x, z) ; +x si le point est sur l'axe. */
    private static double[] versLe(double[] mat, double x, double z) {
        double dx = x - mat[0], dz = z - mat[2], d = Math.hypot(dx, dz);
        return d < 1e-6 ? new double[] {1, 0} : new double[] {dx / d, dz / d};
    }

    /** Ou il se pose sur la hune (ses pieds) : a 1,5 bloc de l'axe, du cote oppose a (depuisX, depuisZ), d'ou viendra le grappin. */
    public static double[] perchoir(double[] mat, double depuisX, double depuisZ) {
        double[] u = versLe(mat, depuisX, depuisZ);
        return new double[] {mat[0] - RECUL_PERCHOIR * u[0], mat[1] - HAUTEUR_HUNE, mat[2] - RECUL_PERCHOIR * u[1]};
    }

    /** Ou le grappin tire depuis (depuisX, depuisZ) depose le joueur (ses pieds) : il s'arrete pres de l'ancrage, puis tombe sur la hune. */
    public static double[] arrivee(double[] mat, double depuisX, double depuisZ) {
        double[] u = versLe(mat, depuisX, depuisZ);
        return new double[] {mat[0] + ARRIVEE_GRAPPIN * u[0], mat[1] - HAUTEUR_HUNE, mat[2] + ARRIVEE_GRAPPIN * u[1]};
    }

    /** Distance du point p a une boite de `largeur` x `hauteur` posee sur `centre` (ses pieds) ; 0 dedans. */
    public static double distanceBoite(double[] p, double[] centre, double largeur, double hauteur) {
        double dx = Math.max(Math.abs(p[0] - centre[0]) - largeur / 2, 0);
        double dz = Math.max(Math.abs(p[2] - centre[2]) - largeur / 2, 0);
        double dy = p[1] < centre[1] ? centre[1] - p[1] : Math.max(p[1] - (centre[1] + hauteur), 0);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Les six pieces de collision {dx, dy, dz, largeur, hauteur} par rapport a ses pieds, tournees selon son lacet comme Minecraft
     * (lacet 0 : il regarde vers +z, sa gauche est +x). Ordre : TETE, AILE_G_INT, AILE_G_EXT, AILE_D_INT, AILE_D_EXT, QUEUE.
     */
    public static double[][] piecesDecalees(float lacetDegres, boolean replie) {
        double a = Math.toRadians(lacetDegres), c = Math.cos(a), s = Math.sin(a);
        double[][] base = replie ? REPLIEES : DEPLIEES;
        double[][] sortie = new double[base.length][];
        for (int i = 0; i < base.length; i++) {
            double lx = base[i][0], lz = base[i][2];
            sortie[i] = new double[] {lx * c - lz * s, base[i][1], lx * s + lz * c, base[i][3], base[i][4]};
        }
        return sortie;
    }

    /** Le rayon de son ombre au sol pendant l'annonce du pique : de 1 a 3 blocs. */
    public static double rayonOmbre(int tick, int annonce) {
        return annonce <= 0 ? 3 : 1 + 2 * Math.min(1.0, tick / (double) annonce);
    }
}
