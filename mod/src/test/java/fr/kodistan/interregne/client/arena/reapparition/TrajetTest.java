package fr.kodistan.interregne.client.arena.reapparition;

import com.google.gson.JsonParser;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.SalleDepart;
import fr.kodistan.interregne.client.arena.cine.CameraArene;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The respawn camera and the flags against the seven arenas the mod ships. */
class TrajetTest
{
    private static final double DUREE = 5;

    private static PlanArene plan(final String id) throws IOException
    {
        final PlanArene plan = PlanArene.lire(id);
        assertNotNull(plan, id);
        return plan;
    }

    @ParameterizedTest
    @ValueSource(strings = {"feu", "jungle", "croissant", "portes", "piege", "abysses", "tenebres"})
    void fourRoomsInTheOrderOfTheServer(final String id) throws IOException
    {
        final PlanArene plan = plan(id);
        final ArenaDefinition arene;
        try (InputStream in = getClass().getResourceAsStream("/data/interregne/arene/" + id + ".json"))
        {
            arene = ArenaDefinition.parse(id, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        }
        final Set<SalleDepart> couleurs = EnumSet.noneOf(SalleDepart.class);
        for (int i = 0; i < 4; i++)
        {
            final PlanArene.Salle salle = plan.salles().get(i);
            couleurs.add(salle.couleur());
            assertEquals(SalleDepart.du(arene.spawns().get(i).side()), salle.couleur());
            final AABB zone = AABB.of(salle.zone());
            assertTrue(zone.contains(Vec3.atCenterOf(arene.spawns().get(i).pos())), "spawn " + i + " in its room");
            assertTrue(zone.contains(new Vec3(salle.mat().x, zone.minY + 1, salle.mat().z)), "pole over its room");
            assertEquals(salle.couleur().ordinal() * Math.PI / 2, Math.floorMod(Math.round(salle.angle() * 1000), 6283L) / 1000.0, 0.16, "angle of " + salle.couleur());
        }
        assertEquals(4, couleurs.size());
        assertFalse(plan.objectifs().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"feu", "jungle", "croissant", "portes", "piege", "abysses", "tenebres"})
    void theOrbitNeverGoesThroughTheBlocks(final String id) throws IOException
    {
        final PlanArene plan = plan(id);
        final Set<BlockPos> pleins = pleins(id);
        for (final PlanArene.Salle salle : plan.salles())
        {
            for (int degre = -45; degre <= 45; degre++)
            {
                final Trajet.Position p = new Trajet.Position(salle.angle() + Math.toRadians(degre), salle.distance(), salle.mat().y, salle.zone().minY());
                final Vec3 oeil = Trajet.orbite(plan, p, 0).oeil();
                for (final BlockPos pres : BlockPos.betweenClosed(BlockPos.containing(oeil.add(-0.4, -0.4, -0.4)), BlockPos.containing(oeil.add(0.4, 0.4, 0.4))))
                {
                    assertFalse(pleins.contains(pres), id + " " + salle.couleur() + " " + degre + "° : caméra dans un bloc en " + pres);
                }
            }
        }
    }

    /** A client that has only 4 chunks round the waiting point: every room keeps its place in the picture. */
    @ParameterizedTest
    @ValueSource(strings = {"feu", "jungle", "croissant", "portes", "piege", "abysses"})
    void besideTheRoomWhenTheChunksStopBehindIt(final String id) throws IOException
    {
        final PlanArene plan = plan(id);
        final Set<BlockPos> pleins = pleins(id);
        for (final PlanArene.Salle salle : plan.salles())
        {
            final Trajet.Position p = Trajet.Position.de(salle, salle.mat().y);
            final Vec3 droit = salle.mat().subtract(Trajet.orbite(plan, p, 0).oeil());
            boolean dedans = false;
            for (double biais = 0; biais <= 1.45 && !dedans; biais += 0.04)
            {
                final CameraArene.Vue vue = Trajet.orbite(plan, p, biais);
                final Vec3 mat = salle.mat().subtract(vue.oeil());
                assertEquals(droit.length(), mat.length(), 1e-6);
                assertFalse(pleins.contains(BlockPos.containing(vue.oeil())), id + " " + salle.couleur() + " : caméra dans un bloc");
                final Vec3 devant = vue.cible().subtract(vue.oeil());
                assertEquals(0, devant.cross(new Vec3(0, 1, 0)).normalize().dot(mat), 1e-6, "in the middle of the picture");
                dedans = Math.abs(vue.oeil().x) < 64 && Math.abs(vue.oeil().z) < 64;
            }
            assertTrue(dedans, id + " " + salle.couleur());
        }
    }

    @Test
    void theFilmStartsOverTheDeathAndEndsInTheRoom() throws IOException
    {
        final PlanArene plan = plan("feu");
        final CameraArene.Vue mort = new CameraArene.Vue(new Vec3(18, 96, 8), new Vec3(18, 87, 0), 54);
        final PlanArene.Salle salle = plan.salles().getFirst();
        final Trajet.Position p = Trajet.Position.de(salle, salle.mat().y);
        assertEquals(mort.oeil(), Trajet.vue(plan, 0.5, DUREE, mort, p, 0).oeil());
        assertEquals(0, Trajet.vue(plan, 3, DUREE, mort, p, 0).oeil().distanceTo(Trajet.orbite(plan, p, 0).oeil()), 1e-6);
        assertTrue(Trajet.vue(plan, DUREE, DUREE, mort, p, 0).oeil().distanceTo(salle.mat()) < 6);
    }

    @Test
    void rightIsRightOnTheScreen() throws IOException
    {
        for (final String id : List.of("feu", "abysses", "tenebres"))
        {
            final PlanArene plan = plan(id);
            for (int i = 0; i < 4; i++)
            {
                final PlanArene.Salle salle = plan.salles().get(i);
                final PlanArene.Salle voisine = plan.salles().get(plan.voisine(i, 1));
                final CameraArene.Vue vue = Trajet.orbite(plan, Trajet.Position.de(salle, salle.mat().y), 0);
                final Vec3 devant = vue.cible().subtract(vue.oeil());
                final Vec3 droite = devant.cross(new Vec3(0, 1, 0));
                assertTrue(voisine.mat().subtract(vue.oeil()).dot(droite) > 0, id + " : à droite de " + salle.couleur() + ", " + voisine.couleur());
                assertEquals(i, plan.voisine(plan.voisine(i, 1), -1));
            }
        }
    }

    @Test
    void theCameraTakesTheShortWayRound()
    {
        assertEquals(-Math.PI / 2, Trajet.tour(0, 3 * Math.PI / 2, 1), 1e-9);
        assertEquals(Math.PI, Trajet.tour(0, Math.PI, 1), 1e-9);
        assertEquals(-Math.PI, Trajet.tour(0, Math.PI, -1), 1e-9);
        final double presque = Trajet.tour(0, Math.PI + 0.1, 1);
        assertTrue(presque > 0);
        assertEquals(0, Math.IEEEremainder(presque - Math.PI - 0.1, 2 * Math.PI), 1e-9);
    }

    /** Every block of the structure but air, water and light. */
    private static Set<BlockPos> pleins(final String id) throws IOException
    {
        final ArenaDefinition arene;
        try (InputStream in = TrajetTest.class.getResourceAsStream("/data/interregne/arene/" + id + ".json"))
        {
            arene = ArenaDefinition.parse(id, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
        }
        final Set<BlockPos> pleins = new HashSet<>();
        for (final ArenaDefinition.Layer couche : arene.layers())
        {
            final CompoundTag nbt;
            try (InputStream in = TrajetTest.class.getResourceAsStream("/data/" + couche.structure().getNamespace() + "/structure/" + couche.structure().getPath() + ".nbt"))
            {
                assertNotNull(in, couche.structure().toString());
                nbt = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            }
            final ListTag palette = nbt.getList("palette", Tag.TAG_COMPOUND);
            final Set<Integer> vides = new HashSet<>();
            for (int i = 0; i < palette.size(); i++)
            {
                final String nom = palette.getCompound(i).getString("Name");
                if (nom.endsWith("air") || nom.equals("minecraft:water") || nom.equals("minecraft:light") || nom.equals("minecraft:structure_void"))
                {
                    vides.add(i);
                }
            }
            final ListTag blocs = nbt.getList("blocks", Tag.TAG_COMPOUND);
            for (int i = 0; i < blocs.size(); i++)
            {
                final CompoundTag bloc = blocs.getCompound(i);
                if (!vides.contains(bloc.getInt("state")))
                {
                    final ListTag pos = bloc.getList("pos", Tag.TAG_INT);
                    pleins.add(couche.origin().offset(pos.getInt(0), pos.getInt(1), pos.getInt(2)));
                }
            }
        }
        return pleins;
    }
}
