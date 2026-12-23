package fr.kodistan.interregne.client.hut.membres;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import fr.kodistan.interregne.client.ui.Palette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A player's face (head and hat layer) in a thin dark frame, as the members' screens draw it. A player online gives
 * the skin the client already has; one offline gives it through the {@code textures} property the server remembered
 * at their last login, loaded once in the background; until it arrives, or when it is unknown, the default skin of
 * their UUID shows.
 */
public final class Tetes
{
    /** Washed over a face that cannot be chosen (« Déjà dans une ville »). */
    private static final int GRIS = 0x99DCC48E;
    private static final Map<UUID, GameProfile> PROFILS = new HashMap<>();

    private Tetes()
    {
    }

    public static void dessine(final GuiGraphics graphics, final UUID uuid, final String nom, final String texValeur, final String texSignature,
      final int x, final int y, final int taille, final boolean gris)
    {
        graphics.renderOutline(x - 1, y - 1, taille + 2, taille + 2, Palette.EDGE);
        PlayerFaceRenderer.draw(graphics, peau(uuid, nom, texValeur, texSignature), x, y, taille);
        if (gris)
        {
            graphics.fill(x, y, x + taille, y + taille, GRIS);
        }
    }

    public static PlayerSkin peau(final UUID uuid, final String nom, final String texValeur, final String texSignature)
    {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() != null)
        {
            final PlayerInfo info = minecraft.getConnection().getPlayerInfo(uuid);
            if (info != null)
            {
                return info.getSkin();
            }
        }
        if (texValeur == null || texValeur.isEmpty())
        {
            return DefaultPlayerSkin.get(uuid);
        }
        final GameProfile profil = PROFILS.computeIfAbsent(uuid, id -> {
            final GameProfile p = new GameProfile(id, nom.isEmpty() ? "?" : nom);
            p.getProperties().put("textures", new Property("textures", texValeur, texSignature == null || texSignature.isEmpty() ? null : texSignature));
            return p;
        });
        // Loads in the background the first time, the default skin meanwhile
        return minecraft.getSkinManager().getInsecureSkin(profil);
    }
}
