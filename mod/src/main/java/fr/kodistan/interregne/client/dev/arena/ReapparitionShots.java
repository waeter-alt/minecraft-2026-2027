package fr.kodistan.interregne.client.dev.arena;

import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.SalleDepart;
import fr.kodistan.interregne.client.arena.ArenaRespawnScreen;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.arena.reapparition.PlanArene;
import fr.kodistan.interregne.client.arena.reapparition.Toits;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * UiShot captures of the respawn and of the rooms' flags, in the arena the player is in ({@code commands=execute as @a run
 * essai arene feu}):
 * <ul>
 * <li>{@code arene-respawn}: every step, each held still;</li>
 * <li>{@code arene-respawn@<est|sud|ouest|nord>@<seconds since the death, out of 5>}: one moment;</li>
 * <li>{@code arene-drapeaux}: the flags and banners alone, from where one plays and from outside.</li>
 * </ul>
 */
public final class ReapparitionShots
{
    private static final String SPEC = "arene-respawn";
    /** For the chunks the camera discovers to be drawn. */
    private static final int POSE = 30;

    private ReapparitionShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (spec.equals("arene-drapeaux"))
        {
            for (final SalleDepart cote : SalleDepart.values())
            {
                targets.add(new UiScenarios.Target("arene-drapeaux-" + nom(cote), POSE, () -> depuisUnLieuDeJeu(cote)));
            }
            targets.add(new UiScenarios.Target("arene-drapeaux-dehors", POSE, ReapparitionShots::dehors));
            return true;
        }
        if (spec.startsWith(SPEC + "@"))
        {
            final String[] parts = spec.split("@");
            final double secondes = Double.parseDouble(parts[2]);
            targets.add(new UiScenarios.Target(SPEC + "-" + parts[1] + "-" + parts[2], POSE, () -> ouvrir("Kai", SalleDepart.du(parts[1]), secondes, -1)));
            return true;
        }
        if (!spec.equals(SPEC))
        {
            return false;
        }
        // Not the last one: held still, its flash only goes with the next target
        targets.add(new UiScenarios.Target(SPEC + "-retour", 0, () -> ArenaRespawnScreen.retourDemo(0, 0.05), java.util.Objects::isNull));
        targets.add(new UiScenarios.Target(SPEC + "-retour-apres", 0, () -> ArenaRespawnScreen.retourDemo(0, 0.55), java.util.Objects::isNull));
        targets.add(new UiScenarios.Target(SPEC + "-elimine", POSE, () -> ouvrir("Kai", SalleDepart.OUEST, 0.8, -1)));
        targets.add(new UiScenarios.Target(SPEC + "-elimine-nom-long", POSE, () -> ouvrir("Chevalier_Brumev", SalleDepart.OUEST, 0.8, -1)));
        targets.add(new UiScenarios.Target(SPEC + "-elimine-seul", POSE, () -> ouvrir("", SalleDepart.OUEST, 0.8, -1)));
        targets.add(new UiScenarios.Target(SPEC + "-envol", POSE, () -> ouvrir("Kai", SalleDepart.OUEST, 1.6, -1)));
        for (final SalleDepart cote : SalleDepart.values())
        {
            targets.add(new UiScenarios.Target(SPEC + "-" + nom(cote), POSE, () -> ouvrir("Kai", cote, 2.6, -1)));
        }
        targets.add(new UiScenarios.Target(SPEC + "-mi-tour", POSE, () -> ouvrir("Kai", SalleDepart.EST, 3.2, 0.275)));
        targets.add(new UiScenarios.Target(SPEC + "-plongee", POSE, () -> ouvrir("Kai", SalleDepart.EST, 4.8, -1)));
        return true;
    }

    static void reset()
    {
        ArenaRespawnScreen.finDemo();
    }

    private static String nom(final SalleDepart cote)
    {
        return cote.name().toLowerCase(Locale.ROOT);
    }

    private static PlanArene plan()
    {
        final PlanArene plan = PlanArene.courant();
        if (plan == null)
        {
            throw new IllegalStateException("le joueur n'est pas dans une arène (commands=execute as @a run essai arene <id>)");
        }
        return plan;
    }

    private static void ouvrir(final String tueur, final SalleDepart cote, final double secondes, final double tour)
    {
        final PlanArene plan = plan();
        int salle = 0;
        while (plan.salles().get(salle).couleur() != cote)
        {
            salle++;
        }
        ArenaRespawnScreen.openDemo(mort(plan.id()), tueur, salle, secondes, tour);
    }

    /** A place players do die at: where the way out of the first room lands, on the bed of the lake in the Abysses. */
    private static Vec3 mort(final String arene)
    {
        final ArenaLayout plan = lire(arene);
        return Vec3.atBottomCenterOf(arene.equals("abysses") ? plan.objectives().getFirst().positions().getFirst() : plan.safeZones().getFirst().landing());
    }

    private static ArenaLayout lire(final String arene)
    {
        try (InputStream in = ReapparitionShots.class.getResourceAsStream("/data/" + InterregneMod.MODID + "/arene/" + arene + ".json"))
        {
            return ArenaLayout.parse(arene, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        }
        catch (final java.io.IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The flags without the respawn screen

    /**
     * From the place of play that sees this room's flag best, a player's height over the ground. How many of them see it goes
     * to the log: the picture alone would only show the good one.
     */
    private static void depuisUnLieuDeJeu(final SalleDepart cote)
    {
        final PlanArene plan = plan();
        final PlanArene.Salle salle = plan.salles().stream().filter(s -> s.couleur() == cote).findFirst().orElseThrow();
        Vec3 choix = null;
        double mieux = -1;
        int voient = 0;
        final List<Vec3> lieux = lieux(plan.id());
        for (final Vec3 oeil : lieux)
        {
            final double vu = vu(salle, oeil);
            voient += vu >= 0.4 ? 1 : 0;
            // Between two that see it as well, the one the most across the arena
            final double note = vu + Math.min(60, oeil.distanceTo(salle.mat())) / 600;
            if (note > mieux)
            {
                mieux = note;
                choix = oeil;
            }
        }
        InterregneMod.LOGGER.info("[drapeaux] {} {} : visible depuis {} lieux de jeu sur {}", plan.id(), nom(cote), voient, lieux.size());
        final Vec3 oeil = choix == null ? plan.centre().add(0, salle.zone().minY() - 4, 0) : choix;
        final List<Vec3> points = points(salle, oeil);
        final Vec3 milieu = points.getFirst().lerp(points.getLast(), 0.5);
        // The spell bar takes the middle of the screen: the flag above it
        final double sous = salle.drapeau() ? oeil.distanceTo(milieu) * 0.15 : -oeil.distanceTo(milieu) * 0.12;
        filmer(new CameraArene.Vue(oeil, milieu.subtract(0, sous, 0), 70));
    }

    /** Around the pads and the pedestals of the arena, its objectives and the ways out of its rooms, where a player fits. */
    private static List<Vec3> lieux(final String arene)
    {
        final ArenaLayout plan = lire(arene);
        final List<BlockPos> reperes = new ArrayList<>();
        plan.safeZones().forEach(zone -> reperes.add(zone.landing().below()));
        plan.launchpads().forEach(pad -> reperes.add(pad.pos()));
        plan.objectives().forEach(objectif -> objectif.positions().forEach(pos -> reperes.add(pos.below())));
        final ClientLevel level = Minecraft.getInstance().level;
        final List<Vec3> lieux = new ArrayList<>();
        for (final BlockPos repere : reperes)
        {
            for (final Direction vers : Direction.Plane.HORIZONTAL)
            {
                final Vec3 pieds = Vec3.atBottomCenterOf(repere.relative(vers, 3).above());
                final AABB place = AABB.ofSize(pieds.add(0, 1, 0), 0.8, 1.9, 0.8);
                final boolean tient = !level.noCollision(place.move(0, -1.5, 0)) || !level.getFluidState(BlockPos.containing(pieds)).isEmpty();
                if (level.noCollision(place) && tient)
                {
                    lieux.add(pieds.add(0, 1.62, 0));
                }
            }
        }
        return lieux;
    }

    private static double vu(final PlanArene.Salle salle, final Vec3 oeil)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final List<Vec3> points = points(salle, oeil);
        int vus = 0;
        for (final Vec3 point : points)
        {
            vus += minecraft.level.clip(new ClipContext(oeil, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player)).getType()
                     == HitResult.Type.MISS ? 1 : 0;
        }
        return vus / (double) points.size();
    }

    /** Points of the cloth as this eye sees it, from its top at the pole to its foot at the other end. */
    private static List<Vec3> points(final PlanArene.Salle salle, final Vec3 oeil)
    {
        final List<Vec3> points = new ArrayList<>();
        final PlanArene.Banniere banniere = salle.banniere();
        if (!salle.drapeau() && banniere != null)
        {
            for (final double k : new double[] {0.1, 0.5, 0.9})
            {
                for (final double x : new double[] {-0.35, 0, 0.35})
                {
                    points.add(banniere.haut().add(banniere.versX() * 0.4 + banniere.versZ() * x * banniere.largeur(), -k * banniere.hauteur(),
                      banniere.versZ() * 0.4 - banniere.versX() * x * banniere.largeur()));
                }
            }
            return points;
        }
        final double toit = Toits.mat(Minecraft.getInstance().level, plan(), plan().salles().indexOf(salle));
        final Vec3 vers = new Vec3(oeil.x - salle.mat().x, 0, oeil.z - salle.mat().z).normalize();
        for (final double y : new double[] {13.4, 11.2, 9})
        {
            for (final double x : new double[] {1.5, 4.5, 7.5})
            {
                points.add(new Vec3(salle.mat().x + vers.z * x, toit + y, salle.mat().z - vers.x * x));
            }
        }
        return points;
    }

    private static void dehors()
    {
        final PlanArene plan = plan();
        final PlanArene.Salle salle = plan.salles().getFirst();
        final double loin = plan.cadrage().dedans() ? 20 : salle.distance() + 28;
        final double haut = plan.cadrage().dedans() ? salle.zone().minY() + 5 : salle.mat().y + 24;
        filmer(new CameraArene.Vue(plan.centre().add(loin * 0.7071, haut, loin * 0.7071), plan.centre().add(0, salle.zone().minY() - 4, 0), 70));
    }

    private static void filmer(final CameraArene.Vue vue)
    {
        Minecraft.getInstance().setScreen(new VueFixe());
        CameraArene.tourner(() -> vue);
    }

    /** Draws nothing; the camera goes back to the player with it. */
    private static final class VueFixe extends Screen
    {
        VueFixe()
        {
            super(Component.empty());
        }

        @Override
        public void render(final GuiGraphics graphics, final int mouseX, final int mouseY, final float partialTick)
        {
        }

        @Override
        public boolean isPauseScreen()
        {
            return false;
        }

        @Override
        public void removed()
        {
            CameraArene.couper();
        }
    }
}
