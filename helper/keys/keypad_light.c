// Makes the light behind the number keys weaker.
// The phone can only switch it on and off: its service mce writes 1 or 0 to LIGHT_FILE, after a key was pressed and
// when it is dark, as set in the phone's settings. While it is on, the light's pin is taken from that switch and
// given back 400 times a second. It is dark for most of the time then, and looks weaker. The phone goes on deciding
// when it is lit, and without this program it is as bright as ever. While the light is off this sleeps.
//
// The choice file holds how much of the time the light is lit, in percent.
//   0 keeps it dark whatever the phone does: closed on the charger, the phone lights the keys for a minute, also
//   when its own setting says off.
//   "show" and the phone's uptime after the percentage say that this was chosen just now: then the light comes on
//   for a few seconds.
#define _GNU_SOURCE
#include <fcntl.h>
#include <poll.h>
#include <sched.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <sys/mman.h>
#include <sys/syscall.h>
#include "inotify_events.h"
#include "programs.h"

#define LIGHT_FILE "/sys/keylight_ctrl/control"
#define GPIO_LIST "/sys/kernel/debug/gpio"
#define PIN_FUNCTIONS "/sys/kernel/debug/pinctrl/10005000.pinctrl-pinctrl_mtk_v2/pinmux-select"
#define LIGHT_PIN 19
#define SWITCH_HAS_PIN "GPIO19 func0\n"
#define BUS_HAS_PIN "GPIO19 func2\n"        // one end of a bus nothing hangs on: low, so dark

#define WAKE_LOCK "/sys/power/wake_lock"
#define WAKE_UNLOCK "/sys/power/wake_unlock"
#define WAKE_NAME "callback-lights-dim"
#define WAKE_LIMIT " 6000000000"            // ns: the kernel drops the lock then, if this program does not

#define SECOND 1000000000LL                 // all times are in nanoseconds
#define TURN 2500000LL                      // 400 a second
#define TURNS_PER_CHECK 400
#define WAKE_UP_TIME 120000LL               // waking up takes this long at most, nearly always
#define SHOW_TIME (4 * SECOND)
#define JUST_NOW 5                          // seconds

// What happened since the last look
enum {
    SWITCHED = 1,       // someone switched the light
    CHOSEN = 2,         // the choice file was written
    CHECK = 4,          // nothing known, but look at the light again
};

// For the signal handler too
static int light_fd;
static int pins_fd;
static volatile sig_atomic_t showing;       // this program has switched the light on, not the phone

struct dimmer {
    const char *choice_file;
    int events;             // inotify
    int light_watch;
    int percent;
    int kept_dark;          // the pin is taken for good, for 0 percent
    int dimming;            // the pin is taken and given back all the time
    int latency_fd;         // open while the processor must not sleep deeply, or -1
    int turns;
    long long next_turn;
    long long owed;         // how much too long it was lit so far, to be made up for
    long long show_end;
};

static void write_text(int fd, const char *text)
{
    ssize_t written = write(fd, text, strlen(text));
    (void)written;          // nothing could be done about it
}

static void write_file(const char *path, const char *text)
{
    int fd = open(path, O_WRONLY | O_CLOEXEC);
    if (fd < 0) return;
    write_text(fd, text);
    close(fd);
}

static void switch_light(int on) { write_text(light_fd, on ? "1" : "0"); }
static void give_pin(void) { write_text(pins_fd, SWITCH_HAS_PIN); }
static void take_pin(void) { write_text(pins_fd, BUS_HAS_PIN); }

static void on_signal(int signal)
{
    (void)signal;
    if (showing) switch_light(0);
    give_pin();
    _exit(0);
}

static long long now(void)
{
    struct timespec time;
    clock_gettime(CLOCK_MONOTONIC, &time);
    return time.tv_sec * SECOND + time.tv_nsec;
}

static struct timespec to_timespec(long long ns)
{
    return (struct timespec){ .tv_sec = ns / SECOND, .tv_nsec = ns % SECOND };
}

// Gives or takes the pin and returns when it happened, which is near the end of the call
static long long timed(void (*change_pin)(void))
{
    long long start = now();
    change_pin();
    return start + (now() - start) * 3 / 4;
}

// Only where the light is on the pin that is meant here: on another one this would switch something else
int can_dim_keypad_light(void)
{
    char line[256];
    int first_pin = -1;
    int light_pin = -1;
    FILE *list = fopen(GPIO_LIST, "re");
    if (!list) return 0;
    while (fgets(line, sizeof line, list)) {
        if (first_pin < 0) sscanf(line, "gpiochip0: GPIOs %d-", &first_pin);
        if (strstr(line, "|keylight ")) sscanf(line, " gpio-%d", &light_pin);
    }
    fclose(list);
    if (first_pin < 0 || light_pin - first_pin != LIGHT_PIN) return 0;
    return !access(LIGHT_FILE, W_OK) && !access(PIN_FUNCTIONS, W_OK);
}

// The time in the file keeps the light from being shown again after a restart, say
static int is_just_chosen(const char *choice)
{
    const char *show = strstr(choice, "show ");
    if (!show) return 0;
    struct timespec uptime;
    clock_gettime(CLOCK_BOOTTIME, &uptime);     // the same as /proc/uptime
    return llabs((long long)uptime.tv_sec - atoll(show + strlen("show "))) < JUST_NOW;
}

// Reads the percentage; anything that is none counts as full. Returns whether the light is to be shown.
static int read_choice(struct dimmer *dimmer)
{
    char choice[32] = "";
    int fd = open(dimmer->choice_file, O_RDONLY | O_CLOEXEC);
    if (fd >= 0) {
        ssize_t size = read(fd, choice, sizeof choice - 1);
        (void)size;         // it stays empty then
        close(fd);
    }
    int percent = atoi(choice);
    int is_zero = !percent && *choice == '0';
    dimmer->percent = (percent > 0 && percent <= 100) || is_zero ? percent : 100;
    return is_just_chosen(choice);
}

static int read_events(const struct dimmer *dimmer)
{
    char buffer[2048] ALIGNED_FOR_EVENTS;
    int happened = 0;
    int size;
    while ((size = read(dimmer->events, buffer, sizeof buffer)) > 0) {
        FOR_EACH_EVENT(event, buffer, size) {
            happened |= event->wd == dimmer->light_watch ? SWITCHED : CHOSEN;
        }
    }
    return happened;
}

// Sleeps until something happens or the time is over; without a time, for as long as it takes.
// Returns `otherwise` when nothing happened.
static int wait_for_events(const struct dimmer *dimmer, const struct timespec *time, int otherwise)
{
    struct pollfd wait = { .fd = dimmer->events, .events = POLLIN };
    return ppoll(&wait, 1, time, 0) > 0 ? read_events(dimmer) : otherwise;
}

static int is_light_on(void)
{
    char state = '0';
    return pread(light_fd, &state, 1, 0) == 1 && state == '1';
}

// A processor in deep sleep wakes up too late for the next turn
static void prevent_deep_sleep(struct dimmer *dimmer)
{
    int limit = 100;        // microseconds
    dimmer->latency_fd = open("/dev/cpu_dma_latency", O_WRONLY | O_CLOEXEC);
    if (dimmer->latency_fd < 0) return;
    ssize_t written = write(dimmer->latency_fd, &limit, sizeof limit);
    (void)written;          // it flickers a little then
}

static void allow_deep_sleep(struct dimmer *dimmer)
{
    if (dimmer->latency_fd >= 0) close(dimmer->latency_fd);
    dimmer->latency_fd = -1;
}

static void start_dimming(struct dimmer *dimmer)
{
    take_pin();
    prevent_deep_sleep(dimmer);
    dimmer->next_turn = now();
    dimmer->owed = 0;
    dimmer->dimming = 1;
}

static void stop_dimming(struct dimmer *dimmer)
{
    give_pin();
    allow_deep_sleep(dimmer);
    dimmer->dimming = 0;
}

// Switches the light on for a few seconds. Returns what else happened.
static int start_showing(struct dimmer *dimmer)
{
    // Awake until it is off again, or it would stay lit while the phone sleeps
    write_file(WAKE_LOCK, WAKE_NAME WAKE_LIMIT);
    switch_light(1);
    int happened = read_events(dimmer) & CHOSEN;    // that was not the phone switching it
    showing = 1;
    dimmer->show_end = now() + SHOW_TIME;
    return happened;
}

// Returns what else happened
static int stop_showing(struct dimmer *dimmer)
{
    switch_light(0);
    int happened = read_events(dimmer) & CHOSEN;    // that was not the phone switching it
    showing = 0;
    write_file(WAKE_UNLOCK, WAKE_NAME);
    return happened;
}

// For 0 percent: the pin stays taken, and there is nothing to do until something happens
static int keep_dark(struct dimmer *dimmer)
{
    if (showing) {
        switch_light(0);
        showing = 0;
        write_file(WAKE_UNLOCK, WAKE_NAME);
    }
    allow_deep_sleep(dimmer);
    dimmer->dimming = 0;
    dimmer->kept_dark = 1;
    take_pin();
    return wait_for_events(dimmer, 0, 0);
}

// One turn: lit for its share, then dark. What was too much or too little is made up for in the next one.
// Returns what happened meanwhile, or `pending`.
static int turn(struct dimmer *dimmer, int pending)
{
    long long share = TURN * dimmer->percent / 100;
    long long start = timed(give_pin);
    long long end = start + share - dimmer->owed;
    if (end < start + share / 4) end = start + share / 4;

    // Asleep for most of it, and awake in time to end it to the point: the eye would see the difference
    if (end - now() > 3 * WAKE_UP_TIME) {
        struct timespec wake_up = to_timespec(end - WAKE_UP_TIME);
        clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &wake_up, 0);
    }
    while (now() < end) { }

    // One turn is the most to make up for, or the light would jump after a long delay
    dimmer->owed += timed(take_pin) - start - share;
    if (dimmer->owed > share) dimmer->owed = share;
    if (dimmer->owed < -share) dimmer->owed = -share;

    dimmer->next_turn += TURN;
    if (dimmer->next_turn < now()) dimmer->next_turn = now();
    long long left = dimmer->next_turn - now();
    struct timespec time = to_timespec(left > 0 ? left : 0);
    int happened = wait_for_events(dimmer, &time, 0);
    if (happened) return happened;

    // Still on? Whatever put it out, this must not go on for ever
    if (++dimmer->turns % TURNS_PER_CHECK == 0) return CHECK;
    return pending;
}

// Sleeps while there is nothing to dim, until something happens or the light was shown for long enough.
// Returns what happened, or `pending`.
static int sleep_undimmed(const struct dimmer *dimmer, int pending)
{
    if (!showing) return wait_for_events(dimmer, 0, pending);
    long long left = dimmer->show_end - now();
    if (left < 0) return pending;
    struct timespec time = to_timespec(left);
    return wait_for_events(dimmer, &time, pending);
}

// Late by a tenth of a millisecond, and the light would flicker: this program goes before the others
static void run_first(void)
{
    int priority = 10;
    syscall(SYS_sched_setscheduler, 0, SCHED_FIFO, &priority);      // musl's own function for this does nothing
    mlockall(MCL_CURRENT | MCL_FUTURE);
}

int dim_keypad_light(const char *choice_file)
{
    struct dimmer dimmer = { .choice_file = choice_file, .percent = 100, .latency_fd = -1 };
    dimmer.events = inotify_init1(IN_CLOEXEC | IN_NONBLOCK);
    light_fd = open(LIGHT_FILE, O_RDWR | O_CLOEXEC);
    pins_fd = open(PIN_FUNCTIONS, O_WRONLY | O_CLOEXEC);
    if (light_fd < 0 || pins_fd < 0) return 1;
    dimmer.light_watch = inotify_add_watch(dimmer.events, LIGHT_FILE, IN_MODIFY);
    if (dimmer.light_watch < 0) return 1;
    if (inotify_add_watch(dimmer.events, choice_file, IN_CLOSE_WRITE) < 0) return 1;
    signal(SIGTERM, on_signal);
    signal(SIGINT, on_signal);
    run_first();

    int happened = CHOSEN;
    for (;;) {
        if (happened) {
            if (happened & SWITCHED) showing = 0;   // from now on the light is the phone's again
            int show = happened & CHOSEN ? read_choice(&dimmer) : 0;
            if (!dimmer.percent) {
                happened = keep_dark(&dimmer);
                continue;
            }
            if (dimmer.kept_dark) give_pin();
            dimmer.kept_dark = 0;

            happened = 0;
            int on = is_light_on();
            if (show && (showing || !on)) {
                happened = start_showing(&dimmer);
                on = 1;
            }
            if (dimmer.percent == 100 && !showing) {
                give_pin();
                return 0;       // as bright as ever: there is nothing to do here
            }
            int dim = on && dimmer.percent < 100;
            if (dim && !dimmer.dimming) start_dimming(&dimmer);
            if (!dim && dimmer.dimming) stop_dimming(&dimmer);
        }
        if (showing && now() >= dimmer.show_end) happened = CHECK | stop_showing(&dimmer);
        else if (dimmer.dimming) happened = turn(&dimmer, happened);
        else happened = sleep_undimmed(&dimmer, happened);
    }
}
