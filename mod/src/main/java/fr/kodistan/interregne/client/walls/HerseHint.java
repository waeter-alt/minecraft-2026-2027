package fr.kodistan.interregne.client.walls;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.tutorial.Bandeaux;
import fr.kodistan.interregne.client.tutorial.Dessin;
import fr.kodistan.interregne.client.tutorial.GesteHud;
import fr.kodistan.interregne.client.tutorial.ZonesReservees;
import fr.kodistan.interregne.network.WallSyncPayload;
import fr.kodistan.interregne.walls.Herses;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Under the crosshair, whenever a member aims at a gate of the town's wall within reach: a right click opens it, or shuts
 * it. A stranger shut in reads how to get out. Always, not only during the tutorial; it leaves the place to the tutorial's own gesture.
 */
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
        // The way out is told under the tutorial's gesture rather than not at all
        if (texte == null || !texte.equals(SORTIR) && !GesteHud.affiche().equals("aucun"))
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
        int y = g.guiHeight() / 2 + 14;
        for (final int[] each : ZonesReservees.occupees(minecraft, g.guiWidth(), g.guiHeight()))
        {
            // Under whatever is there already, unless that is the hotbar's place
            if (x < each[2] + 4 && each[0] - 4 < x + w && y < each[3] + 4 && each[1] - 4 < y + HAUTEUR && each[3] + 4 + HAUTEUR < g.guiHeight() - 50)
            {
                y = each[3] + 4;
            }
        }
        g.fill(x, y, x + w, y + HAUTEUR, Dessin.alpha(BORD, entree));
        g.fill(x + 1, y + 1, x + w - 1, y + HAUTEUR - 1, Dessin.alpha(FOND | 0xFF000000, entree));
        Dessin.souris(g, x + 6, y + (HAUTEUR - Dessin.SOURIS_H) / 2, Dessin.Bouton.DROIT, 0.5f + 0.5f * Mth.sin(now / 220f));
        g.drawString(minecraft.font, texte, x + 6 + Dessin.SOURIS_W + 5, y + (HAUTEUR - 8) / 2, Dessin.alpha(TEXTE, entree), true);
    }

    /** What a right click does now, or null when it does nothing here for this player. */
    @Nullable
    static String texte(final Minecraft minecraft)
    {
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || player.isSpectator() || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
              || !(minecraft.level.getBlockState(hit.getBlockPos()).getBlock() instanceof AbstractBlockGate)
              // Sneaking with something in hand, the click is the item's
              || player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()))
        {
            return null;
        }
        final WallSyncPayload mur = ClientWalls.porte(minecraft.level, hit.getBlockPos());
        if (mur == null)
        {
            return null;
        }
        final IColonyView colony = IColonyManager.getInstance().getColonyView(Integer.parseInt(mur.colony().substring(mur.colony().indexOf('|') + 1)), minecraft.level.dimension());
        final boolean membre = colony != null && colony.getPermissions().isColonyMember(player);
        if (colony == null || membre && mur.building())
        {
            return null;
        }
        // The top row always says shut (its teeth show): the foot tells
        BlockPos pied = hit.getBlockPos();
        while (minecraft.level.getBlockState(pied.below()).getBlock() instanceof AbstractBlockGate)
        {
            pied = pied.below();
        }
        final boolean ouverte = minecraft.level.getBlockState(pied).getValue(DoorBlock.OPEN) && !tombe(mur, pied);
        if (membre)
        {
            return ouverte ? FERMER : OUVRIR;
        }
        return !ouverte && dedans(minecraft.level.getBlockState(pied), pied, colony.getCenter(), player) ? SORTIR : null;
    }

    /** Whether he stands on the town's side of the gate. */
    private static boolean dedans(final BlockState porte, final BlockPos pied, final BlockPos centre, final LocalPlayer player)
    {
        final boolean selonX = porte.getValue(DoorBlock.FACING).getAxis() == Direction.Axis.Z;
        final double lui = selonX ? player.getZ() - pied.getZ() - 0.5 : player.getX() - pied.getX() - 0.5;
        final int ville = selonX ? centre.getZ() - pied.getZ() : centre.getX() - pied.getX();
        return lui != 0 && lui < 0 == ville < 0;
    }

    /** The panel is known by its middle column; the one aimed at may be beside it. */
    private static boolean tombe(final WallSyncPayload mur, final BlockPos pied)
    {
        final List<Integer> portes = mur.gates();
        for (int i = 0; i + 1 < portes.size(); i += 2)
        {
            if (Math.abs(portes.get(i) - pied.getX()) <= 1 && Math.abs(portes.get(i + 1) - pied.getZ()) <= 1
                  && HerseAnimation.tombe(new BlockPos(portes.get(i), pied.getY(), portes.get(i + 1))))
            {
                return true;
            }
        }
        return false;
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
            event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "herse_bandeau"), HerseBandeau::render);
            Bandeaux.attendre(HerseBandeau::visible);
            Herses.clientPorte = pos -> {
                final Minecraft minecraft = Minecraft.getInstance();
                return minecraft.level != null && ClientWalls.porte(minecraft.level, pos) != null;
            };
        }
    }
}
