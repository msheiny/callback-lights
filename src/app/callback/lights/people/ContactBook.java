package app.callback.lights.people;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.RawContacts;
import android.util.Log;
import app.callback.lights.rules.RuleStore;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The phone's contacts, which Sailfish shares with Android, and whose rule goes with them. Only names are ever
 * kept. Each call asks Android again; without the permission there is nobody.
 */
public final class ContactBook {
  private final Context context;
  private final ContentResolver resolver;
  private final RuleStore rules;

  public ContactBook(Context context) {
    this.context = context;
    resolver = context.getContentResolver();
    rules = new RuleStore(context);
  }

  public boolean isAllowed() {
    return context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
  }

  /** Everyone with a phone number, each name once, in order. */
  public Collection<String> names() { return names(null); }

  /** The key of the rule that the owner of this number has for an event, or null. */
  public String ruleForNumber(String event, String number) {
    if (number.isEmpty() || rules.people(event).isEmpty()) return null;
    for (String name : names(number)) {
      String key = rules.findPerson(event, null, name);
      if (key != null) return key;
    }
    return null;
  }

  /**
   * The key of the rule of whoever has the same number as this name, or null. One person is often in the
   * contacts twice, or under another name in a messenger, and the messenger shows the other one.
   */
  public String ruleForSameNumber(String app, String name) {
    if (!isAllowed() || rules.people(app).isEmpty()) return null;
    List<Entry> entries = entries();
    for (Entry named : entries) {
      if (!named.isCalled(name)) continue;
      for (Entry entry : entries) {
        if (!ContactMatch.sameNumber(named.number, entry.number)) continue;
        String key = rules.findPerson(app, null, entry.name);
        if (key == null) key = rules.findPerson(app, null, entry.nameAtSource);
        if (key != null) return key;
      }
    }
    return null;
  }

  /** One phone number in the contacts, with the names that go with it. */
  private static final class Entry {
    final String name;
    /** What the source of the contact, such as WhatsApp, calls them; may be empty. */
    final String nameAtSource;
    final String number;

    Entry(String name, String nameAtSource, String number) {
      this.name = name;
      this.nameAtSource = nameAtSource;
      this.number = number;
    }

    boolean isCalled(String other) { return name.equals(other) || nameAtSource.equals(other); }
  }

  private List<Entry> entries() {
    List<Entry> entries = new ArrayList<>();
    Map<Long, String> namesAtSource = new HashMap<>();
    String[] sourceColumns = {RawContacts._ID, RawContacts.DISPLAY_NAME_PRIMARY};
    String[] phoneColumns = {Phone.RAW_CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER};
    try (Cursor sources = query(RawContacts.CONTENT_URI, sourceColumns);
         Cursor phones = query(Phone.CONTENT_URI, phoneColumns)) {
      while (sources != null && sources.moveToNext()) {
        namesAtSource.put(sources.getLong(0), trimmed(sources.getString(1)));
      }
      while (phones != null && phones.moveToNext()) {
        String number = phones.getString(2);
        if (number == null) continue;
        String nameAtSource = trimmed(namesAtSource.get(phones.getLong(0)));
        entries.add(new Entry(trimmed(phones.getString(1)), nameAtSource, number));
      }
    } catch (RuntimeException e) {
      logFailure(e);
    }
    return entries;
  }

  /** Names of everyone, or only of those with this number. */
  private Collection<String> names(String number) {
    Set<String> names = new TreeSet<>(Collator.getInstance()::compare);
    if (!isAllowed()) return names;
    try (Cursor phones = query(Phone.CONTENT_URI, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER)) {
      while (phones != null && phones.moveToNext()) {
        String name = trimmed(phones.getString(0));
        String theirs = phones.getString(1);
        boolean wanted = number == null || theirs != null && ContactMatch.sameNumber(theirs, number);
        if (!name.isEmpty() && wanted) names.add(name);
      }
    } catch (RuntimeException e) {
      logFailure(e);
    }
    return names;
  }

  private Cursor query(Uri table, String... columns) {
    return resolver.query(table, columns, null, null, null);
  }

  /** The contacts are another app's: it can fail in any way, and then there are just fewer names. */
  private static void logFailure(RuntimeException e) {
    Log.w("Lights", "contacts: " + e.getClass().getSimpleName());
  }

  private static String trimmed(String text) { return text == null ? "" : text.trim(); }
}
