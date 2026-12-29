package fr.kodistan.interregne.client.walls;

import com.minecolonies.api.blocks.decorative.AbstractBlockGate;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.walls.HersePayload;
import fr.kodistan.interregne.walls.HerseRegles;
import fr.kodistan.interregne.walls.WallLayout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashMap;
import java.util.Map;

/**
 * The moving panel of a town gate: MineColonies' gates change at once, so the fall and the way up are drawn here, with the
 * gate's own model. The panel slides in the stone above the passage: a row is drawn only while its foot is under the lintel.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class HerseAnimation
{
    /** The real blocks take over once they are shut; if they never are (refused, broken), the panel is dropped anyway. */
    private static final int RELAIS = 2;
    private static final int ABANDON = 20;

    private record Panneau(HersePayload herse, long depuis)
    {
    }

    private static final Map<BlockPos, Panneau> PANNEAUX = new HashMap<>();

    private HerseAnimation()
    {
    }

    public static void recevoir(final HersePayload herse)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level != null)
        {
            PANNEAUX.put(herse.pied(), new Panneau(herse, level.getGameTime()));
        }
    }

    /** Whether the one with this block at its foot is falling: shut in a moment, though its blocks still say open. */
    static boolean tombe(final BlockPos pied)
    {
        // Known by its middle column; the one aimed at may be beside it
        return PANNEAUX.entrySet().stream().anyMatch(each -> each.getValue().herse().fermeture() && each.getKey().distManhattan(pied) <= 1);
    }

    @SubscribeEvent
    public static void onLogout(final ClientPlayerNetworkEvent.LoggingOut event)
    {
        PANNEAUX.clear();
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final ClientLevel level = Minecraft.getInstance().level;
        if (PANNEAUX.isEmpty() || level == null || Minecraft.getInstance().isPaused())
        {
            return;
        }
        PANNEAUX.values().removeIf(panneau -> {
            final long age = level.getGameTime() - panneau.depuis();
            final BlockPos pied = panneau.herse().pied();
            if (!panneau.herse().fermeture())
            {
                if (age % 6 == 3)
                {
                    level.playLocalSound(pied, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.8F, 0.7F, false);
                }
                return age < 0 || age >= HerseRegles.REMONTEE;
            }
            final BlockState state = level.getBlockState(pied);
            final boolean fermee = state.getBlock() instanceof AbstractBlockGate && !state.getValue(DoorBlock.OPEN);
            return age < 0 || age >= HerseRegles.CHUTE + (fermee ? RELAIS : ABANDON);
        });
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || PANNEAUX.isEmpty() || minecraft.level == null)
        {
            return;
        }
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final double now = minecraft.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (final Panneau panneau : PANNEAUX.values())
        {
            dessiner(minecraft, panneau.herse(), now - panneau.depuis(), event.getPoseStack(), event.getCamera().getPosition(), buffers);
        }
        buffers.endBatch();
    }

    private static void dessiner(final Minecraft minecraft, final HersePayload herse, final double age, final PoseStack pose, final Vec3 camera,
      final MultiBufferSource buffers)
    {
        final double monte = herse.fermeture() ? HerseRegles.chute(age, herse.hauteur()) : HerseRegles.remontee(age, herse.hauteur());
        final BlockState state = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("minecolonies",
          herse.bois() ? AbstractBlockGate.WOODEN_GATE : AbstractBlockGate.IRON_GATE)).defaultBlockState()
                                   .setValue(DoorBlock.FACING, herse.selonX() ? Direction.SOUTH : Direction.EAST);
        for (int rang = 0; rang < herse.hauteur() && rang + monte < herse.hauteur(); rang++)
        {
            for (int along = -WallLayout.PASSAGE_HALF; along <= WallLayout.PASSAGE_HALF; along++)
            {
                final BlockPos colonne = herse.pied().offset(herse.selonX() ? along : 0, 0, herse.selonX() ? 0 : along);
                final double y = colonne.getY() + rang + monte;
                pose.pushPose();
                pose.translate(colonne.getX() - camera.x, y - camera.y, colonne.getZ() - camera.z);
                minecraft.getBlockRenderer().renderSingleBlock(state, pose, buffers, LevelRenderer.getLightColor(minecraft.level, colonne.atY((int) Math.floor(y))),
                  OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
    }
}
