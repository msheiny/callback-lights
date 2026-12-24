// Tells the front screen page (front/) about the volume keys while the phone is shut.
// The phone's service for that screen keeps the keys to itself, so nobody else gets them. This only notices that
// they were read (inotify) and asks the kernel which key is down. It sleeps until then, takes nothing from the
// service and changes nothing.
// The page watches three files: READY_FILE is there while this runs, the file of a key while that key is held.
#define _GNU_SOURCE
#include <dirent.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
#include <linux/input.h>
#include <sys/ioctl.h>
#include "inotify_events.h"
#include "programs.h"

#define INPUT_FOLDER "/dev/input"
#define READY_FILE "/run/callback-lights-key"
#define MAX_DEVICES 8
#define KEYS 2
#define BYTES_FOR(highest_bit) ((highest_bit) / 8 + 1)

static const struct {
    int code;
    const char *file;
} volume_keys[KEYS] = {
    { KEY_VOLUMEUP, "/run/callback-lights-key-up" },
    { KEY_VOLUMEDOWN, "/run/callback-lights-key-down" },
};

struct device {
    int fd;
    int watch;
    int down[KEYS];     // as of the last look
};

static int has_bit(const unsigned char *bits, int n)
{
    return bits[n / 8] >> (n % 8) & 1;
}

static void create_file(const char *path)
{
    int fd = open(path, O_CREAT | O_WRONLY | O_CLOEXEC, 0644);
    if (fd >= 0) close(fd);
}

static void remove_files(void)
{
    unlink(READY_FILE);
    for (int i = 0; i < KEYS; i++) unlink(volume_keys[i].file);
}

static void on_signal(int signal)
{
    (void)signal;
    remove_files();
    _exit(0);
}

// The phone's own volume keys only: the headphone socket has volume keys too, and unlike them it has switches
static int has_own_volume_keys(int fd)
{
    unsigned char keys[BYTES_FOR(KEY_MAX)] = { 0 };
    unsigned char switches[BYTES_FOR(SW_MAX)] = { 0 };
    ioctl(fd, EVIOCGBIT(EV_KEY, sizeof keys), keys);
    ioctl(fd, EVIOCGBIT(EV_SW, sizeof switches), switches);
    for (unsigned i = 0; i < sizeof switches; i++) {
        if (switches[i]) return 0;
    }
    return has_bit(keys, KEY_VOLUMEUP) || has_bit(keys, KEY_VOLUMEDOWN);
}

// Opens and watches a device with volume keys. Returns 0 for any other.
static int add_device(int events, const char *path, struct device *device)
{
    int fd = open(path, O_RDONLY | O_NONBLOCK | O_CLOEXEC);
    if (fd < 0) return 0;
    int watch = has_own_volume_keys(fd) ? inotify_add_watch(events, path, IN_ACCESS) : -1;
    if (watch < 0) {
        close(fd);
        return 0;
    }
    *device = (struct device){ .fd = fd, .watch = watch };
    return 1;
}

// Fills `devices`, prints their paths and returns how many there are
static int find_devices(int events, struct device devices[MAX_DEVICES])
{
    int count = 0;
    DIR *folder = opendir(INPUT_FOLDER);
    if (!folder) return 0;
    while (count < MAX_DEVICES) {
        struct dirent *entry = readdir(folder);
        if (!entry) break;
        if (strncmp(entry->d_name, "event", 5)) continue;
        char path[sizeof INPUT_FOLDER "/" + sizeof entry->d_name];
        snprintf(path, sizeof path, INPUT_FOLDER "/%s", entry->d_name);
        if (!add_device(events, path, &devices[count])) continue;
        printf("%s\n", path);
        count++;
    }
    closedir(folder);
    fflush(stdout);
    return count;
}

static int was_read(const struct device *device, const char *buffer, int size)
{
    FOR_EACH_EVENT(event, buffer, size) {
        if (event->wd == device->watch) return 1;
    }
    return 0;
}

// Asks the kernel which keys are down now, and makes or removes the files of those that changed
static void update_files(struct device *device)
{
    unsigned char keys[BYTES_FOR(KEY_MAX)] = { 0 };
    if (ioctl(device->fd, EVIOCGKEY(sizeof keys), keys) < 0) return;
    for (int i = 0; i < KEYS; i++) {
        int down = has_bit(keys, volume_keys[i].code);
        if (down && !device->down[i]) create_file(volume_keys[i].file);
        if (!down && device->down[i]) unlink(volume_keys[i].file);
        device->down[i] = down;
    }
}

int watch_volume_keys(void)
{
    struct device devices[MAX_DEVICES];
    int events = inotify_init1(IN_CLOEXEC);
    if (events < 0) return 1;
    int count = find_devices(events, devices);
    if (!count) return 1;

    remove_files();     // left from before, after a crash
    signal(SIGTERM, on_signal);
    signal(SIGINT, on_signal);
    create_file(READY_FILE);

    for (;;) {
        char buffer[4096] ALIGNED_FOR_EVENTS;
        int size = read(events, buffer, sizeof buffer);
        if (size <= 0) {
            remove_files();
            return 1;
        }
        for (int i = 0; i < count; i++) {
            if (was_read(&devices[i], buffer, size)) update_files(&devices[i]);
        }
    }
}
