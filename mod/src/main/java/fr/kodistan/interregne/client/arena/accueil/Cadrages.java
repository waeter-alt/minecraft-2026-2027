package fr.kodistan.interregne.client.arena.accueil;

import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * Where the welcome is filmed in each arena. Every entry was looked for and checked against the blocks of the arena's
 * structure: full ground under the characters and along their walk, nothing between them and the camera, the camera clear
 * of the blocks all along its move. To retouch one: {@code /arene dev accueil <plan> <centièmes>} freezes it.
 * <p>
 * Angles in radians, around the vertical: 0 is east (+x), a quarter turn is south (+z).
 *
 * @param survol   the flyover
 * @param duel     the two fighters
 * @param objectif the objective, filmed at one of its places
 * @param socle    a healing pedestal
 */
public record Cadrages(Survol survol, Duel duel, Objectif objectif, Socle socle)
{
    /** One side's start: angle from the room's own side, and which way it turns. */
    public record Depart(double angle, int sens)
    {
    }

    /** From (rayon0, haut0) to (rayon1, haut1) in ten seconds, looking at the arena's axis at {@code vise}. */
    public record Survol(double rayon0, double rayon1, double haut0, double haut1, double vise, Depart est, Depart sud, Depart ouest, Depart nord)
    {
        public Depart depart(final String cote)
        {
            return switch (cote)
            {
                case "sud" -> sud;
                case "ouest" -> ouest;
                case "nord" -> nord;
                default -> est;
            };
        }
    }

    /** @param angle where the camera stands from the middle of the two */
    public record Duel(Vec3 milieu, double angle)
    {
    }

    /**
     * The character ends beside the middle, never in its beam, and walks towards the camera on a slant: seen from three
     * quarters. The camera slowly turns towards the side they stand on, so they only move further from the beam.
     *
     * @param place    which of the objective's places
     * @param rayon    the circle the film draws, 0 for an objective without one; smaller than in play where walls are near
     * @param angle    where the camera stands from the place, {@code distance} blocks away and {@code haut} above it
     * @param vise     how far above the place it looks
     * @param fov      vertical, in degrees
     * @param avance   where the character stops: this much from the middle towards the camera…
     * @param cote     …and this much to the right of the picture
     * @param marche   where the character comes from
     * @param pas      how many blocks they walk
     */
    public record Objectif(int place, double rayon, double angle, double distance, double haut, double vise, double fov, double avance, double cote,
      double marche, double pas)
    {
        public Vec3 oeil(final Vec3 milieu, final double t)
        {
            final double o = angle + (cote < 0 ? -1 : 1) * 0.1 * (1 - Math.cos(t * 0.2));
            return milieu.add(Math.cos(o) * distance, haut, Math.sin(o) * distance);
        }

        public Vec3 cible(final Vec3 milieu)
        {
            return milieu.add(0, vise, 0);
        }

        /** Where the character stops, at the height of the place. */
        public Vec3 arrivee(final Vec3 milieu)
        {
            return milieu.add(Math.cos(angle) * avance + Math.sin(angle) * cote, 0, Math.sin(angle) * avance - Math.cos(angle) * cote);
        }
    }

    /** A pedestal of the arena file, filmed from {@code angle}; the character comes from {@code marche}. */
    public record Socle(int x, int y, int z, double angle, double marche)
    {
    }

    private static final Map<String, Cadrages> TABLE = Map.of(
      "abysses", new Cadrages(
        new Survol(27, 24, 111, 107, 88, new Depart(-0.45, -1), new Depart(-0.15, -1), new Depart(0.3, 1), new Depart(0.3, 1)),
        new Duel(new Vec3(26.5, 92, -9.5), 4.712), new Objectif(1, 3.5, 3.927, 7, 3.4, 0.4, 62, 1.7, -1.2, 0.185, 2.5), new Socle(12, 92, 26, 5.76, 4.189)),
      "croissant", new Cadrages(
        new Survol(44, 36, 125, 118, 90, new Depart(0.9, 1), new Depart(0, 1), new Depart(0, -1), new Depart(0, -1)),
        new Duel(new Vec3(-1.5, 87, 6.5), 1.571), new Objectif(0, 4, 4.276, 8.5, 3.4, 0.25, 57, 1.7, -1.25, 0.534, 5.25), new Socle(-23, 91, -3, 1.309, 5.236)),
      "feu", new Cadrages(
        new Survol(44, 36, 132, 125, 90, new Depart(0.75, 1), new Depart(0, -1), new Depart(0.9, 1), new Depart(0.3, -1)),
        new Duel(new Vec3(-0.5, 93, -0.5), 0), new Objectif(0, 4, 6.196, 8.5, 3.4, 0.25, 57, 1.7, 1.25, 3.504, 5.25), new Socle(15, 87, 19, 4.974, 3.142)),
      "jungle", new Cadrages(
        new Survol(50, 44, 325, 318, 285, new Depart(-0.3, 1), new Depart(0.9, 1), new Depart(-0.3, 1), new Depart(-0.9, -1)),
        new Duel(new Vec3(8.6, 252, -27.5), 1.571), new Objectif(0, 0, 4.538, 5.5, 1.8, 1.25, 57, 0, 0, 1.846, 4.5), new Socle(-41, 257, 10, 2.356, 0.785)),
      "piege", new Cadrages(
        new Survol(44, 36, 122, 114, 88, new Depart(0.15, -1), new Depart(-0.45, -1), new Depart(0, 1), new Depart(0.45, 1)),
        new Duel(new Vec3(20.5, 94, -9.5), 0), new Objectif(0, 4, 5.411, 8.5, 3.4, 0.25, 57, 1.7, -1.25, 1.669, 5.25), new Socle(-12, 94, -20, 4.712, 3.142)),
      "portes", new Cadrages(
        new Survol(44, 36, 120, 112, 87, new Depart(0, 1), new Depart(-0.15, 1), new Depart(-0.15, 1), new Depart(0.15, -1)),
        new Duel(new Vec3(2.5, 87, 8.5), 1.571), new Objectif(1, 0, 4.462, 7.5, 1.6, 2.2, 66, 2.13, -0.544, 1.571, 4.5), new Socle(-16, 87, 41, 0.524, 2.618)),
      "tenebres", new Cadrages(
        new Survol(28, 25, 103, 100, 89, new Depart(-0.75, -1), new Depart(-0.15, 1), new Depart(-0.15, 1), new Depart(-0.75, -1)),
        new Duel(new Vec3(0.5, 89, 5.5), 0.785), new Objectif(0, 0, 0.436, 5.5, 1.8, 1.25, 57, 0, 0, 2.978, 4.5), new Socle(-10, 87, 22, 0, 4.712)));

    /** Null for an arena without framings: it has no welcome. */
    @org.jetbrains.annotations.Nullable
    public static Cadrages de(final String arene)
    {
        return TABLE.get(arene);
    }

    /** The angle of a side of the arena seen from its middle. */
    public static double angle(final String cote)
    {
        return switch (cote)
        {
            case "sud" -> Math.PI / 2;
            case "ouest" -> Math.PI;
            case "nord" -> -Math.PI / 2;
            default -> 0;
        };
    }

    /** The flyover's camera {@code t} seconds in: it slows down and stops turning, for whoever stays on the first page. */
    public static Vec3 oeil(final Survol survol, final String cote, final double t)
    {
        final Depart depart = survol.depart(cote);
        final double k = doux(0, 10, t);
        final double rayon = survol.rayon0() + (survol.rayon1() - survol.rayon0()) * k;
        final double angle = angle(cote) + depart.angle() + depart.sens() * 0.9 * (1 - Math.exp(-t / 15));
        return new Vec3(Math.cos(angle) * rayon, survol.haut0() + (survol.haut1() - survol.haut0()) * k, Math.sin(angle) * rayon);
    }

    /** 0 before a, 1 after b, smooth in between. */
    public static double doux(final double a, final double b, final double t)
    {
        final double k = Math.max(0, Math.min(1, (t - a) / (b - a)));
        return k * k * (3 - 2 * k);
    }
}
