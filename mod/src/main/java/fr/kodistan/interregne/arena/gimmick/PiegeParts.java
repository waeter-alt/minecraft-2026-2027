package fr.kodistan.interregne.arena.gimmick;

import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.arena.ArenaHud;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.ArenaTraps;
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
 *   <li>the capture listener that sets off the Noyau's Overload ({@link PiegeGimmick#overload}) when it is taken;</li>
 *   <li>during a Surge, the pulls on the consoles go through {@link PiegeGimmick#pull} (the short recharge) before
 *   the console's own use;</li>
 *   <li>the values of the Piège's traps ({@link #TUNING}: darts, gas, spring, read from the settings at each use) and its
 *   hammers consoles, which bring the real presses down ({@link PiegePresses#slam});</li>
 *   <li>the Surge's speed: taken back at a death and at the exit, its « Surtension » line in the HUD
 *   ({@link PiegeGimmick#fillHud}).</li>
 * </ul>
 */
public final class PiegeParts
{
    /** The Piège's traps are deadlier than their types' (retours 1, point 3); Les Portes keep the types' values. */
    public static final ArenaTraps.Tuning TUNING = new ArenaTraps.Tuning()
    {
        @Override
        public float damage(final ArenaTraps.Type type, final float fallback)
        {
            return type == ArenaTraps.Type.FLECHETTES ? Config.ARENA_PIEGE_DART_DAMAGE.get() : fallback;
        }

        @Override
        public float gasDamage()
        {
            return Config.ARENA_PIEGE_GAS_DAMAGE.get();
        }

        @Override
        public int gasPoison()
        {
            return Config.ARENA_PIEGE_GAS_POISON_LEVEL.get();
        }

        @Override
        public float ceilingDamage()
        {
            return Config.ARENA_PIEGE_SPRING_CEILING_DAMAGE.get();
        }
    };

    private PiegeParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaTraps.setTuning("piege", TUNING);
        ArenaTraps.setHammerHandler("piege", PiegePresses.INSTANCE::slam);
        ArenaObjectives.addCaptureListener(PiegeGimmick::onCapture);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, PlayerInteractEvent.RightClickBlock.class, PiegeParts::onRightClick);
        ArenaSessions.addDeathHook(PiegeGimmick::slowDown);
        ArenaSessions.addExitHook(PiegeGimmick::slowDown);
        ArenaHud.addProvider(PiegeGimmick::fillHud);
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
