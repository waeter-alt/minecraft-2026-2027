package fr.kodistan.interregne.dev.gametest;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.CiteSpawns;
import fr.kodistan.interregne.cite.CiteTerrain;
import fr.kodistan.interregne.cite.build.CiteRegistry;
import fr.kodistan.interregne.cite.build.MemoryCanvas;
import fr.kodistan.interregne.cite.build.Site;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import fr.kodistan.interregne.cite.eglise.Eglise;
import fr.kodistan.interregne.cite.eglise.PortailsEnPlace;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The portal hall of a world made before dungeon 4 had a gate: the gate is drawn over its niche once, nothing else moves,
 * and each portal gets one text, which follows cite_portails.json and never doubles.
 */
@GameTestHolder(InterregneMod.MODID)
@PrefixGameTestTemplate(false)
public final class PortailsEnPlaceTests
{
    /** Far from the other tests, and lower than the plan, as a test world is. */
    private static final int FX = 6000;
    private static final int FZ = 6000;
    private static final int PLUS_BAS = -40;

    private PortailsEnPlaceTests()
    {
    }

    @GameTest(template = "empty", batch = "portailsEnPlace", timeoutTicks = 600)
    public static void unMondeExistantRecoitLePortailEtUnTexteParPortail(final GameTestHelper helper)
    {
        final ServerLevel level = helper.getLevel();
        final CitePlan plan = CitePlan.load();
        final MemoryCanvas dessin = CiteRegistry.get().jobs(plan, CiteRegistry.BATIMENTS).stream()
          .filter(j -> j.structure().id().equals(Eglise.CATHEDRALE) && j.element() != null).findFirst().orElseThrow().build(plan, new CiteTerrain(plan));
        final Site site = PortailsEnPlace.eglise(plan, dessin);
        final WorldCanvas monde = new WorldCanvas(level, FX, PLUS_BAS, FZ);
        final Map<BlockPos, BlockState> avant = new HashMap<>();
        final Map<BlockPos, BlockState> attendu = new HashMap<>();
        for (int x = 5; x <= 21; x++)
        {
            for (int z = 5; z <= 39; z++)
            {
                for (int h = -9; h <= -1; h++)
                {
                    // The old hall: bay 5 of the east wall was the same niche as bay 1, sixteen blocks further (jamb 24 is dungeon 3's)
                    final boolean travee = x >= 18 && z >= 25 && z <= 28;
                    final int px = site.frame().x(x, z);
                    final int pz = site.frame().z(x, z);
                    final int source = travee ? z - 16 : z;
                    final BlockState s = dessin.get(site.frame().x(x, source), site.y() + h, site.frame().z(x, source));
                    level.setChunkForced((FX + px) >> 4, (FZ + pz) >> 4, true);
                    monde.set(px, site.y() + h, pz, s);
                    final BlockPos w = monde.toWorld(px, site.y() + h, pz);
                    avant.put(w, level.getBlockState(w));
                    attendu.put(w, dessin.get(px, site.y() + h, pz));
                }
            }
        }
        final BlockPos coeur = monde.toWorld(site.frame().x(20, 26), site.y() - 8, site.frame().z(20, 26));
        final AABB salle = new AABB(coeur).inflate(48);
        helper.assertFalse(level.getBlockState(coeur).is(attendu.get(coeur).getBlock()), "l'ancienne salle a déjà le portail 4 : le test ne prouve rien");

        final Map<String, PortalConfig.Entry> config = new HashMap<>();
        helper.startSequence()
          .thenWaitUntil(() -> {
              PortailsEnPlace.installer(level, FX, FZ);
              helper.assertTrue(textes(level, salle).size() == PortalDefs.all().size(), "textes : " + textes(level, salle).size());
          })
          .thenExecute(() -> {
              int changes = 0;
              for (final Map.Entry<BlockPos, BlockState> e : attendu.entrySet())
              {
                  final BlockState s = level.getBlockState(e.getKey());
                  helper.assertTrue(s.is(e.getValue().getBlock()), "en " + e.getKey().toShortString() + " : " + s + " au lieu de " + e.getValue());
                  changes += s == avant.get(e.getKey()) ? 0 : 1;
              }
              helper.assertTrue(changes > 15 && changes < 60, "blocs changés : " + changes);

              // Duncan takes the gate away by hand: it stays away, and the texts do not double
              level.setBlock(coeur, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
              config.put("donjon_4", new PortalConfig.Entry("Donjon renommé", null));
              PortalConfig.put(config);
              PortailsEnPlace.oublier();
              PortailsEnPlace.installer(level, FX, FZ);
              PortailsEnPlace.installer(level, FX, FZ);
              helper.assertTrue(level.getBlockState(coeur).is(Blocks.STONE), "la travée est redessinée une seconde fois");
              helper.assertTrue(textes(level, salle).size() == PortalDefs.all().size(), "textes en double : " + textes(level, salle).size());
              final Entity quatre = level.getEntity(CiteSpawns.get(level.getServer()).entity(PortailsEnPlace.cle(PortalDefs.byId("donjon_4"))));
              final net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
              quatre.saveWithoutId(tag);
              helper.assertTrue(tag.getString("text").contains("Donjon renommé") && tag.getString("text").contains("Bientôt"), "texte : " + tag.getString("text"));
              // Killed, it comes back
              quatre.discard();
              PortailsEnPlace.installer(level, FX, FZ);
              helper.assertTrue(textes(level, salle).size() == PortalDefs.all().size(), "un texte supprimé ne revient pas");
          })
          .thenExecute(() -> {
              textes(level, salle).forEach(Entity::discard);
              PortailsEnPlace.oublier();
              PortalConfig.put(Map.of());
              attendu.keySet().forEach(p -> level.setChunkForced(p.getX() >> 4, p.getZ() >> 4, false));
          })
          .thenSucceed();
    }

    private static List<Display.TextDisplay> textes(final ServerLevel level, final AABB salle)
    {
        return level.getEntitiesOfClass(Display.TextDisplay.class, salle);
    }
}
