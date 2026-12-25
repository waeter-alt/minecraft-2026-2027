package fr.kodistan.interregne.client.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatAuDessusTest
{
    @Test
    void auDessusDeLArmureSeulementLaOuIlLaToucherait()
    {
        assertEquals(230, ChatAuDessus.bas(230, 332, 480, 270, 49), "cœurs seuls : comme avant");
        assertEquals(220, ChatAuDessus.bas(230, 332, 480, 270, 59), "au-dessus de l'armure");
        assertEquals(500, ChatAuDessus.bas(500, 332, 960, 540, 59), "à côté des rangées");
    }
}
