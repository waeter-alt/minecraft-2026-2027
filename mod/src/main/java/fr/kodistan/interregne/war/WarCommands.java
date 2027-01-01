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
 *   /war assaut-de &lt;a&gt; &lt;b&gt; [lég] [arch] [niveau] — a war of a on b, its troops already there, for free (op)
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
        final int ville = defender.getID();
        final String refusal = ATTENTES.stream().anyMatch(attente -> attente.ville.getID() == ville) ? "Cette ville subit déjà un assaut."
          : WarAssaults.refus(level, defender, defender);
        if (refusal != null)
        {
            ctx.getSource().sendFailure(Component.literal(refusal));
            return 0;
        }
        // The slice attacks with the defender's own treasury as payout account
        ATTENTES.add(new Attente(level, defender, player.getUUID(), legionnaires, archers, new PointDeDepart.Approche(level, defender, defender)));
        return 1;
    }

    /** A town's assault on itself ({@code /war assault}) whose ground is loading or whose starting place is being looked for: no war holds it. */
    private record Attente(ServerLevel level, IColony ville, java.util.UUID joueur, int legionnaires, int archeres, PointDeDepart.Approche approche) {}

    private static final java.util.List<Attente> ATTENTES = new java.util.ArrayList<>();

    @SubscribeEvent
    public static void onServerTick(final net.neoforged.neoforge.event.tick.ServerTickEvent.Post event)
    {
        for (final Attente attente : ATTENTES.isEmpty() ? java.util.List.<Attente>of() : java.util.List.copyOf(ATTENTES))
        {
            final int id = attente.ville.getID();
            final boolean disparue = com.minecolonies.api.colony.IColonyManager.getInstance().getColonyByWorld(id, attente.level) != attente.ville;
            final PointDeDepart.Approche.Etat etat = disparue ? PointDeDepart.Approche.Etat.IMPOSSIBLE : attente.approche.avancer(PointDeDepart.BUDGET);
            if (etat == PointDeDepart.Approche.Etat.ATTEND && !attente.approche.tropTard(0))
            {
                continue;
            }
            ATTENTES.remove(attente);
            final ServerPlayer player = event.getServer().getPlayerList().getPlayer(attente.joueur);
            final String refus = etat != PointDeDepart.Approche.Etat.PRETE ? "Le terrain autour de cette ville n'a pas pu se charger."
              : WarAssaults.lancer(attente.level, attente.ville, attente.ville, player, java.util.Collections.nCopies(attente.legionnaires, 0),
                java.util.Collections.nCopies(attente.archeres, 0), attente.approche.depart(attente.legionnaires, attente.archeres), false, java.util.List.of(), java.util.List.of(), true);
            if (refus != null)
            {
                ZoneDeBataille.fermer(id, id);
                if (player != null)
                {
                    player.sendSystemMessage(Component.literal(refus).withStyle(net.minecraft.ChatFormatting.RED));
                }
            }
        }
    }

    /** {@code /war stop}, or the server itself. */
    static void oublierAttentes()
    {
        ATTENTES.forEach(attente -> ZoneDeBataille.fermer(attente.ville.getID(), attente.ville.getID()));
        ATTENTES.clear();
    }

    @SubscribeEvent
    public static void onServerStopping(final net.neoforged.neoforge.event.server.ServerStoppingEvent event)
    {
        oublierAttentes();
    }

    /**
     * Test shortcut: a war of one colony on another, its troops already there (fresh ones, not taken from its garrison). Free:
     * nothing is given back if it is called off.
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
        ctx.getSource().sendSystemMessage(Component.literal("Assaut lancé : la bataille commence dès que le terrain est prêt."));
        return 1;
    }

    /**
     * The war, and its battle as soon as the ground is loaded and a starting place found, a slice a tick ({@link WarMarches}):
     * searched in one go, it froze the server for everyone.
     *
     * @return the refusal, or null
     */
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
        if (legion.isEmpty() && archers.isEmpty())
        {
            return "Choisis au moins un soldat.";
        }
        final fr.kodistan.interregne.politics.Wars wars = fr.kodistan.interregne.politics.Wars.get(server);
        fr.kodistan.interregne.politics.Diplomacy.cutTies(server, attacker.getID(), defender.getID());
        wars.ouvrir(attacker.getID(), defender.getID(), level.getGameTime(), level.getGameTime(), 0, 0);
        WarMarches.partirNeuves(attacker.getID(), defender.getID(), legion, archers);
        fr.kodistan.interregne.politics.Alliances.broadcast(server, attacker, defender);
        return null;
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
