package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.gimmick.TenebresGimmick;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickFx;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaFxPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * UiShot captures of the dark of the Blackout (retours 3, critère 11): target {@code arene-noir}, with fake data around
 * the player in whatever world is open. Four captures: the dark alone, the resting Flame's bubble seen from afar, the
 * sight of one who carries the Flame, and a noise's wave over the dark.
 */
public final class DarknessShots
{
    private DarknessShots()
    {
    }

    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (!"arene-noir".equals(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target("arene-noir", 40, () -> blackout(false, false)));
        targets.add(new UiScenarios.Target("arene-noir-flamme-au-loin", 40, () -> blackout(true, false)));
        targets.add(new UiScenarios.Target("arene-noir-porteur", 40, () -> blackout(false, true)));
        targets.add(new UiScenarios.Target("arene-noir-onde", 10, () -> {
            blackout(false, false);
            final Vec3 at = ahead(7);
            GimmickFx.handle(new ArenaFxPayload(TenebresGimmick.FX_CHANNEL, TenebresGimmick.FX_WAVE, List.of(at, at),
              TenebresGimmick.WAVE_COLOR_DARK, 60, 2F));
        }));
        return true;
    }

    private static void blackout(final boolean restingFlame, final boolean carrying)
    {
        final Minecraft mc = Minecraft.getInstance();
        ClientArena.demo(new ArenaEnterPayload(TenebresGimmick.FX_CHANNEL, "Les Ténèbres", "fermée"),
          new ArenaStatePayload(0, 0, List.of(), 0, 0, "base"), 60_000);
        final CompoundTag extra = new CompoundTag();
        if (carrying)
        {
            extra.putUUID(TenebresGimmick.EXTRA_CARRIER, mc.player.getUUID());
        }
        final List<ArenaGimmickPayload.Objective> objectives = restingFlame
          ? List.of(new ArenaGimmickPayload.Objective(TenebresGimmick.FLAME, ArenaObjectives.CARRIER, ahead(9).add(0, 1, 0), 0F, -1, "",
            false, false))
          : List.of();
        GimmickHudLayer.demo(new ArenaGimmickPayload(TenebresGimmick.FX_CHANNEL, TenebresGimmick.BLACKOUT, ArenaGimmickPayload.ACTIVE, 1200,
          2400, objectives, ArenaGimmickPayload.Bounty.NONE, -1, 0, extra));
    }

    /** A point of the ground this far in front of the player. */
    private static Vec3 ahead(final double blocks)
    {
        final Minecraft mc = Minecraft.getInstance();
        return mc.player.position().add(Vec3.directionFromRotation(0, mc.player.getYRot()).scale(blocks));
    }
}
