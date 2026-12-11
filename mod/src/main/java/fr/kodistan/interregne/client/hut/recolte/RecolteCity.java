package fr.kodistan.interregne.client.hut.recolte;

/**
 * The imperial city far away, as the mock-up's {@code imperialCity(t)} draws it: a silhouette veiled by the haze (its
 * colours pulled toward the sky's), crenellated ramparts, round towers with red conical roofs, a gate between two
 * towers, the red roofs of the houses up the slope, the cathedral and its spire, the palace at the top of the hill, and
 * the Empire's banners (deep red and gold, hazed) fluttering.
 */
final class RecolteCity
{
    private static final int STONE = 0xFFC6CCD4;
    private static final int STONE2 = 0xFFB2BAC6;
    private static final int DARK = 0xFF9BA6B6;
    private static final int ROOF = 0xFFC48A84;
    private static final int ROOF2 = 0xFFB17872;
    private static final int WIN = 0xFF8F9BB0;
    private static final int HILL2 = 0xFF86A97A;
    private static final int RED = 0xFFB0606C;
    private static final int GOLD = 0xFFE2C68E;
    private static final int PALE = 0xFFD2D0C8;
    private static final int PORTCULLIS = 0xFF7E889A;
    private static final int CLOCK = 0xFFE8E4D6;
    private static final int FOG = 0xA9C6D8;

    private static final int[][] HOUSES = {{176, 122}, {184, 119}, {193, 117}, {204, 114}, {214, 113}, {244, 112}, {256, 113}, {266, 115}, {277, 118}, {287, 121},
      {297, 124}};
    private static final double[][] WALL_TOWERS = {{156, 0.4}, {196, 1.9}, {282, 2.7}, {318, 3.5}};

    private RecolteCity()
    {
    }

    static void draw(final Canvas c, final double t)
    {
        // The far hill that carries the city
        c.under(Canvas.join(Canvas.bezier(120, 150, 160, 118, 200, 112, 235, 110, 12), Canvas.bezier(235, 110, 275, 108, 310, 120, 345, 150, 12)), 150, HILL2);

        // Houses behind the walls, stepped up the slope
        for (int i = 0; i < HOUSES.length; i++)
        {
            final double x = HOUSES[i][0];
            final double y = HOUSES[i][1];
            final double w = 7 + i % 3;
            final double h = 5 + (i % 2) * 2;
            c.rect(x - w / 2, y - h, w, h, i % 2 == 1 ? STONE : PALE);
            c.tri(x - w / 2 - 1, y - h, x, y - h - 5 - (i % 2) * 2, x + w / 2 + 1, y - h, i % 4 == 3 ? DARK : ROOF);
            c.rect(x - 1, y - h + 2, 1, 1.5, WIN);
        }

        // Cathedral: nave, clock tower and spire
        c.rect(186, 103, 16, 12, STONE);
        c.rect(196, 103, 6, 12, STONE2);
        c.tri(185, 103, 194, 97, 203, 103, ROOF2);
        c.rect(180, 84, 7, 31, STONE);
        c.rect(185, 84, 2, 31, STONE2);
        disc(c, 183.5, 90, 1.8, CLOCK);
        c.rect(183.2, 88.8, 0.5, 1.4, DARK);
        c.tri(179.5, 84, 183.5, 66, 187.5, 84, DARK);
        c.rect(183.2, 63, 0.6, 3, DARK);
        c.rect(182.3, 64, 2.4, 0.6, DARK);

        // Palace at the top of the hill: square keep and its turrets
        c.rect(222, 86, 26, 26, STONE);
        c.rect(240, 86, 8, 26, STONE2);
        for (int k = 0; k < 6; k++)
        {
            c.rect(222 + k * 4.4, 84, 2.6, 2, STONE);
        }
        for (int k = 0; k < 3; k++)
        {
            c.rect(226 + k * 7, 92, 2, 3.5, WIN);
            c.rect(226 + k * 7, 101, 2, 3.5, WIN);
        }
        tower(c, 235, 86, 9, 10, 13, true, true, t, 0);
        tower(c, 221, 92, 6, 8, 9, true, false, t, 1.3);
        tower(c, 249, 92, 6, 8, 9, true, false, t, 2.1);
        // The Empire's long banner down the palace front
        final double sway = Math.sin(t * 2) * 0.4;
        c.rect(233.5 + sway, 96, 3, 11, RED);
        c.rect(234.4 + sway, 99, 1.2, 1.2, GOLD);
        c.rect(233.5 + sway, 107, 3, 1, GOLD);

        // Crenellated ramparts
        c.rect(150, 124, 175, 14, STONE);
        c.rect(150, 134, 175, 4, STONE2);
        for (int x = 150; x < 325; x += 4)
        {
            c.rect(x, 122, 2.4, 2, STONE);
        }
        // Round towers along the walls
        for (final double[] wt : WALL_TOWERS)
        {
            tower(c, wt[0], 138, 9, 22, 11, true, false, t, wt[1]);
        }
        // Gate: two round towers, pointed arch, portcullis, banners
        tower(c, 232, 138, 10, 26, 12, true, false, t, 0.8);
        tower(c, 252, 138, 10, 26, 12, true, false, t, 1.6);
        c.rect(237, 120, 10, 18, STONE);
        final double[] arch = new double[2 * 13];
        for (int i = 0; i <= 12; i++)
        {
            final double u = i / 12.0;
            arch[2 * i] = (1 - u) * (1 - u) * 239 + 2 * (1 - u) * u * 242 + u * u * 245;
            arch[2 * i + 1] = (1 - u) * (1 - u) * 130 + 2 * (1 - u) * u * 124 + u * u * 130;
        }
        c.under(arch, 138, DARK);
        c.rect(240.5, 129, 3, 0.5, PORTCULLIS);
        c.rect(240.5, 132, 3, 0.5, PORTCULLIS);
        c.rect(229.5, 124, 2, 7, RED);
        c.rect(252.5, 124, 2, 7, RED);
        c.rect(229.5, 124, 2, 1, GOLD);
        c.rect(252.5, 124, 2, 1, GOLD);

        // A veil of haze that pushes it all far away
        c.gradient(140, 60, 200, 90, Canvas.rgba(FOG, 0), Canvas.rgba(FOG, 0.45));
    }

    /**
     * A round tower: its wall with a shaded right side, crenels, a window, a red conical roof, and a pennant on top.
     */
    private static void tower(final Canvas c, final double x, final double base, final double w, final double h, final double roofH, final boolean flag,
      final boolean big, final double t, final double phase)
    {
        c.rect(x - w / 2, base - h, w, h, STONE);
        c.rect(x + w / 2 - w * 0.3, base - h, w * 0.3, h, STONE2);
        for (int k = 0; k < 3; k++)
        {
            c.rect(x - w / 2 + k * (w / 3) + 0.5, base - h - 1.5, w / 3 - 1.5, 1.5, STONE);
        }
        c.rect(x - 0.6, base - h * 0.6, 1.2, 2.2, WIN);
        c.tri(x - w / 2 - 1.2, base - h, x, base - h - roofH, x + w / 2 + 1.2, base - h, ROOF);
        c.tri(x, base - h - roofH, x + w / 2 + 1.2, base - h, x + w * 0.15, base - h, ROOF2);
        if (flag)
        {
            pennant(c, x, base - h - roofH, t, phase, big);
        }
    }

    /**
     * A pennant of the Empire on its pole, waving: the further from the pole, the more it moves.
     */
    private static void pennant(final Canvas c, final double x, final double top, final double t, final double phase, final boolean big)
    {
        final double length = big ? 9 : 6;
        final double height = big ? 4 : 2.4;
        final double pole = big ? 6 : 4;
        c.rect(x - 0.3, top - pole, 0.6, pole, DARK);
        final double y0 = top - pole;
        final double[] upper = new double[14];
        final double[] lower = new double[14];
        for (int k = 0; k <= 6; k++)
        {
            final double u = k / 6.0;
            final double wave = Math.sin(t * 4 + phase + u * 3) * u * 1.2;
            upper[2 * k] = x + u * length;
            upper[2 * k + 1] = y0 + wave + u * height * 0.15;
            lower[2 * k] = x + u * length;
            lower[2 * k + 1] = y0 + height * (1 - u * 0.45) + wave;
        }
        c.band(upper, lower, RED);
        if (big)
        {
            c.rect(x + 2.5, y0 + 1.2 + Math.sin(t * 4 + phase + 1) * 0.4, 1.6, 1.6, GOLD);
        }
    }

    private static void disc(final Canvas c, final double cx, final double cy, final double r, final int argb)
    {
        final double[] xy = new double[24];
        for (int k = 0; k < 12; k++)
        {
            final double a = k * Math.PI / 6;
            xy[2 * k] = cx + Math.cos(a) * r;
            xy[2 * k + 1] = cy + Math.sin(a) * r;
        }
        c.fan(cx, cy, xy, argb);
    }
}
