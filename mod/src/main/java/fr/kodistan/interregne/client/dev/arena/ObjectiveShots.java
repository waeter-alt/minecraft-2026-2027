package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.ObjectiveHud;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the objectives (mod/docs/arenes-gameplay.md, 12), with fake data around the player:
 * <ul>
 *   <li>{@code arene-objectif-zone}: a capture just announced by a long name, a hill in view held by an enemy and
 *   contested (marker), another hill opening behind (arrow at the edge), and the no-gain line;</li>
 *   <li>{@code arene-objectif-porteur}: an enemy carrying the relic off to the side (arrow), oneself carrying the Flame
 *   (hold countdown, no arrow), the golden door opening soon ahead (marker).</li>
 * </ul>
 */
public final class ObjectiveShots
{
    private ObjectiveShots()
    {
    }

    /** @return whether {@code spec} is one of this feature's targets, which are then added */
    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        switch (spec)
        {
            case "arene-objectif-zone" -> targets.add(new UiScenarios.Target("arene-objectif-zone", 0, ObjectiveShots::zone));
            case "arene-objectif-porteur" -> targets.add(new UiScenarios.Target("arene-objectif-porteur", 0, ObjectiveShots::carrier));
            default ->
            {
                return false;
            }
        }
        return true;
    }

    private static void arena()
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        // The capture window is rarely the focused one: without this, the pause menu comes back over the HUD
        mc.options.pauseOnLostFocus = false;
        mc.player.getActiveEffectsMap().clear();
        ClientArena.demo(new ArenaEnterPayload("portes", "Les Portes", "ouverte"),
          new ArenaStatePayload("minecraft:arrow", 14, 20, false, 0, 12, List.of(), 0, 0, "base"), 60_000);
    }

    /** A point {@code ahead} blocks in front of the player's eyes and {@code side} blocks to their right. */
    private static Vec3 around(final double ahead, final double side)
    {
        final Minecraft mc = Minecraft.getInstance();
        final Vec3 eye = mc.player.getEyePosition();
        final Vec3 look = Vec3.directionFromRotation(0, mc.player.getYRot());
        final Vec3 right = new Vec3(-look.z, 0, look.x);
        return eye.add(look.scale(ahead)).add(right.scale(side)).add(0, -1.5, 0);
    }

    private static CompoundTag detail(final int index)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("i", index);
        return tag;
    }

    private static CompoundTag announce(final String key, final String who, final String objective)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putInt("seq", (int) (System.nanoTime() & 0x7FFFFFFF));
        tag.putString("cle", key);
        tag.putString("qui", who);
        tag.putUUID("uuid", UUID.nameUUIDFromBytes(who.getBytes()));
        tag.putInt("camp", -1);
        tag.putString("obj", objective);
        return tag;
    }

    private static void zone()
    {
        arena();
        final CompoundTag extra = new CompoundTag();
        final ListTag details = new ListTag();
        details.add(detail(0));
        final CompoundTag waiting = detail(1);
        waiting.putInt("attente", 12 * 20);
        details.add(waiting);
        extra.put(ArenaObjectives.EXTRA_LIST, details);
        extra.put(ArenaObjectives.EXTRA_ANNOUNCE, announce("captured", "Chevalier_Lumineux", "forge"));
        final List<ArenaGimmickPayload.Objective> objectives = List.of(
          new ArenaGimmickPayload.Objective("feu_tour", ArenaObjectives.ZONE, around(22, -7), 0.6F, -1, "Ariuk_le_Grand", true, true),
          new ArenaGimmickPayload.Objective("forge", ArenaObjectives.ZONE, around(-25, 4), 0F, -1, "", false, true));
        ObjectiveHud.holdFlashForDemo(true);
        GimmickHudLayer.demo(new ArenaGimmickPayload("portes", "", ArenaGimmickPayload.REST, 0, 0, objectives, ArenaGimmickPayload.Bounty.NONE,
          -1, 0, extra));
    }

    private static void carrier()
    {
        arena();
        final Minecraft mc = Minecraft.getInstance();
        final CompoundTag extra = new CompoundTag();
        final ListTag details = new ListTag();
        final CompoundTag enemy = detail(0);
        enemy.putUUID("porteur", UUID.nameUUIDFromBytes("Ariuk_le_Grand".getBytes()));
        enemy.putInt("reste", 18 * 20);
        details.add(enemy);
        final CompoundTag self = detail(1);
        self.putUUID("porteur", mc.player.getUUID());
        self.putInt("reste", 21 * 20);
        details.add(self);
        final CompoundTag door = detail(2);
        door.putInt("attente", 6 * 20);
        details.add(door);
        extra.put(ArenaObjectives.EXTRA_LIST, details);
        extra.put(ArenaObjectives.EXTRA_ANNOUNCE, announce("carrier", "Ariuk_le_Grand", "relique"));
        final String me = mc.player.getGameProfile().getName();
        final List<ArenaGimmickPayload.Objective> objectives = List.of(
          new ArenaGimmickPayload.Objective("relique", ArenaObjectives.CARRIER, around(6, 30), 0.4F, -1, "Ariuk_le_Grand", false, false),
          new ArenaGimmickPayload.Objective("flamme", ArenaObjectives.CARRIER, mc.player.position().add(0, 2.2, 0), 0.3F, -1, me, false, false),
          new ArenaGimmickPayload.Objective("porte_doree", ArenaObjectives.DOOR, around(28, 6), 0F, -1, "", false, false));
        ObjectiveHud.holdFlashForDemo(true);
        GimmickHudLayer.demo(new ArenaGimmickPayload("portes", "", ArenaGimmickPayload.REST, 0, 0, objectives, ArenaGimmickPayload.Bounty.NONE,
          -1, 0, extra));
    }
}
