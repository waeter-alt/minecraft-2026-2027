package fr.kodistan.interregne.client.shader;

import fr.kodistan.interregne.client.shader.ShaderTier.Tier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShaderTierTest
{
    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
      "NVIDIA GeForce RTX 4070 Ti SUPER/PCIe/SSE2;HAUT",
      "NVIDIA GeForce RTX 3050 Laptop GPU/PCIe/SSE2;HAUT",
      "NVIDIA GeForce RTX 2050/PCIe/SSE2;MOYEN",
      "NVIDIA RTX A2000/PCIe/SSE2;HAUT",
      "NVIDIA GeForce GTX 1660 SUPER/PCIe/SSE2;HAUT",
      "NVIDIA GeForce GTX 1650/PCIe/SSE2;MOYEN",
      "NVIDIA GeForce GTX 1080/PCIe/SSE2;HAUT",
      "NVIDIA GeForce GTX 1060 6GB/PCIe/SSE2;MOYEN",
      "NVIDIA GeForce GTX 1050 Ti/PCIe/SSE2;BAS",
      "NVIDIA GeForce GTX 970/PCIe/SSE2;MOYEN",
      "NVIDIA GeForce GTX 960/PCIe/SSE2;BAS",
      "NVIDIA GeForce MX450/PCIe/SSE2;BAS",
      "NVIDIA GeForce GT 1030/PCIe/SSE2;BAS",
      "AMD Radeon RX 6600;HAUT",
      "AMD Radeon RX 7900 XTX;HAUT",
      "AMD Radeon RX 9070 XT;HAUT",
      "AMD Radeon RX 6500 XT;MOYEN",
      "AMD Radeon RX 5500 XT;MOYEN",
      "Radeon RX 580 Series;MOYEN",
      "AMD Radeon RX 550 Series;BAS",
      "AMD Radeon RX Vega 64;HAUT",
      "AMD Radeon 780M;MOYEN",
      "AMD Radeon 680M;BAS",
      "AMD Radeon(TM) Graphics;BAS",
      "AMD Radeon Vega 8 Graphics;BAS",
      "Intel(R) Iris(R) Xe Graphics;BAS",
      "Intel(R) UHD Graphics 620;AUCUN",
      "Intel(R) HD Graphics 520;AUCUN",
      "Intel(R) Arc(TM) A770 Graphics;HAUT",
      "Intel(R) Arc(TM) B580 Graphics;HAUT",
      "Intel(R) Arc(TM) A380 Graphics;MOYEN",
      "Intel(R) Arc(TM) Graphics;BAS",
      "Apple M1;MOYEN",
      "Apple M2 Max;HAUT",
      "Mesa Intel(R) UHD Graphics 630 (CFL GT2);AUCUN",
      "llvmpipe (LLVM 15.0.7, 256 bits);AUCUN",
      "Microsoft Basic Render Driver;AUCUN",
    })
    void cardsGetTheirTier(final String renderer, final Tier expected)
    {
        assertEquals(expected, ShaderTier.forRenderer(renderer), renderer);
    }

    @Test
    void unknownCardGetsTheMiddle()
    {
        assertEquals(Tier.MOYEN, ShaderTier.forRenderer(""));
        assertEquals(Tier.MOYEN, ShaderTier.forRenderer(null));
    }

    @Test
    void normalizeIgnoresCommentsAndOrder()
    {
        assertEquals(ShaderTier.normalize("# a\nB=1\n\nA=2\r\n"), ShaderTier.normalize("A=2\nB=1"));
    }

    @Test
    void onlyThePacksOrOurOwnFileIsReplaced()
    {
        final String shipped = "# Kodistan\nX=1\n";
        final String moyen = "Y=2\n";
        assertTrue(ShaderTier.ours(null, shipped, null), "no file yet");
        assertTrue(ShaderTier.ours("X=1", shipped, null), "the pack's file, rewritten by Iris without comments");
        assertTrue(ShaderTier.ours("Y=2\n", shipped, moyen), "what the mod wrote last time");
        assertFalse(ShaderTier.ours("X=1\nZ=3", shipped, moyen), "the player changed an option");
        assertFalse(ShaderTier.ours("Y=2", shipped, null), "the player picked a profile before the mod ever wrote one");
    }

    @Test
    void highTierIsExactlyWhatThePackInstalls() throws IOException
    {
        // The tests do not run from mod/: walk up to the repository
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.isDirectory(root.resolve("launcher/pack")))
        {
            root = root.getParent();
        }
        assertTrue(root != null, "repository root not found");
        final String pack = Files.readString(root.resolve("launcher/pack/shaderpacks/Solas Shader V3.9.zip.txt"), StandardCharsets.UTF_8);
        final String haut = Files.readString(root.resolve("mod/src/main/resources/assets/interregne/shader/solas/haut.txt"), StandardCharsets.UTF_8);
        assertEquals(ShaderTier.normalize(pack), ShaderTier.normalize(haut));
    }
}
