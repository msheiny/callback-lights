package app.callback.lights.helper;

import android.os.FileObserver;
import java.io.File;
import java.util.function.BiConsumer;

/**
 * Reads each file the helper reports, as it arrives. The helper writes under another name and renames, so a
 * file is complete when it shows up. Android calls {@link #onEvent} on a thread of its own.
 */
final class EventWatcher extends FileObserver {
  /** Where a phone number is while it is read. */
  private static final String NUMBER_IN_USE = "number";

  private final HelperFiles files;
  private final BiConsumer<String, String> onArrival;

  /** onArrival gets the name of the file and its first line. */
  EventWatcher(HelperFiles files, BiConsumer<String, String> onArrival) {
    super(files.reportsPath(), FileObserver.MOVED_TO);
    this.files = files;
    this.onArrival = onArrival;
  }

  void start() {
    files.deletePhoneNumbers();
    files.chosenFile(NUMBER_IN_USE).delete();
    startWatching();
  }

  @Override public void onEvent(int event, String name) {
    if (name != null) arrived(name);
  }

  private void arrived(String name) {
    if (!HelperFiles.isPhoneNumber(name)) {
      onArrival.accept(name, files.reported(name));
      return;
    }
    // Phone numbers do not stay behind. Moved away first: the next one may land here while this one is read.
    File number = files.chosenFile(NUMBER_IN_USE);
    boolean alreadyTaken = !files.reportedFile(name).renameTo(number);
    if (alreadyTaken) return;
    String value = HelperFiles.firstLine(number);
    number.delete();
    onArrival.accept(name, value);
  }
}
