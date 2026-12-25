package app.callback.lights.ui;

/** The colours of Lights. */
public final class Palette {
  public static final int BACKGROUND = 0xff101315;
  public static final int WHITE = 0xffffffff;
  public static final int GREY = 0xffbababa;
  /** Titles and what the two soft keys do. */
  public static final int TEAL = 0xff8fcdd2;
  /** Details and values on the selected row. */
  public static final int PALE_TEAL = 0xffd9eef0;
  /** A light that is not chosen. */
  public static final int UNLIT = 0xff343a3d;
  public static final int WARNING = 0xffe0786f;

  /** The five lights: red, orange, yellow, green and blue. */
  public static final int[] LAMPS = {0xffc4605a, 0xffcb8850, 0xffcdb260, 0xff68a874, 0xff5a98bb};

  public static final int OPAQUE = 255;
  /** The alpha of what is chosen but turned off. */
  public static final int FAINT = 90;

  private Palette() { }
}
