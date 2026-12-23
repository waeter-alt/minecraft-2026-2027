package fr.kodistan.interregne.region;

import com.minecolonies.api.colony.IColony;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.buildings.IBuilding;
import fr.kodistan.interregne.Config;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.heraldry.Heraldry;
import fr.kodistan.interregne.network.RegionActionPayload;
import fr.kodistan.interregne.war.WarAssaults;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gives every new colony its regional resource, the one the fewest colonies produce, and runs the Comptoirs.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class Regions
{
    private static final int ASSIGN_INTERVAL     = 100;
    private static final int PRODUCTION_INTERVAL = 20;

    private Regions()
    {
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        final int tick = server.getTickCount();
        if (tick % ASSIGN_INTERVAL == 0)
        {
            assignNewColonies(server);
        }
        if (tick % PRODUCTION_INTERVAL == 0 && !fr.kodistan.interregne.admin.Pause.active())
        {
            runComptoirs(server);
            ImperialMarket.get(server).restock(server.overworld().getGameTime());
        }
    }

    /**
     * A click in a Comptoir or Marché window.
     */
    public static void onAction(final RegionActionPayload payload, final IPayloadContext context)
    {
        if (!(context.player() instanceof ServerPlayer player))
        {
            return;
        }
        // Explicit routing: an unknown action is dropped instead of reaching the market
        switch (payload.action())
        {
            case RegionActionPayload.COMPTOIR_OPEN, RegionActionPayload.COMPTOIR_TAKE -> DepotRegional.onAction(payload, player);
            case RegionActionPayload.COMPTOIR_GAME_START, RegionActionPayload.COMPTOIR_CASH, RegionActionPayload.COMPTOIR_CASH_BONUS ->
              DepotCollect.onAction(payload, player);
            case RegionActionPayload.MARKET_BUY, RegionActionPayload.MARKET_SELL -> MarketBlock.onAction(payload, player);
            default ->
            {
            }
        }
    }

    /**
     * Ticks one crate takes at a Comptoir of this level.
     */
    public static int ticksPerCrate(final int level)
    {
        return secondsPerCrate(level) * 20;
    }

    public static int secondsPerCrate(final int level)
    {
        final int[] seconds = parseInts(Config.COMPTOIR_SECONDS.get(), new int[] {300, 240, 180, 120, 60});
        return Math.max(1, seconds[Math.clamp(level - 1, 0, seconds.length - 1)]);
    }

    /**
     * The reserve's cap for levels 1 to 5, from the config.
     */
    public static int[] reserveCaps()
    {
        return parseInts(Config.COMPTOIR_RESERVE.get(), new int[] {48, 60, 80, 120, 240});
    }

    /**
     * Crates a Dépôt's reserve holds at this level. The one source for the cap: production stops on it and the
     * fiche's gauge must show it, so the two never disagree.
     */
    public static int reserveCap(final int level)
    {
        return DepotReserve.cap(reserveCaps(), level);
    }

    /**
     * Couronnes to bring a Comptoir to this level (2 to 5).
     */
    public static long upgradeCost(final int targetLevel)
    {
        final int[] costs = parseInts(Config.COMPTOIR_UPGRADE_COSTS.get(), new int[] {200, 400, 800, 1600});
        return Math.max(0, costs[Math.clamp(targetLevel - 2, 0, costs.length - 1)]);
    }

    /**
     * Give a colony its region and announce it to the whole server.
     */
    public static void assign(final MinecraftServer server, final IColony colony, final Crate crate)
    {
        RegionData.get(server).setRegion(colony, crate);
        // The region's emblem goes on top of the colony flag
        Heraldry.applyRegionEmblem(colony, crate.id());
        server.getPlayerList().broadcastSystemMessage(Component.literal(colony.getName() + " devient " + crate.regionName())
                                                        .withStyle(ChatFormatting.GOLD), false);
        InterregneMod.LOGGER.info("Region: colony {} ({}) produces {}", colony.getID(), colony.getName(), crate.id());
    }

    private static void assignNewColonies(final MinecraftServer server)
    {
        final RegionData data = RegionData.get(server);
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            if (!data.hasRegion(colony))
            {
                assign(server, colony, pick(data.claims(), preferred(colony)));
            }
        }
    }

    /**
     * The least claimed resource; among ties, the one suiting the town hall's biome, else one at random.
     */
    private static Crate pick(final Map<Crate, Integer> claims, @Nullable final Crate preferred)
    {
        final int fewest = claims.values().stream().mapToInt(Integer::intValue).min().orElse(0);
        final List<Crate> candidates = new ArrayList<>();
        claims.forEach((crate, count) -> {
            if (count == fewest)
            {
                candidates.add(crate);
            }
        });
        if (preferred != null && candidates.contains(preferred))
        {
            return preferred;
        }
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    /**
     * The resource the land around the town hall suggests.
     */
    @Nullable
    private static Crate preferred(final IColony colony)
    {
        final Level level = colony.getWorld();
        if (level == null)
        {
            return null;
        }
        final IBuilding townHall = colony.getBuildingManager().getTownHall();
        final BlockPos pos = townHall != null ? townHall.getPosition() : colony.getCenter();
        final Holder<Biome> biome = level.getBiome(pos);
        if (biome.is(Tags.Biomes.IS_BADLANDS) || biome.is(Tags.Biomes.IS_CAVE) || biome.is(Tags.Biomes.IS_UNDERGROUND) || biome.is(Tags.Biomes.IS_DEEP_OCEAN))
        {
            return Crate.MINERAI;
        }
        if (biome.is(Tags.Biomes.IS_MOUNTAIN) || biome.is(Tags.Biomes.IS_STONY_SHORES) || biome.is(Tags.Biomes.IS_WINDSWEPT) || biome.is(BiomeTags.IS_HILL))
        {
            return Crate.PIERRE;
        }
        if (biome.is(Tags.Biomes.IS_RIVER) || biome.is(Tags.Biomes.IS_BEACH) || biome.is(Tags.Biomes.IS_SWAMP))
        {
            return Crate.BRIQUE;
        }
        if (biome.is(Tags.Biomes.IS_FOREST) || biome.is(Tags.Biomes.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE))
        {
            return Crate.BOIS;
        }
        if (biome.is(Tags.Biomes.IS_PLAINS) || biome.is(Tags.Biomes.IS_SAVANNA))
        {
            return Crate.BLE;
        }
        return null;
    }

    /**
     * Advance every placed Comptoir by the game time elapsed since it last ran, so an unloaded one catches up
     * (within the configured limit) when its chunk loads again.
     */
    private static void runComptoirs(final MinecraftServer server)
    {
        final RegionData data = RegionData.get(server);
        for (final IColony colony : IColonyManager.getInstance().getAllColonies())
        {
            final BuildingDepotRegional depot = DepotRegional.of(colony);
            if (depot == null || !(colony.getWorld() instanceof ServerLevel level) || !level.isLoaded(depot.getPosition()))
            {
                continue;
            }
            DepotDecor.refresh(level, depot);
            final Crate crate = data.regionOf(colony);
            if (crate == null)
            {
                continue;
            }
            final RegionData.Comptoir comptoir = data.comptoir(colony);
            if (comptoir.pos == null)
            {
                // No catch-up for the time it was not standing
                comptoir.lastTime = level.getGameTime();
            }
            comptoir.pos = depot.getPosition();
            comptoir.level = depot.getBuildingLevel();
            if (produceUnlessRuined(level, comptoir, level.getGameTime()) > 0)
            {
                final BlockPos pos = comptoir.pos;
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0.02);
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 0.9F);
            }
            data.touch();
        }
    }

    /**
     * Like the mine, a Dépôt left in ruins by an assault makes nothing until it is rebuilt: otherwise its reserve would
     * fill again after the pillage, out of reach of any later assault (the pillage only happens when the building falls).
     * The clock still moves, so the rebuilt Dépôt does not catch up on the time it lay in ruins. Returns the crates made.
     */
    public static int produceUnlessRuined(final ServerLevel level, final RegionData.Comptoir comptoir, final long now)
    {
        if (comptoir.pos != null && WarAssaults.isRuined(level, comptoir.pos))
        {
            comptoir.lastTime = now;
            return 0;
        }
        return produce(comptoir, now);
    }

    /**
     * Advances a Dépôt's production to game time {@code now}, without touching the world (the GameTests call it): the
     * crates made go to its reserve only, up to its level's cap, and production stops while the reserve is full. No
     * warehouse is looked for, so production does not depend on loaded chunks. Returns the crates made.
     */
    public static int produce(final RegionData.Comptoir comptoir, final long now)
    {
        final long maxElapsed = Math.max(PRODUCTION_INTERVAL * 2L, Config.COMPTOIR_CATCH_UP_MINUTES.get() * 1200L);
        final long elapsed = comptoir.lastTime < 0 ? 0 : Math.clamp(now - comptoir.lastTime, 0, maxElapsed);
        comptoir.lastTime = now;
        final DepotReserve.Produced produced =
          DepotReserve.produce(comptoir.stock, reserveCap(comptoir.level), comptoir.progress, elapsed, ticksPerCrate(comptoir.level));
        comptoir.stock = produced.stock();
        comptoir.progress = produced.progress();
        return produced.made();
    }

    private static int[] parseInts(final String text, final int[] fallback)
    {
        try
        {
            final String[] parts = text.split(",");
            final int[] values = new int[parts.length];
            for (int i = 0; i < parts.length; i++)
            {
                values[i] = Integer.parseInt(parts[i].trim());
            }
            return values.length == 0 ? fallback : values;
        }
        catch (final NumberFormatException e)
        {
            return fallback;
        }
    }
}
