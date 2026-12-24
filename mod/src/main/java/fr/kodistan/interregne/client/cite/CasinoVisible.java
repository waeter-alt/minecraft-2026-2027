package fr.kodistan.interregne.client.cite;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * The casino mod has its machines and tables drawn whatever the camera looks at, through walls and behind the player: standing
 * at the fountain, 16 % of the frame went to a room out of sight. They are asked the question the game asks for a mob: is any
 * part of the world around it on the screen?
 */
public final class CasinoVisible
{
    /** The largest of them, a table and its lamp, reaches this far from its block. */
    private static final int PORTEE = 4;
    /** From the street, a machine behind a building's windows is not drawn past this many blocks: only the hall's lights are seen. */
    private static final int DEPUIS_LA_RUE = 24;
    private static final MethodHandle INSTANCE;
    private static final MethodHandle VISIBLE;

    static
    {
        MethodHandle instance = null;
        MethodHandle visible = null;
        try
        {
            final Class<?> rendu = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
            final MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            instance = lookup.findStatic(rendu, "instanceNullable", MethodType.methodType(rendu)).asType(MethodType.methodType(Object.class));
            visible = lookup.findVirtual(rendu, "isBoxVisible",
              MethodType.methodType(boolean.class, double.class, double.class, double.class, double.class, double.class, double.class))
              .asType(MethodType.methodType(boolean.class, Object.class, double.class, double.class, double.class, double.class, double.class, double.class));
        }
        catch (final ReflectiveOperationException | LinkageError e)
        {
            // Without Sodium the casino is drawn as its author wants
            instance = null;
        }
        INSTANCE = instance;
        VISIBLE = visible;
    }

    private static final ClassValue<Boolean> DU_CASINO = new ClassValue<>()
    {
        @Override
        protected Boolean computeValue(final Class<?> type)
        {
            return type.getName().startsWith("com.kirri.casino.");
        }
    };

    private CasinoVisible()
    {
    }

    /** Whether this block entity is one of the casino's, in the world shown, and nowhere on the screen. */
    public static boolean cache(final BlockEntity objet)
    {
        if (INSTANCE == null || !DU_CASINO.get(objet.getClass()) || objet.getLevel() != Minecraft.getInstance().level)
        {
            return false;
        }
        try
        {
            final Object rendu = (Object) INSTANCE.invokeExact();
            final BlockPos p = objet.getBlockPos();
            final Vec3 oeil = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (oeil.distanceToSqr(Vec3.atCenterOf(p)) > DEPUIS_LA_RUE * DEPUIS_LA_RUE && !objet.getLevel().canSeeSky(p.above())
                  && objet.getLevel().canSeeSky(BlockPos.containing(oeil)))
            {
                return true;
            }
            return rendu != null && !(boolean) VISIBLE.invokeExact(rendu, (double) (p.getX() - PORTEE), (double) (p.getY() - 1), (double) (p.getZ() - PORTEE),
              (double) (p.getX() + 1 + PORTEE), (double) (p.getY() + 1 + PORTEE), (double) (p.getZ() + 1 + PORTEE));
        }
        catch (final Throwable e)
        {
            return false;
        }
    }
}
