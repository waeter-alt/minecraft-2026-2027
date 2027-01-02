package fr.kodistan.interregne.client.dev;

import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.client.war.BandeauGuerre;
import fr.kodistan.interregne.mixin.client.BossHealthOverlayAccessor;
import fr.kodistan.interregne.network.SignalDefensePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * UiShot, les deux appels des gardes ({@code screen=signal}) : {@code signal-formation}, {@code signal-repli} (sa ville),
 * {@code -ennemi} (l'attaquant) et {@code -allie}, épée en main pour la barre de sorts, avec les barres d'une vraie bataille. La lumière dans le
 * monde ne s'y voit pas : elle demande une bataille ({@code tools/guerre_simple}).
 */
final class SignalShots
{
    private SignalShots()
    {
    }

    static void add(final List<UiScenarios.Target> targets, final IColonyView colony)
    {
        for (final SignalDefensePayload.Genre genre : SignalDefensePayload.Genre.values())
        {
            for (final SignalDefensePayload.Camp camp : SignalDefensePayload.Camp.values())
            {
                final String nom = "signal-" + genre.name().toLowerCase(java.util.Locale.ROOT) + (camp == SignalDefensePayload.Camp.SIEN ? "" : "-" + camp.name().toLowerCase(java.util.Locale.ROOT));
                targets.add(new UiScenarios.Target(nom, 30, () -> {
                    final Minecraft mc = Minecraft.getInstance();
                    mc.setScreen(null);
                    final var inv = mc.player.getInventory();
                    final int place = inv.selected;
                    final ItemStack tenu = inv.getItem(place);
                    inv.setItem(place, new ItemStack(Items.DIAMOND_SWORD));
                    final Runnable barres = barres(mc);
                    figer(genre, camp);
                    UiScenarios.apresCapture(() -> {
                        BandeauGuerre.figer(null);
                        inv.setItem(place, tenu);
                        barres.run();
                    });
                }, Objects::isNull));
            }
        }
    }

    /** Before the battle there is no bar yet: the banner stands at the very top, level with the counters. */
    static void sansBarres(final List<UiScenarios.Target> targets)
    {
        targets.add(new UiScenarios.Target("signal-formation-sans-barres", 30, () -> {
            Minecraft.getInstance().setScreen(null);
            figer(SignalDefensePayload.Genre.FORMATION, SignalDefensePayload.Camp.SIEN);
            UiScenarios.apresCapture(() -> BandeauGuerre.figer(null));
        }, Objects::isNull));
    }

    static void figer(final SignalDefensePayload.Genre genre, final SignalDefensePayload.Camp camp)
    {
        BandeauGuerre.figer(new SignalDefensePayload(genre, camp, "Saint-Aubin-des-Bruyères", BlockPos.ZERO, List.of(1, 2, 3)));
    }

    private static Map<UUID, LerpingBossEvent> evenements(final Minecraft mc)
    {
        return ((BossHealthOverlayAccessor) mc.gui.getBossOverlay()).interregne$events();
    }

    /** The bars of an assault, one more than a small screen has room for; what takes them away. */
    static Runnable barres(final Minecraft mc)
    {
        final List<UUID> ids = List.of(new UUID(7, 1), new UUID(7, 2), new UUID(7, 3), new UUID(7, 4), new UUID(7, 5));
        final List<String> noms = List.of("⚔ Bataille à Saint-Aubin-des-Bruyères — 7:42", "Muraille", "Hôtel de ville", "Caserne", "Tour de garde");
        for (int i = 0; i < ids.size(); i++)
        {
            evenements(mc).put(ids.get(i), new LerpingBossEvent(ids.get(i), Component.literal(noms.get(i)), 0.6F, i == 0 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED,
              i == 0 ? BossEvent.BossBarOverlay.PROGRESS : BossEvent.BossBarOverlay.NOTCHED_10, false, false, false));
        }
        return () -> ids.forEach(evenements(mc)::remove);
    }
}
