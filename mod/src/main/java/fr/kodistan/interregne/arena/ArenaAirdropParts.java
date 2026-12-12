package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaCrateEntity;
import fr.kodistan.interregne.network.ArenaCrateHoldPayload;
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
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Airdrops in the open arenas (T12, mod/docs/mode-pvp.md, 5.7): the crate's entity type, the arena's clock and
 * closing, what stops an opening (a death, an exit, an attack, an item used, a real hit), and {@code /arene dev largage}.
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
        ArenaSessions.addDeathHook(ArenaAirdrops::forget);
        ArenaSessions.addExitHook(ArenaAirdrops::forget);

        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaAirdrops.clear());
        // Only a blow that really landed: one the arena cancels (an ally's, on a protected player) never gets here
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player && ArenaAirdrops.opening(player) != null)
            {
                ArenaAirdrops.interrupt(player, "coup reçu");
            }
        });
        NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player && ArenaAirdrops.opening(player) != null)
            {
                ArenaAirdrops.interrupt(player, "attaque");
            }
        });
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Start.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player && ArenaAirdrops.opening(player) != null)
            {
                ArenaAirdrops.interrupt(player, "objet utilisé");
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player && !event.getItemStack().isEmpty() && ArenaAirdrops.opening(player) != null)
            {
                ArenaAirdrops.interrupt(player, "objet utilisé");
            }
        });

        ArenaCommands.addDev("largage", () -> Commands.literal("largage")
          .executes(context -> devDrop(context, false))
          .then(Commands.literal("ici").executes(context -> devDrop(context, true))));
    }

    /** {@code /arene dev largage}: an airdrop now at one of the zones; {@code ici}: the crate on the ground next to you. */
    private static int devDrop(final CommandContext<CommandSourceStack> context, final boolean here)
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
        if (arena.kind() != ArenaDefinition.Kind.OUVERTE)
        {
            context.getSource().sendFailure(Component.literal("Arène fermée : pas de largage (le socle doré y porte les objets rares)"));
            return 0;
        }
        final ServerLevel level = player.serverLevel();
        if (here)
        {
            final BlockPos at = player.blockPosition().relative(player.getDirection(), 2).above(3);
            ArenaCommands.devLog(context.getSource(), "coffre de largage posé en " + at.toShortString());
            if (ArenaAirdrops.place(level, arena, at, false) == null)
            {
                return 0;
            }
        }
        else
        {
            final BlockPos zone = ArenaAirdrops.launch(level, arena);
            if (zone == null)
            {
                context.getSource().sendFailure(Component.literal("Aucune zone de largage dans " + arena.id()));
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "largage en " + zone.toShortString());
        }
        context.getSource().sendSuccess(() -> Component.translatable("interregne.arena.dev.airdrop"), false);
        return 1;
    }

    /** The use key still held on a crate: the opening goes on. */
    public static void onCrateHold(final ArenaCrateHoldPayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            ArenaAirdrops.hold(player, payload.crate());
        }
    }
}
