package fr.kodistan.interregne.client;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Once the client is up, writes to the log every pair of key mappings (ours or another mod's) that share a key in the
 * same context, so a collision between mods shows up in {@code latest.log} instead of in a playtester's confusion.
 * Reads the mappings as the player actually has them, saved options included. Log only: nothing is rebound.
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
        final KeyMapping[] all = minecraft.options.keyMappings;
        int conflicts = 0;
        for (int i = 0; i < all.length; i++)
        {
            for (int j = i + 1; j < all.length; j++)
            {
                if (conflict(all[i], all[j]))
                {
                    conflicts++;
                    InterregneMod.LOGGER.warn("[Touches] Conflit sur {} : {} ({}) et {} ({})", all[i].getTranslatedKeyMessage().getString(),
                      all[i].getName(), all[i].getCategory(), all[j].getName(), all[j].getCategory());
                }
            }
        }
        InterregneMod.LOGGER.info("[Touches] {} touche(s) configurable(s), {} conflit(s)", all.length, conflicts);
    }

    private static boolean conflict(final KeyMapping a, final KeyMapping b)
    {
        return !a.isUnbound() && !b.isUnbound()
          && a.getKey().equals(b.getKey())
          && a.getKeyModifier() == b.getKeyModifier()
          && (a.getKeyConflictContext().conflicts(b.getKeyConflictContext()) || b.getKeyConflictContext().conflicts(a.getKeyConflictContext()));
    }
}
