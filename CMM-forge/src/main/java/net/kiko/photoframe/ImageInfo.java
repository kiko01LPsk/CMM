package net.kiko.photoframe;

/** Reads the size of a PNG, JPEG, GIF or BMP straight from its header (no decoding), so huge or fake images can be refused cheaply. */
public final class ImageInfo {

    /** Biggest picture accepted: 8 MB of file, at most 8192 pixels on a side and 40 million pixels in all. */
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    public static final int MAX_SIDE = 8192;
    public static final long MAX_PIXELS = 40_000_000L;

    private ImageInfo() {}

    /** {width, height}, or null if the bytes are not a PNG, JPEG, GIF or BMP. */
    public static int[] size(byte[] d) {
        if (d == null || d.length < 26) return null;
        // PNG
        if ((d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') {
            return new int[]{be32(d, 16), be32(d, 20)};
        }
        // GIF
        if (d[0] == 'G' && d[1] == 'I' && d[2] == 'F') {
            return new int[]{le16(d, 6), le16(d, 8)};
        }
        // BMP
        if (d[0] == 'B' && d[1] == 'M') {
            return new int[]{le32(d, 18), Math.abs(le32(d, 22))};
        }
        // JPEG: walk the markers until a "start of frame"
        if ((d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8) {
            int i = 2;
            while (i + 9 < d.length) {
                if ((d[i] & 0xFF) != 0xFF) { i++; continue; }
                int marker = d[i + 1] & 0xFF;
                if (marker == 0xFF) { i++; continue; }
                if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) { i += 2; continue; }
                int len = ((d[i + 2] & 0xFF) << 8) | (d[i + 3] & 0xFF);
                boolean sof = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
                if (sof) return new int[]{((d[i + 7] & 0xFF) << 8) | (d[i + 8] & 0xFF), ((d[i + 5] & 0xFF) << 8) | (d[i + 6] & 0xFF)};
                if (len < 2) return null;
                i += 2 + len;
            }
        }
        return null;
    }

    /** null if fine, otherwise the reason it is refused. */
    public static String check(byte[] data) {
        if (data.length > MAX_BYTES) return "That picture is bigger than 8 MB.";
        int[] s = size(data);
        if (s == null) return "Only PNG, JPG, GIF and BMP pictures work.";
        if (s[0] <= 0 || s[1] <= 0 || s[0] > MAX_SIDE || s[1] > MAX_SIDE || (long) s[0] * s[1] > MAX_PIXELS) {
            return "That picture is too large in pixels (at most 8192 on a side).";
        }
        return null;
    }

    private static int be32(byte[] d, int o) {
        return ((d[o] & 0xFF) << 24) | ((d[o + 1] & 0xFF) << 16) | ((d[o + 2] & 0xFF) << 8) | (d[o + 3] & 0xFF);
    }

    private static int le16(byte[] d, int o) { return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8); }

    private static int le32(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8) | ((d[o + 2] & 0xFF) << 16) | ((d[o + 3] & 0xFF) << 24);
    }
}
