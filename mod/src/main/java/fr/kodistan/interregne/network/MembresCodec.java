package fr.kodistan.interregne.network;

import net.minecraft.network.FriendlyByteBuf;

import javax.annotation.Nullable;
import java.util.UUID;

/** Small helpers shared by the town-members payloads. */
final class MembresCodec
{
    static final int TEXTE = 256;
    /** A skin's textures property: base64 JSON (value) and Mojang's signature; both run past 256 characters. */
    static final int TEXTURES = 32767;

    static void writeUuid(final FriendlyByteBuf buf, @Nullable final UUID id)
    {
        buf.writeBoolean(id != null);
        if (id != null)
        {
            buf.writeUUID(id);
        }
    }

    @Nullable
    static UUID readUuid(final FriendlyByteBuf buf)
    {
        return buf.readBoolean() ? buf.readUUID() : null;
    }

    static String texte(@Nullable final String s)
    {
        return s == null ? "" : s;
    }

    private MembresCodec()
    {
    }
}
