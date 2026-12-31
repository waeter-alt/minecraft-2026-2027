package fr.kodistan.interregne.client.dev;

import fr.kodistan.interregne.client.touches.Touches;
import net.combat_roll.internals.RollManager;
import net.combat_roll.internals.RollingEntity;
import net.minecraft.client.player.LocalPlayer;
import net.spell_engine.client.input.SpellHotbar;
import net.spell_engine.internals.casting.SpellCaster;

import java.util.Locale;

/** What {@link PlayDriver}'s {@code sorts} answers: read from Spell Engine and Combat Roll, both in the test client. */
final class SortsEtat
{
    private SortsEtat()
    {
    }

    static String lire(final LocalPlayer player)
    {
        final StringBuilder sb = new StringBuilder(String.format(Locale.ROOT, "case %d %s | pos %.2f %.2f %.2f | vie %.1f faim %d |", player.getInventory().selected + 1,
          player.getMainHandItem(), player.getX(), player.getY(), player.getZ(), player.getHealth(), player.getFoodData().getFoodLevel()));
        final SpellCaster.Client lanceur = (SpellCaster.Client) player;
        for (final SpellHotbar.Slot slot : SpellHotbar.INSTANCE.slots)
        {
            final var touche = slot.getKeyBinding(net.minecraft.client.Minecraft.getInstance().options);
            sb.append(' ').append(touche == null ? "sans touche" : Touches.nom(touche)).append('=');
            if (slot.spell() == null)
            {
                sb.append(slot.itemStack());
                continue;
            }
            sb.append(slot.spell().unwrapKey().map(k -> k.location().toString()).orElse("?"));
            if (lanceur.getCooldownManager().isCoolingDown(slot.spell()))
            {
                sb.append("(recharge ").append(Math.round(100 * lanceur.getCooldownManager().getCooldownProgress(slot.spell(), 0))).append(" %)");
            }
        }
        if (player.isUsingItem())
        {
            sb.append(" | utilise ").append(player.getUseItem()).append(player.isBlocking() ? " (bloque)" : "");
        }
        if (lanceur.getCastedSpell() != null)
        {
            sb.append(" | incante ").append(lanceur.getSpellCastProcess().spell().unwrapKey().map(k -> k.location().toString()).orElse("?"));
        }
        final RollManager roulades = ((RollingEntity) player).getRollManager();
        final RollManager.CooldownInfo info = roulades.getCooldown();
        return sb.append(" | roulade ").append(roulades.isRolling() ? "EN COURS " : "").append(info.availableRolls()).append('/').append(info.maxRolls())
          .append(" recharge ").append(info.elapsed()).append('/').append(info.total()).toString();
    }
}
