package fr.kodistan.interregne.client.arena.accueil;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The welcome's framings against the seven arenas as they are built: an arena moved or rebuilt breaks this, not the film. */
class CadragesTest
{
    private static final List<String> ARENAS = List.of("croissant", "feu", "jungle", "piege", "abysses", "tenebres", "portes");
    private static final List<String> COTES = List.of("est", "sud", "ouest", "nord");

    /** The blocks of an arena's structure one cannot see or walk through. */
    private record Blocs(Map<BlockPos, String> noms)
    {
        static Blocs lire(final ArenaDefinition arene) throws IOException
        {
            final Map<BlockPos, String> noms = new HashMap<>();
            for (final ArenaDefinition.Layer couche : arene.layers())
            {
                try (InputStream in = CadragesTest.class.getResourceAsStream("/data/interregne/structure/" + couche.structure().getPath() + ".nbt"))
                {
                    assertNotNull(in, couche.structure().toString());
                    final CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                    final ListTag palette = tag.getList("palette", Tag.TAG_COMPOUND);
                    for (final Tag bloc : tag.getList("blocks", Tag.TAG_COMPOUND))
                    {
                        final ListTag pos = ((CompoundTag) bloc).getList("pos", Tag.TAG_INT);
                        noms.put(couche.origin().offset(pos.getInt(0), pos.getInt(1), pos.getInt(2)),
                          palette.getCompound(((CompoundTag) bloc).getInt("state")).getString("Name"));
                    }
                }
            }
            return new Blocs(noms);
        }

        String nom(final Vec3 at)
        {
            return noms.getOrDefault(BlockPos.containing(at), "minecraft:air");
        }

        boolean libre(final Vec3 at)
        {
            return nom(at).matches("minecraft:(air|cave_air|void_air|water|barrier|light|structure_void|bubble_column|kelp|kelp_plant|seagrass|tall_seagrass)");
        }
    }

    private static JsonObject fichier(final String id) throws IOException
    {
        try (InputStream in = CadragesTest.class.getResourceAsStream("/data/interregne/arene/" + id + ".json"))
        {
            assertNotNull(in, id);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static Vec3 autour(final Vec3 milieu, final double angle, final double distance, final double haut)
    {
        return milieu.add(Math.cos(angle) * distance, haut, Math.sin(angle) * distance);
    }

    @Test
    void everyShotOfEveryArenaStandsOnTheGroundWithAClearCamera() throws IOException
    {
        for (final String id : ARENAS)
        {
            final JsonObject json = fichier(id);
            final ArenaDefinition arene = ArenaDefinition.parse(id, json);
            final ArenaLayout layout = ArenaLayout.parse(id, json);
            final Cadrages cadrages = Cadrages.de(id);
            assertNotNull(cadrages, id + " : aucun cadrage");
            final Blocs blocs = Blocs.lire(arene);

            for (final String cote : COTES)
            {
                assertTrue(layout.safeZones().stream().anyMatch(zone -> zone.side().equals(cote)), id + " : pas de salle " + cote);
                assertTrue(arene.counters().stream().anyMatch(guichet -> guichet.side().equals(cote)), id + " : pas de guichet " + cote);
                for (double t = 0; t < 90; t += 0.5)
                {
                    final Vec3 oeil = Cadrages.oeil(cadrages.survol(), cote, t);
                    assertTrue(blocs.libre(oeil), id + ", survol " + cote + " à " + t + " s : la caméra est dans " + blocs.nom(oeil));
                }
            }

            final Vec3 duel = cadrages.duel().milieu();
            final Vec3 droite = new Vec3(Math.sin(cadrages.duel().angle()), 0, -Math.cos(cadrages.duel().angle()));
            for (final double ecart : new double[] {-1.2, 1.2, 1.9})
            {
                final Vec3 pieds = duel.add(droite.scale(ecart));
                assertFalse(blocs.libre(pieds.add(0, -0.5, 0)), id + ", duel : rien sous les pieds en " + pieds);
                assertTrue(blocs.libre(pieds.add(0, 0.5, 0)) && blocs.libre(pieds.add(0, 1.5, 0)), id + ", duel : un bloc dans le personnage en " + pieds);
            }

            // The beaten one falls on their side, two blocks towards the camera
            for (double loin = 0; loin <= 1.9; loin += 0.38)
            {
                for (final double travers : new double[] {-0.4, 0, 0.4})
                {
                    final Vec3 corps = duel.add(droite.scale(1.9 + travers))
                                         .add(Math.cos(cadrages.duel().angle()) * loin, 0, Math.sin(cadrages.duel().angle()) * loin);
                    assertFalse(blocs.libre(corps.add(0, -0.5, 0)), id + ", duel : rien sous le corps couché en " + corps);
                    assertTrue(blocs.libre(corps.add(0, 0.3, 0)), id + ", duel : le corps couché est dans un bloc en " + corps);
                }
            }

            final ArenaLayout.Objective objectif = layout.objectives().getFirst();
            assertTrue(cadrages.objectif().place() < objectif.positions().size(), id + " : place d'objectif inconnue");
            final Vec3 place = Vec3.atBottomCenterOf(objectif.positions().get(cadrages.objectif().place()));
            final BlockPos socle = new BlockPos(cadrages.socle().x(), cadrages.socle().y(), cadrages.socle().z());
            assertTrue(arene.pedestals().stream().anyMatch(p -> p.pos().equals(socle) && p.type().startsWith("cristal")),
              id + " : pas de socle de soin en " + socle);
            for (double o = 0; o <= 0.3; o += 0.05)
            {
                for (final Vec3 oeil : List.of(
                  autour(duel, cadrages.duel().angle() - 0.3 + 2 * o, 5.4, 2),
                  cadrages.objectif().oeil(place, o * 5 * Math.PI / 0.3),
                  autour(Vec3.atBottomCenterOf(socle), cadrages.socle().angle() - 0.05 + o / 3, 5.8, 2.6)))
                {
                    assertTrue(blocs.libre(oeil), id + " : la caméra en " + oeil + " est dans " + blocs.nom(oeil));
                }
            }
        }
    }

    /** Screen place of a point, in the film's 1280 by 720. */
    private static double[] ecran(final Vec3 oeil, final Vec3 cible, final double fov, final Vec3 point)
    {
        final Vec3 devant = cible.subtract(oeil).normalize();
        final Vec3 droite = devant.cross(new Vec3(0, 1, 0)).normalize();
        final Vec3 vers = point.subtract(oeil);
        final double echelle = 360 / Math.tan(Math.toRadians(fov) / 2) / vers.dot(devant);
        return new double[] {640 + vers.dot(droite) * echelle, 360 - vers.dot(droite.cross(devant)) * echelle};
    }

    /** The third shot: nothing under the objective's card nor under the words, the character out of the beam and facing us. */
    @Test
    void theObjectiveAndTheCharacterAreWhollySeen() throws IOException
    {
        for (final String id : ARENAS)
        {
            final JsonObject json = fichier(id);
            final Blocs blocs = Blocs.lire(ArenaDefinition.parse(id, json));
            final ArenaLayout.Objective objectif = ArenaLayout.parse(id, json).objectives().getFirst();
            final Cadrages.Objectif cadre = Cadrages.de(id).objectif();
            final Vec3 place = Vec3.atBottomCenterOf(objectif.positions().get(cadre.place()));
            final Vec3 heros = cadre.arrivee(place);
            assertFalse(blocs.libre(heros.add(0, -0.5, 0)), id + " : rien sous les pieds en " + heros);
            assertTrue(cadre.rayon() > 0 == objectif.type().equals("zone"), id + " : cercle et objectif ne vont pas ensemble");
            final List<Vec3> vus = new ArrayList<>(List.of(heros, heros.add(0, 1.95, 0)));
            for (int i = 0; cadre.rayon() > 0 && i < 24; i++)
            {
                vus.add(autour(place, i * Math.PI / 12, cadre.rayon(), 0));
            }
            if (cadre.rayon() > 0)
            {
                vus.add(place.add(0, Decor.FAISCEAU, 0));
            }
            else if (objectif.type().equals("porteur"))
            {
                vus.add(heros.add(0, 3.1, 0));
            }
            else
            {
                // The golden door's lintel: 5 wide, 5 high, across the way the character comes
                for (final double bord : new double[] {-2.5, 2.5})
                {
                    vus.add(autour(place, cadre.marche() + Math.PI / 2, bord, 5));
                }
            }
            for (double t = 0; t <= 5 * Math.PI; t += Math.PI / 2)
            {
                final Vec3 oeil = cadre.oeil(place, t);
                assertTrue(oeil.multiply(1, 0, 1).distanceTo(place.multiply(1, 0, 1)) > cadre.rayon() + 1, id + " : la caméra est dans le cercle");
                for (final Vec3 point : vus)
                {
                    final double[] xy = ecran(oeil, cadre.cible(place), cadre.fov(), point);
                    assertTrue(xy[0] > 20 && xy[0] < 1260 && xy[1] > 98 && xy[1] < 590, id + " : " + point + " tombe en " + xy[0] + ", " + xy[1]);
                }
                final Vec3 camera = oeil.subtract(heros).multiply(1, 0, 1).normalize();
                assertTrue(camera.dot(new Vec3(-Math.cos(cadre.marche()), 0, -Math.sin(cadre.marche()))) > 0.35, id + " : le personnage tourne le dos");
                if (cadre.rayon() > 0)
                {
                    final double ecart = Math.abs(ecran(oeil, cadre.cible(place), cadre.fov(), heros.add(0, 1, 0))[0]
                                                    - ecran(oeil, cadre.cible(place), cadre.fov(), place.add(0, 1, 0))[0]);
                    assertTrue(ecart > 75, id + " : le personnage est dans le faisceau (" + ecart + " px)");
                }
            }
        }
    }

    @Test
    void theSecondSentenceIsTrueInEveryArena() throws IOException
    {
        final Map<String, String> attendu = Map.of(
          "croissant", "Reste dans son cercle !", "feu", "Reste dans son cercle !", "piege", "Reste dans son cercle !", "abysses", "Reste dans son cercle !",
          "jungle", "Garde la Relique !", "tenebres", "Garde la Flamme !", "portes", "Passe la porte !");
        for (final String id : ARENAS)
        {
            final ArenaLayout.Objective objectif = ArenaLayout.parse(id, fichier(id)).objectives().getFirst();
            assertEquals("Il change à chaque arène. " + attendu.get(id), Textes.phrase(Plans.OBJECTIF, objectif.type(), objectif.id()), id);
        }
    }

    @Test
    void aLoopRingsOncePerTurn()
    {
        int coups = 0;
        for (double t = 0; t < 12.6; t += 0.05)
        {
            coups += Textes.passe(t - 0.05, t, 0.35, 4.2) ? 1 : 0;
        }
        assertEquals(3, coups);
    }
}
