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
     * @param place    which of the objective's places
     * @param angle    where the camera stands from it, {@code distance} blocks away
     * @param marche   where the character comes from
     * @param arret    how far from the middle they stop (a brazier in the way)
     */
    public record Objectif(int place, double angle, double distance, double marche, double arret)
    {
    }

    /** A pedestal of the arena file, filmed from {@code angle}; the character comes from {@code marche}. */
    public record Socle(int x, int y, int z, double angle, double marche)
    {
    }

    private static final Map<String, Cadrages> TABLE = Map.of(
      "abysses", new Cadrages(
        new Survol(27, 24, 111, 107, 88, new Depart(-0.45, -1), new Depart(-0.15, -1), new Depart(0.3, 1), new Depart(0.3, 1)),
        new Duel(new Vec3(26.5, 92, -9.5), 4.712), new Objectif(1, 2.356, 6.5, 0.982, 0), new Socle(12, 92, 26, 5.76, 4.189)),
      "croissant", new Cadrages(
        new Survol(44, 36, 125, 118, 90, new Depart(0.9, 1), new Depart(0, 1), new Depart(0, -1), new Depart(0, -1)),
        new Duel(new Vec3(-1.5, 87, 6.5), 1.571), new Objectif(0, 4.189, 8.8, 5.89, 1.5), new Socle(-23, 91, -3, 1.309, 5.236)),
      "feu", new Cadrages(
        new Survol(44, 36, 132, 125, 90, new Depart(0.75, 1), new Depart(0, -1), new Depart(0.9, 1), new Depart(0.3, -1)),
        new Duel(new Vec3(6.5, 92, 6.5), 0.785), new Objectif(0, 0, 8.8, 1.374, 0), new Socle(15, 87, 19, 4.974, 3.142)),
      "jungle", new Cadrages(
        new Survol(50, 44, 325, 318, 285, new Depart(-0.3, 1), new Depart(0.9, 1), new Depart(-0.3, 1), new Depart(-0.9, -1)),
        new Duel(new Vec3(10.5, 258, 2.5), 5.498), new Objectif(0, 4.712, 7, 3.142, 0), new Socle(-41, 257, 10, 2.356, 0.785)),
      "piege", new Cadrages(
        new Survol(44, 36, 122, 114, 88, new Depart(0.15, -1), new Depart(-0.45, -1), new Depart(0, 1), new Depart(0.45, 1)),
        new Duel(new Vec3(20.5, 94, -9.5), 0), new Objectif(0, 4.189, 8.8, 5.89, 0), new Socle(-12, 94, -20, 4.712, 3.142)),
      "portes", new Cadrages(
        new Survol(44, 36, 120, 112, 87, new Depart(0, 1), new Depart(-0.15, 1), new Depart(-0.15, 1), new Depart(0.15, -1)),
        new Duel(new Vec3(2.5, 87, 8.5), 1.571), new Objectif(1, 5.236, 7.5, 4.712, 0), new Socle(-16, 87, 41, 0.524, 2.618)),
      "tenebres", new Cadrages(
        new Survol(28, 25, 103, 100, 89, new Depart(-0.75, -1), new Depart(-0.15, 1), new Depart(-0.15, 1), new Depart(-0.75, -1)),
        new Duel(new Vec3(4.5, 89, 6.5), 0.785), new Objectif(0, 0.524, 7, 5.301, 0), new Socle(-10, 87, 22, 0, 4.712)));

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
