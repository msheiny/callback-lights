// callback-lights-keys: three small programs for the helper, in one file on the phone.
//   callback-lights-keys                    tells the front screen page about the volume keys, see volume_keys.c
//   callback-lights-keys bell FOLDER PIPE   tells the helper that the app has saved something, see bell.c
//   callback-lights-keys dim FILE           makes the light behind the number keys weaker, see keypad_light.c
//   callback-lights-keys dim                ends with 0 where that can be done, with 2 where it cannot
// build.sh compiles it into the rpm.
#include <string.h>
#include "programs.h"

int main(int argc, char **argv)
{
    if (argc == 4 && !strcmp(argv[1], "bell")) return ring_bell(argv[2], argv[3]);
    if (argc >= 2 && !strcmp(argv[1], "dim")) {
        if (!can_dim_keypad_light()) return 2;
        return argc == 3 ? dim_keypad_light(argv[2]) : 0;
    }
    return watch_volume_keys();
}
