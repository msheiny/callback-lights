package app.callback.lights.front;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Finds cities by name at open-meteo.com, where the forecast comes from too. */
public final class CitySearch {
  private static final String ADDRESS =
    "https://geocoding-api.open-meteo.com/v1/search?count=20&language=en&format=json&name=";
  private static final int TIMEOUT_MILLIS = 15_000;

  /** Countries where temperatures are in Fahrenheit. */
  private static final List<String> FAHRENHEIT =
    Arrays.asList("US", "PR", "GU", "VI", "AS", "MP", "BS", "BZ", "KY", "PW", "FM", "MH", "LR");

  private CitySearch() { }

  /** Cities that begin as typed; null without internet. Waits for the answer: not for the main thread. */
  public static List<FoundCity> search(String typed) {
    try {
      return parse(download(ADDRESS + URLEncoder.encode(typed, "UTF-8")));
    } catch (IOException | JSONException e) {
      return null;
    }
  }

  private static String download(String address) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
    connection.setConnectTimeout(TIMEOUT_MILLIS);
    connection.setReadTimeout(TIMEOUT_MILLIS);
    connection.setRequestProperty("User-Agent", "Lights");
    ByteArrayOutputStream answer = new ByteArrayOutputStream();
    try (InputStream in = connection.getInputStream()) {
      byte[] buffer = new byte[8192];
      for (int read = in.read(buffer); read > 0; read = in.read(buffer)) answer.write(buffer, 0, read);
    } finally {
      connection.disconnect();
    }
    return answer.toString("UTF-8");
  }

  static List<FoundCity> parse(String json) throws JSONException {
    List<FoundCity> cities = new ArrayList<>();
    JSONArray results = new JSONObject(json).optJSONArray("results");
    if (results == null) return cities;
    for (int i = 0; i < results.length(); i++) {
      JSONObject result = results.getJSONObject(i);
      if (isTown(result)) cities.add(city(result));
    }
    return cities;
  }

  /** The search also finds airports and mountains. */
  private static boolean isTown(JSONObject result) {
    return result.optString("feature_code", "PPL").startsWith("PPL");
  }

  private static FoundCity city(JSONObject result) throws JSONException {
    String name = withoutSeparators(result.getString("name"));
    double latitude = result.getDouble("latitude");
    double longitude = result.getDouble("longitude");
    String scale = FAHRENHEIT.contains(result.optString("country_code")) ? "|F" : "";
    String place = String.format(Locale.US, "%s|%.2f|%.2f%s", name, latitude, longitude, scale);
    String region = result.optString("admin1");
    String country = result.optString("country");
    boolean regionHelps = !region.isEmpty() && !region.equals(name);
    return new FoundCity(place, name, regionHelps ? region + ", " + country : country);
  }

  /** The name goes into a file where these characters mean something. */
  private static String withoutSeparators(String name) {
    return name.replaceAll("[|;\"\\\\\\p{Cntrl}]", " ").trim();
  }
}
