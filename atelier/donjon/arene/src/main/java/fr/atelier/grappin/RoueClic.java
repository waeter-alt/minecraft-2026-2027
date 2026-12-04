// [claude-build] Le clic droit sur une roue a aubes, pris a la souris, avant tout le reste : le jeu seul ne porte pas assez loin, la zone
// cliquable que le datapack pose sur chaque roue prendrait le clic, et le grappin ou l'objet en main s'en serviraient.
package fr.atelier.grappin;

import com.mojang.logging.LogUtils;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = Grappin.MODID, value = Dist.CLIENT)
public final class RoueClic {
    private static final Logger LOG = LogUtils.getLogger();

    private RoueClic() {
    }

    @SubscribeEvent
    static void souris(InputEvent.MouseButton.Pre evenement) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer j = mc.player;
        if (evenement.getAction() != GLFW.GLFW_PRESS || j == null || mc.level == null || mc.screen != null || mc.getOverlay() != null
                || j.isSpectator() || !mc.options.keyUse.matchesMouse(evenement.getButton())) {
            return;
        }
        BlockPos roue = visee(mc, j);
        if (roue == null) {
            return;
        }
        // Annule : ni grappin lance, ni bloc pose, ni objet utilise derriere la roue.
        evenement.setCanceled(true);
        PacketDistributor.sendToServer(new RoueClicPayload(roue));
        j.swing(InteractionHand.MAIN_HAND);
    }

    /** La roue que le joueur regarde, ou null : un autre bloc (un mur, pas ses freins) ou une creature devant son coeur gardent le clic. */
    private static BlockPos visee(Minecraft mc, LocalPlayer j) {
        Vec3 oeil = j.getEyePosition(), regard = j.getViewVector(1.0F);
        BlockPos roue = null;
        double distance = Double.MAX_VALUE;
        int r = (int) RoueCalcul.PORTEE_CLIC + 2;
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(oeil).offset(-r, -r, -r), BlockPos.containing(oeil).offset(r, r, r))) {
            if (!(mc.level.getBlockState(pos).getBlock() instanceof RoueAubes)) {
                continue;
            }
            double d = RoueCalcul.viser(oeil.x, oeil.y, oeil.z, regard.x, regard.y, regard.z, pos.getX(), pos.getY(), pos.getZ());
            if (d >= 0 && d < distance) {
                roue = pos.immutable();
                distance = d;
            }
        }
        if (roue == null) {
            return null;
        }
        double coeur = oeil.distanceTo(new Vec3(roue.getX() + 0.5, roue.getY() + 1.1, roue.getZ() + 0.5));
        Vec3 fin = oeil.add(regard.scale(RoueCalcul.PORTEE_CLIC));
        BlockHitResult bloc = mc.level.clip(new ClipContext(oeil, fin, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, j));
        if (bloc.getType() == HitResult.Type.BLOCK && !bloc.getBlockPos().equals(roue) && !RoueAubes.estFrein(mc.level, bloc.getBlockPos(), roue)
                && bloc.getLocation().distanceTo(oeil) < coeur) {
            LOG.info("[Roue] clic laisse au bloc {} devant la roue {}", bloc.getBlockPos().toShortString(), roue.toShortString());
            return null;
        }
        AABB couloir = j.getBoundingBox().expandTowards(regard.scale(RoueCalcul.PORTEE_CLIC)).inflate(1.0);
        EntityHitResult bete = ProjectileUtil.getEntityHitResult(j, oeil, fin, couloir,
                e -> e instanceof LivingEntity && !e.isSpectator() && e.isPickable(), coeur * coeur);
        if (bete != null) {
            LOG.info("[Roue] clic laisse a {} devant la roue {}", bete.getEntity().getType().toShortString(), roue.toShortString());
            return null;
        }
        return roue;
    }
}
