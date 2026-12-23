package fr.kodistan.interregne.client.ecurie;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.ecurie.MontureEntites;
import fr.kodistan.interregne.ecurie.Race;
import fr.kodistan.interregne.ecurie.Style;
import fr.kodistan.interregne.mixin.client.ChevalApercuAccessor;
import icy.betterhorses.net.BhHorseAttachments;
import icy.betterhorses.net.client.render.BhEquineGait;
import icy.betterhorses.net.inventory.GearSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

/**
 * The horses drawn in the windows: real ones of the mod, made by the client and never put in the level, one per place so each
 * keeps its own stride. Their ids are negative, which the game never gives.
 */
final class Chevaux
{
    private static final class Apercu
    {
        final AbstractHorse horse;
        final Race          race;
        @Nullable
        Style               style;
        boolean             selle;
        float               tics = Float.NaN;

        Apercu(final AbstractHorse horse, final Race race)
        {
            this.horse = horse;
            this.race = race;
        }
    }

    private static final Map<String, Apercu>               APERCUS  = new HashMap<>();
    private static final Map<ResourceLocation, Integer>    LARGEURS = new HashMap<>();
    private static       int                               prochain = -7_000_000;
    @Nullable
    private static       ResourceLocation                  halo;

    private Chevaux()
    {
    }

    static void vider()
    {
        APERCUS.values().forEach(a -> BhEquineGait.remove(a.horse.getId()));
        APERCUS.clear();
    }

    /** A fake horse that will not be drawn again: Better Horses keeps its stride by entity id. */
    static void oublier(final AbstractHorse horse)
    {
        BhEquineGait.remove(horse.getId());
    }

    static ItemStack armure(final String id)
    {
        return MontureEntites.armure(id);
    }

    /** A white disc that fades to nothing, tinted where it is drawn. */
    static ResourceLocation halo()
    {
        if (halo == null)
        {
            final NativeImage image = new NativeImage(64, 64, false);
            for (int x = 0; x < 64; x++)
            {
                for (int y = 0; y < 64; y++)
                {
                    final double d = Math.hypot(x - 31.5, y - 31.5) / 32;
                    image.setPixelRGBA(x, y, (int) Math.round(255 * Math.max(0, 1 - d)) << 24 | 0xFFFFFF);
                }
            }
            halo = ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "ecurie/halo");
            final DynamicTexture texture = new DynamicTexture(image);
            texture.setFilter(true, false);
            Minecraft.getInstance().getTextureManager().register(halo, texture);
        }
        return halo;
    }

    /** The real width of a skin: the vendors' are painted at several resolutions. */
    static int largeur(final ResourceLocation texture)
    {
        return LARGEURS.computeIfAbsent(texture, t -> {
            try (var in = Minecraft.getInstance().getResourceManager().open(t); NativeImage image = NativeImage.read(in))
            {
                return image.getWidth();
            }
            catch (final java.io.IOException e)
            {
                return 64;
            }
        });
    }

    @Nullable
    private static Apercu apercu(final String cle, final Race race, final Style style, final boolean selle, @Nullable final BannerPatternLayers armes)
    {
        final Minecraft mc = Minecraft.getInstance();
        Apercu a = APERCUS.get(cle);
        if (a == null || a.race != race || a.horse.level() != mc.level)
        {
            final AbstractHorse horse = nouveau(race);
            if (horse == null)
            {
                return null;
            }
            if (a != null)
            {
                BhEquineGait.remove(a.horse.getId());
            }
            a = new Apercu(horse, race);
            APERCUS.put(cle, a);
        }
        if (!style.equals(a.style) || selle != a.selle)
        {
            a.style = style;
            a.selle = selle;
            habiller(a.horse, style, selle, armes);
        }
        return a;
    }

    /**
     * A horse of this breed for the client's eyes only, never put in the level, with a negative id (the game never gives
     * one) from the same count as every other: the windows' and the boxes' (ExpositionRendu) never share one.
     */
    @Nullable
    static AbstractHorse nouveau(final Race race)
    {
        final Minecraft mc = Minecraft.getInstance();
        final AbstractHorse horse = mc.level == null ? null : MontureEntites.creer(mc.level, race);
        if (horse != null)
        {
            horse.setId(prochain--);
            horse.setOnGround(true);
        }
        return horse;
    }

    /**
     * Dresses a horse that is not in the world as the server photographed the real one ({@link MontureEntites#apparence}):
     * blood attachments, every gear slot, the whole {@code GEAR_FLAGS}, the ender chest, armour, banner, name. On a client
     * the saddle's flag is only set by the server for a real horse, so it is set here.
     */
    static void habiller(final AbstractHorse horse, final CompoundTag apparence)
    {
        MontureEntites.appliquer(horse, apparence);
        ((ChevalApercuAccessor) horse).interregne$drapeau(4, apparence.getBoolean("selle"));
        horse.setCustomNameVisible(false);
    }

    /** On a client the mod reads a horse's gear from what the server told, not from its bags. */
    static void habiller(final AbstractHorse horse, final Style style, final boolean selle, @Nullable final BannerPatternLayers armes)
    {
        MontureEntites.robe(horse, style.robe());
        horse.setCustomName(style.nom().isBlank() ? null : Component.literal(style.nom()));
        horse.setCustomNameVisible(false);
        horse.setBodyArmorItem(armure(style.armure()));
        ((ChevalApercuAccessor) horse).interregne$drapeau(4, selle);
        horse.setData(BhHorseAttachments.UPGRADED_SADDLE, selle);
        final DyeColor couleur = DyeColor.byName(style.tapis(), null);
        horse.setData(BhHorseAttachments.CARPET, couleur == null ? -1 : couleur.getId());
        horse.setData(BhHorseAttachments.GEAR_FLAGS, (style.sacoches() ? 1 << GearSlot.CHEST.ordinal() : 0) | (couleur == null ? 0 : 1 << GearSlot.CARPET.ordinal()));
        final ItemStack banniere = style.banniere() ? new ItemStack(Items.WHITE_BANNER) : ItemStack.EMPTY;
        if (armes != null && !banniere.isEmpty())
        {
            banniere.set(DataComponents.BANNER_PATTERNS, armes);
        }
        horse.setData(BhHorseAttachments.BANNER, banniere);
    }

    /**
     * @param x      the middle of the horse
     * @param sol    the y of its hooves
     * @param k      screen pixels per model pixel
     * @param lacet  0: it faces the viewer; -1 or so: three quarters
     * @param temps  seconds, the clock its breath and its stride follow
     * @param allure 0 standing, 1 at a gallop
     * @param cabre  how far it rears, 0 to 1
     */
    static void dessiner(final GuiGraphics g, final String cle, final Race race, final Style style, @Nullable final BannerPatternLayers armes, final float x, final float sol,
      final float k, final float lacet, final float temps, final float allure, final float cabre, final boolean selle, final float plongee)
    {
        final Apercu a = apercu(cle, race, style, selle, armes);
        if (a == null || k <= 0)
        {
            return;
        }
        final AbstractHorse horse = a.horse;
        final float tics = temps * 20;
        if (Float.isNaN(a.tics) || tics < a.tics || tics - a.tics > 40)
        {
            a.tics = tics;
        }
        while ((int) a.tics < (int) tics)
        {
            a.tics++;
            horse.walkAnimation.update(allure, 0.4F);
        }
        a.tics = tics;
        horse.tickCount = (int) tics;
        final ChevalApercuAccessor interne = (ChevalApercuAccessor) horse;
        interne.interregne$cabre(cabre);
        interne.interregne$cabreAvant(cabre);
        final float yaw = 180 + lacet * Mth.RAD_TO_DEG;
        horse.yBodyRot = yaw;
        horse.yBodyRotO = yaw;
        horse.setYRot(yaw);
        horse.yRotO = yaw;
        horse.yHeadRot = yaw;
        horse.yHeadRotO = yaw;

        final PoseStack pose = g.pose();
        final float s = k * 16;
        pose.pushPose();
        pose.translate(x, sol, 150);
        pose.scale(s, s, -s);
        final Quaternionf penche = new Quaternionf().rotateX(-plongee);
        pose.mulPose(new Quaternionf().rotateZ(Mth.PI).mul(penche));
        Lighting.setupForEntityInInventory();
        final EntityRenderDispatcher rendu = Minecraft.getInstance().getEntityRenderDispatcher();
        rendu.overrideCameraOrientation(penche.conjugate(new Quaternionf()).rotateY(Mth.PI));
        rendu.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> rendu.render(horse, 0, 0, 0, 0, tics - (int) tics, pose, g.bufferSource(), 0xF000F0));
        g.flush();
        rendu.setRenderShadow(true);
        pose.popPose();
        Lighting.setupFor3DItems();
    }
}
