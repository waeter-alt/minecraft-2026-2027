package fr.kodistan.interregne.client.cite.foule;

import fr.kodistan.interregne.InterregneMod;
import fr.kodistan.interregne.cite.foule.Dialogues;
import fr.kodistan.interregne.cite.shop.Vendors;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

import java.util.List;
import java.util.Optional;

/**
 * A right-click on a passer-by of the crowd, within {@link #PORTEE} blocks: it stops, turns to the player for three
 * seconds and says one of its role's lines, shown in grey in this player's chat only (nothing goes over the network: the
 * crowd exists on this client alone). A block or a real entity nearer under the crosshair keeps the click.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class FouleInteraction
{
    public static final double PORTEE = 4;
    private static final int ARRET = 60;

    private FouleInteraction()
    {
    }

    @SubscribeEvent
    public static void onUse(final InputEvent.InteractionKeyMappingTriggered event)
    {
        final Minecraft mc = Minecraft.getInstance();
        if (!event.isUseItem() || mc.player == null || mc.level == null || !FouleClient.actif())
        {
            return;
        }
        double portee = PORTEE;
        final Vec3 oeil = mc.player.getEyePosition(1f);
        final HitResult hit = mc.hitResult;
        if (hit != null && hit.getType() == HitResult.Type.ENTITY)
        {
            return;
        }
        if (hit != null && hit.getType() == HitResult.Type.BLOCK)
        {
            portee = Math.min(portee, hit.getLocation().distanceTo(oeil));
        }
        final Vec3 fin = oeil.add(mc.player.getViewVector(1f).scale(portee));
        int choisi = -1;
        double meilleur = Double.MAX_VALUE;
        for (int i = 0; i < FouleClient.nombre(); i++)
        {
            final double x = FouleClient.x(i, 1f);
            final double y = FouleClient.y(i, 1f);
            final double z = FouleClient.z(i, 1f);
            if (Math.abs(x - oeil.x) > portee + 1 || Math.abs(z - oeil.z) > portee + 1)
            {
                continue;
            }
            // As tall as drawn: a child's model is 18/32 of an adult's
            final double haut = 1.8 * FouleClient.taille(i) * (FouleClient.enfant(i) ? FouleSkins.HAUTEUR_ENFANT / (double) FouleSkins.HAUTEUR : 1);
            final Optional<Vec3> touche = new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + haut, z + 0.3).clip(oeil, fin);
            if (touche.isPresent() && touche.get().distanceToSqr(oeil) < meilleur)
            {
                meilleur = touche.get().distanceToSqr(oeil);
                choisi = i;
            }
        }
        if (choisi < 0)
        {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        final String role = FouleClient.role(choisi);
        FouleClient.parler(choisi, ARRET);
        final List<Dialogues.Replique> lignes = Dialogues.de(role);
        if (!lignes.isEmpty())
        {
            final String texte = lignes.get(mc.level.random.nextInt(lignes.size())).texte();
            mc.gui.getChat().addMessage(Component.literal(Vendors.name(role) + " : « " + texte + " »").withStyle(ChatFormatting.GRAY));
        }
    }
}
