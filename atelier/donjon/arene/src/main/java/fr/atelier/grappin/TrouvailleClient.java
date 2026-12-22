// [claude-build] Le dessin de la trouvaille (voir Trouvaille) : pour le joueur qui ouvre le coffre, la vue passe derriere lui pendant que le couvercle
// se souleve, puis devant lui quand il leve l'objet, sans interface ni texte, et il ne peut plus bouger ; pour tous, le joueur leve les deux bras
// (PlayerModelMixin) et l'objet flotte au-dessus de sa tete en tournant doucement, toujours eclaire. A la fin, la vue d'avant revient.
package fr.atelier.grappin;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

@EventBusSubscriber(modid = Grappin.MODID, value = Dist.CLIENT)
public final class TrouvailleClient {
    /** Les joueurs en pleine trouvaille (id d'entite) : l'objet qu'ils montrent, et s'ils le levent deja. */
    private static final Map<Integer, Etat> EN_COURS = new HashMap<>();
    private static CameraType vueAvant;
    private static boolean interfaceAvant;
    private static boolean mienne;

    private record Etat(ItemStack objet, boolean leve, net.minecraft.core.BlockPos coffre) {
    }

    private TrouvailleClient() {
    }

    static void recevoir(TrouvaillePayload m) {
        Minecraft mc = Minecraft.getInstance();
        boolean moi = mc.player != null && mc.player.getId() == m.idEntite();
        switch (m.etape()) {
            case TrouvaillePayload.DEBUT -> {
                EN_COURS.put(m.idEntite(), new Etat(m.objet(), false, m.coffre()));
                if (moi) {
                    if (!mienne) {
                        vueAvant = mc.options.getCameraType();
                        interfaceAvant = mc.options.hideGui;
                    }
                    mienne = true;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);     // on voit le coffre s'ouvrir par-dessus son epaule
                    mc.options.hideGui = true;
                }
            }
            case TrouvaillePayload.LEVER -> {
                Etat e = EN_COURS.get(m.idEntite());
                EN_COURS.put(m.idEntite(), new Etat(e == null ? ItemStack.EMPTY : e.objet(), true, m.coffre()));
                if (moi) {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);    // il s'est retourne : on le voit de face, le coffre derriere lui
                }
            }
            default -> {
                EN_COURS.remove(m.idEntite());
                if (moi) {
                    rendreLaVue();
                }
            }
        }
    }

    private static void rendreLaVue() {
        Minecraft mc = Minecraft.getInstance();
        if (mienne && vueAvant != null) {
            mc.options.setCameraType(vueAvant);
            mc.options.hideGui = interfaceAvant;
        }
        mienne = false;
        vueAvant = null;
    }

    /** Appele par PlayerModelMixin apres la pose du modele : les deux bras leves, l'objet au-dessus de la tete. */
    public static void bras(PlayerModel<?> modele, LivingEntity entite) {
        Etat e = EN_COURS.get(entite.getId());
        if (e == null || !e.leve()) {
            return;
        }
        modele.rightArm.xRot = (float) -Math.PI * 0.94F;
        modele.leftArm.xRot = (float) -Math.PI * 0.94F;
        modele.rightArm.yRot = 0;
        modele.leftArm.yRot = 0;
        modele.rightArm.zRot = 0.22F;
        modele.leftArm.zRot = -0.22F;
        modele.rightSleeve.copyFrom(modele.rightArm);
        modele.leftSleeve.copyFrom(modele.leftArm);
    }

    /** Ce que le joueur tient, cache le temps de dessiner ses bras leves (sinon son epee se dresse a cote de l'objet trouve). */
    private static final Map<Integer, ItemStack[]> MAINS = new HashMap<>();

    @SubscribeEvent
    static void cacherMains(RenderPlayerEvent.Pre evenement) {
        Player joueur = evenement.getEntity();
        Etat e = EN_COURS.get(joueur.getId());
        if (e == null || !e.leve() || evenement.isCanceled()) {
            return;
        }
        var inv = joueur.getInventory();
        MAINS.put(joueur.getId(), new ItemStack[] {inv.items.get(inv.selected), inv.offhand.get(0)});
        inv.items.set(inv.selected, ItemStack.EMPTY);          // directement dans la liste : aucun son d'equipement, rien n'est envoye
        inv.offhand.set(0, ItemStack.EMPTY);
    }

    @SubscribeEvent
    static void objet(RenderPlayerEvent.Post evenement) {
        Player joueur = evenement.getEntity();
        ItemStack[] mains = MAINS.remove(joueur.getId());
        if (mains != null) {
            var inv = joueur.getInventory();
            inv.items.set(inv.selected, mains[0]);
            inv.offhand.set(0, mains[1]);
        }
        Etat e = EN_COURS.get(joueur.getId());
        if (e == null || !e.leve() || e.objet().isEmpty()) {
            return;
        }
        PoseStack pose = evenement.getPoseStack();
        float age = joueur.tickCount + evenement.getPartialTick();
        pose.pushPose();
        pose.translate(0, joueur.getBbHeight() + 0.55 + 0.04 * Math.sin(age * 0.15), 0);
        pose.mulPose(Axis.YP.rotationDegrees(age * 2.5F));
        pose.scale(0.9F, 0.9F, 0.9F);
        Minecraft.getInstance().getItemRenderer().renderStatic(e.objet(), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                pose, evenement.getMultiBufferSource(), joueur.level(), joueur.getId());
        pose.popPose();
    }

    /** Pendant la scene, le joueur ne bouge pas (le serveur le tient aussi en place : ceci evite seulement qu'il tressaute). */
    @SubscribeEvent
    static void immobile(MovementInputUpdateEvent evenement) {
        if (!EN_COURS.containsKey(evenement.getEntity().getId())) {
            return;
        }
        var entree = evenement.getInput();
        entree.forwardImpulse = 0;
        entree.leftImpulse = 0;
        entree.up = entree.down = entree.left = entree.right = false;
        entree.jumping = false;
        entree.shiftKeyDown = false;
    }

    /** La souris ne tourne plus le joueur : chaque image, il regarde le coffre (puis lui tourne le dos quand il leve l'objet). */
    @SubscribeEvent
    static void regard(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre evenement) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Etat e = EN_COURS.get(mc.player.getId());
        if (e == null) {
            return;
        }
        double dx = e.coffre().getX() + 0.5 - mc.player.getX();
        double dz = e.coffre().getZ() + 0.5 - mc.player.getZ();
        float vers = net.minecraft.util.Mth.wrapDegrees((float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F);
        float lacet = e.leve() ? TrouvailleLogique.dosAuCoffre(vers) : vers;
        float tangage = e.leve() ? -5.0F : 20.0F;
        mc.player.setYRot(lacet);
        mc.player.yRotO = lacet;
        mc.player.setXRot(tangage);
        mc.player.xRotO = tangage;
        mc.player.setYHeadRot(lacet);
        mc.player.yHeadRotO = lacet;
        mc.player.yBodyRot = lacet;
        mc.player.yBodyRotO = lacet;
    }

    @SubscribeEvent
    static void depart(ClientPlayerNetworkEvent.LoggingOut evenement) {
        EN_COURS.clear();
        rendreLaVue();
    }
}
