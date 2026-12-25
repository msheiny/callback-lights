package app.callback.lights;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * The internet, as the app finds it: answers every https request itself and keeps a list of them.
 * Java takes one handler factory per process, and Robolectric loads this class once per Android version. So the
 * factory asks a system property for whoever answers now; without one, https fails as if there were no network.
 */
final class ScreenInternet {
  private static final String ANSWERS = "lights.test.https";

  /** Method, address and User-Agent of each request. */
  final List<String> asked = new CopyOnWriteArrayList<>();
  /** The Location header of an answer; null for none. */
  volatile String redirect;
  /** The body of an answer; null for no network. */
  volatile String body;
  private volatile CountDownLatch held = new CountDownLatch(0);

  void start() {
    install();
    Function<URL, URLConnection> answers = Request::new;
    System.getProperties().put(ANSWERS, answers);
  }

  void stop() {
    release();
    System.getProperties().remove(ANSWERS);
  }

  /** Requests get no answer until release. */
  void hold() { held = new CountDownLatch(1); }

  void release() { held.countDown(); }

  private static void install() {
    Properties p = System.getProperties();
    synchronized (p) {
      if (p.containsKey(ANSWERS + ".installed")) return;
      URL.setURLStreamHandlerFactory(protocol -> !protocol.equals("https") ? null : new URLStreamHandler() {
        @SuppressWarnings("unchecked")
        @Override protected URLConnection openConnection(URL u) throws IOException {
          Object answers = System.getProperties().get(ANSWERS);
          if (answers == null) throw new IOException("no network in tests");
          return ((Function<URL, URLConnection>) answers).apply(u);
        }
      });
      p.put(ANSWERS + ".installed", "yes");
    }
  }

  private final class Request extends HttpURLConnection {
    Request(URL u) { super(u); }

    @Override public void connect() throws IOException {
      if (connected) return;
      asked.add(getRequestMethod() + " " + url
        + (getRequestProperty("User-Agent") == null ? "" : " as " + getRequestProperty("User-Agent"))
        + (getInstanceFollowRedirects() ? "" : ", not followed"));
      connected = true;
      try {
        if (!held.await(20, TimeUnit.SECONDS)) throw new IOException("never released");
      } catch (InterruptedException e) {
        throw new IOException(e);
      }
    }

    @Override public String getHeaderField(String name) {
      try {
        connect();
      } catch (IOException e) {
        return null;
      }
      return name.equals("Location") ? redirect : null;
    }

    @Override public InputStream getInputStream() throws IOException {
      connect();
      if (body == null) throw new IOException("no network");
      return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
    }

    @Override public void disconnect() {}
    @Override public boolean usingProxy() { return false; }
  }
}
