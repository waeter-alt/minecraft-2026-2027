package fr.kodistan.interregne.terrain;

/**
 * Bruit déterministe par position, sans état ni aléa : le client et le serveur tirent les mêmes valeurs pour les
 * mêmes coordonnées, d'une partie à l'autre. Pur (aucune classe Minecraft).
 */
public final class Bruit
{
    private Bruit()
    {
    }

    /**
     * Une valeur dans [0, 1) par colonne, sans lien avec ses voisines.
     */
    public static float grain(final int x, final int z, final int sel)
    {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ sel * 0x165667B19E3779F9L;
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 40) / (float) (1L << 24);
    }

    /**
     * Une valeur dans [0, 1) qui varie doucement : {@link #grain} aux nœuds d'une grille de {@code pas} blocs,
     * interpolé linéairement entre eux. Entre deux colonnes voisines elle change de {@code 1 / pas} au plus.
     */
    public static float lisse(final int x, final int z, final int pas, final int sel)
    {
        final int p = Math.max(1, pas);
        final int gx = Math.floorDiv(x, p);
        final int gz = Math.floorDiv(z, p);
        final float tx = Math.floorMod(x, p) / (float) p;
        final float tz = Math.floorMod(z, p) / (float) p;
        final float a = grain(gx, gz, sel);
        final float b = grain(gx + 1, gz, sel);
        final float c = grain(gx, gz + 1, sel);
        final float d = grain(gx + 1, gz + 1, sel);
        final float haut = a + (b - a) * tx;
        final float bas = c + (d - c) * tx;
        final float v = haut + (bas - haut) * tz;
        return Math.min(v, Math.nextDown(1f));
    }
}
