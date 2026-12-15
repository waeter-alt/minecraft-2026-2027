package fr.kodistan.interregne.client.camera;

import net.minecraft.client.CameraType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SansVueDeFaceTest
{
    /** One press as the game plays it: the vanilla cycle, then the correction at the end of the tick. */
    private static CameraType presser(final CameraType type)
    {
        return SansVueDeFace.corriger(type.cycle());
    }

    @Test
    void laToucheAlterneEntrePremierePersonneEtVueDeDos()
    {
        CameraType type = CameraType.FIRST_PERSON;
        final List<CameraType> vues = new ArrayList<>();
        for (int i = 0; i < 6; i++)
        {
            type = presser(type);
            vues.add(type);
        }
        assertEquals(List.of(CameraType.THIRD_PERSON_BACK, CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK, CameraType.FIRST_PERSON,
          CameraType.THIRD_PERSON_BACK, CameraType.FIRST_PERSON), vues);
    }

    @Test
    void uneVueImposeeParLeCodeResteTelleQuelle()
    {
        assertEquals(CameraType.FIRST_PERSON, SansVueDeFace.corriger(CameraType.FIRST_PERSON));
        assertEquals(CameraType.THIRD_PERSON_BACK, SansVueDeFace.corriger(CameraType.THIRD_PERSON_BACK));
        assertEquals(CameraType.FIRST_PERSON, SansVueDeFace.corriger(CameraType.THIRD_PERSON_FRONT));
    }

    /** Two presses inside the same tick go through the front view: the tick still ends on first person, as with two taps. */
    @Test
    void deuxAppuisDansLeMemeTick()
    {
        assertEquals(CameraType.FIRST_PERSON, SansVueDeFace.corriger(CameraType.FIRST_PERSON.cycle().cycle()));
    }
}
