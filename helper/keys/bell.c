// Writes a line into a pipe the moment the app has saved something in its folder, so that the helper need not wait
// for its next look.
#define _GNU_SOURCE
#include <fcntl.h>
#include <string.h>
#include <unistd.h>
#include "inotify_events.h"
#include "programs.h"

// The files the app writes for the helper
static const char *const saved_files[] = {
    "front", "show", "wifi-ipv6", "blue-light", "sound", "keypad-light", "battery-ask",
};

static int is_saved_file(const char *name)
{
    for (unsigned i = 0; i < sizeof saved_files / sizeof *saved_files; i++) {
        if (!strcmp(name, saved_files[i])) return 1;
    }
    return 0;
}

static void ring(int pipe)
{
    ssize_t written = write(pipe, "\n", 1);
    (void)written;      // it fails when the pipe is full, and then the helper has enough to read already
}

int ring_bell(const char *folder, const char *pipe_path)
{
    int events = inotify_init1(IN_CLOEXEC);
    // Open for reading too: opening a pipe only for writing fails while nobody reads it
    int pipe = open(pipe_path, O_RDWR | O_NONBLOCK | O_CLOEXEC);
    if (events < 0 || pipe < 0) return 1;
    // The app writes some files in place and renames others
    if (inotify_add_watch(events, folder, IN_CLOSE_WRITE | IN_MOVED_TO | IN_ONLYDIR) < 0) return 1;

    for (;;) {
        char buffer[4096] ALIGNED_FOR_EVENTS;
        int size = read(events, buffer, sizeof buffer);
        if (size <= 0) return 1;

        int saved = 0;
        FOR_EACH_EVENT(event, buffer, size) {
            if (event->mask & IN_IGNORED) return 0;     // the folder is gone, with the app
            if (event->len && is_saved_file(event->name)) saved = 1;
        }
        if (saved) ring(pipe);
    }
}
