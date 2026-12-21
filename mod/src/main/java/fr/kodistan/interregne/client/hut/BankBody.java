package fr.kodistan.interregne.client.hut;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import fr.kodistan.interregne.client.ClientTreasury;
import fr.kodistan.interregne.client.tutorial.Anchors;
import fr.kodistan.interregne.client.ui.Palette;
import fr.kodistan.interregne.economy.Wallet;
import fr.kodistan.interregne.network.OpenRegionalBankPayload;
import fr.kodistan.interregne.network.RegionalBankActionPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * The bank's body in its hut window: the treasury against what the bank holds, paying in everything carried, and
 * withdrawing (managers only). The level and its upgrade are the hut window's.
 */
final class BankBody implements HutBody
{
    private static final String MANAGERS = "Réservé au propriétaire et aux officiers de la colonie.";

    @Nullable
    private static OpenRegionalBankPayload state;
    /** When {@link #state} arrived, in game ticks: the upgrade countdown runs from there. */
    private static long receivedAt;
    /** When the window last asked the server again, in game ticks. */
    private static long askedAt = Long.MIN_VALUE;

    static void receive(final OpenRegionalBankPayload payload)
    {
        state = payload;
        receivedAt = gameTime();
        ClientTreasury.set(payload.colonyKey(), payload.balance());
    }

    private static long gameTime()
    {
        final var level = net.minecraft.client.Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    /**
     * Ticks left on the upgrade's construction as the window counts them, -1 when none runs.
     */
    static int upgradeTicksLeft(final OpenRegionalBankPayload bank)
    {
        return bank.upgradeTicks() < 0 ? -1 : (int) Math.max(0, bank.upgradeTicks() - (gameTime() - receivedAt));
    }

    /**
     * The window shows the server's answer of a moment ago: once the builder has raised the bank, or once its countdown is
     * over, it asks again, so the bigger vault shows within a second (playtest 2026-12-20: the old size stayed until the
     * window was opened again).
     */
    private static void refreshIfStale(final OpenRegionalBankPayload bank, final IBuildingView building)
    {
        if (building.getBuildingLevel() != bank.level() || (bank.upgradeTicks() >= 0 && upgradeTicksLeft(bank) == 0))
        {
            ask(building);
        }
    }

    /**
     * Asks the server for the bank's state, at most once a second.
     */
    private static void ask(final IBuildingView building)
    {
        final long now = gameTime();
        if (now - askedAt >= 20 || now < askedAt)
        {
            askedAt = now;
            PacketDistributor.sendToServer(new RegionalBankActionPayload(building.getPosition(), RegionalBankActionPayload.OPEN, 0));
        }
    }

    /**
     * Whether the player stands too far for the server to answer (the catalogue's « Ouvrir » works from anywhere).
     */
    static boolean tooFar(final IBuildingView building)
    {
        if (fr.kodistan.interregne.client.dev.DevOverrides.bankFar != null)
        {
            return fr.kodistan.interregne.client.dev.DevOverrides.bankFar;
        }
        final var player = net.minecraft.client.Minecraft.getInstance().player;
        final double reach = fr.kodistan.interregne.economy.RegionalBank.REACH;
        return player != null && player.distanceToSqr(building.getPosition().getCenter()) > reach * reach;
    }

    private static void send(final OpenRegionalBankPayload bank, final int action, final long amount)
    {
        PacketDistributor.sendToServer(new RegionalBankActionPayload(bank.bank(), action, amount));
    }

    @Override
    public boolean wantsField()
    {
        return true;
    }

    @Override
    public int render(final BodyKit kit, final GuiGraphics graphics, final int mouseX, final int mouseY, final String tab, final IBuildingView building, final int x,
      int y, final int width)
    {
        final OpenRegionalBankPayload bank = state;
        if (building.getBuildingLevel() >= 1 && tooFar(building))
        {
            return y + fr.kodistan.interregne.client.ui.Ui.banner(graphics, kit.font(), x, y, width, fr.kodistan.interregne.client.ui.Ui.State.BAD, "Trop loin",
              "approche-toi à moins de " + fr.kodistan.interregne.economy.RegionalBank.REACH + " blocs de la banque") + 21;
        }
        if (bank == null || !bank.bank().equals(building.getPosition()))
        {
            // Walked back within reach after « Trop loin », or the answer was lost: ask again rather than wait forever
            if (building.getBuildingLevel() >= 1 && fr.kodistan.interregne.client.dev.DevOverrides.bankFar == null)
            {
                ask(building);
            }
            return HutBodies.loading(kit, graphics, x, y, width, building);
        }
        refreshIfStale(bank, building);
        final boolean full = bank.balance() >= bank.capacity();
        final long room = Math.max(0, bank.capacity() - bank.balance());
        final int top = y;
        y = kit.heroCapped(graphics, x, y, width, "TRÉSOR DE LA COLONIE", bank.balance(), bank.capacity());
        kit.heroGauge(graphics, x, top, width, bank.balance(), bank.capacity());
        kit.anchor(Anchors.BANQUE_TRESOR, x, top, width, y - 6 - top);

        final long purse = kit.purse();
        final String depositWhy = !bank.member() ? "Réservé aux membres de la colonie." : full ? "Le trésor est plein : améliore la banque."
          : purse <= 0 ? "Tu ne portes aucune couronne." : null;
        y = kit.bigButton(graphics, mouseX, mouseY, x, y, width, purse > 0 ? "Verser mes " + BodyKit.couronnes(Math.min(purse, room)) + " au trésor" : "Rien à verser",
          depositWhy == null, depositWhy == null ? (purse > room ? "Le trésor ne prend que " + BodyKit.couronnes(room) + " de plus." : null) : depositWhy,
          () -> send(bank, RegionalBankActionPayload.DEPOSIT, 0), Anchors.BANQUE_VERSER);

        y = kit.panel(graphics, mouseX, mouseY, x, y, width, "Retirer", bank.manager() ? null : "officiers seulement", BodyKit.AMOUNTS,
          amount -> !bank.manager() ? MANAGERS : BodyKit.notMore(amount, bank.balance(), "dans le trésor"),
          amount -> send(bank, RegionalBankActionPayload.WITHDRAW, amount), true, amount -> "il restera " + BodyKit.couronnes(bank.balance() - amount));

        final int upgrading = upgradeTicksLeft(bank);
        if (upgrading >= 0)
        {
            y = 14 + 4 + y + fr.kodistan.interregne.client.ui.Ui.banner(graphics, kit.font(), x, y, width, fr.kodistan.interregne.client.ui.Ui.State.WAIT,
              "Agrandissement en cours", BodyKit.couronnes(bank.nextCapacity()) + " dans " + fr.kodistan.interregne.colony.BuildCosts.formatSeconds((upgrading + 19) / 20));
        }
        else if (bank.upgradeCost() >= 0)
        {
            y = kit.note(graphics, x + 2, y + 2, width - 4, "Niveau " + (bank.level() + 1) + " : contient jusqu'à " + BodyKit.couronnes(bank.nextCapacity()), Palette.MUTED) + 4;
        }
        return y;
    }
}
