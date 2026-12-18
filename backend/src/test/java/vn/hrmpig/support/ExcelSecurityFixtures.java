package vn.hrmpig.support;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Shared hostile-workbook fixtures for SEC-14 tests (zip bomb, XXE, corrupted ZIP headers). */
public final class ExcelSecurityFixtures {

  private ExcelSecurityFixtures() {}

  /** Builds a ZIP archive whose single entry expands to {@code megabytes} MiB of zeros. */
  public static byte[] zipBomb(int megabytes) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      byte[] chunk = new byte[1024 * 1024];
      for (int i = 0; i < megabytes; i++) {
        zip.write(chunk);
      }
      zip.closeEntry();
    }
    return out.toByteArray();
  }

  /**
   * Builds a 2-entry ZIP archive whose first entry has a tampered local-header CRC32 followed by a
   * second entry, so a fail-open ZIP scanner would abort on entry #1 and let entry #2 reach POI.
   */
  public static byte[] corruptedEarlyCrcZip(int secondEntryMegabytes) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      byte[] firstData = "entry1-header-payload".getBytes(StandardCharsets.UTF_8);
      CRC32 crc = new CRC32();
      crc.update(firstData);
      ZipEntry first = new ZipEntry("early.txt");
      first.setMethod(ZipEntry.STORED);
      first.setSize(firstData.length);
      first.setCompressedSize(firstData.length);
      first.setCrc(crc.getValue());
      zip.putNextEntry(first);
      zip.write(firstData);
      zip.closeEntry();

      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      byte[] chunk = new byte[1024 * 1024];
      for (int i = 0; i < secondEntryMegabytes; i++) {
        zip.write(chunk);
      }
      zip.closeEntry();
    }
    byte[] bytes = out.toByteArray();
    // Local file header layout: 0..3 signature, 14..17 CRC-32 of entry #1 (STORED -> no descriptor)
    bytes[14] = (byte) (bytes[14] ^ 0xFF);
    return bytes;
  }

  /** Builds a ZIP whose first entry payload is corrupted so its CRC mismatches the directory. */
  public static byte[] corruptedEntryPayloadZip() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      byte[] payload = "stored-entry-data-for-crc-check".getBytes(StandardCharsets.UTF_8);
      CRC32 crc = new CRC32();
      crc.update(payload);
      ZipEntry first = new ZipEntry("xl/worksheets/sheet1.xml");
      first.setMethod(ZipEntry.STORED);
      first.setSize(payload.length);
      first.setCompressedSize(payload.length);
      first.setCrc(crc.getValue());
      zip.putNextEntry(first);
      zip.write(payload);
      zip.closeEntry();
    }
    byte[] bytes = out.toByteArray();
    // Local header is 30 bytes + 24-byte filename ("xl/worksheets/sheet1.xml") -> byte 54 is data
    bytes[54] = (byte) (bytes[54] ^ 0xFF);
    return bytes;
  }

  /** Injects a DOCTYPE/ENTITY XXE declaration and entity reference into {@code sheet1.xml}. */
  public static byte[] injectXxe(byte[] xlsx, String externalUri) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(xlsx));
        ZipOutputStream zip = new ZipOutputStream(out)) {
      ZipEntry entry;
      while ((entry = in.getNextEntry()) != null) {
        byte[] content = in.readAllBytes();
        if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
          String xml = new String(content, StandardCharsets.UTF_8);
          String doctype = "<!DOCTYPE worksheet [<!ENTITY xxe SYSTEM \"" + externalUri + "\">]>";
          int declEnd = xml.indexOf("?>");
          xml =
              declEnd >= 0
                  ? xml.substring(0, declEnd + 2) + doctype + xml.substring(declEnd + 2)
                  : doctype + xml;
          xml =
              xml.replace(
                  "<sheetData>",
                  "<sheetData><row r=\"99\"><c r=\"A99\" t=\"inlineStr\"><is><t>&xxe;</t></is>"
                      + "</c></row>");
          content = xml.getBytes(StandardCharsets.UTF_8);
        }
        zip.putNextEntry(new ZipEntry(entry.getName()));
        zip.write(content);
        zip.closeEntry();
      }
    }
    return out.toByteArray();
  }
}
