package app.callback.lights.ui.pages;

import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;

/** Help for the front screen: what its pages show and what the volume keys do there. */
final class GuidePage extends Page {
  /** One page of the front screen: its picture, its name and a few lines about it. */
  private static final class Topic {
    final String picture;
    final String title;
    final String[] lines;

    Topic(String picture, String title, String... lines) {
      this.picture = picture;
      this.title = title;
      this.lines = lines;
    }
  }

  private static final String WEATHER = "weather";
  private static final String EXAMPLE_CITY = "Zagreb";

  private static final Topic[] TOPICS = {
    new Topic("clock", "Clock",
      "Date, time, battery, signal.",
      "Volume up: next page.",
      "Volume down: page before."),
    new Topic("message", "Messages, missed calls",
      "Volume down: clear it.",
      "It asks first: down again is",
      "yes, up is no."),
    new Topic("call", "Calls",
      "Who is calling, also from",
      "WhatsApp and other apps.",
      "Open the phone to answer."),
    new Topic("alarm", "Alarm",
      "When it rings, volume up or",
      "down snoozes it. You set it",
      "in the phone's own Clock."),
    new Topic("music", "Music",
      "Volume up: next song.",
      "Volume down: song before.",
      "Held a moment: other pages."),
    new Topic(WEATHER, "Weather",
      "Your cities, after the clock",
      "and the alarm. Pick them on",
      "the Weather row, up to three."),
    new Topic("charge", "Charging, low battery",
      "Comes by itself when you",
      "plug in, and when 15 % or",
      "less is left.")};

  /** So many fit on the screen. The selected row is the topic at the top. */
  private static final int VISIBLE = 3;
  private static final float TOPICS_TOP = 48;
  private static final float TOPIC_HEIGHT = 112;

  GuidePage(Navigator navigator) { super(navigator); }

  @Override public String title() { return "What it shows"; }

  @Override public int rowCount() { return TOPICS.length - VISIBLE + 1; }

  @Override public void back() { navigator.open(new FrontPage(navigator, 0)); }

  @Override public void draw(Painter painter) {
    for (int i = 0; i < VISIBLE; i++) {
      drawTopic(painter, TOPICS[selected + i], TOPICS_TOP + i * TOPIC_HEIGHT);
    }
    boolean moreAbove = selected > 0;
    boolean moreBelow = selected < rowCount() - 1;
    String arrows = (moreAbove ? "\u25b2" : "") + (moreBelow ? " \u25bc" : "");
    painter.textRight(arrows, Painter.RIGHT, painter.height() - 16, 15, Palette.TEAL, 60);
    onTapAnywhere(painter, () -> navigator.moveSelection(1));
  }

  private static void drawTopic(Painter painter, Topic topic, float y) {
    painter.frontPreview(y, topic.picture, topic.picture.equals(WEATHER) ? EXAMPLE_CITY : "", true);
    painter.previewTitle(y + 20, topic.title);
    painter.previewNote(y + 44, topic.lines);
  }
}
