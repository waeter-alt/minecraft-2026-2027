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
                  autour(place, cadrages.objectif().angle() + o, cadrages.objectif().distance(), cadrages.objectif().distance() * 0.42),
                  autour(Vec3.atBottomCenterOf(socle), cadrages.socle().angle() - 0.05 + o / 3, 5.8, 2.6)))
                {
                    assertTrue(blocs.libre(oeil), id + " : la caméra en " + oeil + " est dans " + blocs.nom(oeil));
                }
            }
        }
    }

    @Test
    void theSecondSentenceIsTrueInEveryArena() throws IOException
    {
        final Map<String, String> attendu = Map.of(
          "croissant", "Reste dans son cercle !", "feu", "Reste dans son cercle !", "piege", "Reste dans son cercle !", "abysses", "Reste dans son cercle !",
          "jungle", "Garde la Relique !", "tenebres", "Garde la Flamme !", "portes", "Passe la porte en premier !");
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
