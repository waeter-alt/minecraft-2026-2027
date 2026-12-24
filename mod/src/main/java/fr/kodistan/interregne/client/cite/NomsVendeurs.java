package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.entity.ArenaVendor;
import fr.kodistan.interregne.cite.shop.ShopkeeperEntity;
import fr.kodistan.interregne.cite.shop.Vendors;
import fr.kodistan.interregne.client.cite.editeur.PnjEditorMode;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The name of each vendor on a sign above its head, seen from across a street. Written on the interface and not in the
 * world, as the buildings' names are ({@link fr.kodistan.interregne.client.colony.BuildingNames}): it keeps a readable
 * size far away, and neither the night nor a shader dims it. A vendor behind a wall shows only from near, faded.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class NomsVendeurs
{
    private static final double PORTEE = 48;
    /** Behind a wall: the shop one walks along, not the whole street. */
    private static final double PORTEE_CACHE = 14;
    private static final double PRES = 6;
    private static final double LOIN = 24;
    private static final float ECHELLE_PRES = 1.25f;
    private static final float ECHELLE_LOIN = 0.75f;
    private static final float ALPHA_CACHE = 0.45f;
    private static final float PETITE = 0.75f;
    /** What it sells is for someone coming up to it: from across the street, the name alone. */
    private static final double PORTEE_VENTE = 12;
    private static final int RELEVE_TICKS = 5;
    private static final int MARGE = 4;
    private static final int LIGNE = 9;

    private static final int FOND = 0xE02A1A0C;
    private static final int BORD = Palette.SELECTED;

    private static final class Nom
    {
        private final Mob vendeur;
        private final String nom;
        private final String vente;
        private boolean cache;

        private Nom(final Mob vendeur, final String nom, final String vente)
        {
            this.vendeur = vendeur;
            this.nom = nom;
            this.vente = vente;
        }
    }

    /** One sign on the screen: its middle, its bottom, its half width and its height, in interface pixels; pied: where its vendor is. */
    private record Pose(Nom nom, String vente, double x, double bas, double demi, double haut, float echelle, float petite, double pied)
    {
        private boolean touche(final Pose autre)
        {
            return Math.abs(x - autre.x) < demi + autre.demi + 1 && bas - haut < autre.bas + 1 && autre.bas - autre.haut < bas + 1;
        }
    }

    private static List<Nom> noms = List.of();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VUE = new Matrix4f();
    private static final Matrix4f MONDE_ECRAN = new Matrix4f();
    private static final Vector4f POINT = new Vector4f();
    private static Vec3 oeil = Vec3.ZERO;

    private NomsVendeurs()
    {
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "noms_vendeurs"),
          (graphics, delta) -> dessiner(graphics, delta.getGameTimeDeltaPartialTick(false)));
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY)
        {
            PROJECTION.set(event.getProjectionMatrix());
            VUE.set(event.getModelViewMatrix());
            oeil = event.getCamera().getPosition();
        }
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null)
        {
            noms = List.of();
            return;
        }
        if (mc.player.tickCount % RELEVE_TICKS != 0)
        {
            return;
        }
        final List<Nom> lus = new ArrayList<>();
        for (final Entity entity : mc.level.entitiesForRendering())
        {
            final Nom nom = lire(entity);
            if (nom == null)
            {
                continue;
            }
            final double loin = entity.getEyePosition().distanceTo(oeil);
            if (loin <= PORTEE)
            {
                nom.cache = !visible(mc.level, entity);
                if (!nom.cache || loin <= PORTEE_CACHE)
                {
                    lus.add(nom);
                }
            }
        }
        noms = lus;
    }

    private static Nom lire(final Entity entity)
    {
        if (entity instanceof ShopkeeperEntity vendeur && !vendeur.anonyme() && vendeur.hasCustomName())
        {
            return new Nom(vendeur, vendeur.getName().getString(), Vendors.vente(vendeur.vendor()));
        }
        // The arena's clerk opens the kits: the title of its menu says it
        return entity instanceof ArenaVendor guichetier ? new Nom(guichetier, guichetier.getName().getString(), I18n.get("interregne.arena.kits.title")) : null;
    }

    /** Its head or the spot of its sign in plain sight; glass does not hide it. */
    private static boolean visible(final ClientLevel level, final Entity entity)
    {
        return degage(level, entity, entity.getEyePosition()) || degage(level, entity, ancre(entity, 1));
    }

    private static boolean degage(final ClientLevel level, final Entity entity, final Vec3 point)
    {
        return level.clip(new ClipContext(oeil, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity)).getType() == HitResult.Type.MISS;
    }

    private static Vec3 ancre(final Entity entity, final float partiel)
    {
        return entity.getPosition(partiel).add(0, entity.getBbHeight() + 0.3, 0);
    }

    private static void dessiner(final GuiGraphics graphics, final float partiel)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (noms.isEmpty() || mc.level == null || mc.screen != null && !(mc.screen instanceof ChatScreen) || PnjEditorMode.actif())
        {
            return;
        }
        PROJECTION.mul(VUE, MONDE_ECRAN);
        final List<Nom> ordre = new ArrayList<>(noms);
        ordre.removeIf(nom -> nom.vendeur.isRemoved() || nom.vendeur.level() != mc.level);
        // The ones in plain sight take their place first, nearest first; a hidden one never pushes them
        ordre.sort(Comparator.comparing((Nom nom) -> nom.cache).thenComparingDouble(nom -> nom.vendeur.distanceToSqr(oeil)));
        final List<Pose> poses = new ArrayList<>();
        for (final Nom nom : ordre)
        {
            final Pose pose = placer(graphics, mc, nom, partiel, poses);
            if (pose != null)
            {
                poses.add(pose);
            }
        }
        for (final Pose pose : poses)
        {
            tige(graphics, pose);
        }
        for (int i = poses.size() - 1; i >= 0; i--)
        {
            peindre(graphics, mc.font, poses.get(i));
        }
    }

    /** Where this sign goes, raised over the ones already placed that it would cover; null when off screen or without room. */
    private static Pose placer(final GuiGraphics graphics, final Minecraft mc, final Nom nom, final float partiel, final List<Pose> poses)
    {
        final Vec3 at = ancre(nom.vendeur, partiel);
        MONDE_ECRAN.transform(POINT.set((float) (at.x - oeil.x), (float) (at.y - oeil.y), (float) (at.z - oeil.z), 1));
        if (POINT.w <= 0.01f)
        {
            return null;
        }
        final double x = (POINT.x / POINT.w + 1) / 2 * graphics.guiWidth();
        final double y = (1 - POINT.y / POINT.w) / 2 * graphics.guiHeight();
        final double loin = at.distanceTo(oeil);
        final String vente = loin <= PORTEE_VENTE ? nom.vente : "";
        final float t = (float) Mth.clamp((loin - PRES) / (LOIN - PRES), 0, 1);
        // Whole screen pixels per font pixel, or the letters come out uneven
        final double gui = mc.getWindow().getGuiScale();
        final float echelle = entiere(Mth.lerp(t, ECHELLE_PRES, ECHELLE_LOIN), gui);
        final float petite = entiere(echelle * PETITE, gui) / echelle;
        final double large = Math.max(mc.font.width(nom.nom), mc.font.width(vente) * petite);
        final double demi = (large / 2 + MARGE) * echelle;
        final double haut = hauteur(vente) * echelle;
        if (x + demi < 0 || x - demi > graphics.guiWidth() || y < 0 || y - haut > graphics.guiHeight())
        {
            return null;
        }
        Pose pose = new Pose(nom, vente, x, y, demi, haut, echelle, petite, y);
        for (int essai = 0; essai < 3; essai++)
        {
            Pose genant = null;
            for (final Pose autre : poses)
            {
                if (pose.touche(autre))
                {
                    genant = autre;
                    break;
                }
            }
            if (genant == null)
            {
                return pose;
            }
            pose = new Pose(nom, vente, x, genant.bas - genant.haut - 2, demi, haut, echelle, petite, y);
        }
        return null;
    }

    private static float entiere(final float echelle, final double gui)
    {
        return (float) (Math.max(1, Math.round(echelle * gui)) / gui);
    }

    private static int hauteur(final String vente)
    {
        return LIGNE + 4 + (vente.isEmpty() ? 0 : 8);
    }

    /** From a raised sign down to the vendor it names. */
    private static void tige(final GuiGraphics graphics, final Pose pose)
    {
        if (pose.pied > pose.bas)
        {
            graphics.pose().pushPose();
            graphics.pose().translate(pose.x, pose.bas, 0);
            graphics.pose().scale(pose.echelle, 1, 1);
            graphics.fill(0, 0, 1, Mth.ceil(pose.pied - pose.bas), teinte(BORD, pose.nom.cache ? ALPHA_CACHE : 1));
            graphics.pose().popPose();
        }
    }

    private static void peindre(final GuiGraphics graphics, final Font font, final Pose pose)
    {
        final Nom nom = pose.nom;
        final float alpha = nom.cache ? ALPHA_CACHE : 1;
        final int haut = hauteur(pose.vente);
        final int demi = Mth.ceil(pose.demi / pose.echelle);
        graphics.pose().pushPose();
        graphics.pose().translate(pose.x, pose.bas, 0);
        graphics.pose().scale(pose.echelle, pose.echelle, 1);
        graphics.fill(-demi, -haut, demi, 0, teinte(FOND, alpha));
        graphics.renderOutline(-demi, -haut, demi * 2, haut, teinte(BORD, alpha));
        graphics.drawString(font, nom.nom, -font.width(nom.nom) / 2, -haut + 3, teinte(Palette.GOLD_TEXT, alpha), true);
        if (!pose.vente.isEmpty())
        {
            graphics.pose().translate(0, -haut + 3 + LIGNE, 0);
            graphics.pose().scale(pose.petite, pose.petite, 1);
            graphics.drawString(font, pose.vente, -font.width(pose.vente) / 2, 0, teinte(Palette.WHITE, alpha), false);
        }
        graphics.pose().popPose();
    }

    private static int teinte(final int argb, final float alpha)
    {
        return (int) ((argb >>> 24) * alpha) << 24 | argb & 0xFFFFFF;
    }
}
