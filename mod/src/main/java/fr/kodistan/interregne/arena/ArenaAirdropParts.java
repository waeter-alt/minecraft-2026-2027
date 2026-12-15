package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Airdrops in the arenas (T12, mod/docs/mode-pvp.md, 5.7): the crate's entity type, the arena's clock and
 * closing, and {@code /arene dev largage}.
 */
public final class ArenaAirdropParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    /** Never saved: a crate whose chunk unloads is gone, the next airdrop comes anyway. */
    public static final Supplier<EntityType<ArenaCrateEntity>> CRATE = ENTITIES.register("arena_crate",
      () -> EntityType.Builder.<ArenaCrateEntity>of(ArenaCrateEntity::new, MobCategory.MISC)
             .sized(1.3F, 1.2F)
             .clientTrackingRange(10)
             .updateInterval(2)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_crate"));

    private ArenaAirdropParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);

        ArenaRuntime.addOpenHook(ArenaAirdrops::onOpened);
        ArenaRuntime.addCloseHook(ArenaAirdrops::onClosed);
        ArenaRuntime.addTimer(ArenaAirdrops::tick);

        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaAirdrops.clear());
        ArenaCommands.addDev("largage", () -> Commands.literal("largage")
          .executes(context -> devDrop(context, false, 0))
          .then(Commands.literal("ici").executes(context -> devDrop(context, true, 0)))
          .then(Commands.literal("zone").then(Commands.argument("numero", IntegerArgumentType.integer(1))
            .executes(context -> devDrop(context, false, IntegerArgumentType.getInteger(context, "numero"))))));
    }

    /**
     * {@code /arene dev largage}: an airdrop now at one of the zones; {@code zone <numero>}: at this one of the arena's
     * file; {@code ici}: next to you (the crate on the ground, or in a closed arena the chest under the floor).
     */
    private static int devDrop(final CommandContext<CommandSourceStack> context, final boolean here, final int number)
    {
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        if (arena == null || !arena.id().equals(ArenaSessions.arenaOf(player)))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        final ServerLevel level = player.serverLevel();
        final BlockPos ahead = player.blockPosition().relative(player.getDirection(), 2);
        if (here && arena.kind() == ArenaDefinition.Kind.OUVERTE)
        {
            ArenaCommands.devLog(context.getSource(), "coffre de largage posé en " + ahead.above(3).toShortString());
            if (ArenaAirdrops.place(level, arena, ahead.above(3), false) == null)
            {
                return 0;
            }
        }
        else
        {
            final BlockPos zone;
            if (here)
            {
                zone = ArenaAirdrops.launch(level, arena, ahead) ? ahead : null;
            }
            else if (number > 0 && number <= arena.dropZones().size())
            {
                final BlockPos asked = arena.dropZones().get(number - 1);
                zone = ArenaAirdrops.launch(level, arena, asked) ? asked : null;
            }
            else
            {
                zone = number == 0 ? ArenaAirdrops.launch(level, arena) : null;
            }
            if (zone == null)
            {
                context.getSource().sendFailure(Component.literal("Aucune zone de largage utilisable dans " + arena.id()));
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "largage en " + zone.toShortString());
        }
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.airdrop"), false);
        return 1;
    }
}
