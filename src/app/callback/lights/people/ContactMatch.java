package app.callback.lights.people;

import java.text.Normalizer;
import java.util.Locale;

/** Compares phone numbers and names the way people write them. */
public final class ContactMatch {
  /** Shorter numbers, such as 112, have to be the same from the first digit. */
  private static final int MIN_COMMON_DIGITS = 7;

  private ContactMatch() { }

  /**
   * Whether this is the same number, written at home (060 123 4567) or from abroad (+381 60 123 4567).
   * Android's own lookup needs to know the country for that.
   */
  static boolean sameNumber(String a, String b) {
    String x = significantDigits(a);
    String y = significantDigits(b);
    if (x.equals(y)) return !x.isEmpty();
    return Math.min(x.length(), y.length()) >= MIN_COMMON_DIGITS && (x.endsWith(y) || y.endsWith(x));
  }

  private static String significantDigits(String number) {
    return number.replaceAll("\\D", "").replaceFirst("^0+", "");
  }

  /**
   * Whether any word of the name, and what follows it, starts as typed. Accents do not matter: c finds č.
   * What is typed has to be in small letters.
   */
  public static boolean nameMatches(String name, String typed) {
    String plain = withoutAccents(name);
    String start = typed.trim();
    for (int i = 0; i < plain.length(); i++) {
      boolean startsWord = i == 0 || !Character.isLetterOrDigit(plain.charAt(i - 1));
      if (startsWord && plain.startsWith(start, i)) return true;
    }
    return false;
  }

  /** Small letters without accents. Those that Unicode does not take apart are replaced one by one. */
  private static String withoutAccents(String name) {
    return Normalizer.normalize(name, Normalizer.Form.NFD)
      .replaceAll("\\p{M}", "")
      .toLowerCase(Locale.ROOT)
      .replace('đ', 'd')
      .replace('ø', 'o')
      .replace('ł', 'l');
  }
}
