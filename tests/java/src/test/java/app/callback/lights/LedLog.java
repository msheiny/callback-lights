package app.callback.lights;

import static org.junit.Assert.*;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/** Keeps every write to the LED file, in order: a named pipe takes the place of the file. */
public class LedLog implements AutoCloseable {
  private final RandomAccessFile pipe;

  public LedLog(File led) throws Exception {
    assertTrue(led.delete());
    assertEquals(0, new ProcessBuilder("mkfifo", led.getPath()).inheritIO().start().waitFor());
    pipe = new RandomAccessFile(led, "rw"); // open for both, so that neither side waits for the other
  }

  /** What was written since the last call, as it is. */
  public String raw() {
    try {
      FileInputStream in = new FileInputStream(pipe.getFD());
      byte[] b = new byte[in.available()];
      if (b.length > 0) pipe.readFully(b);
      return new String(b, StandardCharsets.US_ASCII);
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** The same in short: "0=ff 3=00" is light 0 to full, then light 3 off. */
  public String next() {
    String s = raw();
    assertTrue(s, s.matches("(0x0[0-4] 0x[0-9a-f]{2}\n)*"));
    return s.replaceAll("0x0(.) 0x(..)\n", "$1=$2 ").trim();
  }

  @Override public void close() throws IOException { pipe.close(); }
}
