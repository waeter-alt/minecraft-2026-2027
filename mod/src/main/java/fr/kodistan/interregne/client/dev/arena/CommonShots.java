package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.BountyHud;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HitMarkerHud;
import fr.kodistan.interregne.client.arena.parts.CommonClientParts;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaHitPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the common items (mod/docs/arenes-gameplay.md, 12), with fake data:
 * <ul>
 *   <li>{@code arene-prime}: the arrow towards a leader with the longest account name, behind and to the right, and
 *   « Prime sur … » just put; {@code arene-prime-toi}: the leader's own line; {@code arene-prime-encaissee}: « PRIME ! »
 *   at the leader's fall;</li>
 *   <li>{@code arene-touche}: the kill marker and a shard's « +4 PV »; {@code arene-touche-normal}: a plain blow;
 *   {@code arene-touche-epaule}: the kill marker in the third person view (Shoulder Surfing's when it is there);</li>
 *   <li>{@code arene-serie-recompense}: « Série de 5 : munitions pleines » under an active event;</li>
 *   <li>{@code arene-frenesie}: the Frenzy active (banner and glowing edges);</li>
 *   <li>{@code arene-evenement-preavis} and {@code arene-evenement-actif}: the Maelström's banner, its longest line.</li>
 * </ul>
 * Each spec adds its own; {@code arene-communs} adds them all.
 */
public final class CommonShots
{
    private static final String ARENA = "portes";
    private static final String LONG_NAME = "WWWWWWWWWWWWWWWW";

    private CommonShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-communs" ->
            {
                for (final String one : List.of("arene-prime", "arene-touche", "arene-serie-recompense", "arene-frenesie", "arene-evenement-preavis",
                  "arene-evenement-actif"))
                {
                    add(targets, one);
                }
            }
            case "arene-prime" ->
            {
                targets.add(target("arene-prime", () -> bounty(false, 400)));
                targets.add(target("arene-prime-toi", () -> bounty(true, 60_000)));
                targets.add(target("arene-prime-encaissee", CommonShots::claimed));
            }
            case "arene-prime-toi" -> targets.add(target(spec, () -> bounty(true, 60_000)));
            case "arene-prime-encaissee" -> targets.add(target(spec, CommonShots::claimed));
            case "arene-touche" ->
            {
                targets.add(target("arene-touche", () -> hit(ArenaHitPayload.Kind.KILL, 4, false)));
                targets.add(target("arene-touche-normal", () -> hit(ArenaHitPayload.Kind.NORMAL, 0, false)));
                targets.add(target("arene-touche-epaule", () -> hit(ArenaHitPayload.Kind.KILL, 0, true)));
            }
            case "arene-touche-normal" -> targets.add(target(spec, () -> hit(ArenaHitPayload.Kind.NORMAL, 0, false)));
            case "arene-touche-epaule" -> targets.add(target(spec, () -> hit(ArenaHitPayload.Kind.KILL, 0, true)));
            case "arene-serie-recompense" -> targets.add(target(spec, CommonShots::streak));
            case "arene-frenesie" -> targets.add(target(spec, () -> event("frenesie", ArenaGimmickPayload.ACTIVE, 240, 300)));
            case "arene-evenement-preavis" -> targets.add(target(spec, () -> event("maelstrom", ArenaGimmickPayload.WARNING, 80, 100)));
            case "arene-evenement-actif" -> targets.add(target(spec, () -> event("maelstrom", ArenaGimmickPayload.ACTIVE, 260, 400)));
            default ->
            {
                return false;
            }
        }
        return true;
    }

    private static UiScenarios.Target target(final String name, final Runnable setUp)
    {
        return new UiScenarios.Target(name, 10, () -> {
            final Minecraft mc = Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.pauseOnLostFocus = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            final LocalPlayer player = mc.player;
            player.getActiveEffectsMap().clear();
            player.setXRot(0F);
            player.xRotO = 0F;
            ClientArena.demo(new ArenaEnterPayload(ARENA, "Les Portes", "fermee"),
              new ArenaStatePayload("minecraft:arrow", 16, 32, false, 2, 12, List.of(), 0, 600, "base"), 60_000);
            HitMarkerHud.demo(null, 0);
            CommonClientParts.StreakRewardHud.demo("", 0);
            state("", ArenaGimmickPayload.REST, 0, 0, ArenaGimmickPayload.Bounty.NONE);
            setUp.run();
            Announcer.demo(null, 0, List.of());
        });
    }

    private static void state(final String event, final int phase, final int ticks, final int total, final ArenaGimmickPayload.Bounty bounty)
    {
        fr.kodistan.interregne.client.arena.EventBannerHud.freeze(true);
        GimmickHudLayer.demo(new ArenaGimmickPayload(ARENA, event, phase, ticks, total, List.of(), bounty, -1, 0, new CompoundTag()));
    }

    /** A leader 40 blocks behind and to the right of the player, or the player themself. */
    private static void bounty(final boolean self, final long putAgo)
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        final UUID who = self ? player.getUUID() : UUID.nameUUIDFromBytes("prime".getBytes());
        final Vec3 behind = player.position().add(new Vec3(-28, 2, -28).yRot((float) Math.toRadians(-player.getYRot())));
        state("", ArenaGimmickPayload.REST, 0, 0, new ArenaGimmickPayload.Bounty(who, self ? player.getGameProfile().getName() : LONG_NAME, 6, 3,
          self ? player.position() : behind));
        BountyHud.demoSince(putAgo);
    }

    private static void claimed()
    {
        final LocalPlayer player = Minecraft.getInstance().player;
        ClientArena.onEvent(new ArenaEventPayload(ArenaEventPayload.Kind.BOUNTY, player.getUUID(), LONG_NAME, 2,
          UUID.nameUUIDFromBytes("prime".getBytes()), LONG_NAME, 3, 6, 0, false, true));
    }

    private static void hit(final ArenaHitPayload.Kind kind, final int pop, final boolean shoulder)
    {
        if (shoulder)
        {
            Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        HitMarkerHud.demo(kind, pop);
    }

    private static void streak()
    {
        event("orage", ArenaGimmickPayload.ACTIVE, 300, 400);
        CommonClientParts.StreakRewardHud.demo("plein", 5);
    }

    private static void event(final String id, final int phase, final int ticks, final int total)
    {
        state(id, phase, ticks, total, ArenaGimmickPayload.Bounty.NONE);
    }
}
