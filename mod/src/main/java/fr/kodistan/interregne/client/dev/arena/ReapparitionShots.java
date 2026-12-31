package fr.kodistan.interregne.client.dev.arena;

import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.SalleDepart;
import fr.kodistan.interregne.client.arena.ArenaRespawnScreen;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import fr.kodistan.interregne.client.arena.reapparition.PlanArene;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * UiShot captures of the respawn and of the rooms' flags, in the arena the player is in ({@code commands=execute as @a run
 * essai arene feu}):
 * <ul>
 * <li>{@code arene-respawn}: every step, each held still;</li>
 * <li>{@code arene-respawn@<est|sud|ouest|nord>@<seconds since the death, out of 5>}: one moment;</li>
 * <li>{@code arene-drapeaux}: the flags and banners alone, from the middle of the arena and from outside.</li>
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
                targets.add(new UiScenarios.Target("arene-drapeaux-" + nom(cote), POSE, () -> depuisLeMilieu(cote)));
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

    /** A place players do die at: where the way out of the first room lands. */
    private static Vec3 mort(final String arene)
    {
        try (InputStream in = ReapparitionShots.class.getResourceAsStream("/data/" + InterregneMod.MODID + "/arene/" + arene + ".json"))
        {
            final ArenaLayout plan = ArenaLayout.parse(arene, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            return Vec3.atBottomCenterOf(plan.safeZones().getFirst().landing());
        }
        catch (final java.io.IOException e)
        {
            throw new java.io.UncheckedIOException(e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The flags without the respawn screen

    private static void depuisLeMilieu(final SalleDepart cote)
    {
        final PlanArene plan = plan();
        final PlanArene.Salle salle = plan.salles().stream().filter(s -> s.couleur() == cote).findFirst().orElseThrow();
        final double cos = Math.cos(salle.angle());
        final double sin = Math.sin(salle.angle());
        // A few blocks under the rooms, from across the middle
        final Vec3 oeil = plan.centre().add(-cos * 8, salle.zone().minY() - 4, -sin * 8);
        filmer(new CameraArene.Vue(oeil, new Vec3(salle.mat().x, salle.mat().y, salle.mat().z), 70));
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
