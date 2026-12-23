package fr.kodistan.interregne.arena.giant;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import fr.kodistan.interregne.arena.ArenaCommands;
import fr.kodistan.interregne.arena.ArenaSessions;
import fr.kodistan.interregne.arena.entity.ArenaMannequin;
import fr.kodistan.interregne.network.ArenaGiantDevPayload;
import fr.kodistan.interregne.network.ArenaGiantInputPayload;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Locale;

/**
 * Registration of the giant (docs/oneshot/arenes-geant-conception.md, 2): {@link ArenaGiant}'s and {@link ArenaStun}'s
 * ticks, the refusals while a giant or lying, the death, exit, logout and stop hooks, the spells' refusal, and
 * {@code /arene dev geant} and {@code /arene dev etourdir}. Called once from {@code ArenaRegistries}.
 */
public final class ArenaGiantParts
{
    /** The puppet's states of {@code /arene dev geant}. */
    public static final List<String> DEV_STATES = List.of("repos", "marche", "charge-blanc", "charge-jaune", "charge-rouge", "onde", "balayage",
      "souffle", "normal", "retirer");
    /** The puppet's skins: ours, the local player's, and a few of the game's default skins, wide and slim arms. */
    public static final List<String> DEV_SKINS = List.of("controle", "local", "test-large", "test-fin", "steve-large", "alex-fin", "efe-fin",
      "noor-fin", "kai-large", "sunny-large", "efe-fin-ancien", "test-fin-ancien");

    private ArenaGiantParts()
    {
    }

    public static void register(final IEventBus modBus)
    {
        ArenaStun.cancelChargeHook = ArenaGiant::cancelCharge;
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> {
            ArenaGiant.tick(event.getServer());
            ArenaStun.tick(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
            ArenaGiant.reset();
            ArenaStun.clearAll();
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player)
            {
                clear(player);
            }
        });
        // At a death and again at the exit (the death hooks run there too)
        ArenaSessions.addDeathHook(ArenaGiantParts::clear);
        ArenaSessions.addExitHook(ArenaGiantParts::clear);

        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickItem.class, ArenaGiantParts::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, ArenaGiantParts::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, ArenaGiantParts::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(LivingEntityUseItemEvent.Start.class, ArenaGiantParts::onUseItem);
        NeoForge.EVENT_BUS.addListener(AttackEntityEvent.class, ArenaGiantParts::onAttack);
        NeoForge.EVENT_BUS.addListener(LivingKnockBackEvent.class, event -> {
            if (ArenaGiant.slamming(event.getEntity()))
            {
                event.setCanceled(true);
            }
        });
        if (ModList.get().isLoaded("spell_engine"))
        {
            GiantSpells.register();
        }

        ArenaCommands.addDev("geant", () -> Commands.literal("geant").then(Commands.argument("pos", Vec3Argument.vec3())
          .then(Commands.argument("lacet", FloatArgumentType.floatArg())
            .then(Commands.argument("etat", StringArgumentType.word())
              .suggests((context, builder) -> SharedSuggestionProvider.suggest(DEV_STATES, builder))
              .executes(context -> devPuppet(context, "controle"))
              .then(Commands.argument("skin", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(DEV_SKINS, builder))
                .executes(context -> devPuppet(context, StringArgumentType.getString(context, "skin").toLowerCase(Locale.ROOT))))))));
        ArenaCommands.addDev("gabarit", () -> Commands.literal("gabarit").then(Commands.argument("arene", StringArgumentType.word())
          .executes(context -> {
              final CommandSourceStack source = context.getSource();
              final String which = StringArgumentType.getString(context, "arene");
              ArenaCommands.devLog(source, "gabarit du géant, " + which);
              final boolean started = GiantClearance.start(source.getServer(), which,
                line -> source.sendSuccess(() -> Component.literal(line), true));
              if (!started)
              {
                  source.sendFailure(Component.literal("Une mesure du gabarit est déjà en cours"));
              }
              return started ? 1 : 0;
          })));
        ArenaCommands.addDev("etourdir", () -> Commands.literal("etourdir").then(Commands.argument("pos", Vec3Argument.vec3())
          .then(Commands.argument("palier", StringArgumentType.word())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(List.of("blanc", "jaune", "rouge"), builder))
            .executes(context -> devStun(context, -1))
            .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 1200))
              .executes(context -> devStun(context, IntegerArgumentType.getInteger(context, "ticks")))))));
    }

    private static void clear(final ServerPlayer player)
    {
        ArenaGiant.clear(player);
        ArenaStun.clear(player);
    }

    /** The giant's intentions: ignored from a player who is not one. */
    public static void onInput(final ArenaGiantInputPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player) || !ArenaGiant.isGiant(player))
        {
            return;
        }
        switch (payload.action())
        {
            case ArenaGiantInputPayload.SWEEP -> ArenaGiant.sweep(player);
            case ArenaGiantInputPayload.CHARGE -> ArenaGiant.chargeStart(player);
            case ArenaGiantInputPayload.RELEASE -> ArenaGiant.release(player);
            default ->
            {
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Refusals: a giant uses no item and hits only by its sweep; a lying victim does nothing at all

    private static boolean lying(final ServerPlayer player)
    {
        return ArenaStun.lying(player);
    }

    private static void onRightClickItem(final PlayerInteractEvent.RightClickItem event)
    {
        if (event.getEntity() instanceof ServerPlayer player && (ArenaGiant.isGiant(player) || lying(player)))
        {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            if (!event.getItemStack().isEmpty() && ArenaGiant.isGiant(player))
            {
                ArenaGiant.tellHands(player);
            }
        }
    }

    /** The block stays usable bare-handed (a door, a lever), never the item; lying, nothing. */
    private static void onRightClickBlock(final PlayerInteractEvent.RightClickBlock event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player))
        {
            return;
        }
        if (lying(player))
        {
            event.setCanceled(true);
        }
        else if (ArenaGiant.isGiant(player))
        {
            event.setUseItem(TriState.FALSE);
        }
    }

    /** A giant still opens an airdrop crate or talks bare-handed (decision 0.7, a question for Duncan); lying, nothing. */
    private static void onEntityInteract(final PlayerInteractEvent.EntityInteract event)
    {
        if (event.getEntity() instanceof ServerPlayer player && lying(player))
        {
            event.setCanceled(true);
        }
    }

    private static void onUseItem(final LivingEntityUseItemEvent.Start event)
    {
        if (event.getEntity() instanceof ServerPlayer player && (ArenaGiant.isGiant(player) || lying(player)))
        {
            event.setCanceled(true);
        }
    }

    /** The sweep never goes through {@code player.attack}: every vanilla hit is refused. */
    private static void onAttack(final AttackEntityEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && (ArenaGiant.isGiant(player) || lying(player)))
        {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dev commands

    /** {@code /arene dev geant <pos> <lacet> <etat> [skin]}: a puppet drawn by the clients of that level (RouteShot). */
    private static int devPuppet(final CommandContext<CommandSourceStack> context, final String skin)
    {
        final String state = StringArgumentType.getString(context, "etat").toLowerCase(Locale.ROOT);
        if (!DEV_STATES.contains(state))
        {
            context.getSource().sendFailure(Component.literal("État inconnu : " + state + " (" + String.join(", ", DEV_STATES) + ")"));
            return 0;
        }
        final Vec3 at = Vec3Argument.getVec3(context, "pos");
        final float yaw = FloatArgumentType.getFloat(context, "lacet");
        final ServerLevel level = context.getSource().getLevel();
        ArenaCommands.devLog(context.getSource(), "pantin de géant « " + state + " » en " + at);
        final ArenaGiantDevPayload payload = new ArenaGiantDevPayload(at.x, at.y, at.z, yaw, state, skin);
        for (final ServerPlayer player : level.players())
        {
            PacketDistributor.sendToPlayer(player, payload);
        }
        context.getSource().sendSuccess(() -> Component.literal("Pantin de géant : " + state), false);
        return 1;
    }

    /** {@code /arene dev etourdir <pos> <palier> [ticks]}: the dummies within 3 blocks stunned (red lays them down). */
    private static int devStun(final CommandContext<CommandSourceStack> context, final int ticks)
    {
        final GiantNumbers.Tier tier = switch (StringArgumentType.getString(context, "palier").toLowerCase(Locale.ROOT))
        {
            case "blanc" -> GiantNumbers.Tier.WHITE;
            case "jaune" -> GiantNumbers.Tier.YELLOW;
            case "rouge" -> GiantNumbers.Tier.RED;
            default -> null;
        };
        if (tier == null)
        {
            context.getSource().sendFailure(Component.literal("Palier inconnu (blanc, jaune, rouge)"));
            return 0;
        }
        final int length = ticks > 0 ? ticks : switch (tier)
        {
            case WHITE -> GiantNumbers.STUN_TICKS_WHITE;
            case YELLOW -> GiantNumbers.STUN_TICKS_YELLOW_MAX;
            case RED -> GiantNumbers.STUN_TICKS_RED;
        };
        final Vec3 at = Vec3Argument.getVec3(context, "pos");
        ArenaCommands.devLog(context.getSource(), "étourdissement " + tier + " des mannequins en " + at);
        int stunned = 0;
        for (final ArenaMannequin dummy : context.getSource().getLevel().getEntitiesOfClass(ArenaMannequin.class, new AABB(at, at).inflate(3),
          ArenaMannequin::isAlive))
        {
            ArenaStun.apply(dummy, tier, length);
            stunned++;
        }
        final int count = stunned;
        context.getSource().sendSuccess(() -> Component.literal(count + " mannequin(s) étourdi(s)"), false);
        return count;
    }
}
