package fr.kodistan.interregne.client.arena.reapparition;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import fr.kodistan.interregne.arena.SalleDepart;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the client draws of an arena without being told by the server: its four rooms with their flag and banner, its
 * objective, and how the respawn camera frames it. Read from the arena file in the mod's own jar: the flags are there for
 * a spectator too, and from the first frame.
 *
 * @param salles in the order of the file's spawns, the one the server counts in
 */
public record PlanArene(String id, Vec3 centre, List<Salle> salles, List<Objectif> objectifs, Cadrage cadrage)
{
    /**
     * @param mat      foot of the flag pole: middle of the roof; y is the roof's height when the world cannot tell it
     * @param angle    seen from the centre: 0 east, growing towards the south
     * @param distance from the centre, on the ground
     */
    public record Salle(SalleDepart couleur, BoundingBox zone, Vec3 mat, double angle, double distance, boolean drapeau, @Nullable Banniere banniere)
    {
    }

    /** Hung under the room, its top bar at {@code haut}, facing the way {@code versX}, {@code versZ} points. */
    public record Banniere(Vec3 haut, int versX, int versZ, double hauteur, double largeur)
    {
    }

    public record Objectif(String id, List<BlockPos> positions)
    {
    }

    /**
     * The camera on its orbit behind a room, tuned on the real blocks of each arena.
     *
     * @param recul       behind the room, from inside short of it across the centre; {@code hauteur} over its roof; both grow by {@code reculMi} and {@code hauteurMi} halfway between two rooms
     * @param visee       where it looks: this share of the way from the centre to the room, {@code viseeHaut} over the roof
     * @param arche       how high the flight from the place of death to the orbit rises
     * @param dedans      closed cave: the camera stays inside and faces the room from across the arena
     * @param autresSalles whether the other rooms get a mark
     */
    public record Cadrage(double recul, double hauteur, double reculMi, double hauteurMi, double visee, double viseeHaut, double fov, double arche,
      boolean dedans, boolean autresSalles)
    {
    }

    private static final double FOV = Math.toDegrees(0.95);
    private static final Cadrage DEHORS = new Cadrage(20.5, 15, 5, 9, 17 / 44.5, -8.5, FOV, 26, false, true);
    private static final Cadrage JUNGLE = new Cadrage(22.5, 19, 5, 9, 20 / 59.5, -16, FOV, 26, false, true);
    private static final Cadrage ABYSSES = new Cadrage(34, 24, 0, 0, 15 / 38.5, -11, FOV, 26, false, true);
    /** 20 blocks across from the room, closer in between: at that distance the stalactites stand in the way. */
    private static final Cadrage TENEBRES = new Cadrage(-20.5, 0, -5.5, 0, 0, 0, Math.toDegrees(0.92), 1, true, false);

    private static final Map<String, Optional<PlanArene>> LUS = new HashMap<>();
    private static final String PREFIXE = "arene_";

    /** The arena the player is in, null anywhere else. */
    @Nullable
    public static PlanArene courant()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
        {
            return null;
        }
        final ResourceLocation dimension = minecraft.level.dimension().location();
        if (!dimension.getNamespace().equals(InterregneMod.MODID) || !dimension.getPath().startsWith(PREFIXE))
        {
            return null;
        }
        return LUS.computeIfAbsent(dimension.getPath().substring(PREFIXE.length()), PlanArene::charger).orElse(null);
    }

    private static Optional<PlanArene> charger(final String id)
    {
        try
        {
            return Optional.ofNullable(lire(id));
        }
        catch (final Exception e)
        {
            // The respawn screen does without the film, the arena without its flags
            InterregneMod.LOGGER.error("Arène {} : plan illisible, ni drapeaux ni caméra de réapparition", id, e);
            return Optional.empty();
        }
    }

    /** @return null when the mod has no such arena */
    @Nullable
    static PlanArene lire(final String id) throws java.io.IOException
    {
        try (InputStream in = PlanArene.class.getResourceAsStream("/data/" + InterregneMod.MODID + "/arene/" + id + ".json"))
        {
            if (in == null)
            {
                return null;
            }
            final JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return de(ArenaDefinition.parse(id, json), ArenaLayout.parse(id, json));
        }
    }

    static PlanArene de(final ArenaDefinition arene, final ArenaLayout plan)
    {
        final Vec3 milieu = AABB.of(arene.box()).getCenter();
        final Vec3 centre = new Vec3(milieu.x, 0, milieu.z);
        final boolean tenebres = arene.id().equals("tenebres");
        final boolean abysses = arene.id().equals("abysses");
        final List<Salle> salles = new ArrayList<>();
        for (final ArenaDefinition.Placement apparition : arene.spawns())
        {
            final ArenaLayout.SafeZone zone = plan.safeZones().stream().filter(z -> z.side().equalsIgnoreCase(apparition.side())).findFirst()
              .orElseThrow(() -> new IllegalArgumentException("pas de zone sûre côté " + apparition.side()));
            salles.add(salle(SalleDepart.du(apparition.side()), zone.box(), centre, tenebres, abysses));
        }
        final Cadrage cadrage = switch (arene.id())
        {
            case "jungle" -> JUNGLE;
            case "abysses" -> ABYSSES;
            case "tenebres" -> TENEBRES;
            default -> DEHORS;
        };
        return new PlanArene(arene.id(), centre, List.copyOf(salles),
          plan.objectives().stream().map(o -> new Objectif(o.id(), o.positions())).toList(), cadrage);
    }

    private static Salle salle(final SalleDepart couleur, final BoundingBox zone, final Vec3 centre, final boolean tenebres, final boolean abysses)
    {
        final AABB boite = AABB.of(zone);
        final int dx = couleur == SalleDepart.EST ? 1 : couleur == SalleDepart.OUEST ? -1 : 0;
        final int dz = couleur == SalleDepart.SUD ? 1 : couleur == SalleDepart.NORD ? -1 : 0;
        // The pole stands in the middle of a block: on an even room, the outer one of the two middle ones
        final double x = surBloc(boite.getCenter().x, dx);
        final double z = surBloc(boite.getCenter().z, dz);
        final Vec3 mat = new Vec3(x, zone.maxY() + 2, z);

        Banniere banniere = null;
        if (tenebres || abysses)
        {
            final double devant = tenebres ? 1.6 : 2.9;
            final double bordX = dx > 0 ? boite.minX : boite.maxX;
            final double bordZ = dz > 0 ? boite.minZ : boite.maxZ;
            final double haut = tenebres ? zone.minY() - 0.6 : zone.minY() - 5.8;
            final Vec3 place = dx != 0 ? new Vec3(bordX - dx * devant, haut, boite.getCenter().z) : new Vec3(boite.getCenter().x, haut, bordZ - dz * devant);
            banniere = tenebres ? new Banniere(place, -dx, -dz, 7.6, 5.4) : new Banniere(place, -dx, -dz, 10, 6.4);
        }
        return new Salle(couleur, zone, mat, Math.atan2(z - centre.z, x - centre.x), Math.hypot(x - centre.x, z - centre.z), !tenebres, banniere);
    }

    private static double surBloc(final double milieu, final int dehors)
    {
        return Math.abs(milieu - Math.rint(milieu)) < 1e-6 ? milieu + (dehors == 0 ? 0.5 : dehors * 0.5) : milieu;
    }

    /**
     * The room next to {@code depuis} when the player turns.
     *
     * @param sens 1 towards the right of the screen, -1 towards the left
     */
    public int voisine(final int depuis, final int sens)
    {
        final int cotes = SalleDepart.values().length;
        // From outside, what is on the right of the screen is the previous side; from inside, the next one
        final int pas = cadrage.dedans() ? sens : -sens;
        for (int k = 1; k < cotes; k++)
        {
            final SalleDepart cote = SalleDepart.values()[Math.floorMod(salles.get(depuis).couleur().ordinal() + pas * k, cotes)];
            for (int i = 0; i < salles.size(); i++)
            {
                if (salles.get(i).couleur() == cote)
                {
                    return i;
                }
            }
        }
        return depuis;
    }
}
