package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.InterregneMod;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the Influence gauge during a capture (retours 3, critère 14), target {@code arene-jauge}, the
 * player in their own hill at 60 %: {@code -capture} (the gauge out above the crosshair, under the objective's bar),
 * {@code -annonce} (with « PENTAKILL » and the streak under it), {@code -banniere} (with the announcement and an active
 * event's banner), {@code -gain} (a kill paid during the capture) and {@code -pire} (all of it, a bounty's banner, both
 * rows of effect icons, a kill feed and five bonuses). {@code -arrivee} is the only one with the clock running: the gauge
 * goes out for the capture first, the announcement comes {@link #ARRIVAL_TICKS} later and the gauge makes it room. Its
 * hill also pays nothing (« pas d'adversaire » under the bar): at 854x480 at scale 2 that stack is the one where the gauge
 * has to move down.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class GaugeShots
{
    private static final List<String> NAMES = List.of("arene-jauge-capture", "arene-jauge-annonce", "arene-jauge-banniere", "arene-jauge-gain",
      "arene-jauge-pire", "arene-jauge-arrivee");
    private static final List<Holder<MobEffect>> EFFECTS = List.of(MobEffects.FIRE_RESISTANCE, MobEffects.DAMAGE_RESISTANCE,
      MobEffects.WEAKNESS);

    private static final int ARRIVAL_TICKS = 20;
    /** Ticks left before the announcement of {@code -arrivee} comes, 0 when none is due. */
    private static int arrival;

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
        // The arrival: the announcement's time to come, then the gauge's to move and the zoom's to end
        targets.add(new UiScenarios.Target(spec, spec.equals("arene-jauge-arrivee") ? ARRIVAL_TICKS + 15 : 10, () -> {
            arrival = 0;
            switch (spec)
            {
                case "arene-jauge-capture" -> capture(false, false, InfluenceGauge.Demo.CAPTURE);
                case "arene-jauge-annonce" -> capture(true, false, InfluenceGauge.Demo.CAPTURE);
                case "arene-jauge-banniere" -> capture(true, true, InfluenceGauge.Demo.CAPTURE);
                case "arene-jauge-gain" -> capture(true, false, InfluenceGauge.Demo.CAPTURE_GAIN);
                case "arene-jauge-arrivee" -> arrive();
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
        gimmick(player, banner ? "maelstrom" : "", ArenaGimmickPayload.Bounty.NONE, false);
        announce(announced ? player.getGameProfile().getName() : null, 900);
        InfluenceGauge.demo(demo);
    }

    private static void arrive()
    {
        capture(false, false, InfluenceGauge.Demo.REST);
        gimmick(Minecraft.getInstance().player, "", ArenaGimmickPayload.Bounty.NONE, true);
        // The demo stopped the clock: running again, the gauge makes its own trip
        InfluenceGauge.reset();
        arrival = ARRIVAL_TICKS;
    }

    @SubscribeEvent
    static void onTick(final ClientTickEvent.Post event)
    {
        if (arrival > 0 && --arrival == 0 && Minecraft.getInstance().player != null)
        {
            announce(Minecraft.getInstance().player.getGameProfile().getName(), 0);
        }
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
        gimmick(player, "maelstrom", bounty, false);
        BountyHud.demoSince(400);
        announce(player.getGameProfile().getName(), 900);
        InfluenceGauge.demo(InfluenceGauge.Demo.CAPTURE_GAIN);
    }

    /** A hill around the player, their own, at 60 %: the gauge works the capture out as in a real one. */
    private static void gimmick(final LocalPlayer player, final String event, final ArenaGimmickPayload.Bounty bounty,
      final boolean unpaid)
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
          player.position(), 0.6F, -1, player.getGameProfile().getName(), false, unpaid));
        EventBannerHud.freeze(true);
        GimmickHudLayer.demo(new ArenaGimmickPayload("feu", event, event.isEmpty() ? ArenaGimmickPayload.REST : ArenaGimmickPayload.ACTIVE,
          event.isEmpty() ? 0 : 260, event.isEmpty() ? 0 : 400, objectives, bounty, -1, 0, extra));
    }

    private static void announce(final String self, final long shownAgo)
    {
        Announcer.demo(self == null ? null
          : new Announcer.Announcement("interregne.arena.announce.penta", "interregne.arena.announce.streak.5", self, "penta", true), shownAgo, List.of());
    }

    private static void kill(final String killer, final String victim, final int streak)
    {
        ClientArena.onEvent(new ArenaEventPayload(ArenaEventPayload.Kind.KILL, UUID.nameUUIDFromBytes(killer.getBytes()), killer, 7,
          UUID.nameUUIDFromBytes(victim.getBytes()), victim, 8, streak, 0, false, true));
    }
}
