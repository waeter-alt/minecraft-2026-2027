package fr.kodistan.interregne.client.colony;

import com.minecolonies.api.colony.IColonyManager;
import com.minecolonies.api.colony.IColonyView;
import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.api.tileentities.AbstractTileEntityColonyBuilding;
import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.catalogue.CatalogueIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Each building of the town has its name written small above its roof: all the time when walking around (near ones only),
 * and from the sky in the build mode. The list and the roof heights are read once a second; a frame only projects them.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class BuildingNames
{
    /** How far from the eyes a name still shows when walking. */
    private static final double RANGE = 32;
    private static final long REFRESH_MS = 1000;
    private static final float SCALE = 0.75f;

    private record Label(Vec3 at, String name, int width) {}

    private static final List<Label> LABELS = new ArrayList<>();
    private static ClientLevel readLevel;
    private static long readAt;

    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f WORLD_TO_CLIP = new Matrix4f();
    private static final Vector4f CLIP = new Vector4f();
    private static Vec3 eye = Vec3.ZERO;

    /** Where the names were written at this frame, {left, top, right, bottom}: the tutorial's arrow keeps off them. */
    private static final List<int[]> BOITES = new ArrayList<>();

    private BuildingNames()
    {
    }

    /** The parts of the screen no name is written over; none from the sky, whose screen keeps its own room. */
    private static List<int[]> occupees = List.of();

    public static List<int[]> boites()
    {
        return List.copyOf(BOITES);
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerBelowAll(ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "building_names"), (graphics, delta) -> walking(graphics));
    }

    @SubscribeEvent
    public static void onRender(final RenderLevelStageEvent event)
    {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY)
        {
            PROJECTION.set(event.getProjectionMatrix());
            VIEW.set(event.getModelViewMatrix());
            eye = event.getCamera().getPosition();
        }
    }

    private static void walking(final GuiGraphics graphics)
    {
        final Minecraft mc = Minecraft.getInstance();
        BOITES.clear();
        // A screen says what it shows itself: the build mode writes these names from the sky
        if (mc.level == null || mc.player == null || mc.screen != null && !(mc.screen instanceof ChatScreen))
        {
            return;
        }
        PROJECTION.mul(VIEW, WORLD_TO_CLIP);
        occupees = fr.kodistan.interregne.client.tutorial.ZonesReservees.occupees(mc, graphics.guiWidth(), graphics.guiHeight());
        draw(graphics, at -> {
            if (at.distanceToSqr(eye) > RANGE * RANGE)
            {
                return null;
            }
            WORLD_TO_CLIP.transform(CLIP.set((float) (at.x - eye.x), (float) (at.y - eye.y), (float) (at.z - eye.z), 1));
            return CLIP.w <= 0.01f ? null : new double[] {(CLIP.x / CLIP.w + 1) / 2, (1 - CLIP.y / CLIP.w) / 2};
        });
        occupees = List.of();
    }

    /**
     * @param project where a world point falls on the screen (fractions from the top left), or null when it is not to be shown.
     */
    public static void draw(final GuiGraphics graphics, final Function<Vec3, double[]> project)
    {
        draw(graphics, project, graphics.guiHeight());
    }

    /**
     * @param bas no name is written below this line of the screen: a line of help without a plate is there
     */
    public static void draw(final GuiGraphics graphics, final Function<Vec3, double[]> project, final int bas)
    {
        final Minecraft mc = Minecraft.getInstance();
        BOITES.clear();
        refresh(mc);
        final var font = mc.font;
        // Nearest first: a name that would land on one already placed is left out, so two touching houses show one
        // « Habitation » (naif-4, 068) and, seen from the sky, a cluster of roofs shows its nearest names whole instead of
        // a pile of overlapping ones
        final List<Object[]> kept = new ArrayList<>();
        for (int i = LABELS.size() - 1; i >= 0; i--)
        {
            final Label label = LABELS.get(i);
            final double[] f = project.apply(label.at());
            if (f == null || f[0] < 0 || f[0] > 1 || f[1] < 0 || f[1] > 1)
            {
                continue;
            }
            final double cx = f[0] * graphics.guiWidth();
            final double cy = f[1] * graphics.guiHeight();
            if (bas < graphics.guiHeight() && cy + 9 * SCALE > bas)
            {
                continue;
            }
            final double half = (label.width() / 2.0 + 3) * SCALE;
            // « Dépôt Régional » was written across the title of the assault's bar (G9)
            boolean covered = !fr.kodistan.interregne.client.tutorial.ZonesReservees.libre(
              new int[] {(int) (cx - half), (int) (cy - 2 * SCALE), (int) Math.ceil(cx + half), (int) Math.ceil(cy + 9 * SCALE)}, occupees);
            for (final Object[] other : kept)
            {
                if (Math.abs(cx - (double) other[1]) < half + (double) other[3] && Math.abs(cy - (double) other[2]) < 11 * SCALE)
                {
                    covered = true;
                    break;
                }
            }
            if (!covered)
            {
                kept.add(new Object[] {label, cx, cy, half});
            }
        }
        // Far ones first, so that the shadow of a near name is never under a far one
        for (int i = kept.size() - 1; i >= 0; i--)
        {
            final Label label = (Label) kept.get(i)[0];
            final double cx = (double) kept.get(i)[1];
            final double cy = (double) kept.get(i)[2];
            final int w = label.width();
            final double demi = (double) kept.get(i)[3];
            BOITES.add(new int[] {(int) (cx - demi), (int) (cy - 2 * SCALE), (int) Math.ceil(cx + demi), (int) Math.ceil(cy + 9 * SCALE)});
            graphics.pose().pushPose();
            graphics.pose().translate(cx, cy, 0);
            graphics.pose().scale(SCALE, SCALE, 1);
            graphics.fill(-w / 2 - 3, -2, w / 2 + 3, 9, 0x90000000);
            graphics.drawString(font, label.name(), -w / 2, 0, 0xFFF3E6C4, false);
            graphics.pose().popPose();
        }
    }

    private static void refresh(final Minecraft mc)
    {
        final long now = System.currentTimeMillis();
        if (mc.level == readLevel && now - readAt < REFRESH_MS)
        {
            return;
        }
        readLevel = mc.level;
        readAt = now;
        LABELS.clear();
        if (mc.level == null || mc.player == null)
        {
            return;
        }
        final IColonyView town = IColonyManager.getInstance().getClosestColonyView(mc.level, mc.player.blockPosition());
        if (town == null)
        {
            return;
        }
        for (final IBuildingView view : town.getBuildings())
        {
            if (view.getBuildingType() == null || view.getParent() != null && !view.getParent().equals(BlockPos.ZERO))
            {
                continue;
            }
            String name = view.getCustomName();
            if (name == null || name.isEmpty())
            {
                name = CatalogueIndex.buildingName(view.getBuildingType().getRegistryName().getPath(), Component.translatable(view.getBuildingDisplayName()).getString());
            }
            LABELS.add(new Label(roof(mc.level, view.getPosition()), name, mc.font.width(name)));
        }
        // Far ones first, so that a near name is written over them
        final Vec3 from = mc.player.position();
        LABELS.sort(Comparator.comparingDouble((Label label) -> label.at().distanceToSqr(from)).reversed());
    }

    /**
     * The middle of a building's roof: the highest block over its footprint, not the top of its blueprint's box, which every
     * level shares (padded to the level 5's size): seen from above at a slant, a name that high floated over the
     * neighbour (naif-4, 068).
     */
    public static Vec3 roof(final ClientLevel level, final BlockPos pos)
    {
        if (level.getBlockEntity(pos) instanceof AbstractTileEntityColonyBuilding hut
              && hut.getSchematicCorners() != null && hut.getSchematicCorners().getA() != null && hut.getSchematicCorners().getB() != null)
        {
            final var corners = hut.getInWorldCorners();
            final var a = corners.getA();
            final var b = corners.getB();
            final int top = Math.max(a.getY(), b.getY()) + 1;
            int roof = pos.getY() + 1;
            int spire = Integer.MIN_VALUE;
            int spireX = 0;
            int spireZ = 0;
            for (int x = Math.min(a.getX(), b.getX()); x <= Math.max(a.getX(), b.getX()); x++)
            {
                for (int z = Math.min(a.getZ(), b.getZ()); z <= Math.max(a.getZ(), b.getZ()); z++)
                {
                    final int solid = Math.min(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z));
                    final int any = Math.min(top, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
                    roof = Math.max(roof, solid);
                    if (any > solid && any > spire)
                    {
                        spire = any;
                        spireX = x;
                        spireZ = z;
                    }
                }
            }
            // A weathervane or a finial (no collision) over the roof: the name went behind it, seen from the street, and hid
            // it (the Écurie's horseshoe vane). Over the finial itself instead, clear of its tip.
            if (spire >= roof)
            {
                return new Vec3(spireX + 0.5, spire + 1.2, spireZ + 0.5);
            }
            return new Vec3((a.getX() + b.getX() + 1) / 2.0, roof + 0.3, (a.getZ() + b.getZ() + 1) / 2.0);
        }
        return new Vec3(pos.getX() + 0.5, pos.getY() + 6, pos.getZ() + 0.5);
    }
}
