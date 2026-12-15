package fr.kodistan.interregne.client.dev.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.arena.GimmickHudLayer;
import fr.kodistan.interregne.client.arena.HeartOrbs;
import fr.kodistan.interregne.client.arena.PickupFlashHud;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaGimmickPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the pickup flash and the orbs of a heart (retours 3, critère 10): target {@code arene-ramassage},
 * or one of its shots by name. Each asks the integrated server for the real pickup message and holds the animation at
 * one age. The hearts: {@code -coeur-depart}, {@code -vol}, {@code -barres} (the bars swollen), and {@code -coeur-or}
 * taken at one's feet; then one shot per other family.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PickupFxShots
{
    /** @param ahead blocks in front of the player where it is taken, {@code aside} to the right */
    private record Shot(String name, String kind, int color, long age, double ahead, double aside)
    {
    }

    private static final List<Shot> SHOTS = List.of(
      heart("arene-ramassage-coeur-depart", ArenaPedestalDraw.HEART, 100, 5, 2),
      heart("arene-ramassage-coeur-vol", ArenaPedestalDraw.HEART, 350, 5, 2),
      heart("arene-ramassage-coeur-barres", ArenaPedestalDraw.HEART, 750, 5, 2),
      heart("arene-ramassage-coeur-or", ArenaPedestalDraw.GOLDEN_HEART, 250, 0, 0),
      content("arene-ramassage-bonus", "vampirisme", 250),
      content("arene-ramassage-grand-bonus", "bouclier", 60),
      content("arene-ramassage-objet", ArenaPickups.LIGHTNING_FLASK, 150),
      new Shot("arene-ramassage-dore", ArenaPickups.GOLD_KIND + "interregne:arena_bat", ArenaPickups.LEGENDARY, 150, 0, 0),
      new Shot("arene-ramassage-relique", ArenaPickups.RELIC_KIND + "interregne:arena_relic", ArenaPickups.RELIC_COLOR, 150, 0, 0));

    /** The state of the shot being taken; the next target's reset replaces it, and the player is then put back. */
    @Nullable
    private static ArenaGimmickPayload shooting;
    @Nullable
    private static GameType before;

    private PickupFxShots()
    {
    }

    private static Shot heart(final String name, final String kind, final long age, final double ahead, final double aside)
    {
        return new Shot(name, kind, ArenaPedestalDraw.color(kind), age, ahead, aside);
    }

    private static Shot content(final String name, final String kind, final long age)
    {
        return new Shot(name, kind, ArenaPedestalDraw.color(kind), age, 0, 0);
    }

    static boolean add(final List<UiScenarios.Target> targets, final String spec)
    {
        final List<Shot> asked = SHOTS.stream().filter(shot -> spec.equals("arene-ramassage") || spec.equals(shot.name())).toList();
        asked.forEach(shot -> targets.add(new UiScenarios.Target(shot.name(), 30, () -> open(shot))));
        return !asked.isEmpty();
    }

    private static void open(final Shot shot)
    {
        final Minecraft mc = Minecraft.getInstance();
        final MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null || mc.gameMode == null)
        {
            return;
        }
        mc.gui.clear();
        ClientArena.demo(new ArenaEnterPayload("feu", "Les Forges", "fermee"), new ArenaStatePayload(4, 37, List.of(), 0, 0, "archere"), 60_000);
        shooting = new ArenaGimmickPayload("feu", "", ArenaGimmickPayload.REST, 0, 0, List.of(), ArenaGimmickPayload.Bounty.NONE, -1, 0,
          new CompoundTag());
        GimmickHudLayer.demo(shooting);
        // The vanilla bars the orbs fly to only show out of creative, and read better half empty
        if (before == null)
        {
            before = mc.gameMode.getPlayerMode();
        }
        mc.gameMode.setLocalMode(GameType.SURVIVAL);
        mc.player.setHealth(8);
        mc.player.getFoodData().setFoodLevel(10);
        mc.player.setXRot(0);

        PickupFlashHud.clear();
        HeartOrbs.clear();
        PickupFlashHud.hold(shot.age());
        HeartOrbs.hold(shot.age());
        final Vec3 forward = Vec3.directionFromRotation(0, mc.player.getYRot());
        final Vec3 at = mc.player.position().add(forward.scale(shot.ahead())).add(forward.yRot((float) -Math.PI / 2).scale(shot.aside()))
          .add(0, shot.ahead() > 0 ? 0.85 : 0, 0);
        final UUID id = mc.player.getUUID();
        server.execute(() -> {
            final ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
            {
                ArenaPickups.tell(player, shot.kind(), at, shot.color());
            }
        });
    }

    @SubscribeEvent
    static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (shooting == null || GimmickHudLayer.state() == shooting)
        {
            return;
        }
        shooting = null;
        PickupFlashHud.clear();
        HeartOrbs.clear();
        if (before != null && mc.player != null && mc.gameMode != null)
        {
            mc.gameMode.setLocalMode(before);
            mc.player.setHealth(mc.player.getMaxHealth());
            mc.player.getFoodData().setFoodLevel(20);
        }
        before = null;
    }
}
