package vn.hrmpig.document.internal.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A fixed file header (magic bytes) that identifies a format (BR-22, TASK-063): one or more byte
 * runs at given offsets, optionally only for some extensions (formats whose header is too short or
 * shared, like {@code BM} for BMP or the OLE2 container of DOC/XLS/PPT).
 */
record FileSignature(String mime, Set<String> extensions, List<Part> parts) {

  /** {@code bytes} expected at {@code offset}. */
  record Part(int offset, byte[] bytes) {}

  static final List<FileSignature> ALL = build();

  /** The MIME type of the first signature {@code head} matches, or null. */
  static String match(byte[] head, String ext) {
    for (FileSignature sig : ALL) {
      if (sig.matches(head, ext)) {
        return sig.mime();
      }
    }
    return null;
  }

  boolean matches(byte[] head, String ext) {
    if (!extensions.isEmpty() && !extensions.contains(ext)) {
      return false;
    }
    for (Part part : parts) {
      if (!startsAt(head, part.offset(), part.bytes())) {
        return false;
      }
    }
    return true;
  }

  static boolean startsAt(byte[] head, int offset, byte[] expected) {
    if (head.length < offset + expected.length) {
      return false;
    }
    for (int i = 0; i < expected.length; i++) {
      if (head[offset + i] != expected[i]) {
        return false;
      }
    }
    return true;
  }

  static byte[] hex(String hex) {
    byte[] out = new byte[hex.length() / 2];
    for (int i = 0; i < out.length; i++) {
      out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
    }
    return out;
  }

  private static byte[] ascii(String text) {
    return text.getBytes(StandardCharsets.US_ASCII);
  }

  private static List<FileSignature> build() {
    List<FileSignature> all = new ArrayList<>();
    add(all, "application/pdf", ascii("%PDF-"));
    add(all, "image/png", hex("89504e470d0a1a0a"));
    add(all, "image/jpeg", hex("ffd8ff"));
    add(all, "image/gif", ascii("GIF87a"));
    add(all, "image/gif", ascii("GIF89a"));
    add(all, "image/tiff", hex("49492a00"));
    add(all, "image/tiff", hex("4d4d002a"));
    add(all, "application/rtf", ascii("{\\rtf"));
    add(all, "application/vnd.rar", hex("526172211a07"));
    add(all, "application/x-7z-compressed", hex("377abcaf271c"));
    all.add(
        new FileSignature(
            "image/webp",
            Set.of(),
            List.of(new Part(0, ascii("RIFF")), new Part(8, ascii("WEBP")))));
    for (String brand : List.of("heic", "heix", "hevc", "hevx")) {
      all.add(isoMedia("image/heic", brand));
    }
    for (String brand : List.of("mif1", "msf1", "heim", "heis")) {
      all.add(isoMedia("image/heif", brand));
    }
    // "BM" is only two bytes: trusted together with the extension
    all.add(new FileSignature("image/bmp", Set.of("bmp", "dib"), parts(0, ascii("BM"))));
    byte[] ole2 = hex("d0cf11e0a1b11ae1");
    all.add(new FileSignature("application/msword", Set.of("doc"), parts(0, ole2)));
    all.add(new FileSignature("application/vnd.ms-excel", Set.of("xls"), parts(0, ole2)));
    all.add(new FileSignature("application/vnd.ms-powerpoint", Set.of("ppt"), parts(0, ole2)));
    return List.copyOf(all);
  }

  private static void add(List<FileSignature> all, String mime, byte[] magic) {
    all.add(new FileSignature(mime, Set.of(), parts(0, magic)));
  }

  /** ISO base media file (HEIF family): {@code ftyp} box at 4, major brand at 8. */
  private static FileSignature isoMedia(String mime, String brand) {
    return new FileSignature(
        mime, Set.of(), List.of(new Part(4, ascii("ftyp")), new Part(8, ascii(brand))));
  }

  private static List<Part> parts(int offset, byte[] bytes) {
    return List.of(new Part(offset, bytes));
  }
}
