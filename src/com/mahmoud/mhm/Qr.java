package com.mahmoud.mhm;

import java.util.ArrayList;

/**
 * Minimal QR Code encoder (byte mode, error correction L or M, versions 1–40), following the
 * ISO/IEC 18004 algorithm as in Project Nayuki's reference implementation. Pure Java.
 */
public final class Qr {
    public static final int ECC_L = 0, ECC_M = 1;
    public final int version, size;
    private final boolean[][] mod, fn;
    private final int ecl;

    private static final int[][] ECC_PER_BLOCK = {
            {-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30},
            {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28}};
    private static final int[][] NUM_BLOCKS = {
            {-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25},
            {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49}};
    private static final int[] FORMAT_ECL = {1, 0};   // L = 01, M = 00

    public boolean get(int x, int y) { return x >= 0 && y >= 0 && x < size && y < size && mod[y][x]; }

    /** Encodes UTF-8 text; returns null when it is too long for a QR code. */
    public static Qr text(String s, int ecl) {
        try { return bytes(s.getBytes("UTF-8"), ecl); } catch (Exception e) { return null; }
    }

    public static Qr bytes(byte[] data, int ecl) {
        int ver = 0;
        for (int v = 1; v <= 40; v++) {
            int cap = dataCodewords(v, ecl) * 8;
            int used = 4 + (v <= 9 ? 8 : 16) + data.length * 8;
            if (used <= cap) { ver = v; break; }
        }
        if (ver == 0) return null;
        // bit stream: mode, length, data, terminator, padding
        ArrayList<Boolean> bb = new ArrayList<>();
        bits(bb, 4, 4);
        bits(bb, data.length, ver <= 9 ? 8 : 16);
        for (byte b : data) bits(bb, b & 0xFF, 8);
        int cap = dataCodewords(ver, ecl) * 8;
        bits(bb, 0, Math.min(4, cap - bb.size()));
        bits(bb, 0, (8 - bb.size() % 8) % 8);
        for (int pad = 0xEC; bb.size() < cap; pad ^= 0xEC ^ 0x11) bits(bb, pad, 8);
        byte[] cw = new byte[bb.size() / 8];
        for (int i = 0; i < bb.size(); i++) if (bb.get(i)) cw[i >>> 3] |= (byte) (1 << (7 - (i & 7)));
        return new Qr(ver, ecl, cw);
    }

    private static void bits(ArrayList<Boolean> bb, int val, int len) {
        for (int i = len - 1; i >= 0; i--) bb.add(((val >>> i) & 1) != 0);
    }

    private Qr(int ver, int ecl, byte[] dataCodewords) {
        version = ver;
        this.ecl = ecl;
        size = ver * 4 + 17;
        mod = new boolean[size][size];
        fn = new boolean[size][size];
        drawFunctionPatterns();
        byte[] all = addEccAndInterleave(dataCodewords);
        drawCodewords(all);
        int best = 0;
        long minPenalty = Long.MAX_VALUE;
        for (int m = 0; m < 8; m++) {
            applyMask(m);
            drawFormatBits(m);
            long p = penalty();
            if (p < minPenalty) { best = m; minPenalty = p; }
            applyMask(m);   // undo (XOR)
        }
        applyMask(best);
        drawFormatBits(best);
    }

    // ------------------------------------------------------------ function patterns
    private void set(int x, int y, boolean dark) { mod[y][x] = dark; fn[y][x] = true; }

    private void drawFunctionPatterns() {
        for (int i = 0; i < size; i++) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0); }
        finder(3, 3); finder(size - 4, 3); finder(3, size - 4);
        int[] al = alignmentPositions();
        int n = al.length;
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++)
                if (!(i == 0 && j == 0 || i == 0 && j == n - 1 || i == n - 1 && j == 0)) alignment(al[i], al[j]);
        drawFormatBits(0);
        drawVersion();
    }

    private void finder(int x, int y) {
        for (int dy = -4; dy <= 4; dy++)
            for (int dx = -4; dx <= 4; dx++) {
                int d = Math.max(Math.abs(dx), Math.abs(dy)), xx = x + dx, yy = y + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) set(xx, yy, d != 2 && d != 4);
            }
    }

    private void alignment(int x, int y) {
        for (int dy = -2; dy <= 2; dy++)
            for (int dx = -2; dx <= 2; dx++) set(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
    }

    private int[] alignmentPositions() {
        if (version == 1) return new int[0];
        int num = version / 7 + 2;
        int step = version == 32 ? 26 : (version * 4 + num * 2 + 1) / (num * 2 - 2) * 2;
        int[] r = new int[num];
        r[0] = 6;
        for (int i = num - 1, pos = size - 7; i >= 1; i--, pos -= step) r[i] = pos;
        return r;
    }

    private void drawFormatBits(int mask) {
        int data = FORMAT_ECL[ecl] << 3 | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = (data << 10 | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) set(8, i, bit(bits, i));
        set(8, 7, bit(bits, 6));
        set(8, 8, bit(bits, 7));
        set(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) set(14 - i, 8, bit(bits, i));
        for (int i = 0; i < 8; i++) set(size - 1 - i, 8, bit(bits, i));
        for (int i = 8; i < 15; i++) set(8, size - 15 + i, bit(bits, i));
        set(8, size - 8, true);
    }

    private void drawVersion() {
        if (version < 7) return;
        int rem = version;
        for (int i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        int bits = version << 12 | rem;
        for (int i = 0; i < 18; i++) {
            boolean b = bit(bits, i);
            int a = size - 11 + i % 3, c = i / 3;
            set(a, c, b);
            set(c, a, b);
        }
    }

    private static boolean bit(int x, int i) { return ((x >>> i) & 1) != 0; }

    // ------------------------------------------------------------ data
    private static int rawModules(int ver) {
        int r = (16 * ver + 128) * ver + 64;
        if (ver >= 2) {
            int num = ver / 7 + 2;
            r -= (25 * num - 10) * num - 55;
            if (ver >= 7) r -= 36;
        }
        return r;
    }

    private static int dataCodewords(int ver, int ecl) { return rawModules(ver) / 8 - ECC_PER_BLOCK[ecl][ver] * NUM_BLOCKS[ecl][ver]; }

    private byte[] addEccAndInterleave(byte[] data) {
        int numBlocks = NUM_BLOCKS[ecl][version], eccLen = ECC_PER_BLOCK[ecl][version];
        int raw = rawModules(version) / 8;
        int numShort = numBlocks - raw % numBlocks, shortLen = raw / numBlocks;
        byte[][] blocks = new byte[numBlocks][];
        byte[] div = rsDivisor(eccLen);
        for (int i = 0, k = 0; i < numBlocks; i++) {
            int datLen = shortLen - eccLen + (i < numShort ? 0 : 1);
            byte[] dat = new byte[datLen];
            System.arraycopy(data, k, dat, 0, datLen);
            k += datLen;
            byte[] ecc = rsRemainder(dat, div);
            byte[] block = new byte[shortLen + 1];
            System.arraycopy(dat, 0, block, 0, datLen);
            System.arraycopy(ecc, 0, block, block.length - eccLen, eccLen);
            blocks[i] = block;
        }
        byte[] out = new byte[raw];
        int n = 0;
        for (int i = 0; i < blocks[0].length; i++)
            for (int j = 0; j < numBlocks; j++)
                if (i != shortLen - eccLen || j >= numShort) out[n++] = blocks[j][i];
        return out;
    }

    private static byte[] rsDivisor(int degree) {
        byte[] r = new byte[degree];
        r[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < r.length; j++) {
                r[j] = (byte) gfMul(r[j] & 0xFF, root);
                if (j + 1 < r.length) r[j] ^= r[j + 1];
            }
            root = gfMul(root, 0x02);
        }
        return r;
    }

    private static byte[] rsRemainder(byte[] data, byte[] div) {
        byte[] r = new byte[div.length];
        for (byte b : data) {
            int factor = (b ^ r[0]) & 0xFF;
            System.arraycopy(r, 1, r, 0, r.length - 1);
            r[r.length - 1] = 0;
            for (int i = 0; i < r.length; i++) r[i] ^= (byte) gfMul(div[i] & 0xFF, factor);
        }
        return r;
    }

    private static int gfMul(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z & 0xFF;
    }

    private void drawCodewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++)
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!fn[y][x] && i < data.length * 8) {
                        mod[y][x] = bit(data[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
        }
    }

    private void applyMask(int m) {
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                boolean inv;
                switch (m) {
                    case 0: inv = (x + y) % 2 == 0; break;
                    case 1: inv = y % 2 == 0; break;
                    case 2: inv = x % 3 == 0; break;
                    case 3: inv = (x + y) % 3 == 0; break;
                    case 4: inv = (x / 3 + y / 2) % 2 == 0; break;
                    case 5: inv = x * y % 2 + x * y % 3 == 0; break;
                    case 6: inv = (x * y % 2 + x * y % 3) % 2 == 0; break;
                    default: inv = ((x + y) % 2 + x * y % 3) % 2 == 0; break;
                }
                if (inv && !fn[y][x]) mod[y][x] = !mod[y][x];
            }
    }

    /** Simplified penalty (runs, 2×2 blocks, finder-like patterns, balance) — enough to avoid bad masks. */
    private long penalty() {
        long p = 0;
        for (int pass = 0; pass < 2; pass++)
            for (int a = 0; a < size; a++) {
                int run = 0; boolean last = false; int hist = 0;
                for (int b = 0; b < size; b++) {
                    boolean c = pass == 0 ? mod[a][b] : mod[b][a];
                    if (b > 0 && c == last) { run++; if (run == 5) p += 3; else if (run > 5) p++; }
                    else run = 1;
                    last = c;
                    hist = ((hist << 1) | (c ? 1 : 0)) & 0x7FF;
                    if (b >= 10 && (hist == 0x05D || hist == 0x5D0)) p += 40;
                }
            }
        int dark = 0;
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++) {
                if (mod[y][x]) dark++;
                if (x < size - 1 && y < size - 1) {
                    boolean c = mod[y][x];
                    if (c == mod[y][x + 1] && c == mod[y + 1][x] && c == mod[y + 1][x + 1]) p += 3;
                }
            }
        int total = size * size;
        int k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1;
        p += Math.max(0, k) * 10L;
        return p;
    }
}
