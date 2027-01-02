package fr.kodistan.interregne.client.walls;

import com.ldtteam.structurize.items.ItemBuildTool;
import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.Geste;
import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import fr.kodistan.interregne.network.WallSyncPayload;
import fr.kodistan.interregne.walls.HerseRegles;
import fr.kodistan.interregne.walls.Herses;
import fr.kodistan.interregne.walls.WallsNetwork;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Over the crosshair, whenever a member aims at a gate of the town's wall from {@link HerseRegles#PORTEE} blocks at most: a
 * right click opens it, or shuts it. A stranger shut in reads how to get out. Under the crosshair are the tutorial's gesture
 * and, at scale 3, the spell a sword casts.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class HerseHint
{
    static final String OUVRIR = "Ouvrir la porte";
    static final String FERMER = "Fermer la porte";
    static final String SORTIR = "Sortir";
    private static final int FOND = 0xF2140E08;
    private static final int BORD = 0xFF915D1D;
    private static final int TEXTE = 0xFFF3E6C4;
    private static final int HAUTEUR = 24;
    private static final long ENTREE_MS = 160;

    private static boolean montre;
    private static long depuis;

    private HerseHint()
    {
    }

    static void render(final GuiGraphics g, final DeltaTracker delta)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final String texte = minecraft.options.hideGui || minecraft.screen != null ? null : texte(minecraft);
        if (texte == null)
        {
            montre = false;
            return;
        }
        final long now = Util.getMillis();
        if (!montre)
        {
            montre = true;
            depuis = now;
        }
        final float entree = Math.max(0.05f, Dessin.doux(Math.min(1f, (now - depuis) / (float) ENTREE_MS)));
        final int w = 6 + Dessin.SOURIS_W + 5 + minecraft.font.width(texte) + 8;
        final int x = (g.guiWidth() - w) / 2;
        final int y = place(x, w, g.guiHeight(), ZonesReservees.occupees(minecraft, g.guiWidth(), g.guiHeight()));
        g.fill(x, y, x + w, y + HAUTEUR, Dessin.alpha(BORD, entree));
        g.fill(x + 1, y + 1, x + w - 1, y + HAUTEUR - 1, Dessin.alpha(FOND | 0xFF000000, entree));
        Dessin.souris(g, x + 6, y + (HAUTEUR - Dessin.SOURIS_H) / 2, Dessin.Bouton.DROIT, 0.5f + 0.5f * Mth.sin(now / 220f));
        g.drawString(minecraft.font, texte, x + 6 + Dessin.SOURIS_W + 5, y + (HAUTEUR - 8) / 2, Dessin.alpha(TEXTE, entree), true);
    }

    /** Over the crosshair; when something is there already, under whatever is below it, unless that is the hotbar's place. */
    static int place(final int x, final int w, final int hauteur, final List<int[]> zones)
    {
        final int dessus = hauteur / 2 - 12 - HAUTEUR;
        if (zones.stream().noneMatch(each -> couvre(x, w, dessus, each)))
        {
            return dessus;
        }
        int y = hauteur / 2 + 14;
        for (final int[] each : zones)
        {
            if (couvre(x, w, y, each) && each[3] + 4 + HAUTEUR < hauteur - 50)
            {
                y = each[3] + 4;
            }
        }
        return y;
    }

    private static boolean couvre(final int x, final int w, final int y, final int[] zone)
    {
        return x < zone[2] + 4 && zone[0] - 4 < x + w && y < zone[3] + 4 && zone[1] - 4 < y + HAUTEUR;
    }

    /** Whether the crosshair is on a gate he can open or shut. */
    public static boolean visible()
    {
        return texte(Minecraft.getInstance()) != null;
    }

    /** The tutorial's gesture, or null when it would tell another right click than the gate's. */
    @Nullable
    public static Geste sansConflit(@Nullable final Geste geste)
    {
        return geste != null && geste.souris() == Geste.Souris.DROIT && texte(Minecraft.getInstance()) != null ? null : geste;
    }

    /** The gate block aimed at, by hand or from as far as {@link HerseRegles#PORTEE}, or null. */
    @Nullable
    private static BlockHitResult vise(final Minecraft minecraft, final LocalPlayer player)
    {
        BlockHitResult hit = minecraft.hitResult instanceof BlockHitResult main ? main : null;
        if (hit != null && hit.getType() == HitResult.Type.MISS && deLoin(player))
        {
            final Vec3 oeil = player.getEyePosition();
            hit = minecraft.level.clip(new ClipContext(oeil, oeil.add(player.getViewVector(1f).scale(HerseRegles.PORTEE)), ClipContext.Block.OUTLINE,
              ClipContext.Fluid.NONE, player));
        }
        return hit != null && hit.getType() == HitResult.Type.BLOCK && minecraft.level.getBlockState(hit.getBlockPos()).getBlock() instanceof AbstractBlockGate ? hit : null;
    }

    /** Past the hand's reach, the click of bread, a block or a bow stays theirs, and a parry before the gate must not open it ({@code ClicMurs.personne} rules likewise). */
    private static boolean deLoin(final LocalPlayer player)
    {
        final Item item = player.getMainHandItem().getItem();
        return player.getMainHandItem().isEmpty() || item instanceof ItemBuildTool || item instanceof DiggerItem;
    }

    /** Before anything else hears of the click: the wand's would open the catalogue. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onClic(final InputEvent.InteractionKeyMappingTriggered event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (!event.isUseItem() || minecraft.hitResult == null || minecraft.hitResult.getType() != HitResult.Type.MISS || texte(minecraft) == null)
        {
            return;
        }
        event.setCanceled(true);
        PacketDistributor.sendToServer(new WallsNetwork.HerseClicPayload(vise(minecraft, minecraft.player)));
    }

    /** What a right click does now, or null when it does nothing here for this player. */
    @Nullable
    static String texte(final Minecraft minecraft)
    {
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || player.isSpectator()
              // Sneaking with something in hand, the click is the item's
              || player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()))
        {
            return null;
        }
        final BlockHitResult hit = vise(minecraft, player);
        final WallSyncPayload mur = hit == null ? null : ClientWalls.porte(minecraft.level, hit.getBlockPos());
        if (mur == null)
        {
            return null;
        }
        final IColonyView colony = IColonyManager.getInstance().getColonyView(Integer.parseInt(mur.colony().substring(mur.colony().indexOf('|') + 1)), minecraft.level.dimension());
        final boolean membre = colony != null && colony.getPermissions().isColonyMember(player);
        if (colony == null)
        {
            return null;
        }
        // The top row always says shut (its teeth show): the foot tells
        BlockPos pied = hit.getBlockPos();
        while (minecraft.level.getBlockState(pied.below()).getBlock() instanceof AbstractBlockGate)
        {
            pied = pied.below();
        }
        final boolean ouverte = minecraft.level.getBlockState(pied).getValue(DoorBlock.OPEN) && !HerseAnimation.tombe(pied);
        if (membre)
        {
            return ouverte ? FERMER : OUVRIR;
        }
        // From afar the gate answers its members only
        return !ouverte && minecraft.hitResult.getType() == HitResult.Type.BLOCK && dedans(minecraft.level.getBlockState(pied), pied, ClientWalls.milieu(mur, pied), player) ? SORTIR : null;
    }

    /** Whether he stands on the town's side of the gate: the side the middle of the wall is on. */
    private static boolean dedans(final BlockState porte, final BlockPos pied, final BlockPos milieu, final LocalPlayer player)
    {
        final boolean selonX = porte.getValue(DoorBlock.FACING).getAxis() == Direction.Axis.Z;
        final double lui = selonX ? player.getZ() - pied.getZ() - 0.5 : player.getX() - pied.getX() - 0.5;
        final int ville = selonX ? milieu.getZ() - pied.getZ() : milieu.getX() - pied.getX();
        return lui != 0 && lui < 0 == ville < 0;
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Calque
    {
        private Calque()
        {
        }

        @SubscribeEvent
        public static void onRegisterLayers(final RegisterGuiLayersEvent event)
        {
            event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "herse_indication"), HerseHint::render);
            event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "bandeau_guerre"), fr.kodistan.interregne.client.war.BandeauGuerre::render);
            Bandeaux.attendre(fr.kodistan.interregne.client.war.BandeauGuerre::visible);
            Herses.clientPorte = pos -> {
                final Minecraft minecraft = Minecraft.getInstance();
                return minecraft.level != null && ClientWalls.porte(minecraft.level, pos) != null;
            };
        }
    }
}
