package fr.kodistan.interregne.admin;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.arena.ArenaDefinition;
import fr.kodistan.interregne.arena.ArenaDimensions;
import fr.kodistan.interregne.arena.ArenaImporter;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.Arenas;
import fr.kodistan.interregne.cite.eglise.PortalConfig;
import fr.kodistan.interregne.cite.eglise.PortalDefs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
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
     * game would lose a player without its exit; dead, the death screen is in front and the body is gone.
     */
    @Nullable
    public static String refusal(final ServerPlayer actor)
    {
        if (ArenaSessions.inGame(actor))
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
                return move(actor, level, arrivee.pos().getX() + 0.5, arrivee.pos().getY(), arrivee.pos().getZ() + 0.5, arrivee.yaw(), false, false);
            }
        }
        final BlockPos spawn = server.overworld().getSharedSpawnPos();
        return move(actor, server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, actor.getYRot(), true, false);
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
        return move(actor, level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, actor.getYRot(), true, false);
    }

    /** To the first spawn of an arena, in spectator: the arena's own rules send back anyone else who is not playing. */
    @Nullable
    public static String toArene(final ServerPlayer actor, final String arenaId)
    {
        final ArenaDefinition arena = Arenas.get(arenaId);
        if (arena == null)
        {
            return "Arène inconnue : " + arenaId + ".";
        }
        final ServerLevel level = ArenaImporter.level(actor.server, arena);
        if (level == null || arena.spawns().isEmpty())
        {
            return arena.name() + " n'est pas posée sur ce serveur.";
        }
        final ArenaDefinition.Placement spawn = arena.spawns().getFirst();
        return move(actor, level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), false, true);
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
        return move(actor, level, d.x(), d.y(), d.z(), d.yaw(), false, false);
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
        return move(actor, other.serverLevel(), other.getX(), other.getY(), other.getZ(), other.getYRot(), false,
          ArenaDimensions.isArena(other.level()));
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
     * {@code surface}), in spectator when {@code spectator}.
     */
    @Nullable
    static String move(final ServerPlayer actor, final ServerLevel level, final double x, final double y, final double z, final float yaw,
      final boolean surface, final boolean spectator)
    {
        final String refusal = refusal(actor);
        if (refusal != null)
        {
            return refusal;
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
        if (spectator && actor.gameMode.getGameModeForPlayer() != GameType.SPECTATOR)
        {
            actor.setGameMode(GameType.SPECTATOR);
        }
        actor.resetFallDistance();
        actor.teleportTo(level, x, ty, z, yaw, actor.getXRot());
        return null;
    }
}
