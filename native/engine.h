#ifndef DUAL_LINK_ENGINE_H
#define DUAL_LINK_ENGINE_H

#include <stddef.h>
#include <stdint.h>

typedef struct LinkSession LinkSession;
LinkSession* link_open(const char* const rom[2], const char* const save[2], int* error);
void link_close(LinkSession* session);
void link_input(LinkSession* session, int side, unsigned keys);
void link_pause(LinkSession* session, int paused);
unsigned link_dimensions(LinkSession* session, int side);
int link_video(LinkSession* session, int side, uint32_t* pixels, unsigned previous);
size_t link_audio(LinkSession* session, int side, int16_t* samples, size_t capacity);
#endif
