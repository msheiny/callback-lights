package app.callback.lights.ui.pages;

import android.Manifest;
import app.callback.lights.helper.HelperEvents;
import app.callback.lights.player.Player;
import app.callback.lights.rules.Rule;
import app.callback.lights.rules.RuleKeys;
import app.callback.lights.rules.RuleLabels;
import app.callback.lights.rules.RuleOwner;
import app.callback.lights.ui.Navigator;
import app.callback.lights.ui.Page;
import app.callback.lights.ui.Painter;
import app.callback.lights.ui.Palette;

/** The lights of one app, event or person. Every change is saved at once. */
public final class RuleEditPage extends Page {
  private static final int LAMPS_ROW = 0;
  private static final int ON_ROW = 1;
  private static final int MODE_ROW = 2;
  private static final int TIME_ROW = 3;
  private static final int SPEED_ROW = 4;
  private static final int LEVEL_ROW = 5;
  /** Leads to the people of an app. Not every page has it, and without it the next row takes its place. */
  static final int PEOPLE_ROW = 6;

  private static final int OPTION_COUNT = LEVEL_ROW;
  private static final String[] LAMP_NAMES = {"Red", "Orange", "Yellow", "Green", "Blue"};

  private static final float LAMPS_X = 44;
  private static final float LAMPS_Y = 76;
  private static final float LAMPS_STEP = 58;
  private static final float LAMP_RADIUS = 16;
  private static final float CURSOR_RADIUS = 21;
  /** How bright a light is on the page when it is not chosen, and at least while the rule is tried. */
  private static final float UNCHOSEN = .3f;
  private static final float DARKEST = .18f;

  private static final float OPTIONS_TOP = 134;
  private static final long TEST_FRAME_MILLIS = 50;

  /** Where it is on the list. */
  private final int listRow;
  private final RuleOwner owner;
  private final Rule rule;
  /** The light under the cursor, while the row of the lights is selected. */
  private int lampCursor;

  private RuleEditPage(Navigator navigator, int selected) {
    super(navigator);
    this.selected = selected;
    listRow = session.apps.openedRow();
    owner = session.apps.opened();
    rule = session.rules.load(owner.key);
    lampCursor = rule.lamps == 0 ? 0 : Integer.numberOfTrailingZeros(rule.lamps);
  }

  /** Opens the page of this row of the list. */
  static void open(Navigator navigator, int listRow) { open(navigator, listRow, LAMPS_ROW); }

  /** The same with another row of the page selected than the first. */
  static void open(Navigator navigator, int listRow, int selected) {
    navigator.session.apps.setOpenedRow(listRow);
    navigator.open(new RuleEditPage(navigator, selected));
  }

  /** Whether this app or event can have people: battery and charging are nobody's. */
  private static boolean hasPeople(String key) {
    if (RuleKeys.isPerson(key)) return false;
    if (!RuleKeys.isEvent(key)) return true;
    return key.equals(RuleKeys.CALL) || key.equals(RuleKeys.MISSED_CALL) || key.equals(RuleKeys.SMS);
  }

  private static int removeRow(String key) { return hasPeople(key) ? PEOPLE_ROW + 1 : PEOPLE_ROW; }

  static int rowCount(String key) { return removeRow(key) + 1; }

  @Override public String title() {
    return session.player.canReachLamps() ? owner.name : "Lights can't be reached";
  }

  @Override public String rightKey() { return isTesting() ? "Stop" : "Test"; }

  @Override public boolean needsNotificationAccess() { return true; }

  @Override public int rowCount() { return rowCount(owner.key); }

  @Override public void back() { NotificationsPage.open(navigator, owner.key); }

  private boolean isTesting() { return session.player.isPlaying(Player.TEST); }

  /** Shows the rule on the phone's own lights, or stops that. */
  @Override public void action() {
    if (isTesting()) session.player.stop(Player.TEST);
    else session.player.play(rule, Player.TEST);
  }

  @Override public void ok() {
    if (selected == LAMPS_ROW) toggleLamp(lampCursor);
    else if (selected == removeRow(owner.key)) remove();
    else if (selected == PEOPLE_ROW) choosePerson();
    else change(1);
  }

  @Override public void change(int step) {
    switch (selected) {
      case LAMPS_ROW:
        lampCursor = turned(lampCursor, step, Rule.LAMP_COUNT);
        navigator.redraw();
        return;
      case ON_ROW:
        rule.on = !rule.on;
        break;
      case MODE_ROW:
        rule.mode = turned(rule.mode, step, RuleLabels.MODES.length);
        break;
      case TIME_ROW:
        rule.time = turned(rule.time, step, RuleLabels.TIMES.length);
        break;
      case SPEED_ROW:
        rule.speed = turned(rule.speed, step, RuleLabels.SPEEDS.length);
        break;
      case LEVEL_ROW:
        rule.level = turned(rule.level, step, RuleLabels.LEVELS.length);
        break;
      default:
        return;
    }
    save();
  }

  private void toggleLamp(int lamp) {
    lampCursor = lamp;
    selected = LAMPS_ROW;
    rule.lamps ^= 1 << lamp;
    save();
  }

  private void save() {
    session.player.stop(Player.TEST);
    session.rules.save(owner.key, rule);
    HelperEvents.get(navigator.context()).ruleChanged(owner.key);
    navigator.redraw();
  }

  private void choosePerson() {
    if (!session.contacts.isAllowed()) navigator.requestPermission(Manifest.permission.READ_CONTACTS);
    PeoplePage.open(navigator);
  }

  /** A person loses the rule; an app or event keeps it, and only goes off the list. */
  private void remove() {
    session.player.stop(Player.TEST);
    if (RuleKeys.isPerson(owner.key)) {
      session.rules.removePerson(owner.key);
      NotificationsPage.open(navigator, RuleKeys.appOf(owner.key));
      return;
    }
    session.rules.setListed(owner.key, false);
    HelperEvents.get(navigator.context()).ruleChanged(owner.key);
    NotificationsPage.open(navigator, listRow);
  }

  // ---- drawing ----

  @Override public void draw(Painter painter) {
    boolean testing = isTesting();
    for (int lamp = 0; lamp < Rule.LAMP_COUNT; lamp++) drawLamp(painter, lamp, testing);

    boolean people = hasPeople(owner.key);
    float height = people ? 32 : 41; // so that one row more fits too
    drawOptions(painter, height);
    float y = OPTIONS_TOP + OPTION_COUNT * height;
    if (people) {
      drawAddPerson(painter, y, height);
      y += height;
    }
    drawRemove(painter, y, height);
    if (testing) navigator.redrawAfter(TEST_FRAME_MILLIS);
  }

  /** Every light keeps its own colour: faint when off, full when on or under the cursor. */
  private void drawLamp(Painter painter, int lamp, boolean testing) {
    float x = LAMPS_X + lamp * LAMPS_STEP;
    boolean chosen = rule.has(lamp);
    boolean underCursor = selected == LAMPS_ROW && lampCursor == lamp;
    float brightness = testing ? testBrightness(lamp) : chosen || underCursor ? 1 : UNCHOSEN;
    int alpha = Math.round(Palette.OPAQUE * brightness);
    painter.circle(x, LAMPS_Y, LAMP_RADIUS, Palette.LAMPS[lamp], alpha);
    if (chosen) drawTick(painter, x, LAMPS_Y);
    if (underCursor) painter.ring(x, LAMPS_Y, CURSOR_RADIUS, 2, Palette.WHITE);
    int nameColor = chosen || underCursor ? Palette.WHITE : Palette.GREY;
    painter.textCentered(LAMP_NAMES[lamp], x, 116, 14, nameColor, LAMPS_STEP);
    painter.onTap(x - LAMPS_STEP / 2, 48, x + LAMPS_STEP / 2, 128, () -> toggleLamp(lamp));
  }

  /** While the rule is tried the page moves with the phone's own lights. From 0 to 1. */
  private float testBrightness(int lamp) {
    return DARKEST + (1 - DARKEST) * rule.glow(lamp, session.player.elapsedMillis());
  }

  private static void drawTick(Painter painter, float x, float y) {
    painter.line(x - 6, y, x - 2, y + 5, 3, Palette.BACKGROUND);
    painter.line(x - 2, y + 5, x + 7, y - 5, 3, Palette.BACKGROUND);
  }

  private void drawOptions(Painter painter, float height) {
    drawOption(painter, ON_ROW, height, "Lights", rule.on ? "On" : "Off");
    drawOption(painter, MODE_ROW, height, "Mode", RuleLabels.MODES[rule.mode]);
    drawOption(painter, TIME_ROW, height, "Time", RuleLabels.time(rule.time, owner.key));
    drawOption(painter, SPEED_ROW, height, "Speed", RuleLabels.SPEEDS[rule.speed]);
    drawOption(painter, LEVEL_ROW, height, "Brightness", RuleLabels.LEVELS[rule.level]);
  }

  private void drawOption(Painter painter, int row, float height, String label, String value) {
    drawOption(painter, row, OPTIONS_TOP + (row - ON_ROW) * height, height, label, value);
  }

  private void drawAddPerson(Painter painter, float y, float height) {
    boolean isSelected = selected == PEOPLE_ROW;
    if (isSelected) painter.highlight(y, height);
    painter.textLeft("Add a person", Painter.LEFT, Painter.optionBaseline(y, height),
      Painter.OPTION_LABEL_SIZE, Palette.WHITE, 270);
    int arrowColor = isSelected ? Palette.WHITE : Palette.GREY;
    painter.arrow(Painter.OPTION_ARROW_RIGHT, y + height / 2, 1, arrowColor);
    painter.onTap(0, y, Painter.WIDTH, y + height, this::choosePerson);
  }

  private void drawRemove(Painter painter, float y, float height) {
    if (selected == removeRow(owner.key)) painter.highlight(y, height);
    painter.textLeft("Remove from list", Painter.LEFT, Painter.optionBaseline(y, height),
      Painter.OPTION_LABEL_SIZE, Palette.WHITE, 290);
    painter.onTap(0, y, Painter.WIDTH, y + height, this::remove);
  }
}
