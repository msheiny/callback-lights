package app.callback.lights;

import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.RawContacts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;

/** The phone's contacts, with people the test puts in. */
public class AddressBook extends ContentProvider {
  private final List<Map<String, Object>> phones = new ArrayList<>(), sources = new ArrayList<>();
  private boolean broken;

  /** Empty, and with the permission to read it. */
  public static AddressBook install() {
    shadowOf((Application) RuntimeEnvironment.getApplication())
      .grantPermissions(Manifest.permission.READ_CONTACTS);
    return Robolectric.setupContentProvider(AddressBook.class, ContactsContract.AUTHORITY);
  }

  public static void forbid() {
    shadowOf((Application) RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.READ_CONTACTS);
  }

  /** Every question from here on fails. */
  public void breakDown() { broken = true; }

  public AddressBook add(String name, String number) { return add(name, null, number); }

  /** source: what the app this contact comes from calls them; null when it has nothing to say. */
  public AddressBook add(String name, String source, String number) {
    long id = phones.size() + 1;
    Map<String, Object> phone = new HashMap<>(), raw = new HashMap<>();
    phone.put(Phone.RAW_CONTACT_ID, id);
    phone.put(Phone.DISPLAY_NAME_PRIMARY, name);
    phone.put(Phone.NUMBER, number);
    phones.add(phone);
    raw.put(RawContacts._ID, id);
    raw.put(RawContacts.DISPLAY_NAME_PRIMARY, source);
    if (source != null) sources.add(raw);
    return this;
  }

  @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) {
    if (broken) throw new IllegalStateException("broken");
    List<Map<String, Object>> rows;
    if (uri.equals(Phone.CONTENT_URI)) rows = phones;
    else if (uri.equals(RawContacts.CONTENT_URI)) rows = sources;
    else throw new AssertionError("unknown " + uri);
    MatrixCursor c = new MatrixCursor(columns);
    for (Map<String, Object> row : rows) {
      MatrixCursor.RowBuilder r = c.newRow();
      for (String column : columns) r.add(row.get(column));
    }
    return c;
  }

  @Override public boolean onCreate() { return true; }
  @Override public String getType(Uri uri) { return null; }
  @Override public Uri insert(Uri uri, ContentValues v) { throw new AssertionError("the app only reads"); }

  @Override public int update(Uri uri, ContentValues v, String where, String[] args) {
    throw new AssertionError("the app only reads");
  }

  @Override public int delete(Uri uri, String where, String[] args) {
    throw new AssertionError("the app only reads");
  }
}
