package fr.kodistan.interregne.client.rpg.classes;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;

import java.util.List;
import java.util.UUID;

/**
 * The player as a dressed puppet on the class screen: a client-only player (never added to the world) wearing the
 * player's own skin and the outfit shown, drawn like the inventory's paper doll but turned by the screen, and posed by
 * {@code MannequinPoseMixin} (arm showing the weapon, raised when chosen). The armour goes through the normal armour
 * layer, so the RPG armours keep their own models.
 */
public final class Mannequin extends RemotePlayer
{
    /** Limb poses of the mock-up ({@code perso.js}, {@code pose3}), in vanilla rotations. */
    public enum Pose
    {
        REPOS, MONTRE, MONTRE_DEUX, MONTRE_ARC, LEVE, LEVE_DOUBLE
    }

    private static final EquipmentSlot[] ARMURE = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Pose pose = Pose.REPOS;
    /** Seconds, for the breathing of the arms. */
    private float temps;
    private float eclat;

    public Mannequin(final ClientLevel level)
    {
        super(level, new GameProfile(UUID.randomUUID(), "Mannequin"));
        setSilent(true);
        final Player moi = Minecraft.getInstance().player;
        if (moi != null)
        {
            // Hat, jacket and sleeves layers as the player set them
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, moi.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
        }
    }

    @Override
    public PlayerSkin getSkin()
    {
        final LocalPlayer moi = Minecraft.getInstance().player;
        return moi != null ? moi.getSkin() : super.getSkin();
    }

    /** Never a name tag over the puppet. */
    @Override
    public boolean isInvisibleTo(final Player player)
    {
        return true;
    }

    public static ItemStack pile(final String id)
    {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElse(Items.AIR));
    }

    /**
     * Dresses the puppet: armour prefix (« wizards:wizard_robe », pieces {@code _head}…) and weapon, a second one in
     * the off hand when {@code deux}. {@code pieces} says which of head, chest, legs, feet, weapon are shown (null: all).
     */
    public void habiller(final String armure, final String arme, final boolean deux, final boolean[] pieces)
    {
        final String[] suffixes = {"_head", "_chest", "_legs", "_feet"};
        for (int i = 0; i < 4; i++)
        {
            mettre(ARMURE[i], pieces == null || pieces[i] ? armure + suffixes[i] : null);
        }
        final boolean armeVue = pieces == null || pieces[4];
        mettre(EquipmentSlot.MAINHAND, armeVue ? arme : null);
        mettre(EquipmentSlot.OFFHAND, armeVue && deux ? arme : null);
    }

    /** Dresses the puppet with real stacks: {@code armure} from head to feet, both hands. */
    public void habiller(final List<ItemStack> armure, final ItemStack main, final ItemStack gauche)
    {
        for (int i = 0; i < ARMURE.length; i++)
        {
            mettre(ARMURE[i], armure.get(i));
        }
        mettre(EquipmentSlot.MAINHAND, main);
        mettre(EquipmentSlot.OFFHAND, gauche);
    }

    private void mettre(final EquipmentSlot slot, final ItemStack pile)
    {
        if (!ItemStack.matches(getItemBySlot(slot), pile))
        {
            setItemSlot(slot, pile.copy());
        }
    }

    /** Brighter until the next call, 0 for the normal light: a flash when the outfit changes. */
    public void eclairer(final double eclat)
    {
        this.eclat = (float) eclat;
    }

    private void mettre(final EquipmentSlot slot, final String id)
    {
        final ItemStack actuel = getItemBySlot(slot);
        if (id == null)
        {
            if (!actuel.isEmpty())
            {
                setItemSlot(slot, ItemStack.EMPTY);
            }
            return;
        }
        if (actuel.isEmpty() || !BuiltInRegistries.ITEM.getKey(actuel.getItem()).toString().equals(id))
        {
            setItemSlot(slot, pile(id));
        }
    }

    /**
     * Draws the puppet with its feet at ({@code cx}, {@code pied}), {@code haut} GUI units for two blocks (the mock-up's
     * « hautPerso », 32 model pixels), turned by {@code yaw} (radians, positive: faces the screen's right) and seen
     * from {@code pitch} above (radians), both around the middle of the body.
     */
    public void dessiner(final GuiGraphics g, final double cx, final double pied, final double haut, final double yaw, final double pitch, final Pose pose,
      final double temps)
    {
        this.pose = pose;
        this.temps = (float) temps;
        final float corps = 180F - (float) Math.toDegrees(yaw);
        yBodyRot = corps;
        yBodyRotO = corps;
        setYRot(corps);
        yRotO = corps;
        yHeadRot = corps;
        yHeadRotO = corps;
        setXRot(0);
        xRotO = 0;

        final float echelle = (float) (haut / 2);
        final Quaternionf incline = new Quaternionf().rotateX((float) -pitch);
        final Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(incline);
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx, pied - echelle, 150);
        g.pose().scale(echelle, echelle, -echelle);
        g.pose().mulPose(rotation);
        // Turn around the middle of the body (one block up), not the feet
        g.pose().translate(0, -1, 0);
        Lighting.setupForEntityInInventory();
        final EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        dispatcher.overrideCameraOrientation(new Quaternionf(incline).conjugate());
        dispatcher.setRenderShadow(false);
        final float lumiere = 1 + eclat * 1.5F;
        RenderSystem.setShaderColor(lumiere, lumiere, lumiere, 1);
        RenderSystem.runAsFancy(() -> dispatcher.render(this, 0, 0, 0, 0, 1, g.pose(), g.bufferSource(), 0xF000F0));
        g.flush();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        dispatcher.setRenderShadow(true);
        g.pose().popPose();
        Lighting.setupFor3DItems();
        // The puppet's depth would hide what is drawn over it afterwards (an overlay, a tooltip)
        RenderSystem.clear(256, Minecraft.ON_OSX);
    }

    /** From the mixin, at the end of {@link HumanoidModel#setupAnim}: the mock-up's limb rotations. */
    public static void poser(final HumanoidModel<?> m, final Mannequin e)
    {
        final float t = e.temps;
        final float b = Mth.cos(t * 1.8F) * 0.05F + 0.05F;
        final float s = Mth.sin(t * 1.35F) * 0.05F;
        final float a = (float) Math.PI / 10;
        rot(m.head, 0, 0, 0);
        rot(m.body, 0, 0, 0);
        rot(m.rightArm, -a + s, 0, b);
        rot(m.leftArm, -s, 0, -b);
        rot(m.rightLeg, 0, 0.04F, 0.04F);
        rot(m.leftLeg, 0, -0.04F, -0.04F);
        switch (e.pose)
        {
            case REPOS ->
            {
            }
            case MONTRE ->
            {
                rot(m.rightArm, -1.22F + s, 0.42F, b);
                rot(m.leftArm, -0.1F - s, 0, -b - 0.04F);
            }
            case MONTRE_DEUX ->
            {
                rot(m.rightArm, -1.1F + s, 0.5F, b);
                rot(m.leftArm, -1.1F - s, -0.5F, -b);
            }
            case MONTRE_ARC ->
            {
                rot(m.rightArm, -0.95F + s, 0.55F, b);
                rot(m.leftArm, -0.1F - s, 0, -b - 0.04F);
            }
            case LEVE ->
            {
                rot(m.rightArm, -2.75F + s * 2, 0, -0.3F);
                rot(m.leftArm, -0.3F, 0, -0.35F);
                rot(m.head, -0.18F, 0, 0);
            }
            case LEVE_DOUBLE ->
            {
                rot(m.rightArm, -2.6F + s * 2, 0, -0.5F);
                rot(m.leftArm, -2.6F - s * 2, 0, 0.5F);
                rot(m.head, -0.18F, 0, 0);
            }
        }
        m.hat.copyFrom(m.head);
    }

    private static void rot(final ModelPart p, final float x, final float y, final float z)
    {
        p.xRot = x;
        p.yRot = y;
        p.zRot = z;
    }
}
