import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The single source of the jpack (jolt-pack) logo: Jolt's tile with its two cut corners, folded into a parcel by two inner
 * edges, with Jolt's J on the front. The tile and the J are the numbers of Jolt's {@code tools/MakeIcon.java}.
 *
 * <pre>
 *   java tools/MakeLogo.java logo.svg        the vector logo
 *   java tools/MakeLogo.java logo.ico        Windows icon: 16, 20, 24, 32, 40, 48, 64, 128 and 256 px
 *   java tools/MakeLogo.java logo.png 256    one PNG of the given size (.github/icon.png is this one)
 * </pre>
 *
 * Never edit a generated file by hand: change this and regenerate.
 */
public final class MakeLogo {

    private static final String FRONT_COLOR = "#F4511E", TOP_COLOR = "#FF8A50", SIDE_COLOR = "#BF360C";

    // ---- the parcel, on a 256 x 256 canvas ----
    private static final double TILE_INSET = 8, TILE_SIZE = 240;
    /** How deep the parcel is: Jolt's corner cut, so that the outline is exactly Jolt's tile. */
    private static final double DEPTH = 60;

    // ---- the J, as Jolt draws it ----
    private static final double BAR_LENGTH = 92, BAR_Y = 56;
    private static final double[][] STEM = {{174, 56}, {174, 94}, {146, 120}, {146, 150}};
    private static final double HOOK_R = 38, HOOK_CY = 150;
    /** Moves Jolt's mark to the middle of the canvas. */
    private static final double SHIFT = 6;

    // ---- the J on the front face: heavier and larger at tiny sizes (24 px and below) ----
    private static final double STROKE = 38, SMALL_STROKE = 42;
    private static final double SCALE = 0.8, SMALL_SCALE = 0.86;

    private static final List<Integer> ICO_SIZES = List.of(16, 20, 24, 32, 40, 48, 64, 128, 256);

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        String name = out.getName();
        if (name.endsWith(".svg")) {
            Files.writeString(out.toPath(), svg());
        } else if (name.endsWith(".ico")) {
            Files.write(out.toPath(), ico());
        } else {
            ImageIO.write(render(args.length > 1 ? Integer.parseInt(args[1]) : 256), "png", out);
        }
    }

    // ---- the faces ----

    /** The whole outline, painted in the side's colour: the top and the front go over it, so no seam shows between faces. */
    private static double[][] outline() {
        double from = TILE_INSET, to = TILE_INSET + TILE_SIZE;
        return new double[][] {{from + DEPTH, from}, {to, from}, {to, to - DEPTH}, {to - DEPTH, to}, {from, to}, {from, from + DEPTH}};
    }

    private static double[][] top() {
        double from = TILE_INSET, to = TILE_INSET + TILE_SIZE;
        return new double[][] {{from, from + DEPTH}, {from + DEPTH, from}, {to, from}, {to - DEPTH, from + DEPTH}};
    }

    private static double[][] front() {
        double from = TILE_INSET, to = TILE_INSET + TILE_SIZE;
        return new double[][] {{from, from + DEPTH}, {to - DEPTH, from + DEPTH}, {to - DEPTH, to}, {from, to}};
    }

    private static Path2D polygon(double[][] corners) {
        Path2D path = new Path2D.Double();
        path.moveTo(corners[0][0], corners[0][1]);
        for (int i = 1; i < corners.length; i++) {
            path.lineTo(corners[i][0], corners[i][1]);
        }
        path.closePath();
        return path;
    }

    // ---- the mark ----

    /** The right end of the bar: flush with the right edge of the stem. */
    private static double barEnd(double stroke) {
        return STEM[0][0] + stroke / 2;
    }

    /** The centre line of the J (bar, stem, hook), where Jolt has it: in the middle of the canvas. */
    private static Path2D centreLine(double stroke) {
        Path2D path = new Path2D.Double();
        path.moveTo(barEnd(stroke) - BAR_LENGTH, BAR_Y);
        path.lineTo(barEnd(stroke), BAR_Y);
        path.moveTo(STEM[0][0], STEM[0][1]);
        for (int i = 1; i < STEM.length; i++) {
            path.lineTo(STEM[i][0], STEM[i][1]);
        }
        double footX = STEM[STEM.length - 1][0];
        path.append(new Arc2D.Double(footX - 2 * HOOK_R, HOOK_CY - HOOK_R, 2 * HOOK_R, 2 * HOOK_R, 0, -180, Arc2D.OPEN), true);
        path.transform(AffineTransform.getTranslateInstance(SHIFT, SHIFT));
        return path;
    }

    /** Takes the J from the middle of the canvas to the middle of the front face, scaled down. */
    private static AffineTransform ontoFront(double scale) {
        double centreX = TILE_INSET + (TILE_SIZE - DEPTH) / 2;
        double centreY = TILE_INSET + DEPTH + (TILE_SIZE - DEPTH) / 2;
        AffineTransform at = AffineTransform.getTranslateInstance(centreX, centreY);
        at.scale(scale, scale);
        at.translate(-128, -128);
        return at;
    }

    // ---- SVG ----

    static String svg() {
        double footX = STEM[STEM.length - 1][0];
        StringBuilder stem = new StringBuilder();
        for (int i = 1; i < STEM.length; i++) {
            stem.append(String.format(Locale.ROOT, " L%.0f %.0f", STEM[i][0] + SHIFT, STEM[i][1] + SHIFT));
        }
        String mark = String.format(Locale.ROOT, "M%.0f %.0f H%.0f M%.0f %.0f%s A%.0f %.0f 0 0 1 %.0f %.0f",
                barEnd(STROKE) - BAR_LENGTH + SHIFT, BAR_Y + SHIFT, barEnd(STROKE) + SHIFT,
                STEM[0][0] + SHIFT, STEM[0][1] + SHIFT, stem, HOOK_R, HOOK_R, footX - 2 * HOOK_R + SHIFT, HOOK_CY + SHIFT);
        AffineTransform at = ontoFront(SCALE);
        return String.format(Locale.ROOT, """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256">
                  <title>jpack logo</title>
                  <!-- the parcel: its outline in the side's colour, then the top and the front over it -->
                  <path d="%s" fill="%s"/>
                  <path d="%s" fill="%s"/>
                  <path d="%s" fill="%s"/>
                  <!-- Jolt's J: top bar, stem and hook -->
                  <path d="%s" fill="none" stroke="#fff" stroke-width="%.0f" stroke-linejoin="miter" transform="matrix(%.2f 0 0 %.2f %.1f %.1f)"/>
                </svg>
                """, data(outline()), SIDE_COLOR, data(top()), TOP_COLOR, data(front()), FRONT_COLOR,
                mark, STROKE, SCALE, SCALE, at.getTranslateX(), at.getTranslateY());
    }

    private static String data(double[][] corners) {
        StringBuilder d = new StringBuilder();
        for (double[] corner : corners) {
            d.append(String.format(Locale.ROOT, "%s%.0f %.0f ", d.isEmpty() ? "M" : "L", corner[0], corner[1]));
        }
        return d.append('Z').toString();
    }

    // ---- bitmaps ----

    /** The logo at {@code size} pixels square, with a transparent background outside the parcel. */
    static BufferedImage render(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(size / 256.0, size / 256.0);

        g.setPaint(Color.decode(SIDE_COLOR));
        g.fill(polygon(outline()));
        g.setPaint(Color.decode(TOP_COLOR));
        g.fill(polygon(top()));
        g.setPaint(Color.decode(FRONT_COLOR));
        g.fill(polygon(front()));
        g.setPaint(Color.WHITE);
        g.fill(glyph(size));
        g.dispose();
        return image;
    }

    /** The J as a filled shape, in its place on the front face. */
    private static Shape glyph(int size) {
        double width = size <= 24 ? SMALL_STROKE : STROKE;
        Shape stroked = new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 4).createStrokedShape(centreLine(width));
        return ontoFront(size <= 24 ? SMALL_SCALE : SCALE).createTransformedShape(stroked);
    }

    /** A Windows icon with one pre-rendered image per size, every one stored as PNG. */
    static byte[] ico() throws Exception {
        List<byte[]> images = new ArrayList<>();
        for (int size : ICO_SIZES) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(render(size), "png", bytes);
            images.add(bytes.toByteArray());
        }
        int offset = 6 + 16 * ICO_SIZES.size();
        ByteBuffer out = ByteBuffer.allocate(offset + images.stream().mapToInt(b -> b.length).sum()).order(ByteOrder.LITTLE_ENDIAN);
        out.putShort((short) 0).putShort((short) 1).putShort((short) ICO_SIZES.size()); // reserved, type 1 = icon, count
        for (int i = 0; i < ICO_SIZES.size(); i++) {
            int size = ICO_SIZES.get(i);
            out.put((byte) (size >= 256 ? 0 : size)).put((byte) (size >= 256 ? 0 : size)); // width, height (0 means 256)
            out.put((byte) 0).put((byte) 0);                                               // palette size, reserved
            out.putShort((short) 1).putShort((short) 32);                                   // planes, bits per pixel
            out.putInt(images.get(i).length).putInt(offset);
            offset += images.get(i).length;
        }
        for (byte[] image : images) {
            out.put(image);
        }
        return out.array();
    }
}
