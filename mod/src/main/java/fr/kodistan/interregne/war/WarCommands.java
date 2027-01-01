package fr.kodistan.interregne.war;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.util.BlockPosUtil;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.production.Huts;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;


import static net.minecraft.commands.Commands.literal;

/**
 * Slice commands: the assault is triggered by hand while the war table UI doesn't exist yet.
 * <pre>
 *   /war assault [legionnaires] [archers]       — assault the colony the player stands in (default 3 légionnaires, op)
 *   /war assaut-de &lt;a&gt; &lt;b&gt; [lég] [arch] [niveau] — a war of a on b and its battle, at once and for free (op)
 *   /war stop                                   — pull every troop out (op)
 *   /war debug archers-siege-only &lt;true|false&gt; — dev-only: archers skip their guard scan and bombard outright
 *   /war debug troop-level &lt;1-5&gt;                — dev-only: look of every légionnaire and archer (one model per upgrade level)
 * </pre>
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class WarCommands
{
    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        final LiteralArgumentBuilder<CommandSourceStack> war = literal("war")
          .requires(source -> source.hasPermission(2))
          .then(literal("assault")
            .executes(ctx -> assault(ctx, 3, 0))
            .then(net.minecraft.commands.Commands.argument("legionnaires", IntegerArgumentType.integer(0, 12))
              .executes(ctx -> assault(ctx, IntegerArgumentType.getInteger(ctx, "legionnaires"), 0))
              .then(net.minecraft.commands.Commands.argument("archers", IntegerArgumentType.integer(0, 12))
                .executes(ctx -> assault(ctx, IntegerArgumentType.getInteger(ctx, "legionnaires"),
                  IntegerArgumentType.getInteger(ctx, "archers"))))))
          .then(literal("assaut-de")
            .then(net.minecraft.commands.Commands.argument("attaquant", IntegerArgumentType.integer(1))
              .then(net.minecraft.commands.Commands.argument("defenseur", IntegerArgumentType.integer(1))
                .executes(ctx -> assaultFrom(ctx, 3, 0, 1))
                .then(net.minecraft.commands.Commands.argument("legionnaires", IntegerArgumentType.integer(0, 24))
                  .executes(ctx -> assaultFrom(ctx, IntegerArgumentType.getInteger(ctx, "legionnaires"), 0, 1))
                  .then(net.minecraft.commands.Commands.argument("archers", IntegerArgumentType.integer(0, 24))
                    .executes(ctx -> assaultFrom(ctx, IntegerArgumentType.getInteger(ctx, "legionnaires"),
                      IntegerArgumentType.getInteger(ctx, "archers"), 1))
                    .then(net.minecraft.commands.Commands.argument("niveau", IntegerArgumentType.integer(1, AssaultTroop.MAX_LEVEL))
                      .executes(ctx -> assaultFrom(ctx, IntegerArgumentType.getInteger(ctx, "legionnaires"),
                        IntegerArgumentType.getInteger(ctx, "archers"), IntegerArgumentType.getInteger(ctx, "niveau")))))))))
          .then(literal("etendard")
            .then(net.minecraft.commands.Commands.argument("defenseur", IntegerArgumentType.integer(1))
              .executes(ctx -> {
                  ctx.getSource().sendSystemMessage(Component.literal(SiegeBanners.describe(IntegerArgumentType.getInteger(ctx, "defenseur"))));
                  return 1;
              })
              .then(literal("figer")
                .then(net.minecraft.commands.Commands.argument("pourcent", IntegerArgumentType.integer(-1, 100))
                  .then(net.minecraft.commands.Commands.argument("etat", IntegerArgumentType.integer(0, 3))
                    .executes(ctx -> {
                        ctx.getSource().sendSystemMessage(Component.literal(SiegeBanners.hold(ctx.getSource().getServer().overworld(),
                          IntegerArgumentType.getInteger(ctx, "defenseur"), IntegerArgumentType.getInteger(ctx, "pourcent"),
                          (byte) IntegerArgumentType.getInteger(ctx, "etat"))));
                        return 1;
                    }))))))
          .then(literal("stop").executes(WarCommands::stop))
          .then(literal("debug")
            .then(literal("archers-siege-only")
              .then(net.minecraft.commands.Commands.argument("on", BoolArgumentType.bool())
                .executes(ctx -> debugArchersSiegeOnly(ctx, BoolArgumentType.getBool(ctx, "on")))))
            .then(literal("troop-level")
              .then(net.minecraft.commands.Commands.argument("level", IntegerArgumentType.integer(1, AssaultTroop.MAX_LEVEL))
                .executes(ctx -> debugTroopLevel(ctx, IntegerArgumentType.getInteger(ctx, "level"))))));
        event.getDispatcher().register(war);
    }

    private static int assault(final CommandContext<CommandSourceStack> ctx, final int legionnaires, final int archers) throws CommandSyntaxException
    {
        final ServerPlayer player = ctx.getSource().getPlayerOrException();
        final ServerLevel level = ctx.getSource().getLevel();
        IColony defender = null;
        for (final IColony candidate : Huts.colonies())
        {
            if (candidate.getWorld() == level && candidate.isCoordInColony(level, player.blockPosition())
                  && (defender == null || BlockPosUtil.getDistance(candidate.getCenter(), player.blockPosition())
                        < BlockPosUtil.getDistance(defender.getCenter(), player.blockPosition())))
            {
                defender = candidate;
            }
        }
        if (defender == null)
        {
            ctx.getSource().sendFailure(Component.literal("Aucune ville ici — place-toi dedans pour l'assiéger."));
            return 0;
        }
        // The slice attacks with the defender's own treasury as payout account; real attacker colonies come with the war table.
        final String refusal = WarAssaults.launch(level, defender, defender, player, legionnaires, archers);
        if (refusal != null)
        {
            ctx.getSource().sendFailure(Component.literal(refusal));
            return 0;
        }
        return 1;
    }

    /**
     * Test shortcut: a war of one colony on another and its battle in one go, as if the attacker's troops had just marched in
     * (fresh troops, not taken from its garrison). Free: nothing is given back if it is called off.
     */
    private static int assaultFrom(final CommandContext<CommandSourceStack> ctx, final int legionnaires, final int archers, final int niveau)
    {
        final net.minecraft.server.MinecraftServer server = ctx.getSource().getServer();
        final ServerLevel level = server.overworld();
        final IColony attacker = com.minecolonies.api.colony.IColonyManager.getInstance()
          .getColonyByWorld(IntegerArgumentType.getInteger(ctx, "attaquant"), level);
        final IColony defender = com.minecolonies.api.colony.IColonyManager.getInstance()
          .getColonyByWorld(IntegerArgumentType.getInteger(ctx, "defenseur"), level);
        if (attacker == null || defender == null || attacker.getID() == defender.getID())
        {
            ctx.getSource().sendFailure(Component.literal("Deux villes différentes, par leur numéro (/mc colony list)."));
            return 0;
        }
        final String refusal = attaquer(level, attacker, defender, java.util.Collections.nCopies(legionnaires, niveau), java.util.Collections.nCopies(archers, niveau));
        if (refusal != null)
        {
            ctx.getSource().sendFailure(Component.literal(refusal));
            return 0;
        }
        ctx.getSource().sendSystemMessage(Component.literal("Assaut lancé : " + SiegeBanners.describe(defender.getID())));
        return 1;
    }

    /** The war and its battle, or neither: the refusal. */
    @org.jetbrains.annotations.Nullable
    public static String attaquer(final ServerLevel level, final IColony attacker, final IColony defender, final java.util.List<Integer> legion,
      final java.util.List<Integer> archers)
    {
        final net.minecraft.server.MinecraftServer server = level.getServer();
        final String refus = fr.kodistan.interregne.admin.Pause.active() ? fr.kodistan.interregne.admin.Pause.REFUS
          : fr.kodistan.interregne.politics.Guerres.empechement(server, attacker, defender);
        if (refus != null)
        {
            return refus;
        }
        final PointDeDepart.Depart depart = PointDeDepart.immediat(level, attacker, defender, legion.size(), archers.size(), null);
        if (depart == null)
        {
            ZoneDeBataille.ouvrirPourUnEssai(level, attacker, defender);
            return "Le terrain autour de cette ville se charge : réessaie dans quelques secondes.";
        }
        final fr.kodistan.interregne.politics.Wars wars = fr.kodistan.interregne.politics.Wars.get(server);
        fr.kodistan.interregne.politics.Diplomacy.cutTies(server, attacker.getID(), defender.getID());
        wars.ouvrir(attacker.getID(), defender.getID(), level.getGameTime(), level.getGameTime(), 0, 0);
        final String refusal = WarAssaults.lancer(level, attacker, defender, null, legion, archers, depart, false, java.util.List.of(), java.util.List.of());
        if (refusal != null)
        {
            wars.end(attacker.getID(), defender.getID());
        }
        fr.kodistan.interregne.politics.Alliances.broadcast(server, attacker, defender);
        return refusal;
    }

    private static int stop(final CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException
    {
        WarAssaults.stopAll(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException());
        return 1;
    }

    /** Dev-only switch: lets Duncan watch the archer bombard a building without waiting for every guard in the
      * colony to clear out first (see {@link AssaultRangedGoal#nearestThreat}). */
    private static int debugArchersSiegeOnly(final CommandContext<CommandSourceStack> ctx, final boolean on)
    {
        WarAssaults.setArchersIgnoreThreats(on);
        ctx.getSource().sendSystemMessage(Component.literal(on
          ? "§6Debug§r : les archers ignorent les gardes et bombardent directement."
          : "§6Debug§r : comportement normal des archers restauré (priorité aux gardes)."));
        return 1;
    }

    /** Dev-only: sets the level (1-5) of every troop already in the world and of the ones spawned from now on, to
      * eyeball the five models one after the other. */
    private static int debugTroopLevel(final CommandContext<CommandSourceStack> ctx, final int level)
    {
        AssaultTroop.setDefaultLevel(level);
        int changed = 0;
        for (final ServerLevel world : ctx.getSource().getServer().getAllLevels())
        {
            for (final net.minecraft.world.entity.Entity entity : world.getAllEntities())
            {
                if (entity instanceof AssaultTroop troop)
                {
                    troop.setTroopLevel(level);
                    changed++;
                }
            }
        }
        final int count = changed;
        ctx.getSource().sendSystemMessage(Component.literal("§6Debug§r : troupes niveau " + level + " (" + count + " déjà présente(s) mise(s) à jour)."));
        return 1;
    }

    private WarCommands()
    {
    }
}
