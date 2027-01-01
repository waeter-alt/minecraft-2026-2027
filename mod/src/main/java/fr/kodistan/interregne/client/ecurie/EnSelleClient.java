package fr.kodistan.interregne.client.ecurie;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * In the saddle, on the client: the view goes behind the rider when they mount and comes back when they dismount. It is only
 * set at those two moments, so a player who prefers first person keeps the key to choose it.
 */
@EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT)
public final class EnSelleClient
{
    private static final String LISTE   = "key.icys-better-horses.manage";
    private static final String SIFFLET = "key.icys-better-horses.call";
    private static final String CHARGE  = "key.icys-better-horses.charge";

    private static boolean enSelle;
    /** The view was first person before mounting, and is to be given back. */
    private static boolean aRendre;

    private EnSelleClient()
    {
    }

    @SubscribeEvent
    public static void onTick(final ClientTickEvent.Post event)
    {
        final Minecraft mc = Minecraft.getInstance();
        final boolean monte = mc.player != null && mc.player.getVehicle() instanceof AbstractHorse;
        if (monte == enSelle)
        {
            return;
        }
        enSelle = monte;
        if (monte)
        {
            aRendre = mc.options.getCameraType().isFirstPerson();
            if (aRendre)
            {
                vue(mc, CameraType.THIRD_PERSON_BACK);
            }
        }
        else if (aRendre)
        {
            aRendre = false;
            vue(mc, CameraType.FIRST_PERSON);
        }
    }

    private static void vue(final Minecraft mc, final CameraType type)
    {
        if (mc.options.getCameraType() != type)
        {
            mc.options.setCameraType(type);
            mc.levelRenderer.needsUpdate();
        }
    }

    /**
     * Frees the keys the horse mod and the rest of the pack both want, on the pairs where one press would do two things: its own
     * list on the diplomacy key (our boxes replace that list, switched off in the mod's settings), vanilla's social window on the
     * whistle, and the charge switch on the backpack's key. A player who moved one of them elsewhere is left alone.
     */
    public static void delierTouches(final Minecraft minecraft)
    {
        delier(minecraft, LISTE, "key.interregne.diplomatie");
        delier(minecraft, "key.socialInteractions", SIFFLET);
        delier(minecraft, CHARGE, "keybind.sophisticatedbackpacks.open_backpack");
    }

    /** The whistle's key, as the player's keyboard writes it; empty when it has none. */
    public static String toucheSifflet()
    {
        final KeyMapping sifflet = touche(Minecraft.getInstance(), SIFFLET);
        return sifflet == null ? "" : fr.kodistan.interregne.client.touches.Touches.nom(sifflet);
    }

    private static void delier(final Minecraft minecraft, final String perdante, final String gagnante)
    {
        final KeyMapping perd = touche(minecraft, perdante);
        final KeyMapping gagne = touche(minecraft, gagnante);
        if (perd == null || gagne == null || perd.isUnbound() || !perd.getKey().equals(gagne.getKey()) || perd.getKeyModifier() != gagne.getKeyModifier())
        {
            return;
        }
        perd.setKey(InputConstants.UNKNOWN);
        KeyMapping.resetMapping();
        minecraft.options.save();
        InterregneMod.LOGGER.info("[Touches] {} déliée : elle partageait {} avec {}", perdante, gagne.getTranslatedKeyMessage().getString(), gagnante);
    }

    @Nullable
    private static KeyMapping touche(final Minecraft minecraft, final String nom)
    {
        for (final KeyMapping mapping : minecraft.options.keyMappings)
        {
            if (mapping.getName().equals(nom))
            {
                return mapping;
            }
        }
        return null;
    }
}
