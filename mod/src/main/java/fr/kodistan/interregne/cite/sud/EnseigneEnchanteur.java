package fr.kodistan.interregne.cite.sud;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.CitePlan;
import fr.kodistan.interregne.cite.build.Devanture;
import fr.kodistan.interregne.cite.build.Geant;
import fr.kodistan.interregne.cite.build.WorldCanvas;
import fr.kodistan.interregne.cite.kit.GeantPleinBlock;
import fr.kodistan.interregne.cite.palais.GardesPalais;
import fr.kodistan.interregne.music.CityZone;
import fr.kodistan.interregne.politics.Empire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The enchanter's parchment sign in place of the giant book (Duncan, 2026-12-12: « parchemin roulé en haut et en bas ;
 * plus de livre »), in a city world that already exists.
 * <p>
 * Duncan's city world is locked against generation (CiteLock), so the swap is made where the world stands: the shop's
 * front sign ({@code devanture_enchanteur}) is looked for in its column from the fountain, the book hangs two blocks above
 * it, and the parchment takes the same anchor. Only the book's own blocks are removed. A world without the book (already
 * swapped, or the book taken away by hand) is left alone, so the swap happens once.
 */
@EventBusSubscriber(modid = InterregneMod.MODID)
public final class EnseigneEnchanteur
{
    public static final String ID = "enseigne_enchanteur";
    static final String LIVRE = "livre_geant";
    /** The front sign's column from the fountain, in every world made from this plan (Cite_test_80, Couronne_vacante). */
    static final int DX = 97;
    static final int DZ = 40;
    /** The book's and the parchment's anchor above the front sign (Enchanteur.front: yg + 6, then yg + 8). */
    static final int AU_DESSUS = 2;
    private static final int PERIODE = 100;

    private static boolean fait;

    private EnseigneEnchanteur()
    {
    }

    @SubscribeEvent
    public static void onServerStopped(final ServerStoppedEvent event)
    {
        fait = false;
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event)
    {
        final MinecraftServer server = event.getServer();
        if (fait || server.getTickCount() % PERIODE != 13)
        {
            return;
        }
        final CityZone zone = Empire.get(server).cityZone();
        if (zone == null || zone.walls().isEmpty())
        {
            return;
        }
        fait = true;
        final double[] fontaine = GardesPalais.fontaine(CitePlan.load(), zone);
        final ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(zone.dimension())));
        if (fontaine == null || level == null)
        {
            return;
        }
        remplacer(level, (int) Math.round(fontaine[0]) + DX, (int) Math.round(fontaine[1]) + DZ);
    }

    /** Swaps the book for the parchment over the front sign found in column (x, z); false when there is nothing to swap. */
    static boolean remplacer(final ServerLevel level, final int x, final int z)
    {
        final Block devanture = bloc("devanture_enchanteur");
        final Block livre = bloc(LIVRE);
        final Block plein = bloc(GeantPleinBlock.ID);
        if (devanture == null || livre == null || plein == null || bloc(ID) == null)
        {
            return false;
        }
        level.getChunk(x >> 4, z >> 4);
        final BlockPos enseigne = chercher(level, x, z, devanture);
        if (enseigne == null)
        {
            return false;
        }
        final Direction out = Devanture.facingOf(level.getBlockState(enseigne));
        final BlockPos accroche = enseigne.above(AU_DESSUS);
        // The anchor itself may be the book's filler (geant_plein): the book is there when one of its tiles is
        final Geant.Pose pose = Geant.pose(Geant.piece(LIVRE), accroche, out);
        if (pose.cellules().stream().noneMatch(m -> level.getBlockState(pose.monde(m)).is(livre)))
        {
            return false;
        }
        int retires = 0;
        for (final BlockPos m : pose.cellules())
        {
            final BlockPos w = pose.monde(m);
            final BlockState s = level.getBlockState(w);
            if (s.is(livre) || s.is(plein))
            {
                level.setBlock(w, Blocks.AIR.defaultBlockState(), WorldCanvas.FLAGS);
                retires++;
            }
        }
        Geant.put(new WorldCanvas(level, 0, 0, 0), ID, accroche.getX(), accroche.getY(), accroche.getZ(), out);
        InterregneMod.LOGGER.info("Cité : le parchemin de l'enchanteur remplace le livre géant en {} ({} blocs du livre retirés)", accroche, retires);
        return true;
    }

    @Nullable
    private static BlockPos chercher(final ServerLevel level, final int x, final int z, final Block devanture)
    {
        final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = level.getMaxBuildHeight() - 1; y >= level.getMinBuildHeight(); y--)
        {
            if (level.getBlockState(p.set(x, y, z)).is(devanture))
            {
                return p.immutable();
            }
        }
        return null;
    }

    @Nullable
    private static Block bloc(final String id)
    {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, id)).orElse(null);
    }
}
