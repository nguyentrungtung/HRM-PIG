package vn.hrmpig.attendance.internal.service.punch;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.shared.BusinessException;

/** Pure IPv4/IPv6 CIDR parser and matcher. */
final class CidrMatcher {

  private CidrMatcher() {}

  static void validate(String raw) {
    parse(raw);
  }

  static boolean matchesAny(List<String> cidrs, String clientIp) {
    if (cidrs.isEmpty() || clientIp == null || clientIp.isBlank()) {
      return false;
    }
    byte[] clientBytes = parseAddressBytes(clientIp.strip());
    if (clientBytes == null) {
      return false;
    }
    for (String cidr : cidrs) {
      if (matchesCidr(parse(cidr), clientBytes)) {
        return true;
      }
    }
    return false;
  }

  private static Cidr parse(String raw) {
    String[] parts = raw.split("/", -1);
    if (parts.length > 2) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_LOCATION_CONFIG, "Invalid CIDR: " + raw);
    }
    byte[] network = parseAddressBytes(parts[0]);
    if (network == null) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_LOCATION_CONFIG, "Invalid IP address: " + raw);
    }
    int prefixLength = parsePrefixLength(parts, network.length * 8, raw);
    return new Cidr(network, prefixLength);
  }

  private static int parsePrefixLength(String[] parts, int maxBits, String raw) {
    if (parts.length == 1) {
      return maxBits;
    }
    try {
      int prefix = Integer.parseInt(parts[1]);
      if (prefix < 0 || prefix > maxBits) {
        throw new BusinessException(
            AttendanceErrorCode.INVALID_LOCATION_CONFIG, "Invalid CIDR prefix range: " + raw);
      }
      return prefix;
    } catch (NumberFormatException ex) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_LOCATION_CONFIG, "Invalid CIDR prefix: " + raw);
    }
  }

  private static byte[] parseAddressBytes(String ip) {
    int pct = ip.indexOf('%');
    String clean = pct >= 0 ? ip.substring(0, pct) : ip;
    try {
      return InetAddress.getByName(clean).getAddress();
    } catch (UnknownHostException ex) {
      return null;
    }
  }

  private static boolean matchesCidr(Cidr cidr, byte[] candidate) {
    if (cidr.network().length != candidate.length) {
      return false;
    }
    int fullBytes = cidr.prefixLength() / 8;
    int remainingBits = cidr.prefixLength() % 8;
    for (int i = 0; i < fullBytes; i++) {
      if (cidr.network()[i] != candidate[i]) {
        return false;
      }
    }
    if (remainingBits > 0) {
      int mask = 0xFF << (8 - remainingBits);
      return (cidr.network()[fullBytes] & mask) == (candidate[fullBytes] & mask);
    }
    return true;
  }

  private record Cidr(byte[] network, int prefixLength) {}
}
