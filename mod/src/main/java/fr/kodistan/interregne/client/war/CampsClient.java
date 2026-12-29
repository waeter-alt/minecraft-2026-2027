package fr.kodistan.interregne.client.war;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.war.AssaultTroop;
import fr.kodistan.interregne.war.Camps;
import fr.kodistan.interregne.war.CampsVus;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * The client's part of the blue and red of an assault that is not in a mixin: which enemy players are in plain sight, and the
 * colour of the names over the heads of the players and of the troops on the march. Their display name itself is left alone, the chat and the tab list use it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class CampsClient
{
    /** The line of sight costs a ray per enemy player: every few ticks, never per frame. */
    private static final int PAS = 5;

    private static int ticks;

    private CampsClient()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (CampsVus.vide() || mc.level == null || mc.player == null || ++ticks % PAS != 0)
        {
            return;
        }
        final IntSet enVue = new IntOpenHashSet();
        for (final AbstractClientPlayer other : mc.level.players())
        {
            if (CampsVus.de(other) == Camps.Vue.ENNEMI && !other.isInvisible() && !other.isSpectator() && mc.player.hasLineOfSight(other))
            {
                enVue.add(other.getId());
            }
        }
        CampsVus.voir(enVue);
    }

    @SubscribeEvent
    public static void onNameTag(final RenderNameTagEvent event)
    {
        if (!(event.getEntity() instanceof Player || event.getEntity() instanceof AssaultTroop))
        {
            return;
        }
        final Integer couleur = CampsVus.nom(event.getEntity());
        if (couleur != null)
        {
            // Flattened: the town's colour sits on the name inside, a colour around it would not show
            event.setContent(Component.literal(event.getContent().getString()).withColor(couleur));
        }
    }

    @SubscribeEvent
    public static void onUnload(final LevelEvent.Unload event)
    {
        if (event.getLevel().isClientSide())
        {
            CampsVus.vider();
        }
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        CampsVus.vider();
    }
}
