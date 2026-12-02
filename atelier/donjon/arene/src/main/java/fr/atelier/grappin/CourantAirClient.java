// [claude-build] Les courants d'air chez le joueur : lecture des blocs CourantAir qu'il touche, et poussee A PIED (bus du jeu, client). Sans
// paravoile ouverte, seuls les courants de travers poussent, par un vrai deplacement (collisions comprises) en plus de la marche ; accroupi, on
// ne tombe pas du bord, comme partout dans le jeu. En vol, c'est ParavoileClient.piloter qui les applique.
package fr.atelier.grappin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = Grappin.MODID, value = Dist.CLIENT)
public final class CourantAirClient {
    private CourantAirClient() {
    }

    /** Les courants que touche le corps du joueur (tous les blocs que sa boite recouvre : un courant d'un bloc de large ne se rate pas). */
    static CourantAirCalcul lire(Player joueur) {
        CourantAirCalcul vent = new CourantAirCalcul();
        AABB b = joueur.getBoundingBox().deflate(1.0E-6);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ), BlockPos.containing(b.maxX, b.maxY, b.maxZ))) {
            BlockState etat = joueur.level().getBlockState(pos);
            if (etat.getBlock() instanceof CourantAir) {
                Direction sens = etat.getValue(CourantAir.SENS);
                vent.ajouter(sens.getStepX(), sens.getStepY(), sens.getStepZ(), etat.getValue(CourantAir.FORCE));
            }
        }
        return vent;
    }

    @SubscribeEvent
    static void aPied(ClientTickEvent.Post evenement) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer j = mc.player;
        if (j == null || mc.level == null || mc.isPaused() || ParavoileClient.Vol.actif || j.isSpectator() || j.getAbilities().flying
                || j.isPassenger() || j.isInWater() || j.isFallFlying() || GrappinClient.Traction.crochetAccroche(j) != null) {
            return;
        }
        double[] p = lire(j).travers(Reglages.COURANT_AIR_PIED.get(), Reglages.COURANT_AIR_PAS_FORCE.get());
        if (p[0] == 0 && p[1] == 0) {
            return;
        }
        boolean auSol = j.onGround();
        j.move(MoverType.SELF, new Vec3(p[0], 0, p[1]));
        j.setOnGround(auSol);                                       // un deplacement a plat fait croire au jeu qu'on est en l'air : on ne pourrait plus sauter
    }
}
