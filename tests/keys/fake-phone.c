// Stands between the program and the system, linked in with -Wl,--wrap=.
// Every path under /dev, /run and /sys is moved into the folder $FAKE_ROOT, so nothing of this computer is touched.
// A path anywhere else ends the program with code 98.
//
// Input devices: $FAKE_ROOT/dev/input/eventN is a plain file. The folder $FAKE_ROOT/state holds what the kernel
// would answer for it, as key codes with spaces between: eventN.keys, eventN.switches and eventN.down.
//
// Time in "dim" is made up and moves only when the program looks at the clock or waits. $FAKE_ROOT/script says what
// happens when, one line each, as "MILLISECONDS WHAT [TEXT]":
//   light 1       the phone switches the light
//   silent 0      the light changes and nobody is told
//   choose TEXT   TEXT is written to $FAKE_ROOT/chosen
//   late NS       from now on every sleep ends this many nanoseconds too late
//   term          SIGTERM
// Waiting on after the last line ends the program with code 99.
// $FAKE_ROOT/log gets a line for everything the program does: "NANOSECONDS WHERE WHAT".
#define _GNU_SOURCE
#include <dirent.h>
#include <fcntl.h>
#include <poll.h>
#include <signal.h>
#include <stdarg.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>
#include <linux/input.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <sys/syscall.h>

#define START 1000000000000LL   // the made-up clock begins at 1000 seconds
#define LOOKING 1000LL          // one look at the clock takes this long
#define MAX_FDS 64

int __real_open(const char *path, int flags, ...);
int __real_close(int fd);
int __real_access(const char *path, int mode);
int __real_unlink(const char *path);
int __real_inotify_add_watch(int fd, const char *path, unsigned mask);
int __real_poll(struct pollfd *fds, nfds_t count, int timeout);
ssize_t __real_write(int fd, const void *data, size_t size);
DIR *__real_opendir(const char *path);
FILE *__real_fopen(const char *path, const char *mode);

static char names[MAX_FDS][300];    // the path each file was opened with, as the program sees it
static long long clock_ns = START;
static long long late;

static const char *root(void)
{
    const char *folder = getenv("FAKE_ROOT");
    if (!folder) {
        fprintf(stderr, "FAKE_ROOT is not set\n");
        _exit(98);
    }
    return folder;
}

static const char *moved(const char *path)
{
    static char result[1024];
    if (!strncmp(path, root(), strlen(root()))) return path;
    if (strncmp(path, "/dev/", 5) && strncmp(path, "/run/", 5) && strncmp(path, "/sys/", 5)) {
        fprintf(stderr, "unexpected path %s\n", path);
        _exit(98);
    }
    snprintf(result, sizeof result, "%s%s", root(), path);
    return result;
}

static FILE *own_file(const char *name, const char *mode)
{
    char path[1024];
    snprintf(path, sizeof path, "%s/%s", root(), name);
    return __real_fopen(path, mode);
}

static void note(const char *where, const char *what)
{
    static FILE *file;
    if (!file) file = own_file("log", "ae");
    if (!file) _exit(98);
    fprintf(file, "%lld %s %s\n", clock_ns - START, where, what);
    fflush(file);
}

static const char *name_of(int fd)
{
    return fd >= 0 && fd < MAX_FDS ? names[fd] : "";
}

static int is_light(int fd)
{
    return !strcmp(name_of(fd), "/sys/keylight_ctrl/control");
}

// ---- Files ----

int __wrap_open(const char *path, int flags, ...)
{
    va_list rest;
    va_start(rest, flags);
    int mode = flags & O_CREAT ? va_arg(rest, int) : 0;
    va_end(rest);
    int fd = __real_open(moved(path), flags, mode);
    if (fd >= MAX_FDS) _exit(98);
    if (fd >= 0) snprintf(names[fd], sizeof names[fd], "%s", path);
    if (fd >= 0 && !strcmp(path, "/dev/cpu_dma_latency")) note(path, "open");
    return fd;
}

int __wrap_close(int fd)
{
    if (!strcmp(name_of(fd), "/dev/cpu_dma_latency")) note(name_of(fd), "close");
    if (fd >= 0 && fd < MAX_FDS) *names[fd] = 0;
    return __real_close(fd);
}

int __wrap_access(const char *path, int mode) { return __real_access(moved(path), mode); }
int __wrap_unlink(const char *path) { return __real_unlink(moved(path)); }
DIR *__wrap_opendir(const char *path) { return __real_opendir(moved(path)); }
FILE *__wrap_fopen(const char *path, const char *mode) { return __real_fopen(moved(path), mode); }

int __wrap_inotify_add_watch(int fd, const char *path, unsigned mask)
{
    return __real_inotify_add_watch(fd, moved(path), mask);
}

ssize_t __wrap_write(int fd, const void *data, size_t size)
{
    char text[100];
    if (!strcmp(name_of(fd), "/dev/cpu_dma_latency") && size == sizeof(int)) {
        snprintf(text, sizeof text, "%d", *(const int *)data);
    } else {
        snprintf(text, sizeof text, "%.*s", (int)size, (const char *)data);
        text[strcspn(text, "\n")] = 0;
    }
    note(name_of(fd), text);
    // A file in /sys has no position: each write replaces the value
    return is_light(fd) ? pwrite(fd, data, size, 0) : __real_write(fd, data, size);
}

// ---- Input devices ----

// Sets the bits listed in state/DEVICE.WHAT. 0 when there is no such file.
static int set_bits(const char *device, const char *what, unsigned char *bits, unsigned size)
{
    char name[400];
    snprintf(name, sizeof name, "state/%s.%s", device, what);
    FILE *file = own_file(name, "re");
    if (!file) return 0;
    memset(bits, 0, size);
    for (unsigned code; fscanf(file, "%u", &code) == 1; )
        if (code / 8 < size) bits[code / 8] |= 1 << code % 8;
    fclose(file);
    return 1;
}

int __wrap_ioctl(int fd, unsigned long request, ...)
{
    va_list rest;
    va_start(rest, request);
    unsigned char *bits = va_arg(rest, unsigned char *);
    va_end(rest);
    const char *device = strrchr(name_of(fd), '/');
    unsigned size = _IOC_SIZE(request);
    const char *what = request == EVIOCGBIT(EV_KEY, size) ? "keys"
        : request == EVIOCGBIT(EV_SW, size) ? "switches"
        : request == EVIOCGKEY(size) ? "down" : 0;
    if (!device || !what) _exit(98);
    return set_bits(device + 1, what, bits, size) ? (int)size : -1;
}

// ---- Priority and memory: only noted ----

long __wrap_syscall(long number, ...)
{
    va_list rest;
    va_start(rest, number);
    int pid = va_arg(rest, int);
    int policy = va_arg(rest, int);
    int *priority = va_arg(rest, int *);
    va_end(rest);
    if (number != SYS_sched_setscheduler) _exit(98);
    char text[100];
    snprintf(text, sizeof text, "%d %d %d", pid, policy, *priority);
    note("setscheduler", text);
    return 0;
}

int __wrap_mlockall(int flags)
{
    note("mlockall", flags == (MCL_CURRENT | MCL_FUTURE) ? "all" : "other");
    return 0;
}

// ---- Time ----

static char script[50][100];
static int lines = -1;
static int done;

static void read_script(void)
{
    lines = 0;
    FILE *file = own_file("script", "re");
    if (!file) return;
    while (lines < 50 && fgets(script[lines], sizeof script[lines], file)) {
        script[lines][strcspn(script[lines], "\n")] = 0;
        lines++;
    }
    fclose(file);
}

static void overwrite(const char *name, int flags, const char *text)
{
    char path[1024];
    snprintf(path, sizeof path, "%s/%s", root(), name);
    int fd = __real_open(path, O_WRONLY | flags);
    if (fd < 0 || __real_write(fd, text, strlen(text)) < 0) _exit(98);
    __real_close(fd);
}

// A change through mapped memory is one that inotify does not see
static void change_silently(const char *name, char value)
{
    char path[1024];
    snprintf(path, sizeof path, "%s/%s", root(), name);
    int fd = __real_open(path, O_RDWR);
    char *memory = mmap(0, 1, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    if (memory == MAP_FAILED) _exit(98);
    *memory = value;
    munmap(memory, 1);
    __real_close(fd);
}

static void perform(const char *line)
{
    const char *what = strchr(line, ' ') + 1;
    note("script", what);
    if (!strncmp(what, "light ", 6)) overwrite("sys/keylight_ctrl/control", 0, what + 6);
    else if (!strncmp(what, "silent ", 7)) change_silently("sys/keylight_ctrl/control", what[7]);
    else if (!strncmp(what, "choose ", 7)) overwrite("chosen", O_TRUNC, what + 7);
    else if (!strncmp(what, "late ", 5)) late = atoll(what + 5);
    else if (!strcmp(what, "term")) raise(SIGTERM);
    else _exit(98);
}

// Waits until something can be read or the time is over; time_left < 0 is for ever
static int wait_for(struct pollfd *fds, nfds_t count, long long time_left)
{
    if (lines < 0) read_script();
    long long end = clock_ns + time_left;
    for (;;) {
        int ready = __real_poll(fds, count, 0);
        if (ready) return ready;
        if (done == lines) {
            note("script", "over");
            _exit(99);
        }
        long long next = START + atoll(script[done]) * 1000000LL;
        if (time_left >= 0 && next > end) {
            clock_ns = end;
            return 0;
        }
        if (next > clock_ns) clock_ns = next;
        perform(script[done++]);
    }
}

int __wrap_poll(struct pollfd *fds, nfds_t count, int timeout)
{
    return wait_for(fds, count, timeout < 0 ? -1 : timeout * 1000000LL);
}

int __wrap_ppoll(struct pollfd *fds, nfds_t count, const struct timespec *timeout, const sigset_t *mask)
{
    (void)mask;
    return wait_for(fds, count, timeout ? timeout->tv_sec * 1000000000LL + timeout->tv_nsec : -1);
}

int __wrap_clock_gettime(clockid_t id, struct timespec *time)
{
    (void)id;
    clock_ns += LOOKING;
    time->tv_sec = clock_ns / 1000000000LL;
    time->tv_nsec = clock_ns % 1000000000LL;
    return 0;
}

int __wrap_clock_nanosleep(clockid_t id, int flags, const struct timespec *until, struct timespec *left)
{
    (void)left;
    if (id != CLOCK_MONOTONIC || flags != TIMER_ABSTIME) _exit(98);
    long long end = until->tv_sec * 1000000000LL + until->tv_nsec + late;
    if (end > clock_ns) clock_ns = end;
    return 0;
}
