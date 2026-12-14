package fr.kodistan.interregne.arena;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * /essai: the short test commands of the arena (retours de Duncan du 2026-12-14), one word per thing, listed by
 * « /essai » alone. Admins only. A player who is not in a game yet enters one first, so any line works from anywhere.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaTestCommands
{
    /** How long a command waits for an arena that is being placed. */
    private static final int WAIT_TICKS = 5 * 60 * 20;
    /** A bonus asked for by a test lasts long enough to be looked at; typing it again starts it over. */
    private static final int BONUS_TICKS = 2 * 60 * 20;

    private record Pending(String arena, Predicate<ServerPlayer> action, int until)
    {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    /** A word of /essai and what it does to a player in a game; false when there was nothing to do. */
    private record Word(String word, Component help, Predicate<ServerPlayer> action)
    {
    }

    private static final List<Word> BONUSES = List.of(
      bonus("geant", "Rage : tu deviens le géant", ArenaBonuses.RAGE),
      bonus("bouclier", "bouclier", ArenaBonuses.SHIELD),
      bonus("hate", "vitesse", ArenaBonuses.HASTE),
      bonus("bond", "saut", ArenaBonuses.LEAP),
      bonus("invisibilite", "invisibilité", ArenaBonuses.INVISIBILITY),
      bonus("vampirisme", "les coups soignent", ArenaBonuses.VAMPIRISM),
      bonus("peau_de_fer", "moins de dégâts", ArenaBonuses.IRON_SKIN));

    private static final List<Word> ITEMS = List.of(
      new Word("batte", Component.literal("batte de baseball"), ArenaBat::give),
      new Word("banniere", Component.literal("bannière de renforts"), player -> {
          final ItemStack banner = ArenaRewards.get("banniere");
          return !banner.isEmpty() && player.getInventory().add(banner);
      }),
      content("grenade", "grenade", ArenaPedestalDraw.GRENADE),
      content("fumigene", "fumigène", ArenaPedestalDraw.SMOKE),
      content("foudre", "fiole de foudre", ArenaPedestalDraw.LIGHTNING_FLASK),
      content("perle", "perle de saut", ArenaPedestalDraw.JUMP_PEARL),
      content("totem", "totem de dernière chance", ArenaPedestalDraw.TOTEM));

    private static final List<Word> PICKUPS = List.of(
      new Word("coeur", Component.translatable("interregne.arena.essai.coeur"), player -> ArenaPedestalEffects.apply(player, ArenaPedestalDraw.HEART)),
      new Word("coeur_or", Component.translatable("interregne.arena.essai.coeur_or"),
        player -> ArenaPedestalEffects.apply(player, ArenaPedestalDraw.GOLDEN_HEART)));

    private ArenaTestCommands()
    {
    }

    private static Word bonus(final String word, final String help, final String type)
    {
        return new Word(word, Component.literal(help + " (2 min)"), player -> ArenaBonuses.apply(player, type, BONUS_TICKS));
    }

    private static Word content(final String word, final String help, final String content)
    {
        return new Word(word, Component.literal(help), player -> ArenaPedestalEffects.apply(player, content));
    }

    @SubscribeEvent
    public static void onRegister(final RegisterCommandsEvent event)
    {
        final LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("essai")
          .requires(source -> source.hasPermission(2))
          .executes(ArenaTestCommands::help)
          .then(Commands.literal("aide").executes(ArenaTestCommands::help))
          .then(Commands.literal("arene").then(Commands.argument("arene", StringArgumentType.word())
            .suggests((context, builder) -> SharedSuggestionProvider.suggest(Arenas.all().stream().map(ArenaDefinition::id), builder))
            .executes(ArenaTestCommands::arena)))
          .then(Commands.literal("sortir").executes(ArenaTestCommands::leave))
          .then(Commands.literal("mannequin").executes(context -> mannequin(context, ArenaMannequins.MANNEQUIN.get())))
          .then(Commands.literal("mannequin_hostile").executes(context -> mannequin(context, ArenaMannequins.HOSTILE.get())))
          .then(Commands.literal("largage").executes(context -> inArena(context, player -> ArenaCommands.airdrop(context) > 0, null)))
          .then(Commands.literal("evenement").executes(context -> inArena(context, player -> ArenaCommands.gimmick(context) > 0, null)))
          .then(Commands.literal("socle_or").executes(context -> inArena(context, player -> ArenaPickupParts.forceGold(context) > 0, null)))
          .then(Commands.literal("gratuit").executes(context -> inArena(context, player -> ArenaCommands.freeKits(context) > 0, null)));
        for (final List<Word> words : List.of(BONUSES, ITEMS, PICKUPS))
        {
            for (final Word word : words)
            {
                root.then(Commands.literal(word.word()).executes(context -> inArena(context, word.action(), word)));
            }
        }
        // « rage » is what the HUD calls it
        root.then(Commands.literal("rage").executes(context -> inArena(context, BONUSES.getFirst().action(), BONUSES.getFirst())));
        event.getDispatcher().register(root);
    }

    static int help(final CommandContext<CommandSourceStack> context)
    {
        final CommandSourceStack source = context.getSource();
        source.sendSystemMessage(Component.literal("Commandes de test de l'arène (clique un mot, ou /essai puis Tab)")
          .withStyle(ChatFormatting.GOLD));
        source.sendSystemMessage(line("Bonus", BONUSES));
        source.sendSystemMessage(line("Objets", ITEMS));
        source.sendSystemMessage(line("Cœurs", PICKUPS));
        source.sendSystemMessage(line("Arène", List.of(
          word("sortir", "quitter la partie, ton inventaire revient"),
          word("mannequin", "cible immobile devant toi"),
          word("mannequin_hostile", "cible qui t'attaque"),
          new Word("largage", Component.translatable("interregne.arena.essai.largage"), player -> false),
          word("evenement", "l'événement de l'arène, tout de suite"),
          word("socle_or", "un socle doré"),
          word("gratuit", "tous les kits gratuits, ou de nouveau payants"))));
        source.sendSystemMessage(Component.literal("Changer d'arène : ").withStyle(ChatFormatting.GRAY)
          .append(arenaLinks()));
        return 1;
    }

    private static Word word(final String word, final String help)
    {
        return new Word(word, Component.literal(help), player -> false);
    }

    private static Component line(final String title, final List<Word> words)
    {
        final MutableComponent line = Component.literal(title + " : ").withStyle(ChatFormatting.GRAY);
        for (int i = 0; i < words.size(); i++)
        {
            line.append(i == 0 ? "" : ", ").append(link(words.get(i).word(), "/essai " + words.get(i).word(), words.get(i).help()));
        }
        return line;
    }

    private static Component arenaLinks()
    {
        final MutableComponent line = Component.empty();
        boolean first = true;
        for (final ArenaDefinition arena : Arenas.all())
        {
            line.append(first ? "" : ", ").append(link("arene " + arena.id(), "/essai arene " + arena.id(), Component.literal(arena.name())));
            first = false;
        }
        return line;
    }

    private static Component link(final String text, final String command, final Component hover)
    {
        return Component.literal(text).withStyle(style -> style.withColor(ChatFormatting.AQUA)
          .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
          .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hover)));
    }

    /**
     * Runs {@code action} on the player in a game. Out of one, enters the open arena first (opening one when none is),
     * and waits for it while it is being placed.
     */
    private static int inArena(final CommandContext<CommandSourceStack> context, final Predicate<ServerPlayer> action,
      @org.jetbrains.annotations.Nullable final Word word) throws CommandSyntaxException
    {
        final ServerPlayer player = context.getSource().getPlayerOrException();
        final Predicate<ServerPlayer> told = word == null ? action : who -> {
            final boolean done = action.test(who);
            who.sendSystemMessage(done ? Component.literal("✔ ").append(word.help()).withStyle(ChatFormatting.GREEN)
              : Component.literal("Rien à faire : ").append(word.help()).withStyle(ChatFormatting.RED));
            if (done)
            {
                ArenaCommands.devLog(context.getSource(), "essai " + word.word());
            }
            return done;
        };
        if (ArenaSessions.inGame(player))
        {
            return told.test(player) ? 1 : 0;
        }
        String arena = ArenaRuntime.open();
        if (arena == null)
        {
            final MinecraftServer server = player.server;
            final ArenaDefinition first = Arenas.all().stream().filter(a -> ArenaRuntime.openable(server, a.id())).findFirst().orElse(null);
            if (first == null)
            {
                context.getSource().sendFailure(Component.literal("Aucune arène ne peut ouvrir sur ce monde."));
                return 0;
            }
            arena = first.id();
            force(server, arena);
        }
        return enterThen(context.getSource(), player, arena, told);
    }

    /** /essai arene <id>: that arena opens (until /arene auto) and the player goes in. */
    private static int arena(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        final ServerPlayer player = context.getSource().getPlayerOrException();
        final String id = StringArgumentType.getString(context, "arene");
        final MinecraftServer server = player.server;
        if (!ArenaRuntime.openable(server, id))
        {
            context.getSource().sendFailure(Component.literal("Arène inconnue ou impossible à ouvrir : " + id));
            return 0;
        }
        if (id.equals(ArenaSessions.arenaOf(player)))
        {
            context.getSource().sendFailure(Component.literal("Tu es déjà dans cette arène."));
            return 0;
        }
        if (ArenaSessions.inGame(player) && !ArenaSessions.exit(player, true))
        {
            context.getSource().sendFailure(Component.literal("Impossible de quitter l'arène en cours."));
            return 0;
        }
        force(server, id);
        return enterThen(context.getSource(), player, id, who -> true);
    }

    private static void force(final MinecraftServer server, final String arena)
    {
        ArenaState.get(server).setForcing(ArenaRotation.Forcing.open(arena));
        ArenaRuntime.apply(server);
    }

    private static int enterThen(final CommandSourceStack source, final ServerPlayer player, final String arena,
      final Predicate<ServerPlayer> action)
    {
        if (!arena.equals(ArenaRuntime.open()))
        {
            PENDING.put(player.getUUID(), new Pending(arena, action, player.server.getTickCount() + WAIT_TICKS));
            source.sendSuccess(() -> Component.literal("Mise en place de l'arène… tu y entres dès qu'elle est prête.")
              .withStyle(ChatFormatting.GRAY), false);
            return 1;
        }
        final String refusal = ArenaSessions.enter(player);
        if (refusal != null)
        {
            source.sendFailure(Component.literal(refusal));
            return 0;
        }
        return action.test(player) ? 1 : 0;
    }

    private static int leave(final CommandContext<CommandSourceStack> context) throws CommandSyntaxException
    {
        final ServerPlayer player = context.getSource().getPlayerOrException();
        PENDING.remove(player.getUUID());
        // Unlike /arene quitter, no combat lock: a test leaves when it wants to
        if (ArenaSessions.inGame(player) ? ArenaSessions.exit(player, true) : ArenaSessions.rescue(player))
        {
            return 1;
        }
        context.getSource().sendFailure(Component.literal("Tu n'es pas dans l'arène."));
        return 0;
    }

    private static int mannequin(final CommandContext<CommandSourceStack> context,
      final EntityType<? extends fr.kodistan.interregne.arena.entity.ArenaMannequin> type) throws CommandSyntaxException
    {
        return inArena(context, player -> {
            final Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot());
            final Vec3 at = player.position().add(ahead.scale(3));
            final boolean done = ArenaMannequins.spawn(type, player.serverLevel(), at, player.getYRot() + 180) != null;
            if (done)
            {
                ArenaCommands.devLog(context.getSource(), "essai " + type.toShortString());
            }
            return done;
        }, null);
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        if (PENDING.isEmpty())
        {
            return;
        }
        final MinecraftServer server = event.getServer();
        for (final Map.Entry<UUID, Pending> entry : List.copyOf(PENDING.entrySet()))
        {
            final ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            final Pending pending = entry.getValue();
            if (player == null || server.getTickCount() > pending.until())
            {
                PENDING.remove(entry.getKey());
            }
            else if (pending.arena().equals(ArenaRuntime.open()))
            {
                PENDING.remove(entry.getKey());
                ArenaSessions.safely(player, "entrée de test", () -> {
                    final String refusal = ArenaSessions.inGame(player) ? null : ArenaSessions.enter(player);
                    if (refusal != null)
                    {
                        player.sendSystemMessage(Component.literal(refusal).withStyle(ChatFormatting.RED));
                    }
                    else
                    {
                        pending.action().test(player);
                    }
                });
            }
        }
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        PENDING.clear();
    }
}
