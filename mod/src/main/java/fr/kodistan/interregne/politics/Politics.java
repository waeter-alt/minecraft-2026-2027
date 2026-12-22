package fr.kodistan.interregne.politics;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.network.InfluenceSyncPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Politics wiring: Influence sync and presence rewards, the Intendants, the tithe clock, and the commands
 * (/influence, /interregne intendant, /interregne dime, /interregne edit).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Politics
{
    private static final int MINUTE = 20 * 60;

    /**
     * Online minutes counted toward each player's next presence point.
     */
    private static final Map<UUID, Integer> MINUTES = new HashMap<>();

    /**
     * What each online player's HUD last received from the minute check: a player can change colony without any
     * Influence moving (rank changed, colony left), so the minute check resends only what changed.
     */
    private record Sent(long influence, int colony)
    {
    }

    private static final Map<UUID, Sent> LAST_SENT = new HashMap<>();

    private static int ticks;

    private Politics()
    {
    }

    public static boolean canRule(final CommandSourceStack source)
    {
        return source.hasPermission(2)
                 || source.getPlayer() != null && Empire.get(source.getServer()).isIntendant(source.getPlayer().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            syncInfluence(player, true);
            Alliances.syncTo(player);
            player.refreshDisplayName();
            player.refreshTabListName();
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        LAST_SENT.remove(event.getEntity().getUUID());
        MINUTES.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        LAST_SENT.clear();
        MINUTES.clear();
    }

    /**
     * What this player's HUD was last told, as {Influence, town id}; null before any send. For GameTests.
     */
    public static long[] lastSentInfluence(final UUID player)
    {
        final Sent sent = LAST_SENT.get(player);
        return sent == null ? null : new long[] {sent.influence(), sent.colony()};
    }

    /**
     * Send the player their colony's Influence (0 and colony -1 without one), unless it is what they already have.
     * Also called when the members of a town change, so the HUD does not wait for the minute tick.
     */
    public static void syncInfluence(final ServerPlayer player, final boolean force)
    {
        final IColony colony = Membership.colonyOf(player.server, player.getUUID());
        final Sent now = new Sent(colony == null ? 0 : Influence.get(player.server, colony.getID()), colony == null ? -1 : colony.getID());
        if (force || !now.equals(LAST_SENT.get(player.getUUID())))
        {
            LAST_SENT.put(player.getUUID(), now);
            PacketDistributor.sendToPlayer(player, new InfluenceSyncPayload(now.influence(), 0, now.colony()));
        }
    }

    @SubscribeEvent
    public static void onNameFormat(final PlayerEvent.NameFormat event)
    {
        if (event.getEntity() instanceof ServerPlayer player && Empire.get(player.server).isIntendant(player.getUUID()))
        {
            event.setDisplayname(Component.literal("[Intendant] ").withStyle(ChatFormatting.DARK_PURPLE).append(event.getDisplayname()));
        }
    }

    @SubscribeEvent
    public static void onTabName(final PlayerEvent.TabListNameFormat event)
    {
        if (event.getEntity() instanceof ServerPlayer player && Empire.get(player.server).isIntendant(player.getUUID()))
        {
            event.setDisplayName(Component.literal("⚜ ").withStyle(ChatFormatting.DARK_PURPLE).append(player.getName()));
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (++ticks % MINUTE != 0 || fr.kodistan.interregne.admin.Pause.active())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        rewardPresence(server);
        Tithe.tick(server);
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            syncInfluence(player, false);
        }
    }

    /**
     * One Influence point per few online minutes, capped per real day so nobody grinds it by idling all night.
     */
    private static void rewardPresence(final MinecraftServer server)
    {
        final Empire empire = Empire.get(server);
        final long day = System.currentTimeMillis() / 86_400_000L;
        for (final ServerPlayer player : server.getPlayerList().getPlayers())
        {
            final int minutes = MINUTES.merge(player.getUUID(), 1, Integer::sum);
            if (minutes < Config.PRESENCE_MINUTES.get())
            {
                continue;
            }
            MINUTES.put(player.getUUID(), 0);
            // Without a colony nothing is earned, and the day's cap is left untouched
            if (empire.presenceToday(player.getUUID(), day) < Config.PRESENCE_CAP.get()
                  && Influence.giveToColonyOf(server, player.getUUID(), 1, "présence") > 0)
            {
                empire.addPresence(player.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        final CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        dispatcher.register(Commands.literal("influence")
          .executes(context -> showInfluence(context.getSource()))
          .then(Commands.literal("donner").requires(Politics::canRule)
                  .then(colonyArgument()
                          .then(Commands.argument("montant", IntegerArgumentType.integer(1))
                                  .executes(context -> adjust(context.getSource(), colonyFrom(context), IntegerArgumentType.getInteger(context, "montant"))))))
          .then(Commands.literal("retirer").requires(Politics::canRule)
                  .then(colonyArgument()
                          .then(Commands.argument("montant", IntegerArgumentType.integer(1))
                                  .executes(context -> adjust(context.getSource(), colonyFrom(context), -IntegerArgumentType.getInteger(context, "montant")))))));

        dispatcher.register(Commands.literal("interregne")
          .then(Commands.literal("intendant").requires(source -> source.hasPermission(2))
                  .then(Commands.literal("ajouter").then(Commands.argument("joueur", EntityArgument.player())
                          .executes(context -> setIntendant(context.getSource(), EntityArgument.getPlayer(context, "joueur"), true))))
                  .then(Commands.literal("retirer").then(Commands.argument("joueur", EntityArgument.player())
                          .executes(context -> setIntendant(context.getSource(), EntityArgument.getPlayer(context, "joueur"), false))))
                  .then(Commands.literal("liste").executes(context -> listIntendants(context.getSource()))))
          .then(Commands.literal("dime")
                  .then(Commands.literal("statut").executes(context -> titheStatus(context.getSource())))
                  .then(Commands.literal("livrer").executes(context -> {
                      Tithe.deliver(context.getSource().getPlayerOrException());
                      return 1;
                  }))
                  .then(Commands.literal("lancer").requires(Politics::canRule).executes(context -> {
                      Tithe.launch(context.getSource().getServer());
                      return 1;
                  }))
                  .then(Commands.literal("annuler").requires(Politics::canRule).executes(context -> {
                      Empire.get(context.getSource().getServer()).endTithe();
                      context.getSource().sendSuccess(() -> Component.literal("Dîme annulée."), true);
                      return 1;
                  })))
          .then(Commands.literal("edit").requires(Politics::canRule)
                  .then(Commands.literal("poids").then(Commands.argument("niveau", StringArgumentType.word())
                          .suggests((context, builder) -> {
                              for (final Empire.TitheWeight weight : Empire.TitheWeight.values())
                              {
                                  builder.suggest(weight.name().toLowerCase(Locale.ROOT));
                              }
                              return builder.buildFuture();
                          })
                          .executes(context -> {
                              Edicts.setTitheWeight(context.getSource().getServer(),
                                Empire.TitheWeight.valueOf(StringArgumentType.getString(context, "niveau").toUpperCase(Locale.ROOT)));
                              return 1;
                          })))
                  .then(Commands.literal("faveur").then(colonyArgument()
                          .then(Commands.argument("montant", IntegerArgumentType.integer(1)).executes(context -> {
                              Edicts.favor(context.getSource().getServer(), colonyFrom(context), IntegerArgumentType.getInteger(context, "montant"));
                              return 1;
                          }))))
                  .then(Commands.literal("disgrace").then(colonyArgument()
                          .then(Commands.argument("montant", IntegerArgumentType.integer(1)).executes(context -> {
                              Edicts.disgrace(context.getSource().getServer(), colonyFrom(context), IntegerArgumentType.getInteger(context, "montant"));
                              return 1;
                          }))))));
    }

    /**
     * A colony id typed by an Intendant (command or throne), checked against the Overworld's colonies.
     *
     * @return the colony, or null for anything that is not the id of an existing colony.
     */
    @Nullable
    public static IColony resolveColony(final MinecraftServer server, final String text)
    {
        final int id;
        try
        {
            id = Integer.parseInt(text.trim());
        }
        catch (final NumberFormatException notANumber)
        {
            return null;
        }
        return IColonyManager.getInstance().getColonyByWorld(id, server.overworld());
    }

    /**
     * The colony id, suggested as "id" with the colony's name beside it.
     */
    private static RequiredArgumentBuilder<CommandSourceStack, String> colonyArgument()
    {
        return Commands.argument("colonie", StringArgumentType.word())
                 .suggests((context, builder) -> {
                     for (final IColony colony : Membership.overworldColonies(context.getSource().getServer()))
                     {
                         builder.suggest(Integer.toString(colony.getID()), Component.literal(colony.getID() + " (" + colony.getName() + ")"));
                     }
                     return builder.buildFuture();
                 });
    }

    private static IColony colonyFrom(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        final String text = StringArgumentType.getString(context, "colonie");
        final IColony colony = resolveColony(context.getSource().getServer(), text);
        if (colony == null)
        {
            throw new SimpleCommandExceptionType(Component.literal("Aucune ville n°" + text + ".")).create();
        }
        return colony;
    }

    /**
     * The /influence text: the player's colony (or why they have none), then the top 10 colonies.
     *
     * @param player       whether a player asked (the console gets the ranking only).
     * @param colonyName   the player's colony, null without one.
     * @param colonyPoints that colony's Influence.
     */
    public static String rankingText(final boolean player, @Nullable final String colonyName, final long colonyPoints, final List<Influence.Standing> ranking)
    {
        final StringBuilder text = new StringBuilder("✦ Influence");
        if (player)
        {
            text.append(colonyName == null ? "\nVous n'appartenez à aucune ville : pas d'Influence."
                          : "\nInfluence de ta ville (" + colonyName + ") : " + colonyPoints);
        }
        if (!ranking.isEmpty())
        {
            text.append("\nClassement des villes :");
        }
        for (int i = 0; i < Math.min(10, ranking.size()); i++)
        {
            final Influence.Standing standing = ranking.get(i);
            text.append("\n ").append(i + 1).append(". ").append(standing.name()).append(" : ").append(standing.influence());
        }
        return text.toString();
    }

    private static int showInfluence(final CommandSourceStack source)
    {
        final MinecraftServer server = source.getServer();
        final IColony colony = source.getPlayer() == null ? null : Membership.colonyOf(server, source.getPlayer().getUUID());
        final String text = rankingText(source.getPlayer() != null, colony == null ? null : colony.getName(),
          colony == null ? 0 : Influence.get(server, colony.getID()), Influence.ranking(server, Membership.overworldColonies(server)));
        source.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        return 1;
    }

    private static int adjust(final CommandSourceStack source, final IColony colony, final int amount)
    {
        final long now = Influence.add(source.getServer(), colony.getID(), amount, "ajusté par " + source.getTextName());
        source.sendSuccess(() -> Component.literal("La ville " + colony.getName() + " a maintenant " + now + " d'Influence."), true);
        return 1;
    }

    private static int setIntendant(final CommandSourceStack source, final ServerPlayer target, final boolean add)
    {
        setIntendant(target, add);
        source.sendSuccess(() -> Component.literal(target.getGameProfile().getName() + (add ? " devient Intendant." : " n'est plus Intendant.")), true);
        return 1;
    }

    /** Makes the player an Intendant or not, and refreshes his name everywhere (/admin's test player mode too). */
    public static void setIntendant(final ServerPlayer target, final boolean add)
    {
        final Empire empire = Empire.get(target.server);
        if (add)
        {
            empire.intendants().add(target.getUUID());
        }
        else
        {
            empire.intendants().remove(target.getUUID());
        }
        empire.markDirty();
        target.refreshDisplayName();
        target.refreshTabListName();
    }

    private static int listIntendants(final CommandSourceStack source)
    {
        final MinecraftServer server = source.getServer();
        final StringBuilder text = new StringBuilder("Intendants :");
        for (final UUID uuid : Empire.get(server).intendants())
        {
            text.append(' ').append(server.getProfileCache() == null ? uuid : server.getProfileCache().get(uuid).map(profile -> profile.getName()).orElse(uuid.toString()));
        }
        source.sendSuccess(() -> Component.literal(text.toString()), false);
        return 1;
    }

    private static int titheStatus(final CommandSourceStack source)
    {
        final MinecraftServer server = source.getServer();
        final Empire empire = Empire.get(server);
        final StringBuilder text = new StringBuilder("⚜ Dîme : ");
        if (!empire.titheActive())
        {
            text.append("aucune en cours.");
        }
        else
        {
            text.append(empire.titheWeightInForce().label()).append(", échéance dans ")
              .append(Proclamations.formatDelay(empire.titheDueAt() - System.currentTimeMillis()));
            if (source.getPlayer() != null)
            {
                final IColony colony = Tithe.colonyOf(source.getPlayer());
                if (colony != null)
                {
                    text.append("\nReste à livrer pour ").append(colony.getName()).append(" : ").append(Tithe.describe(Tithe.remaining(server, colony)));
                }
            }
        }
        text.append("\nTrésor impérial : ").append(empire.treasury());
        source.sendSuccess(() -> Component.literal(text.toString()).withStyle(ChatFormatting.LIGHT_PURPLE), false);
        return 1;
    }
}
