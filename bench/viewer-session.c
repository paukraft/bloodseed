// Writes a session of Cubiomes Viewer 4 for the mushroom question: viewer-session LAST_SEED THREADS
// One condition: mushroom fields in the 1:256 biome layer at cell 10, -5. The fields follow `struct Condition` in its search.h.
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
int main(int n, char **a) {
    if (n != 3) return 2;
    unsigned char c[320] = {0};
    int16_t type = 7; /* F_BIOME */ int32_t at[4] = {2560, -1280, 2815, -1025}, save = 1;
    uint64_t shroom = 1ULL << 14; uint16_t step = 256, version = 4;
    memcpy(c, &type, 2); memcpy(c + 4, at, 16); memcpy(c + 20, &save, 4);
    memcpy(c + 96, &shroom, 8); memcpy(c + 124, &step, 2); memcpy(c + 126, &version, 2);
    printf("#Version:  4.1.2\n#MC:       1.12\n#Large:    0\n#Search:   0\n#Progress: 0\n#Threads:  %s\n#ResStop:  0\n#SMax:     %s\n#Cond: ", a[2], a[1]);
    for (int i = 0; i < 320; i++) printf("%02x", c[i]);
    puts("");
}
