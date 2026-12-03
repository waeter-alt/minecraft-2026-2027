package fr.kodistan.interregne.client.dev.arena;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import fr.kodistan.interregne.client.arena.Announcer;
import fr.kodistan.interregne.client.arena.ClientArena;
import fr.kodistan.interregne.client.dev.UiScenarios;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaEventPayload;
import fr.kodistan.interregne.network.ArenaStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.List;
import java.util.UUID;

/**
 * UiShot captures of the PvP HUD (T5, T6). Every one has six effects on the player (four good, two bad: both rows of
 * the vanilla icons) and a full kill feed, so the feed is seen under the icons and nothing overlaps.
 * <ul>
 *   <li>{@code arene-hud}: the HUD at rest; ammunition at 15 % (red), streak 4, a bonus about to end, a kill that paid
 *   nothing, a 16-letter name, a kill by a reinforcement, a fall.</li>
 *   <li>{@code arene-hud-annonce}: « PENTAKILL » shown, the streak under it, one more announcement waiting.</li>
 *   <li>{@code arene-hud-entree}: the arena's name in big at the entry, a long one.</li>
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
            default -> {
                return false;
            }
        }
        return true;
    }

    private static void hud(final ArenaEnterPayload arena, final long enteredAgo)
    {
        final Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        // The capture window is rarely the focused one: without this, the pause menu comes back over the HUD
        mc.options.pauseOnLostFocus = false;
        final LocalPlayer player = mc.player;
        player.getActiveEffectsMap().clear();
        for (final Holder<MobEffect> effect : EFFECTS)
        {
            player.forceAddEffect(new MobEffectInstance(effect, 20 * 600, 0), null);
        }
        ClientArena.demo(arena, new ArenaStatePayload("minecraft:arrow", 3, 20, false, 4, 37,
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
