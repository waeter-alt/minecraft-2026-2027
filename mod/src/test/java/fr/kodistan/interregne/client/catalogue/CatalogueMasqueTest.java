package fr.kodistan.interregne.client.catalogue;

import fr.kodistan.interregne.colony.BuildingUnlocks;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The catalogue leaves out what the server refuses at every level (R52: the University), and nothing it counts. */
class CatalogueMasqueTest
{
    @BeforeAll
    static void bootstrap()
    {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void lUniversiteNEstPasAuCatalogue()
    {
        assertTrue(CatalogueIndex.masque("university"));
        BuildingUnlocks.rules().stream().filter(BuildingUnlocks.Rule::counted).forEach(rule -> assertFalse(CatalogueIndex.masque(rule.id()), rule.id()));
    }
}
