package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.BountyHud;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.InfluenceGauge;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the Influence gauge during a capture (retours 3, critère 14), target {@code arene-jauge}, the
 * player in their own hill at 60 %: {@code -capture} (the gauge out above the crosshair, under the objective's bar),
 * {@code -annonce} (with « PENTAKILL » and the streak under it), {@code -banniere} (with the announcement and an active
 * event's banner), {@code -gain} (a kill paid during the capture) and {@code -pire} (all of it, a bounty's banner, both
 * rows of effect icons, a kill feed and five bonuses).
 */
public final class GaugeShots
{
    private static final List<String> NAMES = List.of("arene-jauge-capture", "arene-jauge-annonce", "arene-jauge-banniere", "arene-jauge-gain",
      "arene-jauge-pire");
    private static final List<Holder<MobEffect>> EFFECTS = List.of(MobEffects.FIRE_RESISTANCE, MobEffects.DAMAGE_RESISTANCE,
      MobEffects.WEAKNESS);

    private GaugeShots()
    {
    }

    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        if (spec.equals("arene-jauge"))
        {
            NAMES.forEach(name -> add(targets, name));
            return true;
        }
        if (!NAMES.contains(spec))
        {
            return false;
        }
        targets.add(new UiScenarios.Target(spec, 10, () -> {
            switch (spec)
            {
                case "arene-jauge-capture" -> capture(false, false, InfluenceGauge.Demo.CAPTURE);
                case "arene-jauge-annonce" -> capture(true, false, InfluenceGauge.Demo.CAPTURE);
                case "arene-jauge-banniere" -> capture(true, true, InfluenceGauge.Demo.CAPTURE);
                case "arene-jauge-gain" -> capture(true, false, InfluenceGauge.Demo.CAPTURE_GAIN);
                default -> worst();
            }
        }));
        return true;
    }

    /** The player in their own hill of the Forge at 60 %, with or without an announcement and an event's banner. */
    private static void capture(final boolean announced, final boolean banner, final InfluenceGauge.Demo demo)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.gui.clear();
        ClientArena.demo(new ArenaEnterPayload("feu", "Les Forges", "fermee"),
          new ArenaStatePayload(4, 37, List.of(), 0, 0, "archere"), 60_000);
        final LocalPlayer player = mc.player;
        gimmick(player, banner ? "maelstrom" : "", ArenaGimmickPayload.Bounty.NONE);
        announce(announced ? player.getGameProfile().getName() : null);
        InfluenceGauge.demo(demo);
    }

    /** The busiest screen a capture can have. */
    private static void worst()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.gui.clear();
        final LocalPlayer player = mc.player;
        for (final Holder<MobEffect> effect : EFFECTS)
        {
            player.forceAddEffect(new MobEffectInstance(effect, 20 * 600, 0), null);
        }
        // Ticks 15 past a second: the seconds shown do not change during the capture
        ClientArena.demo(new ArenaEnterPayload("feu", "Les Forges", "fermee"), new ArenaStatePayload(4, 37,
          List.of(new ArenaStatePayload.Bonus("hate", 315, 400), new ArenaStatePayload.Bonus("bond", 255, 400),
            new ArenaStatePayload.Bonus("rage", 3015, 3600), new ArenaStatePayload.Bonus("bouclier", 55, 600),
            new ArenaStatePayload.Bonus("peau_de_fer", 215, 240)), 0, 0, "archere"), 60_000);
        kill("Ragnhild", "Sigebert", 1);
        kill("Brumelin", "Aldric", 3);
        kill("WWWWWWWWWWWWWWWW", "Chevalier_Brumel", 7);
        final ArenaGimmickPayload.Bounty bounty = new ArenaGimmickPayload.Bounty(UUID.nameUUIDFromBytes("prime".getBytes()), "WWWWWWWWWWWWWWWW", 6, 3,
          player.position().add(new Vec3(-28, 2, -28).yRot((float) Math.toRadians(-player.getYRot()))));
        gimmick(player, "maelstrom", bounty);
        BountyHud.demoSince(400);
        announce(player.getGameProfile().getName());
        InfluenceGauge.demo(InfluenceGauge.Demo.CAPTURE_GAIN);
    }

    /** A hill around the player, their own, at 60 %: the gauge works the capture out as in a real one. */
    private static void gimmick(final LocalPlayer player, final String event, final ArenaGimmickPayload.Bounty bounty)
    {
        final CompoundTag extra = new CompoundTag();
        final ListTag details = new ListTag();
        final CompoundTag hill = new CompoundTag();
        hill.putInt("i", 0);
        hill.putFloat("rayon", 4F);
        hill.putFloat("hauteur", 4F);
        details.add(hill);
        extra.put(ArenaObjectives.EXTRA_LIST, details);
        final List<ArenaGimmickPayload.Objective> objectives = List.of(new ArenaGimmickPayload.Objective("forge", ArenaObjectives.ZONE,
          player.position(), 0.6F, -1, player.getGameProfile().getName(), false, false));
        EventBannerHud.freeze(true);
        GimmickHudLayer.demo(new ArenaGimmickPayload("feu", event, event.isEmpty() ? ArenaGimmickPayload.REST : ArenaGimmickPayload.ACTIVE,
          event.isEmpty() ? 0 : 260, event.isEmpty() ? 0 : 400, objectives, bounty, -1, 0, extra));
    }

    private static void announce(final String self)
    {
        Announcer.demo(self == null ? null
          : new Announcer.Announcement("interregne.arena.announce.penta", "interregne.arena.announce.streak.5", self, "penta", true), 900, List.of());
    }

    private static void kill(final String killer, final String victim, final int streak)
    {
        ClientArena.onEvent(new ArenaEventPayload(ArenaEventPayload.Kind.KILL, UUID.nameUUIDFromBytes(killer.getBytes()), killer, 7,
          UUID.nameUUIDFromBytes(victim.getBytes()), victim, 8, streak, 0, false, true));
    }
}
