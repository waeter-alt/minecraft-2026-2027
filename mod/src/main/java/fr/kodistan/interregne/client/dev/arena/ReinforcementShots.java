package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.ArenaReinforcementParts;
import fr.kodistan.interregne.arena.entity.ArenaArcher;
import fr.kodistan.interregne.arena.entity.ArenaBannerEntity;
import fr.kodistan.interregne.arena.entity.ArenaSoldier;
import fr.kodistan.interregne.client.dev.UiScenarios;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import java.util.List;

/**
 * UiShot capture of the reinforcements (T11): {@code arene-renforts}, the three soldiers and their banner put in the
 * world a few blocks in front of the player, facing them, to check the GeckoLib look (level 3 légionnaires and archer).
 * Put without an owner and outside {@code ArenaReinforcements}: they fight nobody and are not timed; never saved, they
 * go with the world.
 */
public final class ReinforcementShots
{
    private ReinforcementShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!"arene-renforts".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-renforts", 60, ReinforcementShots::troops));
        return true;
    }

    private static void troops()
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        final MinecraftServer server = minecraft.getSingleplayerServer();
        minecraft.setScreen(null);
        if (player == null || server == null)
        {
            return;
        }
        player.setXRot(15F);
        final float yaw = player.getYRot();
        final double x = player.getX();
        final double y = player.getY();
        final double z = player.getZ();
        final var dimension = player.level().dimension();
        server.execute(() -> {
            final ServerLevel level = server.getLevel(dimension);
            if (level == null)
            {
                return;
            }
            final double sin = Math.sin(Math.toRadians(yaw));
            final double cos = Math.cos(Math.toRadians(yaw));
            // (side, ahead) from the player: the banner in the middle, two légionnaires before it, the archer at its side
            put(level, new ArenaBannerEntity(ArenaReinforcementParts.BANNER.get(), level), x, y, z, sin, cos, 0.0, 6.0, yaw + 180);
            put(level, new ArenaSoldier(ArenaReinforcementParts.SOLDIER.get(), level), x, y, z, sin, cos, -1.4, 4.0, yaw + 180);
            put(level, new ArenaSoldier(ArenaReinforcementParts.SOLDIER.get(), level), x, y, z, sin, cos, 1.4, 4.0, yaw + 180);
            put(level, new ArenaArcher(ArenaReinforcementParts.ARCHER.get(), level), x, y, z, sin, cos, 2.6, 6.0, yaw + 160);
        });
    }

    private static void put(final ServerLevel level, final Entity entity, final double x, final double y, final double z, final double sin,
      final double cos, final double side, final double ahead, final float facing)
    {
        // Minecraft's yaw: ahead is (-sin, cos), the player's right is (-cos, -sin)
        entity.moveTo(x - ahead * sin - side * cos, y, z + ahead * cos - side * sin, facing, 0);
        entity.setYHeadRot(facing);
        if (entity instanceof ArenaSoldier soldier)
        {
            soldier.setYBodyRot(facing);
        }
        level.addFreshEntity(entity);
    }
}
