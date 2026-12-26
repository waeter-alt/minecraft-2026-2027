package fr.kodistan.interregne.colony;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnseignesTest
{
    private static CompoundTag panneau(final String... lignes)
    {
        final ListTag messages = new ListTag();
        for (final String ligne : lignes)
        {
            messages.add(StringTag.valueOf(ligne));
        }
        final CompoundTag face = new CompoundTag();
        face.put("messages", messages);
        face.putString("color", "black");
        final CompoundTag bloc = new CompoundTag();
        bloc.put("front_text", face);
        return bloc;
    }

    private static List<String> lu(final CompoundTag bloc)
    {
        return bloc.getCompound("front_text").getList("messages", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }

    @Test
    void lEntrepotSeLitEnFrancais()
    {
        // As written in the Fortress warehouse's plan
        final CompoundTag bloc = panneau("{\"text\":\"Warehouse\"}", "{\"text\":\"\"}", "{\"text\":\"\"}", "{\"text\":\"\"}");
        Enseignes.traduire(bloc);
        assertEquals(List.of("\"Entrepôt\"", "\"\"", "\"\"", "\"\""), lu(bloc));
        assertEquals("black", bloc.getCompound("front_text").getString("color"));
    }

    @Test
    void uneEnseigneGardeSaLigneEtUnePhraseTientSurQuatre()
    {
        final CompoundTag mineur = panneau("\"\"", "\"Miner\"", "\"\"", "\"\"");
        Enseignes.traduire(mineur);
        assertEquals("\"Mineur\"", lu(mineur).get(1));
        final CompoundTag tete = panneau("\"Place\"", "{\"text\":\"\",\"extra\":[\"Zombie Head\"]}", "\"here.\"", "\"vvv\"");
        Enseignes.traduire(tete);
        assertEquals(List.of("\"Pose une tête\"", "\"de zombie\"", "\"ici\"", "\"vvv\""), lu(tete));
    }

    @Test
    void unPanneauInconnuResteTelQuel()
    {
        assertNull(Enseignes.lignes("Shin's Whinge"));
        final CompoundTag bloc = panneau("\"Shin's Whinge\"", "\"\"", "\"\"", "\"\"");
        final CompoundTag avant = bloc.copy();
        Enseignes.traduire(bloc);
        assertEquals(avant, bloc);
        Enseignes.traduire(null);
        Enseignes.traduire(new CompoundTag());
    }

    @Test
    void chaqueLigneTientSurLePanneau()
    {
        for (final String ligne : Enseignes.toutes())
        {
            assertTrue(ligne.length() <= 16, ligne);
        }
    }
}
