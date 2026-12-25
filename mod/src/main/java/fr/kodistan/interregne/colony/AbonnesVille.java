package fr.kodistan.interregne.colony;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.util.ColonyUtils;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Whoever stands on a town's land receives that town. MineColonies looks every 5 s whether the player has changed chunk, but
 * strikes him off within a second of his leaving, or of his death: back in the same chunk between two looks (respawn, portal,
 * teleport), he was never sent the town again and his game ignored every building placed since.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class AbonnesVille
{
    private static final int PERIODE = 20;

    private AbonnesVille()
    {
    }

    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % PERIODE == 0)
        {
            verifier(player);
        }
    }

    public static void verifier(final ServerPlayer player)
    {
        final ServerLevel level = player.serverLevel();
        final LevelChunk chunk = level.getChunkSource().getChunkNow(player.chunkPosition().x, player.chunkPosition().z);
        final int id = !player.isAlive() || chunk == null ? 0 : ColonyUtils.getOwningColony(chunk);
        final IColony ville = id <= 0 ? null : IColonyManager.getInstance().getColonyByWorld(id, level);
        // The dead player's own entry leaves by itself: until then the new one is taken for him
        if (ville != null && !ville.getPackageManager().getCloseSubscribers().contains(player))
        {
            ville.getPackageManager().addCloseSubscriber(player);
        }
    }
}
