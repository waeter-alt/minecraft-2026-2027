package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.Set;

/**
 * No sound of a breaking object in an arena. Vanilla plays them by itself on the client (a worn-out piece, a shield
 * disabled by an axe, the items of other mods), where no server code can stop them: they are dropped as they are played.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class ArenaBreakSoundFilter
{
    private static final Set<ResourceLocation> BREAKING = Set.of(
      ResourceLocation.withDefaultNamespace("entity.item.break"),
      ResourceLocation.withDefaultNamespace("item.shield.break"));

    private ArenaBreakSoundFilter()
    {
    }

    /** Whether this sound is dropped, for a client that is in an arena or not. */
    static boolean silences(final ResourceLocation sound, final boolean inArena)
    {
        return inArena && BREAKING.contains(sound);
    }

    @SubscribeEvent
    public static void onPlaySound(final PlaySoundEvent event)
    {
        final SoundInstance sound = event.getSound();
        if (sound != null && silences(sound.getLocation(), ClientArena.inArena()))
        {
            event.setSound(null);
        }
    }
}
