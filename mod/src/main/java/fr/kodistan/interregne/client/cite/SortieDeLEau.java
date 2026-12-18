package fr.kodistan.interregne.client.cite;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.client.music.ClientMusic;
import fr.kodistan.interregne.music.CityZone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The imperial city's canals and basins have quays a full block above the water: vanilla's swim-out boost (0.3) never lifts
 * a player over them, so whoever fell in had to drown to get out (j3-tricheur, five times; j2 lost there too). Inside the
 * city's zone, swimming into a quay with jump held lifts him over it, as a ladder would. Client side: the player's own
 * movement is his client's.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class SortieDeLEau
{
    /** Upward speed given while climbing: enough for a full block above the water's surface. */
    static final double ELAN = 0.42;

    /** How high above his feet the way over the quay must be free (a quay one block above the surface, plus the bobbing). */
    static final double HAUTEUR = 1.3;

    private SortieDeLEau()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        final LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || !player.isInWater() || !player.horizontalCollision || !player.input.jumping
            || player.getAbilities().flying)
        {
            return;
        }
        final CityZone zone = ClientMusic.cityZone();
        if (zone == null || !zone.contains(minecraft.level.dimension().location().toString(), player.getX(), player.getZ(), false))
        {
            return;
        }
        final Vec3 vers = player.getLookAngle().multiply(1, 0, 1);
        if (vers.lengthSqr() < 1.0E-4)
        {
            return;
        }
        final Vec3 pas = vers.normalize().scale(0.5);
        if (!minecraft.level.noCollision(player, player.getBoundingBox().move(pas.x, HAUTEUR, pas.z)))
        {
            return;
        }
        final Vec3 v = player.getDeltaMovement();
        if (v.y < ELAN)
        {
            player.setDeltaMovement(v.x, ELAN, v.z);
        }
    }
}
