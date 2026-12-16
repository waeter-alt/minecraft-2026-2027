package fr.kodistan.interregne.arena;

import fr.kodistan.interregne.InterregneMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a player had on them when entering an arena, kept in world/interregne/arene/&lt;uuid&gt;.dat until it is given
 * back (mod/docs/mode-pvp.md, 3.5). Written atomically: a temporary file, then a rename, so a crash leaves the old file
 * or the new one, never half of one.
 */
public final class ArenaStash
{
    private static final String GAME = "Partie";
    private static final String STAGE = "Etat";
    private static final String COLONY = "Colonie";
    private static final String ARENA = "Arene";
    private static final String INVENTORY = "Inventaire";
    private static final String GRID = "Grille";
    private static final String CARRIED = "Curseur";
    private static final String ACCESSORIES = "Accessoires";
    private static final String CURIOS = "Curios";
    private static final String DEPARTURE = "Depart";

    private ArenaStash()
    {
    }

    public static Path folder(final MinecraftServer server)
    {
        return server.getWorldPath(LevelResource.ROOT).resolve("interregne").resolve("arene");
    }

    public static Path file(final MinecraftServer server, final UUID player)
    {
        return folder(server).resolve(player + ".dat");
    }

    public static void write(final MinecraftServer server, final UUID player, final CompoundTag stash) throws IOException
    {
        final Path target = file(server, player);
        Files.createDirectories(target.getParent());
        final Path temporary = target.resolveSibling(player + ".dat.tmp");
        NbtIo.writeCompressed(stash, temporary);
        try
        {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
        catch (final AtomicMoveNotSupportedException e)
        {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The stash of this player, null when there is none. */
    @Nullable
    public static CompoundTag read(final MinecraftServer server, final UUID player) throws IOException
    {
        final Path file = file(server, player);
        return Files.exists(file) ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()) : null;
    }

    /**
     * Whether this player has a stash file. notExists rather than exists: a file whose existence cannot be checked
     * (held by another program, access denied) counts as there, never as gone.
     */
    public static boolean onDisk(final MinecraftServer server, final UUID player)
    {
        return !Files.notExists(file(server, player));
    }

    /**
     * One step of emptying or giving back that must not stop the others: an exception there (another mod's listener,
     * the Accessories reflection) would otherwise come back identically at each try and never let the survival
     * inventory be given back.
     */
    static void bestEffort(final ServerPlayer player, final String step, final Runnable action)
    {
        try
        {
            action.run();
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : étape « {} » impossible pour {}, on continue", step, player.getGameProfile().getName(), e);
        }
    }

    public static void delete(final MinecraftServer server, final UUID player) throws IOException
    {
        Files.deleteIfExists(file(server, player));
    }

    @Nullable
    public static UUID game(@Nullable final CompoundTag stash)
    {
        return stash != null && stash.hasUUID(GAME) ? stash.getUUID(GAME) : null;
    }

    @Nullable
    public static ArenaStashState.Stage stage(@Nullable final CompoundTag stash)
    {
        return stash == null ? null : ArenaStashState.Stage.of(stash.getString(STAGE));
    }

    public static void setStage(final CompoundTag stash, final ArenaStashState.Stage stage)
    {
        stash.putString(STAGE, stage.key());
    }

    public static String arena(final CompoundTag stash)
    {
        return stash.getString(ARENA);
    }

    /** The colony id read at the entry, -1 for none. */
    public static int colony(final CompoundTag stash)
    {
        return stash.contains(COLONY) ? stash.getInt(COLONY) : -1;
    }

    /**
     * Everything the player has, read before anything is emptied. The 2×2 grid and the carried item were taken out by
     * the caller before the screen closed: closing it would put them in the inventory, or on the ground when it is full.
     */
    public static CompoundTag capture(final ServerPlayer player, final UUID game, final String arena, final int colony, final List<ItemStack> grid,
      final ItemStack carried)
    {
        return capture(player, game, arena, colony, grid, carried, null);
    }

    /**
     * The same, with where the player goes back at the exit ({@code departure}, written by {@link #position}): the
     * portal of the hall gives a point in front of it, never the portal block the player walked into. Null: where the
     * player stands.
     */
    public static CompoundTag capture(final ServerPlayer player, final UUID game, final String arena, final int colony, final List<ItemStack> grid,
      final ItemStack carried, @Nullable final CompoundTag departure)
    {
        final CompoundTag stash = new CompoundTag();
        stash.putUUID(GAME, game);
        setStage(stash, ArenaStashState.Stage.EN_ATTENTE);
        stash.putString(ARENA, arena);
        stash.putInt(COLONY, colony);
        stash.put(INVENTORY, slots(player, player.getInventory()));
        final ListTag gridTag = new ListTag();
        for (final ItemStack stack : grid)
        {
            if (!stack.isEmpty())
            {
                gridTag.add(stack.save(player.registryAccess()));
            }
        }
        stash.put(GRID, gridTag);
        if (!carried.isEmpty())
        {
            stash.put(CARRIED, carried.save(player.registryAccess()));
        }
        stash.put(ACCESSORIES, ArenaAccessories.save(player));
        stash.put(CURIOS, ArenaCurios.save(player));
        stash.putInt("Niveau", player.experienceLevel);
        stash.putFloat("Progression", player.experienceProgress);
        stash.putInt("TotalXp", player.totalExperience);
        final ListTag effects = new ListTag();
        for (final MobEffectInstance effect : player.getActiveEffects())
        {
            effects.add(effect.save());
        }
        stash.put("Effets", effects);
        stash.putFloat("Vie", player.getHealth());
        stash.putInt("Faim", player.getFoodData().getFoodLevel());
        stash.putFloat("Saturation", player.getFoodData().getSaturationLevel());
        stash.putFloat("Epuisement", player.getFoodData().getExhaustionLevel());
        stash.putString("Mode", player.gameMode.getGameModeForPlayer().getName());
        if (player.getTeam() != null)
        {
            stash.putString("Equipe", player.getTeam().getName());
        }
        stash.put(DEPARTURE, departure == null ? position(player) : departure.copy());
        return stash;
    }

    private static ListTag slots(final ServerPlayer player, final Container container)
    {
        final ListTag list = new ListTag();
        for (int slot = 0; slot < container.getContainerSize(); slot++)
        {
            final ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty())
            {
                final CompoundTag entry = new CompoundTag();
                entry.putInt("Slot", slot);
                entry.put("Item", stack.save(player.registryAccess()));
                list.add(entry);
            }
        }
        return list;
    }

    /** Where, which way and in which dimension a player stands. */
    public static CompoundTag position(final ServerPlayer player)
    {
        return position(player.level().dimension(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
    }

    /** A position as {@link #teleport} reads it. */
    public static CompoundTag position(final ResourceKey<Level> dimension, final double x, final double y, final double z, final float yaw,
      final float pitch)
    {
        final CompoundTag tag = new CompoundTag();
        tag.putString("Dimension", dimension.location().toString());
        tag.putDouble("X", x);
        tag.putDouble("Y", y);
        tag.putDouble("Z", z);
        tag.putFloat("Yaw", yaw);
        tag.putFloat("Pitch", pitch);
        return tag;
    }

    public static CompoundTag departure(final CompoundTag stash)
    {
        return stash.getCompound(DEPARTURE);
    }

    /** Sends the player to a position written by {@link #position}; false when its dimension is gone. */
    public static boolean teleport(final ServerPlayer player, final CompoundTag position)
    {
        final ResourceKey<Level> dimension = dimension(position);
        final ServerLevel level = dimension == null ? null : player.server.getLevel(dimension);
        if (level == null)
        {
            return false;
        }
        player.teleportTo(level, position.getDouble("X"), position.getDouble("Y"), position.getDouble("Z"), position.getFloat("Yaw"),
          position.getFloat("Pitch"));
        return true;
    }

    /**
     * Gives everything back, slot for slot, on a player emptied of the arena gear.
     *
     * @return what found no room (grid, carried item, an accessory whose slot is gone), for the caller to hand over
     *   once the player is out of the arena
     */
    public static List<ItemStack> restore(final ServerPlayer player, final CompoundTag stash)
    {
        final List<ItemStack> leftover = new ArrayList<>();
        final Inventory inventory = player.getInventory();
        final ListTag slots = stash.getList(INVENTORY, Tag.TAG_COMPOUND);
        for (int i = 0; i < slots.size(); i++)
        {
            final CompoundTag entry = slots.getCompound(i);
            final ItemStack stack = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("Item"));
            final int slot = entry.getInt("Slot");
            if (stack.isEmpty())
            {
                continue;
            }
            if (slot >= 0 && slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty())
            {
                inventory.setItem(slot, stack);
            }
            else
            {
                leftover.add(stack);
            }
        }
        final ListTag accessories = stash.getList(ACCESSORIES, Tag.TAG_COMPOUND);
        try
        {
            leftover.addAll(ArenaAccessories.restore(player, accessories));
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : emplacements Accessories de {} illisibles, ses accessoires vont dans l'inventaire", player.getGameProfile().getName(), e);
            for (int i = 0; i < accessories.size(); i++)
            {
                leftover.add(ItemStack.parseOptional(player.registryAccess(), accessories.getCompound(i).getCompound("Item")));
            }
        }
        final ListTag curios = stash.getList(CURIOS, Tag.TAG_COMPOUND);
        try
        {
            leftover.addAll(ArenaCurios.restore(player, curios));
        }
        catch (final RuntimeException e)
        {
            InterregneMod.LOGGER.error("Arène : emplacements Curios de {} illisibles, ses curios vont dans l'inventaire", player.getGameProfile().getName(), e);
            for (int i = 0; i < curios.size(); i++)
            {
                leftover.add(ItemStack.parseOptional(player.registryAccess(), curios.getCompound(i).getCompound("Item")));
            }
        }
        final List<ItemStack> loose = new ArrayList<>();
        final ListTag grid = stash.getList(GRID, Tag.TAG_COMPOUND);
        for (int i = 0; i < grid.size(); i++)
        {
            loose.add(ItemStack.parseOptional(player.registryAccess(), grid.getCompound(i)));
        }
        if (stash.contains(CARRIED, Tag.TAG_COMPOUND))
        {
            loose.add(ItemStack.parseOptional(player.registryAccess(), stash.getCompound(CARRIED)));
        }
        leftover.addAll(loose);
        final List<ItemStack> noRoom = new ArrayList<>();
        for (final ItemStack stack : leftover)
        {
            if (!stack.isEmpty() && !inventory.add(stack))
            {
                noRoom.add(stack);
            }
        }

        bestEffort(player, "effets rendus", () -> {
            player.removeAllEffects();
            final ListTag effects = stash.getList("Effets", Tag.TAG_COMPOUND);
            for (int i = 0; i < effects.size(); i++)
            {
                final MobEffectInstance effect = MobEffectInstance.load(effects.getCompound(i));
                if (effect != null)
                {
                    player.addEffect(effect);
                }
            }
        });
        player.setExperienceLevels(stash.getInt("Niveau"));
        player.experienceProgress = stash.getFloat("Progression");
        player.totalExperience = stash.getInt("TotalXp");
        final float health = Math.max(1, stash.getFloat("Vie"));
        player.setHealth(Math.min(player.getMaxHealth(), health));
        if (health > player.getHealth())
        {
            HEALTH_OWED.put(player.getUUID(), new Owed(health, player.server.getTickCount() + HEALTH_WAIT_TICKS, player.getHealth()));
        }
        player.getFoodData().setFoodLevel(stash.getInt("Faim"));
        player.getFoodData().setSaturation(stash.getFloat("Saturation"));
        player.getFoodData().setExhaustion(stash.getFloat("Epuisement"));
        bestEffort(player, "mode de jeu rendu", () -> player.setGameMode(GameType.byName(stash.getString("Mode"), player.server.getDefaultGameType())));
        bestEffort(player, "équipe rendue", () -> restoreTeam(player, stash.contains("Equipe") ? stash.getString("Equipe") : null));
        return noRoom;
    }

    /**
     * The life given back above the maximum of the moment: armour and curios given back raise the maximum only when
     * their modifiers are applied, at the player's next ticks. Topped up then, for a few ticks only, and never after a
     * loss of life (a hit taken in between is not healed back).
     */
    private static final Map<UUID, Owed> HEALTH_OWED = new ConcurrentHashMap<>();
    private static final int HEALTH_WAIT_TICKS = 10;

    private record Owed(float health, int until, float last) {}

    /** Called each tick of a player: tops their life up to what was given back, once the maximum allows it. */
    static void topUpHealth(final ServerPlayer player)
    {
        final Owed owed = HEALTH_OWED.get(player.getUUID());
        if (owed == null)
        {
            return;
        }
        if (player.server.getTickCount() > owed.until() || player.isDeadOrDying() || player.getHealth() < owed.last())
        {
            HEALTH_OWED.remove(player.getUUID());
            return;
        }
        if (player.getMaxHealth() > player.getHealth())
        {
            player.setHealth(Math.min(player.getMaxHealth(), owed.health()));
        }
        if (player.getHealth() >= owed.health())
        {
            HEALTH_OWED.remove(player.getUUID());
        }
        else
        {
            HEALTH_OWED.put(player.getUUID(), new Owed(owed.health(), owed.until(), player.getHealth()));
        }
    }

    private static void restoreTeam(final ServerPlayer player, @Nullable final String saved)
    {
        final Scoreboard scoreboard = player.server.getScoreboard();
        final PlayerTeam current = scoreboard.getPlayersTeam(player.getScoreboardName());
        final PlayerTeam wanted = saved == null ? null : scoreboard.getPlayerTeam(saved);
        if (current == wanted)
        {
            return;
        }
        if (wanted == null)
        {
            scoreboard.removePlayerFromTeam(player.getScoreboardName());
        }
        else
        {
            scoreboard.addPlayerToTeam(player.getScoreboardName(), wanted);
        }
    }

    /** The dimension of a position written by {@link #position}, null when unreadable. */
    @Nullable
    public static ResourceKey<Level> dimension(final CompoundTag position)
    {
        final ResourceLocation location = ResourceLocation.tryParse(position.getString("Dimension"));
        return location == null ? null : ResourceKey.create(Registries.DIMENSION, location);
    }
}
