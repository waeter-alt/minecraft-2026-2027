package fr.kodistan.interregne.colony;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.politics.Membership;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells a player who still looks for where to found the structures standing around him (G3: the ground the tutorial advised
 * was the floor of a quarry, inside a wooden fort of the world). Only the chunks already loaded are read, none is generated.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class StructuresProches
{
    private static final int TOUS_LES = 60;
    private static final int CHUNKS = 14;
    /** Around a structure: its walls are not a town's neighbours. */
    private static final int MARGE = 4;

    /** What each player was told last. */
    private static final Map<UUID, List<List<Integer>>> DITES = new HashMap<>();

    private StructuresProches()
    {
    }

    @SubscribeEvent
    public static void onTick(final PlayerTickEvent.Post event)
    {
        if (!(event.getEntity() instanceof final ServerPlayer player) || player.tickCount % TOUS_LES != 0 || player.level().dimension() != Level.OVERWORLD
              || Membership.colonyOf(player.server, player.getUUID()) != null)
        {
            return;
        }
        final List<int[]> emprises = autour(player.serverLevel(), SectionPos.blockToSectionCoord(player.getBlockX()), SectionPos.blockToSectionCoord(player.getBlockZ()));
        final List<List<Integer>> dites = emprises.stream().map(e -> List.of(e[0], e[1], e[2], e[3])).toList();
        if (!dites.equals(DITES.getOrDefault(player.getUUID(), List.of())))
        {
            DITES.put(player.getUUID(), dites);
            PacketDistributor.sendToPlayer(player, new StructuresPayload(emprises));
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        DITES.remove(event.getEntity().getUUID());
    }

    private static List<int[]> autour(final ServerLevel level, final int cx, final int cz)
    {
        final List<int[]> out = new ArrayList<>();
        for (int x = cx - CHUNKS; x <= cx + CHUNKS; x++)
        {
            for (int z = cz - CHUNKS; z <= cz + CHUNKS; z++)
            {
                final LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null)
                {
                    continue;
                }
                for (final StructureStart start : chunk.getAllStarts().values())
                {
                    // A mine or a stronghold underneath keeps nobody from building
                    if (start.isValid() && start.getStructure().step() == GenerationStep.Decoration.SURFACE_STRUCTURES)
                    {
                        final BoundingBox b = start.getBoundingBox();
                        out.add(new int[] {b.minX() - MARGE, b.minZ() - MARGE, b.maxX() + MARGE, b.maxZ() + MARGE});
                    }
                }
            }
        }
        return out;
    }
}
