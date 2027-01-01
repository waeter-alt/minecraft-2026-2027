package fr.kodistan.interregne.client.arena.accueil;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * A character of the welcome. Never added to the level: the film draws it by hand, so there is nothing to take away
 * afterwards, nothing for another mod to meet, and nobody else sees it. Its pose is worked out from the film's time
 * alone, so a frozen shot is always the same.
 */
final class Figurant extends RemotePlayer
{
    /** Lit at least this much: a dark arena would show two shadows fighting. */
    private static final int LUMIERE = 11;

    private final PlayerSkin peau;
    boolean visible;
    private float fraction;

    Figurant(final ClientLevel level, final PlayerSkin peau)
    {
        super(level, new GameProfile(UUID.randomUUID(), "Figurant"));
        this.peau = peau;
        setId(Integer.MIN_VALUE + level.random.nextInt(1_000_000));
        // The skin's second layer: hat, sleeves…
        getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7E);
        setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
    }

    @Override
    public PlayerSkin getSkin()
    {
        return peau;
    }

    /**
     * @param t       the film's time, in seconds
     * @param regard  where the character faces
     * @param parcouru blocks walked so far, for the legs
     * @param marche  0 standing, 1 running
     * @param coup    the sword's swing, 0 to 1, 0 at rest
     * @param touche  red from a blow
     * @param mort    seconds since the death, below 0 alive
     */
    void poser(final double t, final Vec3 pos, final Vec3 regard, final double parcouru, final float marche, final float coup, final boolean touche,
      final double mort)
    {
        visible = true;
        final double temps = mort >= 0 ? mort : t;
        tickCount = (int) (temps * 20);
        fraction = (float) (temps * 20 - tickCount);
        moveTo(pos.x, pos.y, pos.z, 0, 0);
        final double dx = regard.x - pos.x;
        final double dz = regard.z - pos.z;
        final float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        yHeadRotO = yaw;
        yBodyRotO = yaw;
        setOldPosAndRot();
        xCloak = xCloakO = pos.x;
        yCloak = yCloakO = pos.y;
        zCloak = zCloakO = pos.z;
        jambes((float) (parcouru * 3.7) + marche * (1 - fraction), marche);
        attackAnim = coup;
        oAttackAnim = coup;
        swingingArm = InteractionHand.MAIN_HAND;
        hurtTime = touche ? 5 : 0;
        hurtDuration = 10;
        deathTime = mort >= 0 ? tickCount + 1 : 0;
    }

    /** The walk's state only moves on by its speed: a first step to just before the place wanted, a second at the speed wanted. */
    private void jambes(final float position, final float vitesse)
    {
        walkAnimation.setSpeed(position - vitesse - walkAnimation.position());
        walkAnimation.update(0, 0);
        walkAnimation.setSpeed(vitesse);
        walkAnimation.update(vitesse, 0);
    }

    void dessiner(final PoseStack pose, final MultiBufferSource buffers, final Vec3 camera)
    {
        final BlockPos tete = BlockPos.containing(getX(), getY() + 1.5, getZ());
        final int light = LightTexture.pack(Math.max(LUMIERE, level().getBrightness(LightLayer.BLOCK, tete)), level().getBrightness(LightLayer.SKY, tete));
        Minecraft.getInstance().getEntityRenderDispatcher().render(this, getX() - camera.x, getY() - camera.y, getZ() - camera.z, getYRot(), fraction,
          pose, buffers, light);
    }
}
