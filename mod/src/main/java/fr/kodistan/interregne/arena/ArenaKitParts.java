package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.build.ArenaBuildActions;
import fr.kodistan.interregne.arena.build.ArenaOwnGear;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.network.ArenaKitChoicePayload;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import net.minecraft.ChatFormatting;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * The counter (mod/docs/mode-pvp.md, 4): the clerk's entity type, the clerks put at the arena's counters and taken away
 * at its closing, the session hooks of {@link ArenaLoadout}, the requests on the builds and the HUD part.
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
        ArenaBuildActions.setHandler(ArenaLoadout::onAction);
        // Lowest priority: once the login reconciliation has given the survival inventory back
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerEvent.PlayerLoggedInEvent.class, event -> search(event.getEntity()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerEvent.PlayerChangedDimensionEvent.class, event -> {
            if (ArenaDimensions.isArena(event.getFrom()))
            {
                search(event.getEntity());
            }
        });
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
            context.getSource().sendSuccess(() -> Component.literal("Guichet ouvert ici, hors de la salle aussi"), false);
            return 1;
        }));
        ArenaCommands.addDev("builds", () -> Commands.literal("builds")
          .then(Commands.literal("debloquer").executes(context -> builds(context, 1))
            .then(Commands.argument("niveau", IntegerArgumentType.integer(1, 2)).executes(context -> builds(context, IntegerArgumentType.getInteger(context, "niveau")))))
          .then(Commands.literal("oublier").executes(context -> builds(context, 0))));
    }

    /** All sixteen builds at this level without paying, or 0: every purchase forgotten. In or out of a game. */
    private static int builds(final CommandContext<CommandSourceStack> context, final int niveau)
    {
        final ServerPlayer player = context.getSource().getPlayer();
        if (player == null)
        {
            return 0;
        }
        final String done = niveau == 0 ? "Achats de builds oubliés" : "Tous les builds débloqués au niveau " + niveau;
        ArenaCommands.devLog(context.getSource(), done);
        ArenaLoadout.devBuilds(player, niveau);
        context.getSource().sendSuccess(() -> Component.literal(done), false);
        return 1;
    }

    private static void search(final Player who)
    {
        if (who instanceof ServerPlayer player)
        {
            ArenaSessions.safely(player, "recherche d'objets prêtés", () -> ArenaOwnGear.fouiller(player));
        }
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
     * « Quitter l'arène » on the builds' screen: the rule of /arene quitter, checked here. Refused: said in the chat, and
     * the screen gets its new countdown.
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
                        ArenaLoadout.envoyer(player, ArenaLoadout.etat(player));
                    }
                }
            });
        }
    }

    /** The old kit menu, which nothing opens any more: does nothing, until its packets are removed. */
    public static void onChoice(final ArenaKitChoicePayload payload, final IPayloadContext context)
    {
    }
}
