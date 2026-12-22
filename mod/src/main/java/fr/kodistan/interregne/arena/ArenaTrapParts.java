package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.block.ArenaConsoleBlock;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.item.BlockItem;

import java.util.List;

/**
 * Registration of the traps fired from a console (mod/docs/arenes-gameplay.md, 4.4 and 5, item 8): the console block and
 * its item, the server tick of {@link ArenaTraps}, its hooks (opening, closing, fixture, exit, kill feed, server
 * stopping) and {@code /arene dev piege <id>}. Called once from {@link ArenaRegistries}.
 */
public final class ArenaTrapParts
{
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);

    public static final DeferredBlock<ArenaConsoleBlock> CONSOLE = BLOCKS.registerBlock("arena_console", ArenaConsoleBlock::new,
      BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(-1.0F, 3_600_000.0F)
        .noLootTable()
        .sound(SoundType.METAL)
        .pushReaction(PushReaction.BLOCK)
        .noOcclusion()
        .lightLevel(state -> state.getValue(ArenaConsoleBlock.READY) ? 9 : 5));

    public static final DeferredItem<BlockItem> CONSOLE_ITEM = ITEMS.registerSimpleBlockItem("arena_console", CONSOLE);

    private ArenaTrapParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);

        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ArenaTraps.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, event -> ArenaTraps.stopping(event.getServer()));
        ArenaRuntime.addOpenHook(ArenaTraps::restConsoles);
        ArenaRuntime.addFixture(ArenaTraps::restConsoles);
        ArenaRuntime.addCloseHook(ArenaTraps::onClosed);
        ArenaSessions.addExitHook(ArenaTraps::onExit);
        ArenaScoring.addKillListener(ArenaTraps::onDeath);

        ArenaCommands.addDev("piege", () -> Commands.literal("piege")
          .then(Commands.argument("id", StringArgumentType.word())
            .suggests((context, builder) -> {
                final ArenaDefinition arena = openArena();
                return SharedSuggestionProvider.suggest(arena == null ? List.of()
                  : ArenaTraps.traps(ArenaLayouts.get(arena)).stream().map(ArenaTraps.Trap::id).toList(), builder);
            })
            .executes(ArenaTrapParts::fire)));
    }

    @org.jetbrains.annotations.Nullable
    private static ArenaDefinition openArena()
    {
        final String open = ArenaRuntime.open();
        return open == null ? null : Arenas.get(open);
    }

    /** Fires the trap now, whatever its recharge; for the player who typed it when they play, for nobody otherwise. */
    private static int fire(final CommandContext<CommandSourceStack> context)
    {
        final ArenaDefinition arena = openArena();
        final ServerLevel level = arena == null ? null : ArenaImporter.level(context.getSource().getServer(), arena);
        if (level == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        final String id = StringArgumentType.getString(context, "id");
        final ArenaTraps.Trap trap = ArenaTraps.trap(ArenaLayouts.get(arena), id);
        if (trap == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown",
              String.join(", ", ArenaTraps.traps(ArenaLayouts.get(arena)).stream().map(ArenaTraps.Trap::id).toList())));
            return 0;
        }
        final ServerPlayer player = context.getSource().getPlayer();
        final ServerPlayer puller = player != null && ArenaSessions.inGame(player) ? player : null;
        ArenaCommands.devLog(context.getSource(), "piège " + id + " de " + arena.id());
        final ArenaTraps.Pull result = ArenaTraps.fire(level, arena, trap, puller, true);
        if (result != ArenaTraps.Pull.FIRED)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.trap.cooldown", 1));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.trap", id), false);
        return 1;
    }
}
