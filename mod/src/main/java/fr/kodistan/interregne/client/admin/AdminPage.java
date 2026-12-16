package fr.kodistan.interregne.client.admin;

import net.minecraft.client.gui.GuiGraphics;

/**
 * One page of the admin window: it asks the server for what it shows, and draws its body from a y, returning the y
 * below its last line. mouseY is off-screen when the mouse is outside the body.
 */
abstract class AdminPage
{
    final AdminScreen s;

    AdminPage(final AdminScreen screen)
    {
        this.s = screen;
    }

    void request()
    {
    }

    abstract int render(GuiGraphics graphics, int mouseX, int mouseY, int x, int y, int width);

    static String duree(final long seconds)
    {
        if (seconds >= 86_400)
        {
            final long days = seconds / 86_400;
            final long hours = seconds % 86_400 / 3600;
            return hours == 0 ? days + " j" : days + " j " + hours + " h";
        }
        if (seconds >= 3600)
        {
            final long minutes = seconds % 3600 / 60;
            return seconds / 3600 + " h" + (minutes == 0 ? "" : " " + (minutes < 10 ? "0" : "") + minutes);
        }
        if (seconds >= 60)
        {
            return seconds / 60 + " min";
        }
        return seconds + " s";
    }

    static String chrono(final long seconds)
    {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }
}
