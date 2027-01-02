package fr.kodistan.interregne.client.arena;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.arena.ArenaItemParts;
import fr.kodistan.interregne.arena.ArenaPedestalDraw;
import fr.kodistan.interregne.arena.ArenaPickups;
import fr.kodistan.interregne.client.arena.match.Annonce;
import fr.kodistan.interregne.client.arena.match.SuiviMatch;
import fr.kodistan.interregne.client.arena.match.Toile;
import fr.kodistan.interregne.network.ArenaFxPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * Something picked up in an arena (retours 3, critère 10; channel {@link ArenaPickups#FX}): the edges of the screen
 * flash in its family's colour, under the whole HUD, and its name takes the announcements' place when it is free. A
 * heart also sends its orbs ({@link HeartOrbs}).
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class PickupFlashHud
{
    static final long FLASH_MS = 300;
    private static final float FLASH_ALPHA = 0.6F;

    private static String kind = "";
    private static int color;
    private static long pickedAt;
    /** UiShot: the age held still, in milliseconds; negative while the clock runs. */
    private static long held = -1;

    private PickupFlashHud()
    {
    }

    @SubscribeEvent
    public static void onSetup(final FMLClientSetupEvent event)
    {
        event.enqueueWork(() -> GimmickFx.register(ArenaPickups.FX, PickupFlashHud::onFx));
    }

    @SubscribeEvent
    public static void onRegisterLayers(final RegisterGuiLayersEvent event)
    {
        event.registerBelow(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(InterregneMod.MODID, "arena_pickup_flash"),
          PickupFlashHud::flash);
    }

    private static void onFx(final ArenaFxPayload payload)
    {
        kind = payload.kind();
        color = payload.color();
        pickedAt = System.currentTimeMillis();
        if (held < 0)
        {
            SuiviMatch.objet(name(kind), bright(color));
        }
        else
        {
            SuiviMatch.demo(Annonce.de(Annonce.Sorte.OBJET, "", bright(color), name(kind), null), 300);
        }
        if (ArenaPedestalDraw.family(kind) == ArenaPedestalDraw.Family.COEUR && !payload.points().isEmpty())
        {
            HeartOrbs.start(payload.points().getFirst(), color);
        }
    }

    /** UiShot: the flash and the name held at this age, until {@link #clear}. */
    public static void hold(final long ageMillis)
    {
        held = ageMillis;
    }

    public static void clear()
    {
        kind = "";
        held = -1;
        SuiviMatch.demo((Annonce) null, 0);
    }

    private static long age()
    {
        return held >= 0 ? held : System.currentTimeMillis() - pickedAt;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Timing, pure

    /** The flash: full at once, gone after {@value #FLASH_MS} ms. */
    static float flashAlpha(final long age)
    {
        return age >= FLASH_MS ? 0F : FLASH_ALPHA * (1F - (float) Math.max(0, age) / FLASH_MS);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The edges

    private static void flash(final GuiGraphics graphics, final DeltaTracker delta)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (kind.isEmpty() || !ClientArena.inArena() || mc.options.hideGui)
        {
            return;
        }
        final float alpha = flashAlpha(age());
        if (alpha <= 0F)
        {
            return;
        }
        Toile.bords(graphics, color, alpha, 0.22F);
    }

    private static Component name(final String what)
    {
        if (ArenaPedestalDraw.HEART.equals(what) || ArenaPedestalDraw.GOLDEN_HEART.equals(what))
        {
            return Component.translatableWithFallback("interregne.arena.pedestal." + what,
              ArenaPedestalDraw.GOLDEN_HEART.equals(what) ? "Cœur doré" : "Cœur");
        }
        if (what.startsWith(ArenaPickups.RELIC_KIND))
        {
            final ResourceLocation id = ResourceLocation.tryParse(what.substring(what.indexOf(':') + 1));
            return new ItemStack(id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id)).getHoverName();
        }
        if (what.startsWith(ArenaPickups.ITEM_PREFIX))
        {
            final Item item = ArenaItemParts.item(what);
            return new ItemStack(item == null ? Items.AIR : item).getHoverName();
        }
        return Component.translatableWithFallback("interregne.arena.bonus." + what, what);
    }

    /** The colour, a third of the way to white: readable on the dark band. */
    private static int bright(final int rgb)
    {
        final int r = rgb >> 16 & 0xFF;
        final int g = rgb >> 8 & 0xFF;
        final int b = rgb & 0xFF;
        return (r + (255 - r) / 3) << 16 | (g + (255 - g) / 3) << 8 | (b + (255 - b) / 3);
    }
}
