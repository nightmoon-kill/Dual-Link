#ifndef DUAL_LINK_DS_ENGINE_H
#define DUAL_LINK_DS_ENGINE_H
#include <stddef.h>
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif
typedef struct DsSession DsSession;
DsSession* ds_open(const char* const rom[2], const char* const save[2], int* error);
void ds_close(DsSession*);
void ds_pause(DsSession*, int paused);
void ds_input(DsSession*, int side, unsigned keys);
void ds_touch(DsSession*, int side, int x, int y);
int ds_video(DsSession*, int side, uint32_t* pixels, unsigned previous);
size_t ds_audio(DsSession*, int side, int16_t* samples, size_t capacity);
#ifdef __cplusplus
}
#endif
#endif
