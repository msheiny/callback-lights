package app.callback.lights;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.util.ArrayList;
import java.util.List;
import org.robolectric.Robolectric;

/** The phone's contacts: names, each with a number. */
public class ScreenContacts extends ContentProvider {
  private final List<String[]> people = new ArrayList<>();

  static void install(String... names) {
    ScreenContacts c = Robolectric.setupContentProvider(ScreenContacts.class, "com.android.contacts");
    for (int i = 0; i < names.length; i++) c.people.add(new String[]{names[i], "+3816012345" + (10 + i)});
  }

  @Override public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) {
    MatrixCursor q = new MatrixCursor(columns);
    if (!uri.equals(Phone.CONTENT_URI)) return q;
    for (String[] p : people) {
      MatrixCursor.RowBuilder row = q.newRow();
      for (String c : columns)
        row.add(c.equals(Phone.NUMBER) ? p[1] : c.equals(Phone.DISPLAY_NAME_PRIMARY) ? p[0] : null);
    }
    return q;
  }

  @Override public boolean onCreate() { return true; }
  @Override public String getType(Uri uri) { return null; }
  @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
  @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }

  @Override public int update(Uri uri, ContentValues v, String where, String[] args) {
    throw new UnsupportedOperationException();
  }
}
