package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaIncognito;
import fr.kodistan.interregne.arena.ArenaRuntime;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaState;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The quick teleports of /admin (cité, a town, an arena, a dungeon, a player), on the admin himself only.
 */
public final class AdminTeleports
{
    public static final String EN_PARTIE = "Quitte d'abord la partie d'arène (bouton Sortir).";
    public static final String MORT      = "Tu es mort : réapparais d'abord.";

    private AdminTeleports()
    {
    }

    /**
     * Why the admin cannot be moved now, or null. In an arena game the stash would give back the wrong mode and the
     * game would lose a player without its exit (a visit as a hidden admin ends by itself, see {@link #move}); dead, the
     * death screen is in front and the body is gone.
     */
    @Nullable
    public static String refusal(final ServerPlayer actor)
    {
        if (ArenaSessions.inGame(actor) && !ArenaIncognito.is(actor))
        {
            return EN_PARTIE;
        }
        if (!actor.isAlive() || actor.isDeadOrDying())
        {
            return MORT;
        }
        return null;
    }

    @Nullable
    public static String toCite(final ServerPlayer actor)
    {
        final MinecraftServer server = actor.server;
        final AdminData.Arrivee arrivee = AdminData.get(server).citeArrivee();
        if (arrivee != null)
        {
            final ServerLevel level = server.getLevel(arrivee.dimension());
            if (level != null)
            {
                return move(actor, level, arrivee.pos().getX() + 0.5, arrivee.pos().getY(), arrivee.pos().getZ() + 0.5, arrivee.yaw(), false);
            }
        }
        final BlockPos spawn = server.overworld().getSharedSpawnPos();
        return move(actor, server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, actor.getYRot(), true);
    }

    @Nullable
    public static String toVille(final ServerPlayer actor, final IColony colony)
    {
        if (!(colony.getWorld() instanceof ServerLevel level))
        {
            return "Le monde de cette ville n'est pas chargé.";
        }
        final IBuilding hall = colony.getBuildingManager().getTownHall();
        final BlockPos at = hall != null ? hall.getPosition() : colony.getCenter();
        return move(actor, level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, actor.getYRot(), true);
    }

    /** Into an arena, at its first spawn: in creative and unseen, with everything in it at hand. */
    @Nullable
    public static String toArene(final ServerPlayer actor, final String arenaId)
    {
        final ArenaDefinition arena = Arenas.get(arenaId);
        if (arena == null)
        {
            return "Arène inconnue : " + arenaId + ".";
        }
        final String refusal = enter(actor, arena);
        if (refusal == null)
        {
            final ArenaDefinition.Placement spawn = arena.spawns().getFirst();
            actor.teleportTo(actor.serverLevel(), spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
        }
        return refusal;
    }

    /** The admin hidden in this arena, wherever he is now (another arena included: out of it first). */
    @Nullable
    private static String enter(final ServerPlayer actor, final ArenaDefinition arena)
    {
        final String refusal = refusal(actor);
        if (refusal != null)
        {
            return refusal;
        }
        if (ArenaIncognito.is(actor) && arena.id().equals(ArenaSessions.arenaOf(actor)))
        {
            return null;
        }
        if (!arena.id().equals(ArenaRuntime.open()) && ArenaState.get(actor.server).placed(arena.id()) == null)
        {
            return arena.name() + " n'est pas encore installée : ouvre-la d'abord.";
        }
        final String out = outOfArena(actor);
        if (out != null)
        {
            return out;
        }
        if (actor.isSleeping())
        {
            actor.stopSleeping();
        }
        return ArenaSessions.enterHidden(actor, arena);
    }

    /** Ends the admin's visit of an arena, if any: his things and his mode back, where he came from. */
    @Nullable
    public static String outOfArena(final ServerPlayer actor)
    {
        return ArenaIncognito.is(actor) ? ArenaSessions.leave(actor) : null;
    }

    @Nullable
    public static String toDonjon(final ServerPlayer actor, final String defId)
    {
        final PortalDefs.Def def = donjon(defId);
        if (def == null)
        {
            return "Donjon inconnu : " + defId + ".";
        }
        final PortalConfig.Destination d = PortalConfig.destination(def);
        if (d == null)
        {
            return "Destination de " + PortalConfig.name(def) + " non réglée.";
        }
        final ServerLevel level = actor.server.getLevel(ResourceKey.create(Registries.DIMENSION, d.dimension()));
        if (level == null)
        {
            return "La dimension de " + PortalConfig.name(def) + " manque sur le serveur.";
        }
        return move(actor, level, d.x(), d.y(), d.z(), d.yaw(), false);
    }

    @Nullable
    public static String toJoueur(final ServerPlayer actor, final UUID target)
    {
        final ServerPlayer other = actor.server.getPlayerList().getPlayer(target);
        if (other == null)
        {
            return "Ce joueur n'est pas en ligne.";
        }
        if (other == actor)
        {
            return "C'est toi.";
        }
        if (ArenaDimensions.isArena(other.level()))
        {
            final ArenaDefinition arena = arenaAt(other.serverLevel());
            if (arena == null)
            {
                return "L'arène de ce joueur est inconnue.";
            }
            final String refusal = enter(actor, arena);
            if (refusal == null)
            {
                actor.teleportTo(other.serverLevel(), other.getX(), other.getY(), other.getZ(), other.getYRot(), 0);
            }
            return refusal;
        }
        return move(actor, other.serverLevel(), other.getX(), other.getY(), other.getZ(), other.getYRot(), false);
    }

    @Nullable
    private static ArenaDefinition arenaAt(final ServerLevel level)
    {
        for (final ArenaDefinition arena : Arenas.all())
        {
            if (arena.dimension().equals(level.dimension().location()))
            {
                return arena;
            }
        }
        return null;
    }

    @Nullable
    static PortalDefs.Def donjon(final String defId)
    {
        for (final PortalDefs.Def def : PortalDefs.all())
        {
            if (def.dungeon() && def.id().equals(defId))
            {
                return def;
            }
        }
        return null;
    }

    /**
     * Moves the admin: off his mount or bed first, then to the spot (the highest standing place of the column when
     * {@code surface}). A visit of an arena ends first.
     */
    @Nullable
    static String move(final ServerPlayer actor, final ServerLevel level, final double x, final double y, final double z, final float yaw,
      final boolean surface)
    {
        final String refusal = refusal(actor);
        if (refusal != null)
        {
            return refusal;
        }
        final String out = outOfArena(actor);
        if (out != null)
        {
            return out;
        }
        double ty = y;
        if (surface)
        {
            level.getChunk(BlockPos.containing(x, y, z));
            ty = Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)), level.getMinBuildHeight() + 1);
        }
        actor.stopRiding();
        if (actor.isSleeping())
        {
            actor.stopSleeping();
        }
        actor.resetFallDistance();
        actor.teleportTo(level, x, ty, z, yaw, actor.getXRot());
        return null;
    }
}
