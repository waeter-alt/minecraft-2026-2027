package fr.kodistan.interregne.client.arena.parts;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import java.util.HashMap;
import java.util.Map;

/**
 * Where an item really shows in its slot, to draw it dead centre at a given size. A slot's middle is not the item's: a
 * model's {@code gui} transform may move it (the bat) and a custom renderer may draw it well off (the banner, GeckoLib).
 * So the item is drawn once off screen, as the inventory would, and its opaque pixels are what is measured: it works
 * for a flat sprite, a model and a renderer alike. Render thread only, outside any scissor.
 */
public final class ItemBounds
{
    /** The measured square around the slot's middle, in item units (a slot is 16 wide). */
    private static final float CANVAS = 64;
    private static final int PIXELS = 384;
    private static final Map<Key, Rect> CACHE = new HashMap<>();

    private ItemBounds()
    {
    }

    /** The visible part, in item units: its middle from the slot's middle (y downwards), and its size. */
    public record Rect(float centreX, float centreY, float width, float height)
    {
        /** The whole slot: an item of which nothing shows. */
        public static final Rect SLOT = new Rect(0, 0, 16, 16);

        /** The scale that makes the visible part's longest side {@code box} units long. */
        public float scale(final float box)
        {
            return box / Math.max(width, height);
        }
    }

    private record Key(int stack, BakedModel model)
    {
    }

    /** Whether the pixel (x, y) of a picture, from its top left, shows something. */
    @FunctionalInterface
    public interface Opaque
    {
        boolean at(int x, int y);
    }

    /**
     * @param pixels the picture's side, its middle being the slot's
     * @param units  what that side spans, in item units
     */
    public static Rect visible(final int pixels, final float units, final Opaque opaque)
    {
        int left = pixels;
        int top = pixels;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < pixels; y++)
        {
            for (int x = 0; x < pixels; x++)
            {
                if (opaque.at(x, y))
                {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        if (right < 0)
        {
            return Rect.SLOT;
        }
        final float unit = units / pixels;
        return new Rect((left + right + 1) / 2F * unit - units / 2, (top + bottom + 1) / 2F * unit - units / 2,
          (right + 1 - left) * unit, (bottom + 1 - top) * unit);
    }

    /** Draws the item with what shows of it centred on (x, y), its longest side {@code box} GUI units long. */
    public static void draw(final GuiGraphics graphics, final ItemStack stack, final float x, final float y, final float box)
    {
        final Rect rect = of(graphics, stack);
        final float scale = rect.scale(box);
        final PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        pose.translate(-rect.centreX(), -rect.centreY(), 0);
        graphics.renderFakeItem(stack, -8, -8);
        pose.popPose();
    }

    /** Measured the first time, kept after: a resource reload bakes new models, so measures anew. */
    public static Rect of(final GuiGraphics graphics, final ItemStack stack)
    {
        if (stack.isEmpty())
        {
            return Rect.SLOT;
        }
        final Key key = new Key(ItemStack.hashItemAndComponents(stack), Minecraft.getInstance().getItemRenderer().getModel(stack, null, null, 0));
        Rect rect = CACHE.get(key);
        if (rect == null)
        {
            // What the caller has drawn so far goes to the screen, not into the measure
            graphics.flush();
            rect = measure(stack);
            CACHE.put(key, rect);
        }
        return rect;
    }

    private static Rect measure(final ItemStack stack)
    {
        final Minecraft mc = Minecraft.getInstance();
        final TextureTarget target = new TextureTarget(PIXELS, PIXELS, true, Minecraft.ON_OSX);
        final Matrix4fStack view = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        view.pushMatrix();
        try (NativeImage image = new NativeImage(PIXELS, PIXELS, false))
        {
            target.setClearColor(0, 0, 0, 0);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            // The GUI's own projection, over a square of CANVAS units whose middle is the slot's
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, CANVAS, CANVAS, 0, 1000, ClientHooks.getGuiFarPlane()), VertexSorting.ORTHOGRAPHIC_Z);
            view.translation(0, 0, 10000 - ClientHooks.getGuiFarPlane());
            RenderSystem.applyModelViewMatrix();
            final GuiGraphics off = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            off.pose().translate(CANVAS / 2, CANVAS / 2, 0);
            off.renderFakeItem(stack, -8, -8);
            off.flush();
            RenderSystem.bindTexture(target.getColorTextureId());
            image.downloadTexture(0, false);
            image.flipY();
            return visible(PIXELS, CANVAS, (x, y) -> (image.getPixelRGBA(x, y) >>> 24) > 16);
        }
        finally
        {
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            target.destroyBuffers();
            mc.getMainRenderTarget().bindWrite(true);
        }
    }
}
