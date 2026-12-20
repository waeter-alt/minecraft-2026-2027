package fr.kodistan.interregne.client;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.rpg.RpgClientCompat;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Once the client is up, frees or moves the keys several mods want and logs whatever still collides, see
 * {@link fr.kodistan.interregne.client.touches.ReglesTouches}. Reads the mappings as the player actually has them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class KeyConflictCheck
{
    private static boolean done;

    private KeyConflictCheck()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (done || minecraft.options == null)
        {
            return;
        }
        done = true;
        RpgClientCompat.delierBasculeShaders(minecraft);
        fr.kodistan.interregne.client.ecurie.EnSelleClient.delierTouches(minecraft);
        fr.kodistan.interregne.client.touches.Touches.appliquer(minecraft);
    }
}
