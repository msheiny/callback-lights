package app.callback.lights.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** Draws the page that is open, with its title and soft keys, and passes taps on. */
public final class PageView extends View {
  private static final float KEY_SIZE = 17;
  private static final float KEY_WIDTH = 120;
  private static final long SPINNER_FRAME_MILLIS = 16;

  // The helper is mostly done at once, and the arc would only flash up: it comes late, and then stays a moment.
  private static final long HELPER_SLOW_MILLIS = 400;
  private static final long SPINNER_MIN_MILLIS = 600;
  private static final long HELPER_CHECK_MILLIS = 100;
  private static final long NEVER = 0;

  private final Navigator navigator;
  private final Painter painter;

  /** Since when the page has been waiting for the helper, or NEVER. */
  private long waitingSince = NEVER;
  /** Since when the arc has been turning for that, or NEVER. */
  private long turningSince = NEVER;

  PageView(Context context, Navigator navigator) {
    super(context);
    this.navigator = navigator;
    painter = new Painter(context);
    setFocusable(true);
    // Or Android uses the first arrow key only to leave touch mode.
    setFocusableInTouchMode(true);
    setDefaultFocusHighlightEnabled(false);
  }

  /** Pixels per dp of a page. */
  private float scale() { return getWidth() / Painter.WIDTH; }

  @Override protected void onDraw(Canvas canvas) {
    canvas.scale(scale(), scale());
    canvas.drawColor(Palette.BACKGROUND);
    painter.begin(canvas, getHeight() / scale(), Painter.WIDTH / getWidth());
    // From here, as every change of the page or its rows ends up here.
    navigator.updateWeatherRequest();

    Page page = navigator.visiblePage();
    // Both can end while the page is drawn: asked before it, they get what was drawn too early drawn again.
    boolean waiting = page.isWaitingForHelper();
    boolean working = page.isWorking();
    page.draw(painter);
    // The helper can also be there only since then, with something to do.
    boolean helperSlow = isHelperSlow(waiting || page.isWaitingForHelper());
    drawFrame(page, working || helperSlow);
  }

  /** The title and the soft keys. */
  private void drawFrame(Page page, boolean working) {
    if (working) {
      painter.spinner(SystemClock.uptimeMillis());
      postInvalidateDelayed(SPINNER_FRAME_MILLIS);
    }
    painter.textLeft(page.title(), Painter.LEFT, 30, 18, Palette.TEAL, working ? 256 : 288);

    float height = painter.height();
    float top = height - Page.SOFT_KEYS_HEIGHT;
    float middle = Painter.WIDTH / 2;
    painter.textLeft(page.leftKey(), Painter.LEFT, height - 16, KEY_SIZE, Palette.TEAL, KEY_WIDTH);
    painter.textRight(page.rightKey(), Painter.RIGHT, height - 16, KEY_SIZE, Palette.TEAL, KEY_WIDTH);
    painter.onTap(0, top, middle, height, navigator::back);
    painter.onTap(middle, top, Painter.WIDTH, height, navigator::action);
  }

  /** Whether to show that the page waits for the helper. */
  private boolean isHelperSlow(boolean waiting) {
    long now = SystemClock.uptimeMillis();
    if (waiting) {
      if (waitingSince == NEVER) waitingSince = now;
      if (turningSince == NEVER && now - waitingSince >= HELPER_SLOW_MILLIS) turningSince = now;
      postInvalidateDelayed(HELPER_CHECK_MILLIS);
    } else {
      waitingSince = NEVER;
      if (now - turningSince >= SPINNER_MIN_MILLIS) turningSince = NEVER;
    }
    return turningSince != NEVER;
  }

  @Override public boolean onTouchEvent(MotionEvent event) {
    if (event.getAction() == MotionEvent.ACTION_UP) painter.tap(event.getX() / scale(), event.getY() / scale());
    return true;
  }
}
