package fr.kodistan.interregne.client.arena.reapparition;

import fr.kodistan.interregne.client.arena.cine.CameraArene;
import net.minecraft.world.phys.Vec3;

/** Where the respawn camera is at each moment (seconds since the death). Pure. */
public final class Trajet
{
    /** « Éliminé » over the place of death; nothing answers the player before its end. */
    public static final double MORTE = 1.1;
    /** The flight from there to the room. */
    public static final double VOL = 0.95;
    /** From one room to the next. */
    public static final double TOUR = 0.55;
    /** Into the room, at the end of the countdown. */
    public static final double PLONGEE = 0.38;

    private Trajet()
    {
    }

    /** Where the orbit stands: an angle and what it takes from the room there, blended while it turns. */
    public record Position(double angle, double distance, double toit, double sol)
    {
        static Position de(final PlanArene.Salle salle, final double toit)
        {
            return new Position(salle.angle(), salle.distance(), toit, salle.zone().minY());
        }

        Position vers(final Position autre, final double k)
        {
            return new Position(mi(angle, autre.angle, k), mi(distance, autre.distance, k), mi(toit, autre.toit, k), mi(sol, autre.sol, k));
        }
    }

    /**
     * @param biais turns the camera round the flag of the room, from straight behind it (0) to beside it (a quarter turn): the
     *              room keeps its place and its size in the picture when the client has no chunks that far out
     */
    public static CameraArene.Vue orbite(final PlanArene plan, final Position p, final double biais)
    {
        final PlanArene.Cadrage c = plan.cadrage();
        final double cos = Math.cos(p.angle());
        final double sin = Math.sin(p.angle());
        final double mi = 0.5 - 0.5 * Math.cos(4 * p.angle());
        final double rayon = p.distance() + c.recul() + c.reculMi() * mi;
        if (c.dedans())
        {
            // Across the cave, lower for the northern room: a stalactite hangs in front of it
            final Vec3 oeil = new Vec3(-rayon * cos + 0.5, p.sol() + 5.4 - 5 * Math.max(0, -sin), -rayon * sin + 0.5);
            return new CameraArene.Vue(plan.centre().add(oeil), plan.centre().add(34 * cos + 0.5, p.sol() - 3.8, 34 * sin + 0.5), c.fov());
        }
        final double hauteur = p.toit() + c.hauteur() + c.hauteurMi() * mi;
        final double visee = p.distance() * c.visee();
        final Vec3 mat = plan.centre().add(cos * p.distance(), 0, sin * p.distance());
        final double bx = Math.cos(p.angle() + biais);
        final double bz = Math.sin(p.angle() + biais);
        final double derriere = rayon - p.distance();
        final double devant = p.distance() - visee;
        return new CameraArene.Vue(mat.add(bx * derriere, hauteur, bz * derriere), mat.add(-bx * devant, p.toit() + c.viseeHaut(), -bz * devant), c.fov());
    }

    /** The end of the dive: at the roof of the room from outside, at its threshold from inside. */
    static CameraArene.Vue fondDePlongee(final PlanArene plan, final Position p)
    {
        final double cos = Math.cos(p.angle());
        final double sin = Math.sin(p.angle());
        final double fov = plan.cadrage().fov();
        if (plan.cadrage().dedans())
        {
            return new CameraArene.Vue(plan.centre().add(cos * (p.distance() - 5), p.sol() + 2, sin * (p.distance() - 5)),
              plan.centre().add(cos * (p.distance() + 6), p.sol() + 1, sin * (p.distance() + 6)), fov);
        }
        return new CameraArene.Vue(plan.centre().add(cos * (p.distance() + 4), p.toit() + 3, sin * (p.distance() + 4)),
          plan.centre().add(cos * (p.distance() - 6), p.toit() - 6, sin * (p.distance() - 6)), fov);
    }

    /**
     * @param t     seconds since the death; {@code duree}, those of the whole countdown
     * @param mort  the view over the place of death at this moment
     */
    public static CameraArene.Vue vue(final PlanArene plan, final double t, final double duree, final CameraArene.Vue mort, final Position p,
      final double biais)
    {
        final CameraArene.Vue orbite = orbite(plan, p, biais);
        final double vol = lisse(MORTE, MORTE + VOL, t);
        Vec3 oeil = mort.oeil().lerp(orbite.oeil(), vol).add(0, Math.sin(vol * Math.PI) * plan.cadrage().arche(), 0);
        Vec3 cible = mort.cible().lerp(orbite.cible(), lisse(MORTE, MORTE + VOL * 0.8, t));
        final double plongee = plongee(t, duree);
        if (plongee > 0)
        {
            final CameraArene.Vue fond = fondDePlongee(plan, p);
            oeil = oeil.lerp(fond.oeil(), plongee * plongee);
            cible = cible.lerp(fond.cible(), plongee * plongee);
        }
        return new CameraArene.Vue(oeil, cible, orbite.fov());
    }

    /** 0 before the dive, 1 at its end. */
    public static double plongee(final double t, final double duree)
    {
        return borne((t - (duree - PLONGEE)) / PLONGEE);
    }

    /** The shortest way round from one angle to another; {@code sens} settles a half turn. */
    public static double tour(final double de, final double vers, final int sens)
    {
        final double ecart = Math.IEEEremainder(vers - de, 2 * Math.PI);
        final boolean demiTour = Math.abs(Math.abs(ecart) - Math.PI) < 0.2;
        return demiTour && ecart * sens < 0 ? ecart + 2 * Math.PI * Math.signum(sens) : ecart;
    }

    public static double borne(final double v)
    {
        return Math.max(0, Math.min(1, v));
    }

    public static double lisse(final double a, final double b, final double t)
    {
        final double k = borne((t - a) / (b - a));
        return k * k * (3 - 2 * k);
    }

    public static double mi(final double a, final double b, final double k)
    {
        return a + (b - a) * k;
    }
}
