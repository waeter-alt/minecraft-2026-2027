package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import fr.kodistan.interregne.arena.objective.ArenaObjectives;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Registration of what the gimmick of Piège adds (its DeferredRegisters, {@code /arene dev} sub-commands and
 * listeners), called once from {@code ArenaRegistries}: the arena's task never edits a shared register.
 * <ul>
 *   <li>the capture listener that hands the scientist's key to whoever takes the Noyau;</li>
 *   <li>during a Surge, the pulls on the consoles go through {@link PiegeGimmick#pull} (the short recharge) before
 *   the console's own use.</li>
 * </ul>
 */
public final class PiegeParts
{
    private PiegeParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaObjectives.addCaptureListener(PiegeGimmick::onCapture);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerInteractEvent.RightClickBlock.class, PiegeParts::onRightClick);
    }

    private static void onRightClick(final PlayerInteractEvent.RightClickBlock event)
    {
        if (!PiegeGimmick.INSTANCE.surging() || !(event.getEntity() instanceof ServerPlayer player)
          || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof ArenaConsoleBlock))
        {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() == InteractionHand.MAIN_HAND)
        {
            PiegeGimmick.INSTANCE.pull(player, event.getPos());
        }
    }
}
