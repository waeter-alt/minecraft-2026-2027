package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlock;
import fr.kodistan.interregne.arena.block.ArenaPedestalBlockEntity;
import fr.kodistan.interregne.arena.item.ArenaCrystalItem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Pedestals, crystals and bonuses, the golden pedestal (T8, T9, mod/docs/mode-pvp.md, 5.1 to 5.4 and 5.7): the block,
 * its block entity and the crystals; the hooks into {@link ArenaSessions} (crystals counted before the death's clear,
 * bonuses gone at the death and the exit), {@link ArenaRuntime} (pedestals put and set at the opening, as fixtures,
 * timed while someone plays), {@link ArenaHud} (bonuses) and {@code /arene dev socledore|donner|bonus}.
 */
public final class ArenaPickupParts
{
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(InterregneMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(InterregneMod.MODID);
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

    public static final DeferredItem<ArenaCrystalItem> CRYSTAL_SMALL = ITEMS.registerItem("arena_crystal_small",
      properties -> new ArenaCrystalItem(false, properties), new Item.Properties().stacksTo(16));
    public static final DeferredItem<ArenaCrystalItem> CRYSTAL_LARGE = ITEMS.registerItem("arena_crystal_large",
      properties -> new ArenaCrystalItem(true, properties), new Item.Properties().stacksTo(16));

    private ArenaPickupParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);

        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> {
            ArenaBonuses.tick(event.getServer());
            ArenaPickups.watchAmmo(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, ArenaBonuses::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(ItemEntityPickupEvent.Pre.class, ArenaPickups::onItemPickup);
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, ArenaPickups::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Pre.class, ArenaPickups::onDamage);

        ArenaSessions.addBeforeClearHook(ArenaPickups::dropCrystals);
        ArenaSessions.addDeathHook(ArenaBonuses::clear);
        ArenaSessions.addExitHook(ArenaPickups::forgetAmmo);
        ArenaHud.addProvider(ArenaBonuses::fillHud);
        ArenaRuntime.addOpenHook(ArenaPickups::onOpened);
        ArenaRuntime.addCloseHook(ArenaPickups::onClosed);
        ArenaRuntime.addFixture(ArenaPickups::place);
        ArenaRuntime.addTimer(ArenaPickups::tick);

        ArenaCommands.addDev("socledore", () -> Commands.literal("socledore").executes(ArenaPickupParts::forceGold));
        // Merged by Brigadier with the bat's and the banner's own « donner »: each adds its words under it
        ArenaCommands.addDev("donner_cristal", () -> Commands.literal("donner")
          .then(Commands.literal(ArenaPickups.CRYSTAL_SMALL).executes(context -> giveCrystal(context, false)))
          .then(Commands.literal(ArenaPickups.CRYSTAL_LARGE).executes(context -> giveCrystal(context, true))));
        ArenaCommands.addDev("bonus", () -> Commands.literal("bonus")
          .then(Commands.argument("type", StringArgumentType.word())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(ArenaBonuses.TYPES, builder))
            .executes(ArenaPickupParts::giveBonus)));
    }

    private static int forceGold(final CommandContext<CommandSourceStack> context)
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

    private static int giveCrystal(final CommandContext<CommandSourceStack> context, final boolean large)
    {
        final ServerPlayer player = ArenaCommands.devPlayer(context);
        if (player == null)
        {
            return 0;
        }
        final String name = large ? ArenaPickups.CRYSTAL_LARGE : ArenaPickups.CRYSTAL_SMALL;
        ArenaCommands.devLog(context.getSource(), "donner " + name);
        // Never into the bag: as if touched on a pedestal
        if (!ArenaLoadout.applyCrystal(player, large))
        {
            context.getSource().sendFailure(Component.translatable("interregne.arena.dev.unknown", name));
            return 0;
        }
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.given", name), false);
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
