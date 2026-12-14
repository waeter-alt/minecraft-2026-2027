package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlock;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Pedestals and bonuses, the golden pedestal (T8, T9, mod/docs/mode-pvp.md, 5.1 to 5.4 and 5.7): the block and its
 * block entity; the hooks into {@link ArenaSessions} (bonuses gone at the death), {@link ArenaRuntime} (pedestals put
 * and set at the opening, as fixtures, timed while someone plays), {@link ArenaHud} (bonuses) and
 * {@code /arene dev socledore|bonus}.
 */
public final class ArenaPickupParts
{
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, InterregneMod.MODID);

    public static final DeferredBlock<ArenaPedestalBlock> PEDESTAL = BLOCKS.registerBlock("arena_pedestal", ArenaPedestalBlock::new,
      net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE)
        .strength(-1.0F, 3_600_000.0F)
        .noLootTable()
        .sound(SoundType.STONE)
        .pushReaction(PushReaction.BLOCK)
        .noOcclusion()
        .lightLevel(state -> 7));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<ArenaPedestalBlockEntity>> PEDESTAL_ENTITY = BLOCK_ENTITIES.register("arena_pedestal",
      () -> BlockEntityType.Builder.of(ArenaPedestalBlockEntity::new, PEDESTAL.get()).build(null));

    private ArenaPickupParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);

        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ArenaBonuses.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, ArenaBonuses::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, ArenaPickups::onEntityJoin);

        ArenaSessions.addDeathHook(ArenaBonuses::clear);
        ArenaHud.addProvider(ArenaBonuses::fillHud);
        ArenaRuntime.addOpenHook(ArenaPickups::onOpened);
        ArenaRuntime.addCloseHook(ArenaPickups::onClosed);
        ArenaRuntime.addFixture(ArenaPickups::place);
        ArenaRuntime.addTimer(ArenaPickups::tick);

        ArenaCommands.addDev("socledore", () -> Commands.literal("socledore").executes(ArenaPickupParts::forceGold));
        ArenaCommands.addDev("bonus", () -> Commands.literal("bonus")
          .then(Commands.argument("type", StringArgumentType.word())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(ArenaBonuses.TYPES, builder))
            .executes(ArenaPickupParts::giveBonus)));
    }

    static int forceGold(final CommandContext<CommandSourceStack> context)
    {
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(context.getSource().getServer(), arena);
        if (level == null)
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.no_arena"));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "socle doré forcé dans " + arena.id());
        if (!ArenaPickups.forceGold(level, arena))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", String.join(", ", ArenaRewards.ids())));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.gold_pedestal"), false);
        return 1;
    }

    private static int giveBonus(final CommandContext<CommandSourceStack> context)
    {
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final String type = StringArgumentType.getString(context, "type");
        if (!ArenaBonuses.apply(player, type))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", type));
            return 0;
        }
        ArenaCommands.devLog(context.getSource(), "bonus " + type);
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.bonus", Component.translatable("interregne.arena.bonus." + type)), false);
        return 1;
    }
}
