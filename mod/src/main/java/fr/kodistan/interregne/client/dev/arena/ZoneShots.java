package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * UiShot captures of the capture zones (retours 3, critère 5): target {@code arene-zone}, a hill put around the player
 * in the test world. {@code arene-zone} is standing in a hill one's side is taking; with it, {@code -ennemi} and
 * {@code -conteste} (inside too), and {@code -loin}, a free hill seen from 16 blocks.
 */
public final class ZoneShots
{
    private ZoneShots()
    {
    }

    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!spec.equals("arene-zone"))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-zone", 30, () -> zone(0, 0.6F, "moi", false)));
        targets.add(new UiScenarios.Target("arene-zone-ennemi", 30, () -> zone(0, 0.35F, "Ariuk_le_Grand", false)));
        targets.add(new UiScenarios.Target("arene-zone-conteste", 30, () -> zone(0, 0.5F, "Ariuk_le_Grand", true)));
        targets.add(new UiScenarios.Target("arene-zone-loin", 30, () -> zone(16, 0F, "", false)));
        return true;
    }

    /** @param holder « moi » for oneself, empty for nobody */
    private static void zone(final double ahead, final float progress, final String holder, final boolean contested)
    {
        final Minecraft mc = Minecraft.getInstance();
        ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "ouverte"),
          new ArenaStatePayload("minecraft:arrow", 14, 20, false, 0, 12, List.of(), 0, 0, "base"), 60_000);
        mc.player.setXRot(ahead > 0 ? 8F : 28F);
        final Vec3 look = Vec3.directionFromRotation(0, mc.player.getYRot());
        final BlockPos at = BlockPos.containing(mc.player.position().add(look.scale(ahead)));
        final CompoundTag detail = new CompoundTag();
        detail.putInt("i", 0);
        detail.putFloat("rayon", 4F);
        detail.putFloat("hauteur", 4F);
        final ListTag details = new ListTag();
        details.add(detail);
        final CompoundTag extra = new CompoundTag();
        extra.put(ArenaObjectives.EXTRA_LIST, details);
        final String name = holder.equals("moi") ? mc.player.getGameProfile().getName() : holder;
        GimmickHudLayer.demo(new ArenaGimmickPayload("portes", "", ArenaGimmickPayload.REST, 0, 0,
          List.of(new ArenaGimmickPayload.Objective("forge", ArenaObjectives.ZONE, Vec3.atBottomCenterOf(at), progress, -1, name, contested,
            false)), ArenaGimmickPayload.Bounty.NONE, -1, 0, extra));
    }
}
