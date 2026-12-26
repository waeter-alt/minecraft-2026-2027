package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.network.ArenaKitChoicePayload;
import fr.kodistan.interregne.network.ArenaKitsPayload;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Kits, the counter clerk and the kit menu (T7, mod/docs/mode-pvp.md, 4): the clerk's entity type, the clerks put at
 * the arena's counters and taken away at its closing, the session hooks of {@link ArenaLoadout} and its HUD part.
 */
public final class ArenaKitParts
{
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, InterregneMod.MODID);

    /** Never saved: the arena's fixtures put the clerks back where their chunk is loaded, none survives a restart. */
    public static final Supplier<EntityType<ArenaVendor>> VENDOR = ENTITIES.register("arena_vendor",
      () -> EntityType.Builder.<ArenaVendor>of(ArenaVendor::new, MobCategory.MISC)
             .sized(0.6F, 1.95F)
             .clientTrackingRange(10)
             .noSave()
             .noSummon()
             .fireImmune()
             .build("arena_vendor"));

    private ArenaKitParts()
    {
    }

    /** Called once from the mod constructor, through {@link ArenaRegistries}. */
    public static void register(final IEventBus modBus)
    {
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class, event -> event.put(VENDOR.get(), ArenaVendor.attributes().build()));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> ArenaLoadout.tick(event.getServer()));

        ArenaSessions.addDeathHook(ArenaLoadout::onDeath);
        ArenaSessions.addExitHook(ArenaLoadout::forget);
        ArenaHud.addProvider(ArenaLoadout::fillHud);
        ArenaRuntime.addFixture(ArenaKitParts::placeVendors);
        ArenaRuntime.addCloseHook(ArenaKitParts::removeVendors);
        ArenaRuntime.addCloseHook((level, arena) -> ArenaLoadout.setFreeKits(level.getServer(), false));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> ArenaLoadout.reset());
        ArenaCommands.addDev("guichet", () -> Commands.literal("guichet").executes(context -> {
            final ServerPlayer player = ArenaCommands.devPlayer(context);
            if (player == null)
            {
                return 0;
            }
            ArenaCommands.devLog(context.getSource(), "guichet ouvert sans protection");
            ArenaLoadout.openCounterForDev(player);
            context.getSource().sendSuccess(() -> Component.literal("Changement de kit ouvert pour " + ArenaLoadout.COUNTER_WINDOW_TICKS / 20 + " s"), false);
            return 1;
        }));
    }

    /** A clerk at each counter of the file, facing the way written there, where its chunk is loaded. */
    static void placeVendors(final ServerLevel level, final ArenaDefinition arena)
    {
        for (final ArenaDefinition.Placement counter : arena.counters())
        {
            ArenaRuntime.ensureEntity(level, counter.pos(), entity -> entity instanceof ArenaVendor, () -> {
                final ArenaVendor vendor = new ArenaVendor(VENDOR.get(), level);
                vendor.setYRot(counter.angle());
                vendor.setYHeadRot(counter.angle());
                vendor.setYBodyRot(counter.angle());
                return vendor;
            });
        }
    }

    /** Every clerk of the arena, loaded ones (the others are not saved, they are gone with their chunk). */
    static void removeVendors(final ServerLevel level, final ArenaDefinition arena)
    {
        level.getEntities(VENDOR.get(), AABB.of(arena.box()).inflate(4), vendor -> true).forEach(ArenaVendor::discard);
    }

    /**
     * « Quitter l'arène » in the counter's menu: the rule of /arene quitter, checked here. Refused: said in the chat, and
     * the menu gets its new countdown.
     */
    public static void onLeave(final ArenaLeavePayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            ArenaSessions.safely(player, "sortie par le guichet", () -> {
                final String refusal = ArenaSessions.leave(player);
                if (refusal != null)
                {
                    player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                    if (ArenaSessions.inGame(player))
                    {
                        PacketDistributor.sendToPlayer(player, ArenaLoadout.payload(player, ArenaKitsPayload.Context.VENDOR));
                    }
                }
            });
        }
    }

    /** A kit picked in the kit menu: checked here, the client is never trusted. */
    public static void onChoice(final ArenaKitChoicePayload payload, final IPayloadContext context)
    {
        if (context.player() instanceof ServerPlayer player)
        {
            ArenaSessions.safely(player, "choix de kit", () -> ArenaLoadout.choose(player, payload.kit(), payload.context()));
        }
    }
}
