package fr.kodistan.interregne.politics.membres;

import com.minecolonies.api.colony.IColony;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.ecurie.EcurieData;
import fr.kodistan.interregne.ecurie.Monture;
import fr.kodistan.interregne.ecurie.Montures;
import fr.kodistan.interregne.politics.Membership;
import fr.kodistan.interregne.war.AssaultRespawn;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;

/**
 * Whoever has a town comes back to life at its town hall, from its foundation on (Duncan, 24/12); the others at the
 * imperial city. Arenas and dungeons bring their own dead back themselves. An assault's own
 * rule ({@link AssaultRespawn}, later in the order) has the last word, and a bed slept in keeps its use.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class RetourEnVille
{
    /** Blocks around the point of return cleared of wild monsters. */
    private static final double CHASSE = 16;

    private RetourEnVille()
    {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRespawnPosition(final PlayerRespawnPositionEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isFromEndFight() || ArenaDimensions.isArena(player.level())
              || Membres.donjon(player.level()) || litValide(player, event))
        {
            return;
        }
        final IColony ville = Membership.colonyOf(player.server, player.getUUID());
        if (ville == null || Membres.abandonnee(ville))
        {
            return;
        }
        final DimensionTransition avant = event.getDimensionTransition();
        final Vec3 ici = AssaultRespawn.standNear(player.server.overworld(), ville.getCenter());
        chasser(player.server.overworld(), ici);
        event.setDimensionTransition(new DimensionTransition(player.server.overworld(), ici, Vec3.ZERO, avant.yRot(), avant.xRot(), DimensionTransition.DO_NOTHING));
    }

    /**
     * A zombie come in under the town hall's roof killed him again at each return (verif11): the wild monsters around go.
     * Only Minecraft's own, with no name and not kept: neither raiders, troops nor a creature someone put there.
     */
    private static void chasser(final ServerLevel level, final Vec3 ici)
    {
        level.getEntitiesOfClass(Mob.class, AABB.ofSize(ici, 2 * CHASSE, CHASSE, 2 * CHASSE), mob -> mob instanceof Enemy && !mob.hasCustomName()
          && !mob.isPersistenceRequired() && "minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace())).forEach(Mob::discard);
    }

    /** His horse stayed where he fell, sometimes far away: it comes when he whistles, nothing else says so then. */
    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isEndConquered() || player.level().dimension() != Level.OVERWORLD || !Montures.disponible())
        {
            return;
        }
        final EcurieData.Ecurie ecurie = EcurieData.get(player.server).trouver(player.getUUID());
        final Monture monture = ecurie == null ? null : ecurie.active();
        if (monture != null && monture.dehors() && Montures.interdit(player) == null)
        {
            player.displayClientMessage(Component.literal("Siffle ton cheval : touche ").append(Component.keybind("key.icys-better-horses.call")).append("."), true);
        }
    }

    /** A bed of his own, still standing. A night at the city's inn (a forced point) gives way to the town. */
    private static boolean litValide(final ServerPlayer player, final PlayerRespawnPositionEvent event)
    {
        return player.getRespawnPosition() != null && !player.isRespawnForced() && !event.getDimensionTransition().missingRespawnBlock();
    }
}
