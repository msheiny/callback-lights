// Walks through the events of one read() from inotify. They follow each other, each with a name of its own length.
#ifndef INOTIFY_EVENTS_H
#define INOTIFY_EVENTS_H

#include <sys/inotify.h>

// For a buffer that events are read into
#define ALIGNED_FOR_EVENTS __attribute__((aligned(__alignof__(struct inotify_event))))

#define FOR_EACH_EVENT(event, buffer, size) \
    for (const struct inotify_event *event = (const struct inotify_event *)(buffer); \
         (const char *)event < (buffer) + (size); \
         event = next_event(event))

static inline const struct inotify_event *next_event(const struct inotify_event *event)
{
    return (const struct inotify_event *)((const char *)event + sizeof *event + event->len);
}

#endif
