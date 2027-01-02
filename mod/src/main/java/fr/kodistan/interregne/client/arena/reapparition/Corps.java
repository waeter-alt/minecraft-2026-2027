package fr.kodistan.interregne.client.arena.reapparition;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.UUID;

/**
 * The dead player's body on the film. The real one is invisible and far away by then: without it the camera looked at an
 * empty floor. Never added to the level, drawn by hand, seen by this player alone.
 */
public final class Corps extends RemotePlayer
{
    private static final int LUMIERE = 9;
    private static final double DEMI_TAILLE = 0.9;
    private static final double CHUTE = 0.5;
    private static final double EPAISSEUR = 0.16;

    private final PlayerSkin peau;
    /** Where the head falls, null for someone standing. */
    @Nullable
    private final Vec3 tete;

    private Corps(final ClientLevel level, final PlayerSkin peau, @Nullable final Vec3 tete, final Vec3 pieds, final double lacet)
    {
        super(level, new GameProfile(UUID.randomUUID(), "Corps"));
        this.peau = peau;
        this.tete = tete;
        setId(Integer.MIN_VALUE + level.random.nextInt(1_000_000));
        getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7E);
        final float yaw = (float) Math.toDegrees(lacet);
        moveTo(pieds.x, pieds.y, pieds.z, yaw, 0);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        yHeadRotO = yaw;
        yBodyRotO = yaw;
        setOldPosAndRot();
        xCloak = xCloakO = pieds.x;
        yCloak = yCloakO = pieds.y;
        zCloak = zCloakO = pieds.z;
    }

    /** Which way the head lies: across the picture when there is room for it, on the ground all along. */
    static Vec3 couche(final ClientLevel level, final Vec3 lieu, final Vec3 oeil)
    {
        final Vec3 vers = new Vec3(lieu.x - oeil.x, 0, lieu.z - oeil.z);
        final Vec3 fond = vers.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : vers.normalize();
        final Vec3 gauche = new Vec3(fond.z, 0, -fond.x);
        for (final Vec3 sens : new Vec3[] {gauche, gauche.scale(-1), fond, fond.scale(-1)})
        {
            if (pose(level, lieu.add(sens.scale(DEMI_TAILLE))) && pose(level, lieu.subtract(sens.scale(DEMI_TAILLE))))
            {
                return sens;
            }
        }
        return gauche;
    }

    /** Falls on its back with its head this way, its middle on the place of death. */
    static Corps tombe(final ClientLevel level, final PlayerSkin peau, final Vec3 lieu, final Vec3 tete)
    {
        return new Corps(level, peau, tete, lieu.subtract(tete.scale(DEMI_TAILLE)), Math.atan2(tete.x, -tete.z));
    }

    /** Captures only: someone standing at the head, facing the body, where the real killer would be a real player. */
    static Corps debout(final ClientLevel level, final PlayerSkin peau, final Vec3 lieu, final Vec3 tete, final ItemStack arme)
    {
        final Vec3 a = lieu.add(tete.scale(DEMI_TAILLE + 0.9));
        final double sens = pose(level, a) ? 1 : -1;
        final Corps tueur = new Corps(level, peau, null, lieu.add(tete.scale(sens * (DEMI_TAILLE + 0.9))), Math.atan2(tete.x * sens, -tete.z * sens));
        tueur.setItemInHand(InteractionHand.MAIN_HAND, arme);
        return tueur;
    }

    private static boolean pose(final ClientLevel level, final Vec3 pieds)
    {
        final AABB place = AABB.ofSize(pieds.add(0, 0.35, 0), 0.5, 0.5, 0.5);
        return level.noCollision(place) && !level.noCollision(place.move(0, -0.4, 0));
    }

    /** @param temps seconds since the death */
    void dessiner(final PoseStack pose, final MultiBufferSource buffers, final Vec3 camera, final double temps)
    {
        tickCount = (int) (temps * 20);
        final float fraction = (float) (temps * 20 - tickCount);
        hurtTime = tete != null && temps < 0.35 ? 5 : 0;
        final BlockPos buste = BlockPos.containing(getX(), getY() + 1, getZ());
        final int light = LightTexture.pack(Math.max(LUMIERE, level().getBrightness(LightLayer.BLOCK, buste)), level().getBrightness(LightLayer.SKY, buste));
        final EntityRenderDispatcher rendu = Minecraft.getInstance().getEntityRenderDispatcher();
        pose.pushPose();
        pose.translate(getX() - camera.x, getY() - camera.y, getZ() - camera.z);
        if (tete != null)
        {
            // Not the game's own fall: it lays the dead on their side, half sunk into the floor
            final double chute = Math.min(1, temps / CHUTE);
            pose.translate(0, EPAISSEUR * chute, 0);
            pose.mulPose(new Quaternionf().rotationAxis((float) (Math.PI / 2 * chute * chute), (float) tete.z, 0, (float) -tete.x));
            rendu.setRenderShadow(false);
        }
        try
        {
            rendu.render(this, 0, 0, 0, getYRot(), fraction, pose, buffers, light);
        }
        finally
        {
            rendu.setRenderShadow(true);
            pose.popPose();
        }
    }

    @Override
    public PlayerSkin getSkin()
    {
        return peau;
    }
}
