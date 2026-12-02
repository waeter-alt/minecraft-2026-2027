package fr.kodistan.interregne.arena;

import com.minecolonies.api.colony.IColony;
import com.mojang.authlib.GameProfile;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.war.WarAssaults;
import fr.kodistan.interregne.war.WarMarches;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Unbreakable;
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
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Entering and leaving an arena without ever losing or duplicating an item (mod/docs/mode-pvp.md, 3.5). The player's
 * file is the truth: the game number lives in its PlayerPersisted tag (the only one NeoForge copies on a real death),
 * and the stash ({@link ArenaStash}) carries a stage that says how far an entry or an exit got, for the reconciliation
 * at login and at startup ({@link ArenaStashState}).
 * <p>
 * Death in an arena never happens: it is cancelled and the player put back at a spawn point (the full death state and
 * the choice of spawn come with T3).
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
    /** Players back from a real death in the arena, whose exit waits for the next tick. */
    private static final Set<UUID> RESPAWNED = ConcurrentHashMap.newKeySet();
    /** GameTests: players whose death goes through, to test a real death that got past the cancelling. */
    private static final Set<UUID> LET_DIE = ConcurrentHashMap.newKeySet();
    /** GameTests: the step where a player's next entry breaks down. */
    private static final Map<UUID, EntryStep> BREAK_AT = new ConcurrentHashMap<>();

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

    private static CompoundTag persisted(final Player player)
    {
        final CompoundTag data = player.getPersistentData();
        if (!data.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
        {
            data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return data.getCompound(Player.PERSISTED_NBT_TAG);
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
        final Integer tick = LAST_HIT.get(player.getUUID());
        return tick != null && player.server.getTickCount() - tick < Config.ARENA_COMBAT_LOCK_SECONDS.get() * 20;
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
        final MinecraftServer server = player.server;
        if (inGame(player))
        {
            return "Tu es déjà dans l'arène.";
        }
        final String open = ArenaRuntime.open();
        final ArenaDefinition arena = open == null ? null : Arenas.get(open);
        final ServerLevel level = arena == null ? null : ArenaImporter.level(server, arena);
        if (level == null || arena.spawns().isEmpty())
        {
            return "Aucune arène n'est ouverte en ce moment.";
        }
        if (player.isDeadOrDying())
        {
            return "Impossible : tu es mort.";
        }
        if (outOfPlay(player))
        {
            return "Impossible en mode créatif ou spectateur.";
        }
        if (ArenaDimensions.isArena(player.level()))
        {
            return "Tu es déjà dans une arène.";
        }
        if (!ArenaAccessories.usable())
        {
            return "Arène indisponible : les emplacements d'Accessories ne peuvent pas être mis à l'abri (voir le journal du serveur).";
        }
        final IColony colony = ArenaCamps.resolve(player);
        if (colony != null && atWar(colony.getID()))
        {
            return "Impossible pendant un assaut ou une marche de guerre de ta colonie.";
        }
        if (recentlyHit(player))
        {
            return "Tu as été frappé il y a moins de " + Config.ARENA_COMBAT_LOCK_SECONDS.get() + " s : attends un peu.";
        }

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
            stash = ArenaStash.capture(player, game, arena.id(), colonyId, grid, carried);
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
            ArenaCamps.start(player.getUUID(), colonyId);
            player.setGameMode(GameType.ADVENTURE);
            final ArenaDefinition.Placement spawn = arena.spawns().get(player.getRandom().nextInt(arena.spawns().size()));
            player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
            giveBaseKit(player);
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
            try
            {
                exit(player, true);
            }
            catch (final RuntimeException again)
            {
                InterregneMod.LOGGER.error("Arène : rendu impossible après l'entrée interrompue de {}, sa sauvegarde reste pour /arene quitter",
                  player.getGameProfile().getName(), again);
                return "Entrée interrompue par une erreur : ton inventaire est à l'abri, tape /arene quitter pour le récupérer.";
            }
            return "Entrée annulée par une erreur : tout t'a été rendu.";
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
        InterregneMod.LOGGER.info("Arène : {} entre dans {} (partie {})", player.getGameProfile().getName(), arena.name(), game);
        player.sendSystemMessage(Component.literal("⚔ " + arena.name() + " : ton inventaire est à l'abri jusqu'à ta sortie (/arene quitter).")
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
    private static void refresh(final ServerPlayer player)
    {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        player.getFoodData().setExhaustion(0);
        player.clearFire();
        player.fallDistance = 0;
        player.setDeltaMovement(Vec3.ZERO);
    }

    /** The base kit, until the kits come as data (T7). */
    static void giveBaseKit(final ServerPlayer player)
    {
        player.getInventory().setItem(0, unbreakable(new ItemStack(Items.IRON_SWORD)));
        player.getInventory().setItem(1, unbreakable(new ItemStack(Items.BOW)));
        player.getInventory().setItem(2, new ItemStack(Items.BREAD, 4));
        player.getInventory().setItem(9, new ItemStack(Items.ARROW, 16));
        player.setItemSlot(EquipmentSlot.HEAD, unbreakable(new ItemStack(Items.LEATHER_HELMET)));
        player.setItemSlot(EquipmentSlot.CHEST, unbreakable(new ItemStack(Items.LEATHER_CHESTPLATE)));
        player.setItemSlot(EquipmentSlot.LEGS, unbreakable(new ItemStack(Items.LEATHER_LEGGINGS)));
        player.setItemSlot(EquipmentSlot.FEET, unbreakable(new ItemStack(Items.LEATHER_BOOTS)));
    }

    private static ItemStack unbreakable(final ItemStack stack)
    {
        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        return stack;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Exit

    /**
     * Takes the player out of their game and gives everything back.
     *
     * @param home whether they are sent back where they entered; not on a logout nor on a server stop (no dimension
     *             change on a player being removed): they go home at their next login
     * @return false when there was no game to leave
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
            final CompoundTag stash = readStash(player);
            if (ArenaStashState.reconcile(game, ArenaStash.game(stash), ArenaStash.stage(stash)) == ArenaStashState.Action.ORPHAN)
            {
                orphan(player, game, home);
            }
            else
            {
                giveBack(player, stash, home);
            }
            return true;
        }
        finally
        {
            EXITING.remove(player.getUUID());
        }
    }

    @Nullable
    private static CompoundTag readStash(final ServerPlayer player)
    {
        try
        {
            return ArenaStash.read(player.server, player.getUUID());
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : sauvegarde de {} illisible", player.getGameProfile().getName(), e);
            return null;
        }
    }

    /**
     * Destroys whatever belongs to the arena: grid, carried item, inventory, accessories, effects, the arena's
     * attribute modifiers. The grid and the carried item go first: closing the screen would put them in the survival
     * inventory about to be given back.
     */
    private static void stripArenaGear(final ServerPlayer player)
    {
        destroyGridAndCarried(player);
        player.closeContainer();
        player.getInventory().clearContent();
        ArenaAccessories.clear(player);
        player.removeAllEffects();
        removeArenaModifiers(player);
    }

    private static void destroyGridAndCarried(final ServerPlayer player)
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
    private static void removeArenaModifiers(final ServerPlayer player)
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

    private static void giveBack(final ServerPlayer player, @Nullable final CompoundTag stash, final boolean home)
    {
        final MinecraftServer server = player.server;
        if (stash == null)
        {
            throw new IllegalStateException("sortie sans sauvegarde");
        }
        stripArenaGear(player);
        final List<ItemStack> noRoom = ArenaStash.restore(player, stash);
        ArenaStash.setStage(stash, ArenaStashState.Stage.RENDUE);
        try
        {
            ArenaStash.write(server, player.getUUID(), stash);
        }
        catch (final IOException e)
        {
            // Still at validee: a crash before the save below gives everything back again on a player emptied first
            InterregneMod.LOGGER.error("Arène : passage à « rendue » de la sauvegarde de {} impossible", player.getGameProfile().getName(), e);
        }
        final CompoundTag persisted = persisted(player);
        persisted.remove(GAME);
        keepLeftover(player, noRoom);
        ARENAS.remove(player.getUUID());
        ArenaCamps.end(player.getUUID());
        savePlayer(player);
        try
        {
            ArenaStash.delete(server, player.getUUID());
        }
        catch (final IOException e)
        {
            InterregneMod.LOGGER.error("Arène : suppression de la sauvegarde de {} impossible (elle sera jetée à sa prochaine connexion)",
              player.getGameProfile().getName(), e);
        }
        if (home)
        {
            goHome(player, ArenaStash.departure(stash));
        }
        InterregneMod.LOGGER.info("Arène : {} sort, inventaire rendu", player.getGameProfile().getName());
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
        ArenaCamps.end(player.getUUID());
        savePlayer(player);
        final Component warning = Component.literal("[Arène] " + player.getGameProfile().getName()
          + " avait une partie sans sauvegarde d'inventaire : rien n'a pu lui être rendu (voir le journal du serveur).").withStyle(ChatFormatting.RED);
        for (final ServerPlayer admin : server.getPlayerList().getPlayers())
        {
            if (admin.hasPermissions(2))
            {
                admin.sendSystemMessage(warning);
            }
        }
        final CompoundTag back = persisted(player).getCompound(RETURN);
        if (home && !back.isEmpty())
        {
            goHome(player, back);
        }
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
        handOverLeftover(player);
    }

    /** Everyone in this arena goes home: the arena closes. */
    public static void closeArena(final MinecraftServer server, final String arena)
    {
        for (final ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers()))
        {
            if (arena.equals(ARENAS.get(player.getUUID())))
            {
                exit(player, true);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Reconciliation

    /** At login: what the player's file and the stash say, settled (table of 3.5). */
    public static ArenaStashState.Action reconcile(final ServerPlayer player)
    {
        final UUID game = gameOf(player);
        final CompoundTag stash = readStash(player);
        final ArenaStashState.Action action = ArenaStashState.reconcile(game, ArenaStash.game(stash), ArenaStash.stage(stash));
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
                    InterregneMod.LOGGER.error("Arène : {} a une sauvegarde validée sans numéro de partie : sortie complète", player.getGameProfile().getName());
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
                final CompoundTag stash = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                final ArenaStashState.Action action = ArenaStashState.reconcile(offlineGame(server, player), ArenaStash.game(stash), ArenaStash.stage(stash));
                if (ArenaStashState.settledOffline(action))
                {
                    Files.deleteIfExists(file);
                    discarded++;
                }
                else
                {
                    waiting++;
                }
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
            reconcile(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(final PlayerEvent.PlayerLoggedOutEvent event)
    {
        if (event.getEntity() instanceof ServerPlayer player)
        {
            exit(player, false);
            LAST_HIT.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(final ServerStoppingEvent event)
    {
        for (final ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers()))
        {
            exit(player, false);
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
            exit(player, true);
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
        respawn(player);
    }

    /** Back on a spawn point with the base kit (the death state, the countdown and the choice of spawn come with T3). */
    private static void respawn(final ServerPlayer player)
    {
        final ArenaDefinition arena = Arenas.get(ARENAS.getOrDefault(player.getUUID(), ""));
        final ServerLevel level = arena == null ? null : ArenaImporter.level(player.server, arena);
        player.getInventory().clearContent();
        player.removeAllEffects();
        removeArenaModifiers(player);
        refresh(player);
        giveBaseKit(player);
        if (level != null && !arena.spawns().isEmpty())
        {
            final ArenaDefinition.Placement spawn = arena.spawns().getFirst();
            player.teleportTo(level, spawn.pos().getX() + 0.5, spawn.pos().getY(), spawn.pos().getZ() + 0.5, spawn.angle(), 0);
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
        if (RESPAWNED.isEmpty())
        {
            return;
        }
        for (final UUID uuid : List.copyOf(RESPAWNED))
        {
            RESPAWNED.remove(uuid);
            final ServerPlayer player = event.getServer().getPlayerList().getPlayer(uuid);
            if (player != null && inGame(player))
            {
                exit(player, true);
            }
            else if (player != null)
            {
                reconcile(player);
            }
        }
    }

    /** Leftover items wait in the player's file until they are out of the arena. */
    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event)
    {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0
              && player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).contains(LEFTOVER) && !EXITING.contains(player.getUUID()))
        {
            handOverLeftover(player);
        }
    }
}
