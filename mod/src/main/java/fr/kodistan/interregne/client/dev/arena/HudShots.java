package fr.kodistan.interregne.client.dev.arena;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.BountyHud;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.EventBannerHud;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HitMarkerHud;
import fr.kodistan.interregne.client.arena.InfluenceGauge;
import fr.kodistan.interregne.client.arena.parts.CommonClientParts;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ColonyColorsPayload;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaHitPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * UiShot captures of the PvP HUD (T5, T6). Every one has six effects on the player (four good, two bad: both rows of
 * the vanilla icons) and a full kill feed, so the feed is seen under the icons and nothing overlaps.
 * <ul>
 *   <li>{@code arene-hud}: the HUD at rest; no ammunition plate, streak 4, a bonus about to end, a kill that paid
 *   nothing, a 16-letter name, a kill by a reinforcement, a fall.</li>
 *   <li>{@code arene-hud-annonce}: « PENTAKILL » shown, the streak under it, one more announcement waiting.</li>
 *   <li>{@code arene-hud-entree}: the arena's name in big at the entry, a long one.</li>
 *   <li>{@code arene-hud-fil-camps}: the feed with a dark camp colour (navy, made light enough), one's own kills and
 *   losses marked on the left edge, streak flames.</li>
 *   <li>{@code arene-hud-fil-renforts}: the feed with reinforcement kills (banner in the killer's colour) and trap kills
 *   (cog).</li>
 *   <li>{@code arene-sous-titres}: the vanilla subtitles on, eight arena sounds just played around the player, over the
 *   HUD's bottom right corner (the streak's plate under them): the kill feed gives way to them.</li>
 *   <li>{@code arene-hud-complet}: the whole HUD at once (mod/docs/arenes-gameplay.md, 12), five bonuses, the
 *   Influence gauge in the spotlight with a gain popping.</li>
 *   <li>{@code arene-hud-influence}: the Influence gauge in five captures (mod/docs/arenes-retours-1/9-jauge.md):
 *   {@code -repos}, {@code -capture} (the player in a hill at 60 %, the gauge shaking), {@code -gains} (in the spotlight
 *   above the crosshair, a second « +N » popping, a flash, the figure rolling up; docs/oneshot/arenes-retours-2-
 *   conception.md, 3.4), {@code -vedette} (the middle of its hold, « +12 » for a bounty) and {@code -vedette-pire} (with
 *   « PENTAKILL », a bounty's banner, the full feed and the Noyau's overload title).</li>
 *   <li>{@code arene-hud-bonus-zones}: the bonus lines of the captured zones (docs/oneshot/arenes-retours-2, point 6):
 *   Surcharge, Chaleur, Bénédiction, Flamme and the Cœur's Favour, each with its icon and its seconds.</li>
 * </ul>
 * The client stays "in the arena" after the captures, until the next logout.
 */
public final class HudShots
{
    private static final List<Holder<MobEffect>> EFFECTS = List.of(MobEffects.FIRE_RESISTANCE, MobEffects.DAMAGE_RESISTANCE,
      MobEffects.DAMAGE_BOOST, MobEffects.WATER_BREATHING, MobEffects.WEAKNESS, MobEffects.DIG_SLOWDOWN);

    private HudShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-hud" -> targets.add(new UiScenarios.Target("arene-hud", 0, () -> {
                hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                Announcer.demo(null, 0, List.of());
            }));
            case "arene-hud-annonce" -> targets.add(new UiScenarios.Target("arene-hud-annonce", 0, () -> {
                hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                final String self = Minecraft.getInstance().player.getGameProfile().getName();
                Announcer.demo(new Announcer.Announcement("interregne.arena.announce.penta", "interregne.arena.announce.streak.5", self, "penta", true),
                  900, List.of(new Announcer.Announcement("interregne.arena.announce.shutdown", null, "Ragnhild", "interruption", false)));
            }));
            case "arene-hud-entree" -> targets.add(new UiScenarios.Target("arene-hud-entree", 0, () -> {
                hud(new ArenaEnterPayload("croissant", "Croissant de glace", "ouverte"), 1_200);
                Announcer.demo(null, 0, List.of());
            }));
            case "arene-hud-fil-camps" -> targets.add(new UiScenarios.Target("arene-hud-fil-camps", 0, () -> {
                hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                campsFeed();
                Announcer.demo(null, 0, List.of());
            }));
            case "arene-hud-fil-renforts" -> targets.add(new UiScenarios.Target("arene-hud-fil-renforts", 0, () -> {
                hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                reinforcementFeed();
                Announcer.demo(null, 0, List.of());
            }));
            case "arene-sous-titres" -> targets.add(new UiScenarios.Target("arene-sous-titres", SUBTITLE_SETTLE, () -> {
                hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                Announcer.demo(null, 0, List.of());
                Minecraft.getInstance().options.showSubtitles().set(true);
                // The subtitle overlay starts listening at its first frame with the option on: the sounds come after it
                soundsIn = 3;
            }));
            case "arene-hud-complet" -> targets.add(new UiScenarios.Target("arene-hud-complet", 10, HudShots::everything));
            case "arene-hud-influence" -> {
                targets.add(new UiScenarios.Target("arene-hud-influence-repos", 0, () -> {
                    hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                    Announcer.demo(null, 0, List.of());
                    InfluenceGauge.demo(InfluenceGauge.Demo.REST);
                }));
                targets.add(new UiScenarios.Target("arene-hud-influence-capture", 10, () -> {
                    hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                    Announcer.demo(null, 0, List.of());
                    captureAroundPlayer();
                    InfluenceGauge.demo(InfluenceGauge.Demo.CAPTURE);
                }));
                targets.add(new UiScenarios.Target("arene-hud-influence-gains", 10, () -> {
                    hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                    Announcer.demo(null, 0, List.of());
                    InfluenceGauge.demo(InfluenceGauge.Demo.GAINS);
                }));
                targets.add(new UiScenarios.Target("arene-hud-influence-vedette", 10, () -> {
                    hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
                    Announcer.demo(null, 0, List.of());
                    InfluenceGauge.demo(InfluenceGauge.Demo.SPOTLIGHT);
                }));
                targets.add(new UiScenarios.Target("arene-hud-influence-vedette-pire", 10, HudShots::spotlightWorst));
            }
            case "arene-hud-bonus-zones" -> targets.add(new UiScenarios.Target("arene-hud-bonus-zones", 0, HudShots::zoneBonuses));
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Everything at once, the worst case of a busy minute: the six effect icons, a full kill feed, two bonuses, a
     * streak, an announcement with one waiting, an active event's banner, two objectives (one contested,
     * one waiting), a bounty on a long name behind the player, the kill marker and a streak reward. Nothing may cover
     * anything else at any of the three sizes.
     */
    private static void everything()
    {
        hud(new ArenaEnterPayload("portes", "Les Portes", "fermee"), 60_000);
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        final String self = player.getGameProfile().getName();
        Announcer.demo(new Announcer.Announcement("interregne.arena.announce.penta", "interregne.arena.announce.streak.5", self, "penta", true),
          900, List.of(new Announcer.Announcement("interregne.arena.announce.shutdown", null, "Ragnhild", "interruption", false)));
        final Vec3 look = Vec3.directionFromRotation(0, player.getYRot());
        final Vec3 right = new Vec3(-look.z, 0, look.x);
        final Vec3 eye = player.getEyePosition().add(0, -1.5, 0);
        final CompoundTag extra = new CompoundTag();
        final ListTag details = new ListTag();
        final CompoundTag first = new CompoundTag();
        first.putInt("i", 0);
        details.add(first);
        final CompoundTag waiting = new CompoundTag();
        waiting.putInt("i", 1);
        waiting.putInt("attente", 12 * 20);
        details.add(waiting);
        extra.put(ArenaObjectives.EXTRA_LIST, details);
        final List<ArenaGimmickPayload.Objective> objectives = List.of(
          new ArenaGimmickPayload.Objective("feu_tour", ArenaObjectives.ZONE, eye.add(look.scale(22)).add(right.scale(-7)), 0.6F, -1, "Ariuk_le_Grand", true, false),
          new ArenaGimmickPayload.Objective("forge", ArenaObjectives.ZONE, eye.add(look.scale(-25)).add(right.scale(4)), 0F, -1, "", false, false));
        final ArenaGimmickPayload.Bounty bounty = new ArenaGimmickPayload.Bounty(UUID.nameUUIDFromBytes("prime".getBytes()), "WWWWWWWWWWWWWWWW", 6, 3,
          player.position().add(new Vec3(-28, 2, -28).yRot((float) Math.toRadians(-player.getYRot()))));
        EventBannerHud.freeze(true);
        GimmickHudLayer.demo(new ArenaGimmickPayload("portes", "maelstrom", ArenaGimmickPayload.ACTIVE, 260, 400, objectives, bounty, -1, 0, extra));
        BountyHud.demoSince(400);
        HitMarkerHud.demo(ArenaHitPayload.Kind.KILL, 4);
        CommonClientParts.StreakRewardHud.demo("plein", 5);
        // Five bonuses, the most the pedestals can stack, the gauge in the spotlight. Their ticks are 15 past a
        // second, like hud()'s: the seconds shown must not change during the capture
        ClientArena.onState(new ArenaStatePayload(4, 37, List.of(new ArenaStatePayload.Bonus("hate", 315, 400),
          new ArenaStatePayload.Bonus("bond", 255, 400), new ArenaStatePayload.Bonus("rage", 3015, 3600), new ArenaStatePayload.Bonus("bouclier", 55, 600),
          new ArenaStatePayload.Bonus("peau_de_fer", 215, 240)), 0, 0, "archere"));
        InfluenceGauge.demo(InfluenceGauge.Demo.GAINS);
    }

    /**
     * The gauge in the spotlight in the busiest case around the crosshair: « PENTAKILL » with one more waiting, a bounty's
     * banner at the top, the full kill feed under both rows of effect icons, the Noyau's overload title (vanilla) with
     * its subtitle. The gauge must keep clear of all of it, and the feed step down under it.
     */
    private static void spotlightWorst()
    {
        hud(new ArenaEnterPayload("piege", "Le Piège", "fermee"), 60_000);
        final Minecraft mc = Minecraft.getInstance();
        final LocalPlayer player = mc.player;
        final String self = player.getGameProfile().getName();
        Announcer.demo(new Announcer.Announcement("interregne.arena.announce.penta", "interregne.arena.announce.streak.5", self, "penta", true),
          900, List.of(new Announcer.Announcement("interregne.arena.announce.shutdown", null, "Ragnhild", "interruption", false)));
        final ArenaGimmickPayload.Bounty bounty = new ArenaGimmickPayload.Bounty(UUID.nameUUIDFromBytes("prime".getBytes()), "WWWWWWWWWWWWWWWW", 6, 3,
          player.position().add(new Vec3(-28, 2, -28).yRot((float) Math.toRadians(-player.getYRot()))));
        GimmickHudLayer.demo(new ArenaGimmickPayload("piege", "", ArenaGimmickPayload.REST, 0, 0, List.of(), bounty, -1, 0, new CompoundTag()));
        BountyHud.demoSince(400);
        // As PiegeGimmick sends it at the Noyau's capture, kept up for the whole capture
        mc.gui.setTimes(0, 20 * 60, 0);
        mc.gui.setSubtitle(Component.translatable("interregne.arena.piege.overload_ours"));
        mc.gui.setTitle(Component.translatable("interregne.arena.piege.overload"));
        // Taken down by tick() once this capture is over: the next targets (other features', which do not go through
        // hud()) would have it over them
        listen();
        overloadTitleFor = 0;
        InfluenceGauge.demo(InfluenceGauge.Demo.SPOTLIGHT);
    }

    /**
     * The zone bonuses' lines, top left, one per captured zone whose bonus no other capture shows. Ticks 15 past a
     * second, like hud()'s, so the seconds shown do not change during the capture.
     */
    private static void zoneBonuses()
    {
        hud(new ArenaEnterPayload("piege", "Le Piège", "fermee"), 60_000);
        Announcer.demo(null, 0, List.of());
        ClientArena.onState(new ArenaStatePayload(4, 37, List.of(new ArenaStatePayload.Bonus("surcharge", 395, 600),
          new ArenaStatePayload.Bonus("chaleur", 595, 600), new ArenaStatePayload.Bonus("benediction", 315, 400),
          new ArenaStatePayload.Bonus("flamme", 1195, 1200), new ArenaStatePayload.Bonus("coeur_abysses", 55, 600)), 0, 0, "archere"));
    }

    /** A hill around the player, their own, at 60 %: the gauge works the capture out as in a real one. */
    private static void captureAroundPlayer()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        final CompoundTag extra = new CompoundTag();
        final ListTag details = new ListTag();
        final CompoundTag hill = new CompoundTag();
        hill.putInt("i", 0);
        hill.putFloat("rayon", 4F);
        details.add(hill);
        extra.put(ArenaObjectives.EXTRA_LIST, details);
        final List<ArenaGimmickPayload.Objective> objectives = List.of(new ArenaGimmickPayload.Objective("forge", ArenaObjectives.ZONE,
          player.position(), 0.6F, -1, player.getGameProfile().getName(), false, false));
        GimmickHudLayer.demo(new ArenaGimmickPayload("portes", "", ArenaGimmickPayload.REST, 0, 0, objectives, ArenaGimmickPayload.Bounty.NONE, -1, 0,
          extra));
    }

    /** Ticks given to the subtitles' capture: the sounds play 3 ticks in, the subtitles last 3 s. */
    private static final int SUBTITLE_SETTLE = 20;
    /** Arena sounds with the longest subtitles, and a few short ones, played around the player. */
    private static final List<String> SUBTITLE_SOUNDS = List.of("arene.renforts.fumee", "arene.zone.ejection", "arene.socle.legendaire",
      "arene.largage.annonce", "arene.cristal", "arene.batte.homerun", "arene.foule.grand", "arene.tremplin");
    /** A dark camp colour: the feed must lighten it. */
    private static final int NAVY = 0x1B2A6B;
    private static final int DEMO_COLONY = 9_001;
    private static final int DEMO_ENEMY_COLONY = 9_002;

    /** Ticks before the subtitles' sounds play, -1 when none wait. */
    private static int soundsIn = -1;
    /** Ticks the demo colours are still put back (the server's colour sync, every 5 s, would take them away). */
    private static int coloursFor;
    private static boolean listening;
    /**
     * Ticks since the worst spotlight put the Noyau's title up, -1 when it is down. Its own capture is taken at UiShot's
     * settle (8) + its 10 + 3 = 21 ticks, the next target's 11 ticks at least after its own start: taken down in between.
     */
    private static int overloadTitleFor = -1;
    private static final int OVERLOAD_TITLE_TICKS = 26;

    private static void listen()
    {
        if (!listening)
        {
            listening = true;
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick()
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
        {
            soundsIn = -1;
            coloursFor = 0;
            overloadTitleFor = -1;
            return;
        }
        // Counted here and not by the title's own timer: that one stops while a screen pauses the game (a tooltip's)
        if (overloadTitleFor >= 0 && ++overloadTitleFor > OVERLOAD_TITLE_TICKS)
        {
            overloadTitleFor = -1;
            mc.gui.clear();
        }
        if (coloursFor > 0)
        {
            coloursFor--;
            ColonyColors.receive(new ColonyColorsPayload(Map.of(DEMO_COLONY, NAVY, DEMO_ENEMY_COLONY, 0xC03A2B), Map.of(mc.player.getUUID(), NAVY)));
        }
        if (soundsIn >= 0 && soundsIn-- == 0)
        {
            for (int i = 0; i < SUBTITLE_SOUNDS.size(); i++)
            {
                // Around the player, so the subtitles' arrows point both ways
                final double angle = Math.PI * 2 * i / SUBTITLE_SOUNDS.size();
                mc.getSoundManager().play(new SimpleSoundInstance(ResourceLocation.fromNamespaceAndPath("interregne", SUBTITLE_SOUNDS.get(i)),
                  SoundSource.PLAYERS, 0.4F, 1.0F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.LINEAR,
                  mc.player.getX() + Math.sin(angle) * 4, mc.player.getY(), mc.player.getZ() + Math.cos(angle) * 4, false));
            }
        }
    }

    /** Oneself and an ally in a navy colony, enemies of another: kills both ways, streaks, an unpaid one. */
    private static void campsFeed()
    {
        listen();
        coloursFor = 400;
        final LocalPlayer player = Minecraft.getInstance().player;
        final UUID self = player.getUUID();
        final String selfName = player.getGameProfile().getName();
        final UUID ally = UUID.nameUUIDFromBytes("Sigebert".getBytes());
        final UUID enemy = UUID.nameUUIDFromBytes("Ragnhild".getBytes());
        final UUID other = UUID.nameUUIDFromBytes("Brumelin".getBytes());
        ColonyColors.receive(new ColonyColorsPayload(Map.of(DEMO_COLONY, NAVY, DEMO_ENEMY_COLONY, 0xC03A2B), Map.of(self, NAVY)));
        ClientArena.onEvent(kill(other, "Brumelin", DEMO_ENEMY_COLONY, UUID.nameUUIDFromBytes("Aldric".getBytes()), "Aldric", 8, 1, false, true));
        ClientArena.onEvent(kill(enemy, "Ragnhild", DEMO_ENEMY_COLONY, self, selfName, DEMO_COLONY, 3, false, true));
        ClientArena.onEvent(kill(ally, "Sigebert", DEMO_COLONY, enemy, "Ragnhild", DEMO_ENEMY_COLONY, 1, false, false));
        ClientArena.onEvent(kill(ally, "Sigebert", DEMO_COLONY, other, "Brumelin", DEMO_ENEMY_COLONY, 4, false, true));
        ClientArena.onEvent(kill(self, selfName, DEMO_COLONY, UUID.nameUUIDFromBytes("Chevalier_Brumel".getBytes()), "Chevalier_Brumel", 7, 12, false, true));
    }

    /** Reinforcement kills (ally, enemy, oneself) and trap kills, with a long name and a streak on the longest line. */
    private static void reinforcementFeed()
    {
        listen();
        coloursFor = 400;
        final LocalPlayer player = Minecraft.getInstance().player;
        final UUID self = player.getUUID();
        final String selfName = player.getGameProfile().getName();
        final UUID ally = UUID.nameUUIDFromBytes("Sigebert".getBytes());
        final UUID enemy = UUID.nameUUIDFromBytes("Ragnhild".getBytes());
        ColonyColors.receive(new ColonyColorsPayload(Map.of(DEMO_COLONY, NAVY, DEMO_ENEMY_COLONY, 0xC03A2B), Map.of(self, NAVY)));
        ClientArena.onEvent(kill(enemy, "Ragnhild", DEMO_ENEMY_COLONY, ally, "Sigebert", DEMO_COLONY, 2, true, true));
        // As the server does: every credited kill as KILL, then the trap's TRAP_KILL for the same death
        ClientArena.onEvent(kill(ally, "Sigebert", DEMO_COLONY, enemy, "Ragnhild", DEMO_ENEMY_COLONY, 1, false, true));
        ClientArena.onEvent(trapKill(ally, "Sigebert", DEMO_COLONY, enemy, "Ragnhild", DEMO_ENEMY_COLONY, 1));
        ClientArena.onEvent(kill(self, selfName, DEMO_COLONY, UUID.nameUUIDFromBytes("Chevalier_Brumel".getBytes()), "Chevalier_Brumel", 7, 5, true, true));
        ClientArena.onEvent(kill(enemy, "Ragnhild", DEMO_ENEMY_COLONY, self, selfName, DEMO_COLONY, 3, false, true));
        ClientArena.onEvent(trapKill(enemy, "Ragnhild", DEMO_ENEMY_COLONY, self, selfName, DEMO_COLONY, 3));
        ClientArena.onEvent(kill(ally, "Sigebert", DEMO_COLONY, UUID.nameUUIDFromBytes("WWWWWWWWWWWWWWWW".getBytes()), "WWWWWWWWWWWWWWWW", 8, 7, true, false));
    }

    private static ArenaEventPayload trapKill(final UUID killer, final String killerName, final int killerColony, final UUID victim,
                                              final String victimName, final int victimColony, final int streak)
    {
        return new ArenaEventPayload(ArenaEventPayload.Kind.TRAP_KILL, killer, killerName, killerColony, victim, victimName, victimColony,
          streak, 0, false, true);
    }

    private static void hud(final ArenaEnterPayload arena, final long enteredAgo)
    {
        coloursFor = 0;
        soundsIn = -1;
        overloadTitleFor = -1;
        InfluenceGauge.reset();
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        // A title left by another capture (the worst spotlight's) would cover this one
        mc.gui.clear();
        // The capture window is rarely the focused one: without this, the pause menu comes back over the HUD
        mc.options.pauseOnLostFocus = false;
        final LocalPlayer player = mc.player;
        player.getActiveEffectsMap().clear();
        for (final Holder<MobEffect> effect : EFFECTS)
        {
            player.forceAddEffect(new MobEffectInstance(effect, 20 * 600, 0), null);
        }
        ClientArena.demo(arena, new ArenaStatePayload(4, 37,
          List.of(new ArenaStatePayload.Bonus("hate", 315, 400), new ArenaStatePayload.Bonus("bouclier", 55, 600)), 0, 0, "archere"), enteredAgo);

        final UUID self = player.getUUID();
        final String selfName = player.getGameProfile().getName();
        final IColony own = IColonyManager.getInstance().getIColonyByOwner(mc.level, player);
        final int colony = own == null ? -1 : own.getID();
        final UUID ally = UUID.nameUUIDFromBytes("Sigebert".getBytes());
        final UUID enemy = UUID.nameUUIDFromBytes("Ragnhild".getBytes());
        // Oldest first: the feed shows the newest on top
        ClientArena.onEvent(kill(UUID.nameUUIDFromBytes("Brumelin".getBytes()), "Brumelin", 7, UUID.nameUUIDFromBytes("Aldric".getBytes()), "Aldric", 8, 1, false, true));
        ClientArena.onEvent(kill(self, selfName, colony, UUID.nameUUIDFromBytes("Chevalier_Brumel".getBytes()), "Chevalier_Brumel", 7, 4, false, true));
        ClientArena.onEvent(kill(ally, "Sigebert", colony, enemy, "Ragnhild", 7, 1, false, false));
        ClientArena.onEvent(kill(ArenaEventPayload.NOBODY, "", -1, UUID.nameUUIDFromBytes("Ysolde".getBytes()), "Ysolde", 8, 0, false, false));
        ClientArena.onEvent(kill(enemy, "Ragnhild", 7, ally, "Sigebert", colony, 2, true, true));
    }

    private static ArenaEventPayload kill(final UUID killer, final String killerName, final int killerColony, final UUID victim,
                                          final String victimName, final int victimColony, final int streak, final boolean reinforcement,
                                          final boolean paid)
    {
        return new ArenaEventPayload(ArenaEventPayload.Kind.KILL, killer, killerName, killerColony, victim, victimName, victimColony,
          streak, 0, reinforcement, paid);
    }
}
