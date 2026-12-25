// What main.c can start. The int is the exit code.
#ifndef PROGRAMS_H
#define PROGRAMS_H

int watch_volume_keys(void);
int ring_bell(const char *folder, const char *pipe);

int can_dim_keypad_light(void);     // 1 for yes, not an exit code
int dim_keypad_light(const char *choice_file);

#endif
