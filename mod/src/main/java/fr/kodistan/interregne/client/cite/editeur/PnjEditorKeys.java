package fr.kodistan.interregne.client.cite.editeur;

import com.mojang.blaze3d.platform.InputConstants;
import fr.kodistan.interregne.InterregneMod;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The NPC editor's keys, all rebindable in the controls, all on keys no vanilla action uses (arrows, Page Up/Down, End,
 * Home, Enter, Ctrl+Z, Insert, F7), so the game takes none of them while editing. Escape keeps its pause menu. Only F7
 * is always listening; the others act in the editor mode alone ({@link #EDITION}).
 */
public final class PnjEditorKeys
{
    private static final String CATEGORY = "key.categories.interregne";

    /**
     * The editing keys only act while the editor mode is on: the rest of the time the arrows, Page Up/Down and the others
     * stay free for any mod that uses them (Shoulder Surfing moves its camera with them, in its own view).
     */
    public static final IKeyConflictContext EDITION = new IKeyConflictContext()
    {
        @Override
        public boolean isActive()
        {
            return KeyConflictContext.IN_GAME.isActive() && PnjEditorMode.actif();
        }

        @Override
        public boolean conflicts(final IKeyConflictContext other)
        {
            return this == other;
        }
    };

    public static final KeyMapping BASCULE = new KeyMapping("key.interregne.pnj.bascule", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, CATEGORY);
    public static final KeyMapping AVANT = key("avant", GLFW.GLFW_KEY_UP);
    public static final KeyMapping ARRIERE = key("arriere", GLFW.GLFW_KEY_DOWN);
    public static final KeyMapping GAUCHE = key("gauche", GLFW.GLFW_KEY_LEFT);
    public static final KeyMapping DROITE = key("droite", GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping MONTER = key("monter", GLFW.GLFW_KEY_PAGE_UP);
    public static final KeyMapping DESCENDRE = key("descendre", GLFW.GLFW_KEY_PAGE_DOWN);
    public static final KeyMapping RETICULE = key("reticule", GLFW.GLFW_KEY_END);
    public static final KeyMapping ORIGINE = key("origine", GLFW.GLFW_KEY_HOME);
    public static final KeyMapping ENREGISTRER = key("enregistrer", GLFW.GLFW_KEY_ENTER);
    public static final KeyMapping ANNULER = new KeyMapping("key.interregne.pnj.annuler", EDITION, KeyModifier.CONTROL,
      InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    public static final KeyMapping LISTE = key("liste", GLFW.GLFW_KEY_INSERT);

    public static final List<KeyMapping> ALL = List.of(BASCULE, AVANT, ARRIERE, GAUCHE, DROITE, MONTER, DESCENDRE, RETICULE, ORIGINE, ENREGISTRER, ANNULER, LISTE);

    private PnjEditorKeys()
    {
    }

    private static KeyMapping key(final String name, final int glfw)
    {
        return new KeyMapping("key.interregne.pnj." + name, EDITION, InputConstants.Type.KEYSYM, glfw, CATEGORY);
    }

    @EventBusSubscriber(modid = InterregneMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Register
    {
        @SubscribeEvent
        public static void onKeys(final RegisterKeyMappingsEvent event)
        {
            ALL.forEach(event::register);
        }
    }
}
