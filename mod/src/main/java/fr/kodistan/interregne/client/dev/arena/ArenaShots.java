package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HitMarkerHud;
import fr.kodistan.interregne.client.arena.ObjectiveHud;
import fr.kodistan.interregne.client.arena.parts.BatClientParts;
import fr.kodistan.interregne.client.arena.parts.CommonClientParts;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

/**
 * The UiShot captures of the PvP mode, one file per feature (docs/oneshot/mode-pvp-conception.md, 16): each feature
 * adds its targets in its own file, none edits {@link UiScenarios}.
 */
public final class ArenaShots
{
    private ArenaShots()
    {
    }

    /**
     * @param spec the whole spec, lower case ({@code arene-hud}, {@code arene-prime}…)
     * @return whether a feature knew the spec and added its targets
     */
    public static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        final List<UiScenarios.Target> added = new ArrayList<>();
        if (!addOwn(added, spec))
        {
            return false;
        }
        // Each target starts from a clean HUD: what one leaves (an objective, a frozen banner, the subtitles…) would show on the next
        for (final UiScenarios.Target target : added)
        {
            targets.add(new UiScenarios.Target(target.name(), target.settleTicks(), () -> {
                reset();
                target.open().run();
            }));
        }
        return true;
    }

    /** Every arena HUD part back to rest, the player alive and standing, in the first person view, with no effect. */
    private static void reset()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        mc.options.pauseOnLostFocus = false;
        mc.options.showSubtitles().set(false);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (mc.player != null)
        {
            if (mc.player.isDeadOrDying())
            {
                InterregneMod.LOGGER.warn("UiShot arène : joueur mort avant une capture, il réapparaît");
                mc.player.respawn();
            }
            mc.player.getActiveEffectsMap().clear();
        }
        Announcer.demo(null, 0, List.of());
        EventBannerHud.freeze(false);
        ObjectiveHud.holdFlashForDemo(false);
        HitMarkerHud.demo(null, 0);
        CommonClientParts.StreakRewardHud.demo("", 0);
        BatClientParts.demoHomeRun(false);
        BatClientParts.demoCharge(Double.NaN);
        GiantShots.reset();
        BuildShots.reset();
        MatchShots.reset();
        ReapparitionShots.reset();
        GimmickHudLayer.demo(new ArenaGimmickPayload("", "", ArenaGimmickPayload.REST, 0, 0, List.of(), ArenaGimmickPayload.Bounty.NONE, false,
          new CompoundTag()));
    }

    private static boolean addOwn(final List<UiScenarios.Target> targets, final String spec)
    {
        return HudShots.add(targets, spec)
          || BuildShots.add(targets, spec)
          || MatchShots.add(targets, spec)
          || PortalShots.add(targets, spec)
          || PickupShots.add(targets, spec)
          || BatShots.add(targets, spec)
          || ReinforcementShots.add(targets, spec)
          || AirdropShots.add(targets, spec)
          || SafeZoneShots.add(targets, spec)
          || ObjectiveShots.add(targets, spec)
          || CommonShots.add(targets, spec)
          || TrapShots.add(targets, spec)
          || ModelShots.add(targets, spec)
          || GiantShots.add(targets, spec)
          || SoundShots.add(targets, spec)
          || ZoneShots.add(targets, spec)
          || HeartShots.add(targets, spec)
          || PickupFxShots.add(targets, spec)
          || GaugeShots.add(targets, spec)
          || WheelShots.add(targets, spec)
          || DarknessShots.add(targets, spec)
          || ReapparitionShots.add(targets, spec);
    }
}
