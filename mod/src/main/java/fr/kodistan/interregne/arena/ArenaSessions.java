package fr.kodistan.interregne.arena;

import com.minecolonies.api.colony.IColony;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.admin.Admin;
import fr.kodistan.interregne.admin.tablette.Tablette;
import fr.kodistan.interregne.cite.jeux.ArcheryGame;
import fr.kodistan.interregne.colony.ColonyColors;
import fr.kodistan.interregne.network.ArenaEnterPayload;
import fr.kodistan.interregne.network.ArenaLeavePayload;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Entering and leaving an arena without ever losing or duplicating an item (mod/docs/mode-pvp.md, 3.5). The player's
 * file is the truth: the game number lives in its PlayerPersisted tag (the only one NeoForge copies on a real death),
 * and the stash ({@link ArenaStash}) carries a stage that says how far an entry or an exit got, for the reconciliation
 * at login and at startup ({@link ArenaStashState}).
 * <p>
 * Death in an arena never happens: it is cancelled and the player goes through the arena death state ({@link ArenaDeath}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class ArenaSessions
{
    public static final String GAME = "interregne_arene_partie";
    public static final String RETURN = "interregne_arene_retour";
    /** Items given back that found no room, handed over once the player is out of the arena. */
    public static final String LEFTOVER = "interregne_arene_reste";

    /** Players whose exit is under way: their own teleport home must not start another exit. */
    private static final Set<UUID> EXITING = ConcurrentHashMap.newKeySet();
    /** The arena of each player in a game. */
    private static final Map<UUID, String> ARENAS = new ConcurrentHashMap<>();
    /** Server tick of the last hit each player took. */
    private static final Map<UUID, Integer> LAST_HIT = new ConcurrentHashMap<>();
    public static final String PREPARING = "Arène en préparation : elle ouvre dans un instant.";
    public static final String FALLING = "Pas en pleine chute : pose-toi d'abord.";

    /** In the air and already falling for real (a jump is not a fall; elytra and creative flight are not either). */
    static boolean falling(final ServerPlayer player)
    {
        return !player.onGround() && player.fallDistance > 3 && !player.getAbilities().flying && !player.isFallFlying()
          && !player.isInWater() && !player.onClimbable();
    }

    /** Server tick each player was last sent back out of an arena: the portal of the hall waits a little before taking them again. */
    private static final Map<UUID, Integer> RETURNED = new ConcurrentHashMap<>();
    /** Players back from a real death in the arena, whose exit waits for the next tick. */
    private static final Set<UUID> RESPAWNED = ConcurrentHashMap.newKeySet();
    /** GameTests: players whose death goes through, to test a real death that got past the cancelling. */
    private static final Set<UUID> LET_DIE = ConcurrentHashMap.newKeySet();
    /** GameTests: the step where a player's next entry breaks down. */
    private static final Map<UUID, EntryStep> BREAK_AT = new ConcurrentHashMap<>();
    /** Players whose exit or reconciliation is held back (stash unreadable or not writable), with the tick of the next try. */
    private static final Map<UUID, Integer> HELD = new ConcurrentHashMap<>();
    private static final int RETRY_TICKS = 10 * 20;

    /** Where an entry can break down: before the stash is on disk, while emptying the player, once in the arena. */
    public enum EntryStep
    {
        CAPTURE,
        EMPTYING,
        ARRIVAL
    }

    private ArenaSessions()
    {
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hooks of the lot 2-4 features (docs/oneshot/mode-pvp-conception.md, 1.3), each added from its feature's parts

    private static final List<Consumer<ServerPlayer>> BEFORE_CLEAR_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<ServerPlayer>> DEATH_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<ServerPlayer>> EXIT_HOOKS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<ServerPlayer>> APPEAR_HOOKS = new CopyOnWriteArrayList<>();

    /**
     * At an arena death, before the kit is cleared: the arena inventory is still there. Never at the exit.
     */
    public static void addBeforeClearHook(final Consumer<ServerPlayer> hook)
    {
        BEFORE_CLEAR_HOOKS.add(hook);
    }

    /**
     * At an arena death, once the kit is cleared (bonuses, bat), and again at the exit (a player can leave without dying):
     * must be harmless when run twice. What the session keeps until the exit (kits bought, reinforcements) is not
     * touched here: see {@link #addExitHook}.
     */
    public static void addDeathHook(final Consumer<ServerPlayer> hook)
    {
        DEATH_HOOKS.add(hook);
    }

    /**
     * At the exit only (command, logout, closing, restart, forced dimension change), after the death hooks: what lives
     * for the whole session (kits bought, counter window, reinforcements). Never at a death.
     */
    public static void addExitHook(final Consumer<ServerPlayer> hook)
    {
        EXIT_HOOKS.add(hook);
    }

    /**
     * Each time a player is put at a spawn point (lots 5 to 8: safe zones, arena equipment): at the entry, right after
     * the teleport and before the kit, and at each respawn, once teleported. The player stands at the spawn.
     */
    public static void addAppearHook(final Consumer<ServerPlayer> hook)
    {
        APPEAR_HOOKS.add(hook);
    }

    /** For the GameTests, which add hooks of their own for the time of a test. */
    public static void removeHook(final Consumer<ServerPlayer> hook)
    {
        BEFORE_CLEAR_HOOKS.remove(hook);
        DEATH_HOOKS.remove(hook);
        EXIT_HOOKS.remove(hook);
        APPEAR_HOOKS.remove(hook);
    }

    /** Each hook on its own: one that throws must not keep the others, nor the death or the exit, from going on. */
    private static void runHooks(final ServerPlayer player, final String what, final List<Consumer<ServerPlayer>> hooks)
    {
        for (final Consumer<ServerPlayer> hook : hooks)
        {
            ArenaStash.bestEffort(player, what, () -> hook.accept(player));
        }
    }

    static void beforeDeathClear(final ServerPlayer player)
    {
        runHooks(player, "crochet avant vidage à la mort", BEFORE_CLEAR_HOOKS);
    }

    static void onAppear(final ServerPlayer player)
    {
        runHooks(player, "crochet d'apparition", APPEAR_HOOKS);
    }

    static void onArenaDeath(final ServerPlayer player)
    {
        runHooks(player, "crochet de mort", DEATH_HOOKS);
    }

    private static void onArenaExit(final ServerPlayer player)
    {
        runHooks(player, "crochet de mort à la sortie", DEATH_HOOKS);
        runHooks(player, "crochet de sortie", EXIT_HOOKS);
    }

    /** Players online in a game of this arena. */
    public static List<ServerPlayer> playersIn(final MinecraftServer server, final String arena)
    {
        final List<ServerPlayer> players = new ArrayList<>();
        for (final Map.Entry<UUID, String> entry : ARENAS.entrySet())
        {
            final ServerPlayer player = arena.equals(entry.getValue()) ? server.getPlayerList().getPlayer(entry.getKey()) : null;
            if (player != null)
            {
                players.add(player);
            }
        }
        return players;
    }

    private static CompoundTag persisted(final Player player)
    {
        final CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
        {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** {@link #playersIn} without the hidden admins: how many people play there, for whoever asks. */
    public static List<ServerPlayer> playingIn(final MinecraftServer server, final String arena)
    {
        final List<ServerPlayer> players = playersIn(server, arena);
        players.removeIf(ArenaIncognito::is);
        return players;
    }

    /** The game number of a player in an arena, null otherwise. */
    @Nullable
    public static UUID gameOf(final Player player)
    {
        final CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.hasUUID(GAME) ? persisted.getUUID(GAME) : null;
    }

    public static boolean inGame(final Player player)
    {
        return gameOf(player) != null;
    }

    /** The arena of a player in a game, null otherwise. */
    @Nullable
    public static String arenaOf(final Player player)
    {
        return ARENAS.get(player.getUUID());
    }

    public static void letDie(final UUID player)
    {
        LET_DIE.add(player);
    }

    public static void breakEntryAt(final UUID player, final EntryStep step)
    {
        BREAK_AT.put(player, step);
    }

    private static void breakdown(final ServerPlayer player, final EntryStep step)
    {
        if (BREAK_AT.remove(player.getUUID(), step))
        {
            throw new IllegalStateException("panne d'entrée simulée : " + step);
        }
    }

    private static boolean outOfPlay(final ServerPlayer player)
    {
        final GameType mode = player.gameMode.getGameModeForPlayer();
        return mode == GameType.CREATIVE || mode == GameType.SPECTATOR;
    }

    /** Whether the player took a hit in the last combatLockSeconds. */
    public static boolean recentlyHit(final ServerPlayer player)
    {
        return combatLockTicks(player) > 0;
    }

    /** Ticks before the player may enter or leave of their own will again, 0 when they may (combatLockSeconds after a hit). */
    public static int combatLockTicks(final ServerPlayer player)
    {
        final Integer tick = ArenaIncognito.is(player) ? null : LAST_HIT.get(player.getUUID());
        return tick == null ? 0 : Math.max(0, Config.ARENA_COMBAT_LOCK_SECONDS.get() * 20 - (player.server.getTickCount() - tick));
    }

    /** Ticks since the player was last sent back out of an arena (exit, closing, login), {@link Integer#MAX_VALUE} when never. */
    public static int ticksSinceReturn(final ServerPlayer player)
    {
        final Integer tick = RETURNED.get(player.getUUID());
        return tick == null ? Integer.MAX_VALUE : Math.max(0, player.server.getTickCount() - tick);
    }

    private static void returned(final ServerPlayer player)
    {
        RETURNED.put(player.getUUID(), player.server.getTickCount());
    }

    /**
     * Why nobody can enter now, null when the open arena takes players: in preparation, closed by an admin, or none
     * today. Read by the portal of the hall too, which shows it as it is.
     */
    @Nullable
    public static String unavailable(final MinecraftServer server)
    {
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        if (arena != null && ArenaImporter.busy(arena.id()))
        {
            return PREPARING;
        }
        if (arena != null && ArenaImporter.level(server, arena) != null && !arena.spawns().isEmpty())
        {
            return null;
        }
        return switch (ArenaRuntime.status())
        {
            case PREPARING -> PREPARING;
            case FAILED -> "L'arène du jour n'a pas pu être installée : préviens un intendant.";
            default -> ArenaState.get(server).forcing().mode() == ArenaRotation.Mode.CLOSED ? "L'arène est fermée par un intendant."
              : "Aucune arène n'est ouverte en ce moment.";
        };
    }

    private static boolean atWar(final int colony)
    {
        for (final IColony[] pair : WarAssaults.running())
        {
            if (pair[0].getID() == colony || pair[1].getID() == colony)
            {
                return true;
            }
        }
        return WarMarches.involves(colony);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Entry

    /**
     * Sends the player into the open arena.
     *
     * @return why not, null once inside
     */
    @Nullable
    public static String enter(final ServerPlayer player)
    {
        return enter(player, null);
    }

    /**
     * Sends the player into the open arena; the exit brings them back to {@code departure} (written by
     * {@link ArenaStash#position}), or where they stand now when null.
     *
     * @return why not, null once inside
     */
    @Nullable
    public static String enter(final ServerPlayer player, @Nullable final CompoundTag departure)
    {
        return enter(player, departure, null);
    }

    /**
     * An admin into any arena, open or not, unseen and in creative ({@link ArenaIncognito}): same stash, same kit, same
     * ways out as a player, but no camp. What keeps a player from slipping out of a fight or a war does not apply.
     *
     * @return why not, null once inside
     */
    @Nullable
    public static String enterHidden(final ServerPlayer player, final ArenaDefinition arena)
    {
        if (!Admin.isAdmin(player))
        {
            return Admin.REFUS;
        }
        if (ArenaImporter.busy(arena.id()))
        {
            return PREPARING;
        }
        // Left in an arena without a game (an old visit as spectator): from there, the exit would lead nowhere
        rescue(player);
        return enter(player, null, arena);
    }

    /** @param visited the arena an admin enters unseen, null for a player entering the open one */
    @Nullable
    private static String enter(final ServerPlayer player, @Nullable final CompoundTag departure, @Nullable final ArenaDefinition visited)
    {
        final MinecraftServer server = player.server;
        final boolean hidden = visited != null;
        if (inGame(player))
        {
            return "Tu es déjà dans l'arène.";
        }
        final String closed = hidden ? null : unavailable(server);
        if (closed != null)
        {
            return closed;
        }
        final ArenaDefinition arena = hidden ? visited : Arenas.get(ArenaRuntime.open());
        final ServerLevel level = ArenaImporter.level(server, arena);
        if (level == null || arena.spawns().isEmpty())
        {
            return arena.name() + " n'est pas posée sur ce serveur.";
        }
        if (player.isDeadOrDying())
        {
            return "Impossible : tu es mort.";
        }
        if (!hidden && player.isSpectator())
        {
            return "Impossible en mode spectateur.";
        }
        if (ArenaDimensions.isArena(player.level()))
        {
            return "Tu es déjà dans une arène.";
        }
        if (ArenaStash.onDisk(server, player.getUUID()))
        {
            // A stash not settled yet (a deletion that failed, an unreadable file): writing this entry's over it would
            // destroy the only copy of what it holds
            reconcile(player);
            if (ArenaStash.onDisk(server, player.getUUID()))
            {
                return "Une ancienne sauvegarde de ton inventaire n'est pas encore réglée : entrée impossible pour l'instant (préviens un admin si ça dure).";
            }
        }
        if (!ArenaAccessories.usable())
        {
            return "Arène indisponible : les emplacements d'Accessories ne peuvent pas être mis à l'abri (voir le journal du serveur).";
        }
        if (!ArenaCurios.usable())
        {
            return "Arène indisponible : les emplacements Curios ne peuvent pas être mis à l'abri (voir le journal du serveur).";
        }
        final IColony colony = ArenaCamps.resolve(player);
        if (!hidden && colony != null && atWar(colony.getID()))
        {
            return "Impossible pendant un assaut ou une marche de guerre de ta ville.";
        }
        if (!hidden && recentlyHit(player))
        {
            return "Tu as été frappé il y a moins de " + Config.ARENA_COMBAT_LOCK_SECONDS.get() + " s : attends un peu.";
        }
        if (ArcheryGame.of(player.getUUID()) != null)
        {
            // Its lent bow and arrows would go into the stash, then come back at the exit after the game took them back
            return "Termine d'abord ta partie au stand de tir.";
        }
        if (!hidden && falling(player))
        {
            // The entry resets the fall, and the exit brings back to the departure: a free rescue otherwise
            return FALLING;
        }

        // Off the horse or the boat first: the mount stays where it is, the stash keeps the rider
        player.stopRiding();
        // The grid and the carried item first: closing the screen would put them in the inventory, or on the ground
        // when it is full
        final List<ItemStack> grid = takeGrid(player);
        final ItemStack carried = player.containerMenu.getCarried().copy();
        player.containerMenu.setCarried(ItemStack.EMPTY);
        player.closeContainer();

        final UUID game = UUID.randomUUID();
        final int colonyId = colony == null ? -1 : colony.getID();
        final CompoundTag stash;
        try
        {
            breakdown(player, EntryStep.CAPTURE);
            // Can throw too (an item component that cannot be encoded, the Accessories reflection)
            stash = ArenaStash.capture(player, game, arena.id(), colonyId, grid, carried, departure);
            ArenaStash.write(server, player.getUUID(), stash);
        }
        catch (final IOException | RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : sauvegarde de l'inventaire de {} impossible, entrée annulée", player.getGameProfile().getName(), e);
            grid.forEach(stack -> player.getInventory().placeItemBackInInventory(stack));
            player.getInventory().placeItemBackInInventory(carried);
            return "Entrée annulée : ton inventaire n'a pas pu être mis à l'abri. Rien n'a bougé.";
        }

        try
        {
            player.getInventory().clearContent();
            ArenaAccessories.clear(player);
            ArenaCurios.clear(player);
            player.removeAllEffects();
            breakdown(player, EntryStep.EMPTYING);
            player.setExperienceLevels(0);
            player.experienceProgress = 0;
            player.totalExperience = 0;
            refresh(player);
            final CompoundTag persisted = persisted(player);
            persisted.putUUID(GAME, game);
            persisted.put(RETURN, ArenaStash.departure(stash).copy());
            ARENAS.put(player.getUUID(), arena.id());
            if (hidden)
            {
                ArenaIncognito.begin(player);
                ArenaTeams.joinHidden(player);
                player.setGameMode(GameType.CREATIVE);
            }
            else
            {
                ArenaCamps.start(player.getUUID(), colonyId);
                ArenaTeams.joinCamp(player);
                player.setGameMode(GameType.ADVENTURE);
            }
            final ArenaDefinition.Placement spawn = hidden ? arena.spawns().getFirst() : arena.spawns().get(ArenaDeath.pickSpawn(player, arena, level));
            player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
            onAppear(player);
            giveBaseKit(player);
            if (hidden)
            {
                player.getInventory().add(Tablette.create(player));
            }
            breakdown(player, EntryStep.ARRIVAL);
            savePlayer(player);
        }
        catch (final RuntimeException e)
        {
            // Brigadier catches it and the server goes on: a player emptied without a game number would see their
            // stash taken for a leftover (no game + en_attente) and thrown away. With the number, the stash on disk is
            // this game's: the exit gives everything back, whichever step broke.
            InterregneMod.LOGGER.error("Arène : entrée de {} interrompue, tout lui est rendu", player.getGameProfile().getName(), e);
            persisted(player).putUUID(GAME, game);
            boolean out;
            try
            {
                out = exit(player, true);
            }
            catch (final RuntimeException again)
            {
                InterregneMod.LOGGER.error("Arène : rendu impossible après l'entrée interrompue de {}, sa sauvegarde reste pour /arene quitter",
                  player.getGameProfile().getName(), again);
                out = false;
            }
            return out ? "Entrée annulée par une erreur : tout t'a été rendu."
              : "Entrée interrompue par une erreur : ton inventaire est à l'abri, tape /arene quitter pour le récupérer.";
        }

        ArenaStash.setStage(stash, ArenaStashState.Stage.VALIDEE);
        try
        {
            ArenaStash.write(server, player.getUUID(), stash);
        }
        catch (final IOException e)
        {
            // Left at en_attente with the game in the player's file: the reconciliation still gives everything back
            InterregneMod.LOGGER.error("Arène : passage à « validee » de la sauvegarde de {} impossible", player.getGameProfile().getName(), e);
        }
        ArenaStash.bestEffort(player, "camps envoyés", () -> {
            ArenaCamps.broadcast(server, null);
            ColonyColors.sync(server);
        });
        ArenaStash.bestEffort(player, "arène annoncée au client", () -> {
            PacketDistributor.sendToPlayer(player, new ArenaEnterPayload(arena.id(), arena.name(), arena.kind().name().toLowerCase(Locale.ROOT)));
            ArenaHud.push(player);
        });
        final boolean open = arena.id().equals(ArenaRuntime.open());
        if (open)
        {
            ArenaStash.bestEffort(player, "installations de l'arène", () -> ArenaRuntime.ensureFixtures(level, arena));
        }
        if (hidden)
        {
            InterregneMod.LOGGER.info("Arène : {} (admin, invisible) entre dans {} (partie {})", player.getGameProfile().getName(), arena.name(), game);
            if (!open)
            {
                player.sendSystemMessage(Component.literal(arena.name() + " est fermée : ses mécanismes dorment tant que tu ne l'ouvres pas.")
                  .withStyle(ChatFormatting.GOLD));
            }
            return null;
        }
        InterregneMod.LOGGER.info("Arène : {} entre dans {} (partie {})", player.getGameProfile().getName(), arena.name(), game);
        player.sendSystemMessage(Component.literal("⚔ " + arena.name() + " : ton inventaire est à l'abri jusqu'à ta sortie.")
          .withStyle(ChatFormatting.GOLD));
        return null;
    }

    private static List<ItemStack> takeGrid(final ServerPlayer player)
    {
        final CraftingContainer grid = player.inventoryMenu.getCraftSlots();
        final List<ItemStack> stacks = new ArrayList<>();
        for (int slot = 0; slot < grid.getContainerSize(); slot++)
        {
            stacks.add(grid.removeItemNoUpdate(slot));
        }
        player.inventoryMenu.slotsChanged(grid);
        return stacks;
    }

    /** Full life and food, nothing burning or falling. */
    static void refresh(final ServerPlayer player)
    {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        player.getFoodData().setExhaustion(0);
        player.clearFire();
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
    }

    /** The player's kit (the base one until they pick another), at the entry and at each respawn. */
    static void giveBaseKit(final ServerPlayer player)
    {
        ArenaLoadout.give(player);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Exit

    /**
     * A player leaves of their own will (/arene quitter, the counter's button): not within combatLockSeconds of a hit,
     * no escaping a fight.
     *
     * @return why not, null once out
     */
    @Nullable
    public static String leave(final ServerPlayer player)
    {
        if (!inGame(player))
        {
            return "Tu n'es pas dans l'arène.";
        }
        if (recentlyHit(player))
        {
            return ArenaLeavePayload.leaveLocked((combatLockTicks(player) + 19) / 20);
        }
        return exit(player, true) ? null : "Ta sortie est suspendue : ton inventaire est à l'abri, nouvel essai automatique dans quelques secondes.";
    }

    /**
     * Takes the player out of their game and gives everything back.
     *
     * @param home whether they are sent back where they entered; not on a logout nor on a server stop (no dimension
     *             change on a player being removed): they go home at their next login
     * @return whether the player left their game: false when there was none, or when the exit is held back (stash
     *   unreadable or not writable: nothing moved, tried again later)
     */
    public static boolean exit(final ServerPlayer player, final boolean home)
    {
        final UUID game = gameOf(player);
        if (game == null)
        {
            return false;
        }
        if (player.isDeadOrDying())
        {
            // A real death got through: what is given back to a corpse is lost at the respawn (keepInventory off, and
            // DeathRule stays out of the arena). The game and the stash wait, saved with the player if they log out;
            // the respawn does the exit (onRespawn, or the reconciliation at the login of a player saved dead).
            InterregneMod.LOGGER.info("Arène : {} est mort, sa sortie attend sa réapparition", player.getGameProfile().getName());
            return false;
        }
        if (!EXITING.add(player.getUUID()))
        {
            return false;
        }
        try
        {
            final FoundStash found = findStash(player);
            switch (action(player, game, found))
            {
                case ORPHAN ->
                {
                    orphan(player, game, home);
                    return true;
                }
                case HOLD ->
                {
                    hold(player, "sauvegarde d'inventaire illisible (" + ArenaStash.file(player.server, player.getUUID()) + ")");
                    return false;
                }
                default ->
                {
                    return giveBack(player, found.stash(), home);
                }
            }
        }
        finally
        {
            EXITING.remove(player.getUUID());
        }
    }

    /** The stash as found now: whether a file is there, and what it holds (null when absent or unreadable). */
    private record FoundStash(boolean onDisk, @Nullable CompoundTag stash)
    {
    }

    private static FoundStash findStash(final ServerPlayer player)
    {
        if (!ArenaStash.onDisk(player.server, player.getUUID()))
        {
            return new FoundStash(false, null);
        }
        try
        {
            return new FoundStash(true, ArenaStash.read(player.server, player.getUUID()));
        }
        catch (final IOException | RuntimeException e)
        {
            // Once per hold, not at each try every RETRY_TICKS
            if (!HELD.containsKey(player.getUUID()))
            {
                InterregneMod.LOGGER.error("Arène : sauvegarde de {} illisible", player.getGameProfile().getName(), e);
            }
            return new FoundStash(true, null);
        }
    }

    private static ArenaStashState.Action action(final ServerPlayer player, @Nullable final UUID game, final FoundStash found)
    {
        return ArenaStashState.reconcile(game, found.onDisk(), ArenaStash.game(found.stash()), ArenaStash.stage(found.stash()),
          ArenaDimensions.isArena(player.level()));
    }

    /**
     * Nothing moves: the game and the stash stay as they are, the player and the admins are told (once), and the exit or
     * the reconciliation is tried again every RETRY_TICKS while the player is online, and at their next login.
     */
    private static void hold(final ServerPlayer player, final String why)
    {
        if (HELD.put(player.getUUID(), player.server.getTickCount() + RETRY_TICKS) != null)
        {
            return;
        }
        InterregneMod.LOGGER.error("Arène : sortie de {} suspendue, rien n'a bougé : {}", player.getGameProfile().getName(), why);
        player.sendSystemMessage(Component.literal("Arène : ton inventaire de survie est à l'abri mais ne peut pas t'être rendu pour l'instant. "
          + "Rien n'a bougé, nouvel essai automatique dans quelques secondes.").withStyle(ChatFormatting.RED));
        warnAdmins(player.server, "[Arène] Sortie de " + player.getGameProfile().getName() + " suspendue : " + why
          + ". Nouvel essai toutes les " + RETRY_TICKS / 20 + " s (voir le journal du serveur).");
    }

    private static void warnAdmins(final MinecraftServer server, final String text)
    {
        final Component warning = Component.literal(text).withStyle(ChatFormatting.RED);
        for (final ServerPlayer admin : server.getPlayerList().getPlayers())
        {
            if (admin.hasPermissions(2))
            {
                admin.sendSystemMessage(warning);
            }
        }
    }

    /**
     * Destroys whatever belongs to the arena: grid, carried item, inventory, accessories, effects, the arena's
     * attribute modifiers. The grid and the carried item go first: closing the screen would put them in the survival
     * inventory about to be given back. Each step on its own: one that throws must not keep the stash from being given
     * back, and would throw again at every try.
     */
    private static void stripArenaGear(final ServerPlayer player)
    {
        ArenaStash.bestEffort(player, "état de mort d'arène", () -> ArenaDeath.forget(player));
        ArenaStash.bestEffort(player, "score de session", () -> ArenaScoring.onExit(player));
        onArenaExit(player);
        ArenaStash.bestEffort(player, "grille et curseur", () -> destroyGridAndCarried(player));
        ArenaStash.bestEffort(player, "fermeture de l'écran", player::closeContainer);
        ArenaStash.bestEffort(player, "inventaire d'arène", () -> player.getInventory().clearContent());
        ArenaStash.bestEffort(player, "accessoires d'arène", () -> ArenaAccessories.clear(player));
        ArenaStash.bestEffort(player, "curios d'arène", () -> ArenaCurios.clear(player));
        ArenaStash.bestEffort(player, "effets d'arène", player::removeAllEffects);
        ArenaStash.bestEffort(player, "modificateurs d'arène", () -> removeArenaModifiers(player));
    }

    static void destroyGridAndCarried(final ServerPlayer player)
    {
        final CraftingContainer grid = player.inventoryMenu.getCraftSlots();
        for (int slot = 0; slot < grid.getContainerSize(); slot++)
        {
            grid.removeItemNoUpdate(slot);
        }
        player.containerMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
    }

    /** Every attribute modifier whose id is interregne:arene_… (size, speed, jump of the lot 3 bonuses). */
    static void removeArenaModifiers(final ServerPlayer player)
    {
        for (final Holder<Attribute> attribute : BuiltInRegistries.ATTRIBUTE.asHolderIdMap())
        {
            final AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null)
            {
                continue;
            }
            for (final AttributeModifier modifier : List.copyOf(instance.getModifiers()))
            {
                final ResourceLocation id = modifier.id();
                if (InterregneMod.MODID.equals(id.getNamespace()) && id.getPath().startsWith("arene_"))
                {
                    instance.removeModifier(id);
                }
            }
        }
    }

    /**
     * @return false when the exit is held back: the stash could not be marked as given back, nothing moved
     */
    private static boolean giveBack(final ServerPlayer player, @Nullable final CompoundTag stash, final boolean home)
    {
        final long start = System.nanoTime();
        final MinecraftServer server = player.server;
        if (stash == null)
        {
            throw new IllegalStateException("sortie sans sauvegarde");
        }
        // Marked rendue before anything moves. Marked after, a failed write then a failed deletion (same file, same
        // lock) left a validee stash next to a player saved without the game, and the next reconciliation gave it a
        // second time over whatever they held by then. Before is just as safe: nothing is on disk until savePlayer, so
        // a crash in between finds the game with rendue, an exit again.
        final CompoundTag givenBack = stash.copy();
        ArenaStash.setStage(givenBack, ArenaStashState.Stage.RENDUE);
        try
        {
            ArenaStash.write(server, player.getUUID(), givenBack);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : passage à « rendue » de la sauvegarde de {} impossible", player.getGameProfile().getName(), e);
            hold(player, "sauvegarde d'inventaire impossible à mettre à jour (" + e.getMessage() + ")");
            return false;
        }
        stripArenaGear(player);
        final List<ItemStack> noRoom = ArenaStash.restore(player, stash);
        final CompoundTag persisted = persisted(player);
        persisted.remove(GAME);
        keepLeftover(player, noRoom);
        ARENAS.remove(player.getUUID());
        // Before the teleport: whoever stands where he arrives must be sent his body, and nobody in the arena is within a tick
        ArenaIncognito.end(player);
        ArenaCamps.end(player.getUUID());
        campsChanged(player);
        savePlayer(player);
        HELD.remove(player.getUUID());
        try
        {
            ArenaStash.delete(server, player.getUUID());
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : suppression de la sauvegarde « rendue » de {} impossible (elle sera jetée à sa prochaine connexion)",
              player.getGameProfile().getName(), e);
        }
        if (home)
        {
            goHome(player, ArenaStash.departure(stash));
        }
        InterregneMod.LOGGER.info("Arène : {} sort, inventaire rendu ({} ms)", player.getGameProfile().getName(), (System.nanoTime() - start) / 1_000_000);
        return true;
    }

    /**
     * The player's file. For the host of a solo world, level.dat too: a reload reads the host from its Player tag, not
     * from playerdata, and Minecraft writes it only at a full save of the world (autosave, stop).
     */
    private static void savePlayer(final ServerPlayer player)
    {
        final MinecraftServer server = player.server;
        server.getPlayerList().save(player);
        if (isHost(server, player.getUUID()))
        {
            server.storageSource.saveDataTag(server.registryAccess(), server.getWorldData(), player.saveWithoutId(new CompoundTag()));
        }
    }

    /**
     * The host of a solo world: IntegratedServer.isSingleplayerOwner, by UUID (the files are named by UUID).
     * GameTestServer answers false there whatever its profile; a GameTest makes a host by setting the profile.
     */
    private static boolean isHost(final MinecraftServer server, final UUID player)
    {
        final GameProfile host = server.getSingleplayerProfile();
        return host != null && player.equals(host.getId());
    }

    /**
     * Back to where the player entered, then the return position is forgotten. Kept until after the teleport: a crash
     * in between still finds it at the next login.
     */
    private static void goHome(final ServerPlayer player, final CompoundTag departure)
    {
        if (!ArenaStash.teleport(player, departure))
        {
            final ServerLevel overworld = player.server.overworld();
            final var spawn = overworld.getSharedSpawnPos();
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
        }
        persisted(player).remove(RETURN);
        returned(player);
        handOverLeftover(player);
        player.sendSystemMessage(Component.literal("Tu quittes l'arène : ton inventaire t'est rendu.").withStyle(ChatFormatting.GOLD));
    }

    /** A game number without its stash: should never happen. The arena gear goes, the game too, admins are told. */
    private static void orphan(final ServerPlayer player, final UUID game, final boolean home)
    {
        final MinecraftServer server = player.server;
        InterregneMod.LOGGER.error("Arène : {} a la partie {} sans sauvegarde d'inventaire correspondante : inventaire d'arène vidé, rien à rendre",
          player.getGameProfile().getName(), game);
        stripArenaGear(player);
        player.setGameMode(server.getDefaultGameType());
        persisted(player).remove(GAME);
        ARENAS.remove(player.getUUID());
        ArenaIncognito.end(player);
        ArenaCamps.end(player.getUUID());
        ArenaStash.bestEffort(player, "équipe d'arène quittée", () -> ArenaTeams.leave(player));
        campsChanged(player);
        savePlayer(player);
        warnAdmins(server, "[Arène] " + player.getGameProfile().getName()
          + " avait une partie sans sauvegarde d'inventaire : rien n'a pu lui être rendu (voir le journal du serveur).");
        final CompoundTag back = persisted(player).getCompound(RETURN);
        if (home && !back.isEmpty())
        {
            goHome(player, back);
        }
    }

    /** Out of the camps: emptied arena teams go, the others stop seeing the player's outline, colors are sent again. */
    private static void campsChanged(final ServerPlayer player)
    {
        ArenaStash.bestEffort(player, "camps mis à jour", () -> {
            ArenaTeams.pruneEmpty(player.server);
            ArenaCamps.broadcast(player.server, player);
            ColonyColors.sync(player.server);
        });
    }

    private static void keepLeftover(final ServerPlayer player, final List<ItemStack> stacks)
    {
        if (stacks.isEmpty())
        {
            return;
        }
        final CompoundTag persisted = persisted(player);
        final ListTag list = persisted.getList(LEFTOVER, Tag.TAG_COMPOUND);
        for (final ItemStack stack : stacks)
        {
            list.add(stack.save(player.registryAccess()));
        }
        persisted.put(LEFTOVER, list);
    }

    /** What found no room on the way out, out of the arena: into the inventory, at the player's feet when it is full. */
    private static void handOverLeftover(final ServerPlayer player)
    {
        final CompoundTag persisted = persisted(player);
        if (!persisted.contains(LEFTOVER, Tag.TAG_LIST) || ArenaDimensions.isArena(player.level()) || inGame(player))
        {
            return;
        }
        final ListTag list = persisted.getList(LEFTOVER, Tag.TAG_COMPOUND);
        persisted.remove(LEFTOVER);
        for (int i = 0; i < list.size(); i++)
        {
            final ItemStack stack = ItemStack.parseOptional(player.registryAccess(), list.getCompound(i));
            if (!stack.isEmpty() && !player.getInventory().add(stack))
            {
                player.drop(stack, false);
            }
        }
    }

    /** A player in an arena dimension without a game: back where they came from, or to the world spawn. */
    private static void sendBack(final ServerPlayer player)
    {
        final CompoundTag back = persisted(player).getCompound(RETURN);
        if (back.isEmpty() || !ArenaStash.teleport(player, back))
        {
            final ServerLevel overworld = player.server.overworld();
            final var spawn = overworld.getSharedSpawnPos();
            player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), player.getXRot());
        }
        persisted(player).remove(RETURN);
        returned(player);
        handOverLeftover(player);
    }

    /**
     * A player standing in an arena dimension without a game (creative or spectator, left there by a capture tool or an
     * admin visit): the login reconciliation leaves such players where they are, so this is their way out.
     *
     * @return true if the player was sent back
     */
    public static boolean rescue(final ServerPlayer player)
    {
        if (inGame(player) || !ArenaDimensions.isArena(player.level()))
        {
            return false;
        }
        sendBack(player);
        return true;
    }

    /** Everyone in this arena goes home at once; a closing sends them one per tick ({@link ArenaRuntime}). */
    public static void closeArena(final MinecraftServer server, final String arena)
    {
        playersIn(server, arena).forEach(ArenaSessions::sendHome);
    }

    /** The arena closes: this player goes home. */
    static void sendHome(final ServerPlayer player)
    {
        safely(player, "sortie à la fermeture de l'arène", () -> exit(player, true));
    }

    /**
     * The arena is about to be placed again: nobody stays in it, hidden admins and visitors without a game included. They
     * would fall through blocks taken away, and wake its water up before the end.
     */
    static void sendEveryoneOut(final ServerLevel level, final String arena)
    {
        // An arena that is closing sends its players home itself, one per tick; its placing waits for the last one
        if (!ArenaRuntime.closing(arena))
        {
            closeArena(level.getServer(), arena);
        }
        for (final ServerPlayer player : List.copyOf(level.players()))
        {
            safely(player, "sortie avant la pose de l'arène", () -> rescue(player));
        }
    }

    /**
     * For the event listeners: an exception out of a login, logout, stop or tick would kick the player at each login,
     * leave a ghost in the PlayerList, or stop the server; the game and the stash stay for the next try.
     */
    public static void safely(final ServerPlayer player, final String what, final Runnable action)
    {
        try
        {
            action.run();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : {} de {} impossible, sa partie et sa sauvegarde restent", what, player.getGameProfile().getName(), e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reconciliation

    /** At login: what the player's file and the stash say, settled (table of 3.5). */
    public static ArenaStashState.Action reconcile(final ServerPlayer player)
    {
        final UUID game = gameOf(player);
        final FoundStash found = findStash(player);
        final CompoundTag stash = found.stash();
        final ArenaStashState.Action action = action(player, game, found);
        if (player.isDeadOrDying() && action != ArenaStashState.Action.NOTHING && action != ArenaStashState.Action.DISCARD)
        {
            // Saved dead (a real death in the arena, then a logout or a stop): settled at the respawn, see exit
            InterregneMod.LOGGER.info("Arène : {} revient mort, réconciliation ({}) remise à sa réapparition", player.getGameProfile().getName(), action);
            return action;
        }
        switch (action)
        {
            case NOTHING ->
            {
            }
            case DISCARD ->
            {
                InterregneMod.LOGGER.info("Arène : sauvegarde {} de {} jetée, son inventaire est déjà dans son fichier", ArenaStash.stage(stash),
                  player.getGameProfile().getName());
                deleteStash(player);
            }
            case EXIT, EXIT_LOST_GAME ->
            {
                if (action == ArenaStashState.Action.EXIT_LOST_GAME)
                {
                    InterregneMod.LOGGER.error("Arène : {} a une sauvegarde validée sans numéro de partie dans une arène : sortie complète",
                      player.getGameProfile().getName());
                    // The game back on the player and on disk first: the exit marks the stash rendue, which without the
                    // game in the player's file reads as already given back after a crash
                    persisted(player).putUUID(GAME, ArenaStash.game(stash));
                    savePlayer(player);
                }
                EXITING.add(player.getUUID());
                try
                {
                    giveBack(player, stash, true);
                }
                finally
                {
                    EXITING.remove(player.getUUID());
                }
            }
            case SET_ASIDE -> setAside(player);
            case HOLD ->
            {
                // Not even sent back out of an arena: a validated stash read later must still find them there
                hold(player, "sauvegarde d'inventaire illisible (" + ArenaStash.file(player.server, player.getUUID()) + ")");
                return action;
            }
            case ORPHAN -> orphan(player, game, true);
        }
        if (!inGame(player))
        {
            if (ArenaDimensions.isArena(player.level()) && !outOfPlay(player))
            {
                sendBack(player);
            }
            else if (!ArenaDimensions.isArena(player.level()))
            {
                persisted(player).remove(RETURN);
                handOverLeftover(player);
            }
        }
        return action;
    }

    /**
     * A validated stash, no game, the player out of the arenas: renamed out of the way (kept for the admins, no longer
     * read at login nor at startup), nothing given, nothing taken.
     */
    private static void setAside(final ServerPlayer player)
    {
        final Path file = ArenaStash.file(player.server, player.getUUID());
        final Path aside = file.resolveSibling(player.getUUID() + "-" + System.currentTimeMillis() + ".a_verifier");
        try
        {
            Files.move(file, aside);
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : mise de côté de la sauvegarde de {} impossible", player.getGameProfile().getName(), e);
            hold(player, "sauvegarde validée sans partie, impossible à mettre de côté (" + e.getMessage() + ")");
            return;
        }
        InterregneMod.LOGGER.error("Arène : {} a une sauvegarde validée sans partie, hors des arènes : sans doute déjà rendue. Rien n'est rendu ni retiré, "
          + "sauvegarde mise de côté : {}", player.getGameProfile().getName(), aside);
        warnAdmins(player.server, "[Arène] Sauvegarde d'inventaire de " + player.getGameProfile().getName()
          + " validée sans partie (sans doute déjà rendue) : mise de côté sans rien rendre, à vérifier : " + aside.getFileName());
    }

    private static void deleteStash(final ServerPlayer player)
    {
        try
        {
            ArenaStash.delete(player.server, player.getUUID());
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : suppression de la sauvegarde de {} impossible", player.getGameProfile().getName(), e);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(final ServerStartedEvent event)
    {
        ARENAS.clear();
        EXITING.clear();
        RESPAWNED.clear();
        LAST_HIT.clear();
        RETURNED.clear();
        HELD.clear();
        ArenaDeath.clear();
        ArenaKillCredit.clear();
        ArenaScoring.reset();
        final int teams = ArenaTeams.removeAll(event.getServer());
        if (teams > 0)
        {
            InterregneMod.LOGGER.info("Arène : {} équipe(s) d'arène restée(s) d'un arrêt brutal retirée(s)", teams);
        }
        settleOffline(event.getServer());
    }

    /**
     * At startup, players offline: only the leftover stashes can go (giving back needs the player), the others wait
     * for their player's login.
     *
     * @return how many stashes were deleted
     */
    public static int settleOffline(final MinecraftServer server)
    {
        final Path folder = ArenaStash.folder(server);
        if (!Files.isDirectory(folder))
        {
            return 0;
        }
        int discarded = 0;
        int waiting = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.dat"))
        {
            for (final Path file : files)
            {
                final String name = file.getFileName().toString();
                final UUID player;
                try
                {
                    player = UUID.fromString(name.substring(0, name.length() - 4));
                }
                catch (final IllegalArgumentException e)
                {
                    continue;
                }
                try
                {
                    final CompoundTag stash = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                    // Where the player stands only matters for a validated stash, never settled offline
                    final ArenaStashState.Action action = ArenaStashState.reconcile(offlineGame(server, player), true, ArenaStash.game(stash),
                      ArenaStash.stage(stash), true);
                    if (ArenaStashState.settledOffline(action))
                    {
                        Files.deleteIfExists(file);
                        discarded++;
                        continue;
                    }
                }
                catch (final IOException | RuntimeException e)
                {
                    // One unreadable file must not stop the others: this one waits for its player's login
                    InterregneMod.LOGGER.error("Arène : sauvegarde {} illisible au démarrage, elle attend la connexion de son joueur", file, e);
                }
                waiting++;
            }
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : lecture des sauvegardes d'inventaire au démarrage impossible", e);
        }
        if (discarded + waiting > 0)
        {
            InterregneMod.LOGGER.info("Arène : {} sauvegarde(s) périmée(s) jetée(s), {} rendue(s) à la prochaine connexion de leur joueur", discarded, waiting);
        }
        return discarded;
    }

    /**
     * The game number in the saved file of an offline player: the one PlayerList.load will read, so level.dat for the
     * host of a solo world when it holds them.
     */
    @Nullable
    public static UUID offlineGame(final MinecraftServer server, final UUID player) throws IOException
    {
        CompoundTag saved = null;
        final Path levelFile = server.getWorldPath(LevelResource.LEVEL_DATA_FILE);
        if (isHost(server, player) && Files.exists(levelFile))
        {
            final CompoundTag data = NbtIo.readCompressed(levelFile, NbtAccounter.unlimitedHeap()).getCompound("Data");
            if (data.contains("Player", Tag.TAG_COMPOUND))
            {
                saved = data.getCompound("Player");
            }
        }
        if (saved == null)
        {
            final Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player + ".dat");
            if (!Files.exists(file))
            {
                return null;
            }
            saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        }
        final CompoundTag persisted = saved.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.hasUUID(GAME) ? persisted.getUUID(GAME) : null;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Events

    @SubscribeEvent
    public static void onLogin(final PlayerEvent.PlayerLoggedInEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            safely(player, "réconciliation à la connexion", () -> reconcile(player));
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            if (inGame(player) && ArenaDimensions.isArena(player.level()) && !ArenaDeath.isDead(player) && !player.isDeadOrDying())
            {
                safely(player, "crédit du kill à la déconnexion", () -> ArenaKillCredit.onLogout(player));
            }
            safely(player, "sortie à la déconnexion", () -> exit(player, false));
            LAST_HIT.remove(player.getUUID());
            HELD.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers()))
        {
            safely(player, "sortie à l'arrêt du serveur", () -> exit(player, false));
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(final PlayerEvent.PlayerChangedDimensionEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || EXITING.contains(player.getUUID()))
        {
            return;
        }
        if (ArenaDimensions.isArena(event.getFrom()) && inGame(player))
        {
            // Wherever they were sent, they go home: an unplanned way out must not become free transport
            InterregneMod.LOGGER.warn("Arène : {} a quitté {} sans passer par la sortie : sortie forcée", player.getGameProfile().getName(),
              event.getFrom().location());
            safely(player, "sortie forcée", () -> exit(player, true));
        }
        else if (ArenaDimensions.isArena(event.getTo()) && !inGame(player) && !outOfPlay(player))
        {
            sendBack(player);
        }
    }

    /**
     * Leaving a dimension drops the 2×2 grid and the carried item where the player stood (the player is removed from
     * the level, no longer alive for the menu): arena items, destroyed here instead, before the exit that follows.
     */
    @SubscribeEvent
    public static void onTravel(final EntityTravelToDimensionEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && ArenaDimensions.isArena(player.level()) && inGame(player)
              && !EXITING.contains(player.getUUID()))
        {
            destroyGridAndCarried(player);
        }
    }

    @SubscribeEvent
    public static void onDamage(final LivingDamageEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof LivingEntity attacker && attacker != player)
        {
            LAST_HIT.put(player.getUUID(), player.server.getTickCount());
        }
    }

    /** Highest priority: no death in an arena, before any other mod hears of it. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(final LivingDeathEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player) || !inGame(player) || !ArenaDimensions.isArena(player.level())
              || LET_DIE.remove(player.getUUID()))
        {
            return;
        }
        event.setCanceled(true);
        if (ArenaIncognito.is(player))
        {
            ArenaIncognito.backToSpawn(player);
        }
        else if (ArenaDeath.isDead(player))
        {
            refresh(player);
        }
        else
        {
            ArenaDeath.die(player, event.getSource());
        }
    }

    @SubscribeEvent
    public static void onDrops(final LivingDropsEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player && inGame(player))
        {
            event.setCanceled(true);
        }
    }

    /**
     * A real death got through: the game number survived the Clone, the exit gives the survival inventory back. At the
     * next tick: during this event the connection still points to the dead player, so a teleport would move the corpse.
     */
    @SubscribeEvent
    public static void onRespawn(final PlayerEvent.PlayerRespawnEvent event)
    {
        if (!(event.getEntity() instanceof ServerPlayer player))
        {
            return;
        }
        if (inGame(player))
        {
            InterregneMod.LOGGER.warn("Arène : {} est vraiment mort dans l'arène : sortie", player.getGameProfile().getName());
            RESPAWNED.add(player.getUUID());
        }
        else if (Files.exists(ArenaStash.file(player.server, player.getUUID())))
        {
            // A stash whose reconciliation waited for this respawn (validated, but the game number lost)
            RESPAWNED.add(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        for (final UUID uuid : List.copyOf(RESPAWNED))
        {
            RESPAWNED.remove(uuid);
            settleNow(server, uuid, "sortie à la réapparition");
        }
        for (final Map.Entry<UUID, Integer> held : List.copyOf(HELD.entrySet()))
        {
            if (held.getValue() <= server.getTickCount() && HELD.remove(held.getKey(), held.getValue()))
            {
                // Put back by hold() as a repeat, without telling anyone again, when the stash still cannot be settled
                HELD.put(held.getKey(), Integer.MAX_VALUE);
                settleNow(server, held.getKey(), "nouvel essai de sortie");
                HELD.remove(held.getKey(), Integer.MAX_VALUE);
            }
        }
    }

    private static void settleNow(final MinecraftServer server, final UUID uuid, final String what)
    {
        final ServerPlayer player = server.getPlayerList().getPlayer(uuid);
        if (player != null)
        {
            safely(player, what, () -> {
                if (inGame(player))
                {
                    exit(player, true);
                }
                else
                {
                    reconcile(player);
                }
            });
        }
    }

    /** Leftover items wait in the player's file until they are out of the arena. */
    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer owed)
        {
            ArenaStash.topUpHealth(owed);
        }
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0
              && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(LEFTOVER) && !EXITING.contains(player.getUUID()))
        {
            handOverLeftover(player);
        }
    }
}
