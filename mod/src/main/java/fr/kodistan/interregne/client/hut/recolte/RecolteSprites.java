package fr.kodistan.interregne.client.hut.recolte;

/**
 * The mock-up's sprites, shape for shape and colour for colour (mod/docs/maquette-caisses.html): the five resources
 * (about 10 units, centred), the player's open crate seen from the front, the single heap that swells, and the stars of
 * the sparks. Drawn on a {@link Canvas} in the mock-up's units.
 */
final class RecolteSprites
{
    private static final int BARB = 0xE6F0D678;
    private static final int[] RAYS = {0xFFFFF6C0, 0xFFFFE680};

    private RecolteSprites()
    {
    }

    /**
     * The mock-up's hash: a fixed pseudo-random 0..1 per (i, k), so the heap's lattice never shuffles.
     */
    static double hash(final double i, final double k)
    {
        final double v = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453;
        return v - Math.floor(v);
    }

    /**
     * A resource at (x, y), turned by {@code rot} radians, at {@code s} times its size.
     */
    static void item(final Canvas c, final RecolteSkins.Kind kind, final double x, final double y, final double rot, final double s)
    {
        c.push();
        c.translate(x, y);
        c.rotate(rot);
        c.scale(s, s);
        switch (kind)
        {
            case LOG ->
            {
                c.rect(-6, -3, 12, 6, 0xFF6B4A2B);
                c.rect(-6, -3, 12, 1, 0xFF8A6236);
                c.rect(4, -3, 2, 6, 0xFFC9A46A);
                c.rect(5, -1, 1, 2, 0xFF8A6A3A);
            }
            case BRICK ->
            {
                c.rect(-6, -3, 12, 6, 0xFFA33F2A);
                c.rect(-6, -3, 12, 1, 0xFFCF5A3C);
                c.rect(-1, -3, 1, 3, 0xFF6E2A1C);
                c.rect(-6, 0, 12, 1, 0xFF6E2A1C);
                c.rect(3, 0, 1, 3, 0xFF6E2A1C);
            }
            case WHEAT -> wheatStalk(c);
            case STONE ->
            {
                c.rect(-5, -4, 10, 8, 0xFF7D7D7D);
                c.rect(-5, -4, 10, 1, 0xFFA5A5A5);
                c.rect(-2, -1, 3, 2, 0xFF9A9A9A);
                c.rect(-5, 3, 10, 1, 0xFF5C5C5C);
            }
            case ORE ->
            {
                c.rect(-5, -4, 10, 8, 0xFF6D6D6D);
                c.rect(-5, -4, 10, 1, 0xFF8F8F8F);
                c.rect(-3, -2, 2, 2, 0xFFE6C84A);
                c.rect(1, 0, 2, 2, 0xFF3FA7C9);
                c.rect(2, -3, 2, 1, 0xFFD07A4A);
                c.rect(-2, 2, 2, 1, 0xFF3FA7C9);
            }
        }
        c.pop();
    }

    /**
     * A wheat stalk: stem, leaf, an ear of alternating grains with their barbs (about 9 × 17, centred).
     */
    private static void wheatStalk(final Canvas c)
    {
        c.rect(0, 1, 1, 4, 0xFFC2A948);
        c.rect(1, 1, 0.5, 4, 0xFF9C8530);
        c.rect(-0.5, 5, 1, 4, 0xFFB39C3E);
        c.rect(0.5, 5, 0.5, 4, 0xFF8D7A2C);
        c.rect(-0.5, 4, 1.5, 0.7, 0xFF8D7A2C);
        c.rect(-1.5, 3.5, 1, 1, 0xFFA9B348);
        c.rect(-2.5, 2.5, 1, 1, 0xFFA9B348);
        c.rect(-3.5, 2, 1, 1, 0xFFC0C45A);
        c.rect(-2.5, 3.5, 1, 1, 0xFF7F8A34);
        c.rect(0, -7, 1, 8, 0xFFCAA23A);
        final double[][] rows = {{1, -1.5, 2}, {0, -2.5, 2}, {1, -3.5, 1.8}, {0, -4.5, 1.8}, {1, -5.5, 1.6}, {0, -6.5, 1.5}};
        for (int i = 0; i < rows.length; i++)
        {
            final boolean side = rows[i][0] != 0;
            final double y = rows[i][1];
            final double s = rows[i][2];
            final double x = side ? 0.6 : -s + 0.4;
            c.rect(x, y - s / 2, s, s, 0xFFD9AC3C);
            c.rect(x + (side ? 0 : s * 0.4), y - s / 2, s * 0.6, s * 0.5, 0xFFF5D977);
            c.rect(x + (side ? s * 0.5 : 0), y + s * 0.2, s * 0.5, s * 0.3, 0xFFB07F26);
            final double dir = side ? 1 : -1;
            final double bx = side ? x + s * 0.7 : x + s * 0.3;
            final double by = y - s / 2 + 0.2;
            c.line(bx, by, bx + dir * (1.4 + i * 0.1), by - 3.2, 0.35, BARB);
        }
        c.rect(-0.1, -8.5, 1.2, 1.3, 0xFFF0CF62);
        c.line(0.5, -8.5, 0.4, -11.5, 0.35, BARB);
        c.line(0.3, -8.4, -0.8, -11, 0.35, BARB);
        c.line(0.7, -8.4, 1.8, -11, 0.35, BARB);
    }

    /**
     * The player's crate, open, centred on {@code cx}, squashed by a catch; returns its top.
     */
    static double box(final Canvas c, final double cx, final RecolteSkins.Skin sk, final double squash)
    {
        final double w = RecolteGame.BOX_W * (1 + squash * 0.12);
        final double h = RecolteGame.BOX_H * (1 - squash * 0.15);
        final double x = cx - w / 2;
        final double y = RecolteGame.BOX_Y - h;
        c.rect(x + 2, RecolteGame.BOX_Y, w - 4, 3, 0x59000000);
        c.rect(x, y, w, h, sk.wood()[0]);
        for (int i = 5; i < h; i += 5)
        {
            c.rect(x, y + i, w, 1, sk.wood()[2]);
        }
        c.rect(x, y, 3, h, sk.wood()[1]);
        c.rect(x + w - 3, y, 3, h, sk.wood()[1]);
        c.rect(x, y + h - 3, w, 3, sk.wood()[1]);
        c.rect(x, y, w, 3, sk.wood()[1]);
        if (sk.corners())
        {
            final double[][] corners = {{0, 0}, {w - 5, 0}, {0, h - 5}, {w - 5, h - 5}};
            for (final double[] k : corners)
            {
                c.rect(x + k[0], y + k[1], 5, 5, sk.band());
            }
        }
        else if (sk.rope())
        {
            c.rect(x + w / 3, y, 2, h, 0xFFC9B070);
            c.rect(x + 2 * w / 3, y, 2, h, 0xFFC9B070);
        }
        else
        {
            c.rect(x, y + 7, w, 2, sk.band());
        }
        c.rect(cx - 4, y + h / 2, 8, 6, sk.stamp());
        c.rect(cx - 2, y + h / 2 + 2, 4, 2, 0x59FFFFFF);
        return y;
    }

    /**
     * The heap's outline: one hill {@code h} high and {@code wb} wide, its base on y = 0 (the mock-up's two Béziers).
     */
    private static double[] heapShape(final double h, final double wb)
    {
        final double[] left = Canvas.bezier(-wb / 2, 0, -wb / 2, -h * 0.55, -wb * 0.22, -h, 0, -h, 12);
        final double[] right = Canvas.bezier(0, -h, wb * 0.22, -h, wb / 2, -h * 0.55, wb / 2, 0, 12);
        return Canvas.join(left, right);
    }

    /**
     * The single heap on the crate's rim: golden rays behind it once BONUS MAX is reached ({@code glow}), its mass in
     * two tones, the resources set on it in a fixed lattice that grows with it, and a twinkle on top.
     */
    static void heap(final Canvas c, final RecolteSkins.Skin sk, final double cx, final double rimY, final double h, final double squash, final double t,
      final double glow)
    {
        if (h < 0.5)
        {
            return;
        }
        final double wb = Math.max(RecolteGame.BOX_W - 6, h * 1.55);
        c.push();
        c.translate(cx, rimY + 2);
        c.scale(1 + squash * 0.10, 1 - squash * 0.12);
        if (glow > 0)
        {
            final double before = c.alpha();
            c.alpha(before * 0.35 * glow);
            for (int k = 0; k < 10; k++)
            {
                final double a = t * 0.6 + k * Math.PI / 5;
                final double oy = -h * 0.55;
                c.tri(0, oy, Math.cos(a) * 220, oy + Math.sin(a) * 220, Math.cos(a + 0.18) * 220, oy + Math.sin(a + 0.18) * 220, RAYS[k % 2 == 0 ? 0 : 1]);
            }
            c.alpha(before);
        }
        c.under(heapShape(h, wb), 0, sk.heap()[0]);
        c.under(heapShape(h * 0.92, wb * 0.9), 0, sk.heap()[1]);

        final int rowsCount = 6;
        final double s = Math.max(0.55, h / rowsCount / 5.2);
        for (int j = rowsCount - 1; j >= 0; j--)
        {
            final double v = (j + 0.45) / rowsCount;
            final double half = wb / 2 * Math.pow(1 - Math.pow(v, 1.8), 0.55);
            final int cols = Math.max(1, (int) Math.round(7 * Math.pow(1 - v, 0.6)));
            for (int col = 0; col < cols; col++)
            {
                final int id = j * 11 + col;
                final double u = cols == 1 ? 0 : (col / (double) (cols - 1)) * 2 - 1;
                final double x = u * half * 0.82 + (hash(id, 1) - 0.5) * s * 4;
                final double y = -v * h + (hash(id, 2) - 0.5) * s * 3;
                item(c, sk.item(), x, y, (hash(id, 3) - 0.5) * 1.1, s);
            }
        }
        final double tw = (Math.sin(t * 5) + 1) / 2;
        final double before = c.alpha();
        c.alpha(before * (0.5 + tw * 0.5));
        star(c, wb * 0.12, -h * 0.85, 1.5 + tw * 1.5, 0xFFFFFBE0);
        c.alpha(before);
        c.pop();
    }

    /**
     * A four-pointed star of radius r (the mock-up's sparkle).
     */
    static void star(final Canvas c, final double x, final double y, final double r, final int argb)
    {
        final double[] xy = new double[16];
        for (int k = 0; k < 8; k++)
        {
            final double a = k * Math.PI / 4;
            final double rr = k % 2 == 1 ? r * 0.35 : r;
            xy[2 * k] = x + Math.cos(a) * rr;
            xy[2 * k + 1] = y + Math.sin(a) * rr;
        }
        c.fan(x, y, xy, argb);
    }
}
