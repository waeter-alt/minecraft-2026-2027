package fr.kodistan.interregne.cite.build;

/**
 * The materials of one building, by role. The named sets live in {@link Palettes}; a structure varies one with the
 * {@code with…} methods (a house picks its own roof, plaster and shutters).
 *
 * @param plaster    the infill between the timbers (crépi);
 * @param timber     posts, beams and braces of the timber frame (a log: it is turned along each piece);
 * @param base       stone ground floor and foundations;
 * @param baseAlt    the stone it is sprinkled with (mossy, cracked) so it does not look flat;
 * @param trim       stone corners, sills and steps;
 * @param floor      floors;
 * @param window     glazing (a pane);
 * @param door       doors;
 * @param shutter    shutters and balcony boards (a trapdoor);
 * @param fence      railings and posts;
 * @param chimney    chimney stacks;
 * @param roof       the roof's stairs, slab and full block.
 */
public record Palette(Mat plaster, Mat timber, Mat base, Mat baseAlt, Mat trim, Mat floor, Mat window, Mat door, Mat shutter, Mat fence, Mat chimney,
                      Roof roof)
{
    /**
     * A roof material: the stairs of its slopes, the slab of its ridge, the full block that fills under it.
     */
    public record Roof(Mat stairs, Mat slab, Mat full)
    {
    }

    public Palette withRoof(final Roof r)
    {
        return new Palette(plaster, timber, base, baseAlt, trim, floor, window, door, shutter, fence, chimney, r);
    }

    public Palette withPlaster(final Mat p)
    {
        return new Palette(p, timber, base, baseAlt, trim, floor, window, door, shutter, fence, chimney, roof);
    }

    public Palette withShutter(final Mat s)
    {
        return new Palette(plaster, timber, base, baseAlt, trim, floor, window, door, s, fence, chimney, roof);
    }

    public Palette withTimber(final Mat t)
    {
        return new Palette(plaster, t, base, baseAlt, trim, floor, window, door, shutter, fence, chimney, roof);
    }

    public Palette withDoor(final Mat d)
    {
        return new Palette(plaster, timber, base, baseAlt, trim, floor, window, d, shutter, fence, chimney, roof);
    }
}
