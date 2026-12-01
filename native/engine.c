/* Lockstep callbacks adapted from mGBA's MultiplayerController.cpp.
 * Copyright (c) 2013-2015 Jeffrey Pfau
 * Licensed under the Mozilla Public License, v. 2.0.
 * https://mozilla.org/MPL/2.0/
 */
#define _GNU_SOURCE
#include "engine.h"
#include <mgba/core/core.h>
#include <mgba/core/thread.h>
#include <mgba/internal/gb/gb.h>
#include <mgba/internal/gb/sio/lockstep.h>
#include <mgba/internal/gba/sio/lockstep.h>
#include <mgba/internal/gba/gba.h>
#include <mgba-util/vfs.h>
#include <mgba/core/blip_buf.h>
#include <stdatomic.h>

enum { PIXELS = 256 * 224, AUDIO_SAMPLES = 8192, SAMPLE_RATE = 44100 };

struct Player {
    LinkSession* session;
    struct mCore* core;
    struct mCoreThread thread;
    union {
        struct GBSIOLockstepNode gb;
        struct GBASIOLockstepNode gba;
    } node;
    int32_t cycles;
    unsigned waitMask;
    bool asleep;
    unsigned width, height;
    atomic_uint keys;
    color_t pixels[PIXELS];
    uint32_t video[PIXELS];
    unsigned frame;
    int16_t audio[AUDIO_SAMPLES];
    size_t audioStart, audioSize;
    pthread_mutex_t output;
    int64_t deadline;
};

struct LinkSession {
    struct Player players[2];
    enum mPlatform platform;
    union {
        struct mLockstep common;
        struct GBSIOLockstep gb;
        struct GBASIOLockstep gba;
    } cable;
    pthread_mutex_t link;
    pthread_mutex_t gate;
    pthread_cond_t ready;
    bool running, paused;
    atomic_bool closing;
};

static struct Player* player(struct mLockstep* cable, int id) {
    LinkSession* s = cable->context;
    for (int i = 0; i < 2; ++i) {
        struct Player* p = &s->players[i];
        int nodeId = s->platform == mPLATFORM_GBA ? p->node.gba.id : p->node.gb.id;
        if (nodeId == id) return p;
    }
    abort();
}

static void lockCable(struct mLockstep* cable) {
    LinkSession* s = cable->context;
    pthread_mutex_lock(&s->link);
}

static void unlockCable(struct mLockstep* cable) {
    LinkSession* s = cable->context;
    pthread_mutex_unlock(&s->link);
}

static void wake(struct Player* p) {
    if (p->asleep) {
        mCoreThreadStopWaiting(&p->thread);
        p->asleep = false;
    }
}

static bool signalPrimary(struct mLockstep* cable, unsigned mask) {
    struct Player* p = player(cable, 0);
    p->waitMask &= ~mask;
    bool waiting = p->asleep && !p->waitMask;
    if (waiting) wake(p);
    return waiting;
}

static bool waitPrimary(struct mLockstep* cable, unsigned mask) {
    struct Player* p = player(cable, 0);
    p->waitMask |= mask;
    if (p->asleep) return false;
    mCoreThreadWaitFromThread(&p->thread);
    p->asleep = true;
    return true;
}

static void postCycles(struct mLockstep* cable, int id, int32_t count) {
    LinkSession* s = cable->context;
    struct Player* p = player(cable, 1);
    if (!id && s->platform == mPLATFORM_GBA && p->node.gba.d.p->mode > SIO_MULTI) {
        return;
    }
    p->cycles += count;
    if (!id && p->asleep) {
        if (s->platform == mPLATFORM_GBA) p->node.gba.nextEvent += p->cycles;
        else p->node.gb.nextEvent += p->cycles;
        wake(p);
    }
}

static int32_t useCycles(struct mLockstep* cable, int id, int32_t count) {
    struct Player* p = player(cable, id);
    p->cycles -= count;
    if (p->cycles <= 0) {
        mCoreThreadWaitFromThread(&p->thread);
        p->asleep = true;
    }
    return p->cycles;
}

static int32_t unusedCycles(struct mLockstep* cable, int id) {
    return player(cable, id)->cycles;
}

static void unload(struct mLockstep* cable, int id) {
    LinkSession* s = cable->context;
    if (atomic_load(&s->closing)) return;
    if (id) {
        player(cable, id)->cycles = 0;
        signalPrimary(cable, 1u << id);
        return;
    }
    struct Player* p = player(cable, 1);
    if (s->platform == mPLATFORM_GBA) {
        p->cycles += player(cable, 0)->node.gba.eventDiff;
        if (p->asleep) p->node.gba.nextEvent += p->cycles;
    } else {
        p->cycles += player(cable, 0)->node.gb.eventDiff;
        if (p->asleep) p->node.gb.nextEvent += p->cycles;
    }
    wake(p);
}

static void attachCable(LinkSession* s) {
    struct mLockstep* cable = &s->cable.common;
    mLockstepInit(cable);
    cable->context = s;
    cable->lock = lockCable;
    cable->unlock = unlockCable;
    cable->signal = signalPrimary;
    cable->wait = waitPrimary;
    cable->addCycles = postCycles;
    cable->useCycles = useCycles;
    cable->unusedCycles = unusedCycles;
    cable->unload = unload;
    if (s->platform == mPLATFORM_GBA) {
        GBASIOLockstepInit(&s->cable.gba);
        for (int i = 0; i < 2; ++i) {
            struct Player* p = &s->players[i];
            GBASIOLockstepNodeCreate(&p->node.gba);
            GBASIOLockstepAttachNode(&s->cable.gba, &p->node.gba);
        }
        for (int i = 0; i < 2; ++i) {
            struct Player* p = &s->players[i];
            struct GBA* gba = p->core->board;
            GBASIOSetDriver(&gba->sio, &p->node.gba.d, SIO_MULTI);
            GBASIOSetDriver(&gba->sio, &p->node.gba.d, SIO_NORMAL_32);
        }
    } else {
        GBSIOLockstepInit(&s->cable.gb);
        for (int i = 0; i < 2; ++i) {
            struct Player* p = &s->players[i];
            GBSIOLockstepNodeCreate(&p->node.gb);
            GBSIOLockstepAttachNode(&s->cable.gb, &p->node.gb);
            struct GB* gb = p->core->board;
            GBSIOSetDriver(&gb->sio, &p->node.gb.d);
        }
    }
}

static void waitForStart(struct mCoreThread* thread) {
    struct Player* p = thread->userData;
    LinkSession* s = p->session;
    pthread_mutex_lock(&s->gate);
    while (!s->running && !atomic_load(&s->closing)) {
        pthread_cond_wait(&s->ready, &s->gate);
    }
    pthread_mutex_unlock(&s->gate);
}

static int64_t clockNs(void) {
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (int64_t)now.tv_sec * 1000000000 + now.tv_nsec;
}

static void pace(struct Player* p) {
    LinkSession* s = p->session;
    pthread_mutex_lock(&s->gate);
    while (s->paused && !atomic_load(&s->closing)) {
        pthread_cond_wait(&s->ready, &s->gate);
    }
    pthread_mutex_unlock(&s->gate);
    int64_t now = clockNs();
    int64_t period = 1000000000LL * p->core->frameCycles(p->core) / p->core->frequency(p->core);
    if (p->deadline < now - 3 * period) p->deadline = now;
    p->deadline += period;
    int64_t delay = p->deadline - now;
    if (delay > 0 && !atomic_load(&s->closing)) {
        struct timespec interval = {delay / 1000000000, delay % 1000000000};
        nanosleep(&interval, NULL);
    }
}

static void frameReady(struct mCoreThread* thread) {
    struct Player* p = thread->userData;
    struct mCore* core = p->core;
    int16_t pcm[2048];
    blip_t* left = core->getAudioChannel(core, 0);
    blip_t* right = core->getAudioChannel(core, 1);
    int frames = blip_samples_avail(left);
    if (frames > 1024) frames = 1024;
    memset(pcm, 0, frames * 2 * sizeof(*pcm));
    blip_read_samples(left, pcm, frames, 1);
    blip_read_samples(right, pcm + 1, frames, 1);

    pthread_mutex_lock(&p->output);
    for (size_t i = 0; i < p->width * p->height; ++i) {
        color_t c = p->pixels[i];
        p->video[i] = 0xFF000000u | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF);
    }
    size_t incoming = frames * 2;
    if (p->audioSize + incoming > AUDIO_SAMPLES) {
        size_t drop = p->audioSize + incoming - AUDIO_SAMPLES;
        p->audioStart = (p->audioStart + drop) % AUDIO_SAMPLES;
        p->audioSize -= drop;
    }
    for (size_t i = 0; i < incoming; ++i) {
        p->audio[(p->audioStart + p->audioSize + i) % AUDIO_SAMPLES] = pcm[i];
    }
    p->audioSize += incoming;
    ++p->frame;
    pthread_mutex_unlock(&p->output);
    core->setKeys(core, atomic_load(&p->keys));
    pace(p);
}

LinkSession* link_open(const char* const rom[2], const char* const save[2], int* error) {
    LinkSession* s = calloc(1, sizeof(*s));
    *error = 5;
    if (!s) return NULL;
    pthread_mutex_init(&s->link, NULL);
    pthread_mutex_init(&s->gate, NULL);
    pthread_cond_init(&s->ready, NULL);
    atomic_init(&s->closing, false);
    for (int i = 0; i < 2; ++i) {
        s->players[i].session = s;
        atomic_init(&s->players[i].keys, 0);
        pthread_mutex_init(&s->players[i].output, NULL);
    }
    for (int i = 0; i < 2; ++i) {
        struct Player* p = &s->players[i];
        struct mCore* core = mCoreFind(rom[i]);
        *error = i + 1;
        if (!core) goto fail;
        if (!core->init(core)) {
            free(core);
            goto fail;
        }
        p->core = core;
        mCoreInitConfig(core, NULL);
        mCoreConfigSetDefaultIntValue(&core->config, "useBios", 0);
        mCoreConfigSetDefaultIntValue(&core->config, "skipBios", 1);
        mCoreConfigSetDefaultIntValue(&core->config, "volume", 0x100);
        mCoreConfigSetDefaultIntValue(&core->config, "sgb.borders", 0);
        mCoreLoadForeignConfig(core, &core->config);
        if (!mCoreLoadFile(core, rom[i])) goto fail;
        *error = i + 3;
        if (!mCoreLoadSaveFile(core, save[i], false)) goto fail;
        core->desiredVideoDimensions(core, &p->width, &p->height);
        core->setVideoBuffer(core, p->pixels, p->width);
        blip_set_rates(core->getAudioChannel(core, 0), core->frequency(core), SAMPLE_RATE);
        blip_set_rates(core->getAudioChannel(core, 1), core->frequency(core), SAMPLE_RATE);
        core->setAudioBufferSize(core, 2048);
        p->thread.core = core;
        p->thread.userData = p;
        p->thread.frameCallback = frameReady;
        p->thread.resetCallback = waitForStart;
    }
    s->platform = s->players[0].core->platform(s->players[0].core);
    *error = 6;
    if (s->platform != s->players[1].core->platform(s->players[1].core)) goto fail;

    mCoreThreadStart(&s->players[0].thread);
    mCoreThreadStart(&s->players[1].thread);
    attachCable(s);
    pthread_mutex_lock(&s->gate);
    s->running = true;
    pthread_cond_broadcast(&s->ready);
    pthread_mutex_unlock(&s->gate);
    *error = 0;
    return s;
fail:
    link_close(s);
    return NULL;
}

void link_close(LinkSession* s) {
    if (!s) return;
    atomic_store(&s->closing, true);
    pthread_mutex_lock(&s->gate);
    pthread_cond_broadcast(&s->ready);
    pthread_mutex_unlock(&s->gate);
    for (int i = 0; i < 2; ++i) {
        if (s->players[i].thread.impl) mCoreThreadEnd(&s->players[i].thread);
    }
    for (int i = 0; i < 2; ++i) mCoreThreadJoin(&s->players[i].thread);
    if (s->running) {
        for (int i = 0; i < 2; ++i) {
            struct Player* p = &s->players[i];
            if (s->platform == mPLATFORM_GBA) {
                struct GBA* gba = p->core->board;
                GBASIOSetDriver(&gba->sio, NULL, SIO_MULTI);
                GBASIOSetDriver(&gba->sio, NULL, SIO_NORMAL_32);
            } else {
                struct GB* gb = p->core->board;
                GBSIOSetDriver(&gb->sio, NULL);
            }
        }
        mLockstepDeinit(&s->cable.common);
    }
    for (int i = 0; i < 2; ++i) {
        struct Player* p = &s->players[i];
        if (p->core) {
            mCoreConfigDeinit(&p->core->config);
            p->core->deinit(p->core);
        }
        pthread_mutex_destroy(&p->output);
    }
    pthread_cond_destroy(&s->ready);
    pthread_mutex_destroy(&s->gate);
    pthread_mutex_destroy(&s->link);
    free(s);
}

void link_input(LinkSession* s, int side, unsigned keys) {
    atomic_store(&s->players[side].keys, keys);
}

void link_pause(LinkSession* s, int paused) {
    pthread_mutex_lock(&s->gate);
    s->paused = paused;
    if (!paused) pthread_cond_broadcast(&s->ready);
    pthread_mutex_unlock(&s->gate);
}

unsigned link_dimensions(LinkSession* s, int side) {
    const struct Player* p = &s->players[side];
    return (p->width << 16) | p->height;
}

int link_video(LinkSession* s, int side, uint32_t* pixels, unsigned previous) {
    struct Player* p = &s->players[side];
    pthread_mutex_lock(&p->output);
    unsigned frame = p->frame;
    if (frame != previous) memcpy(pixels, p->video, p->width * p->height * sizeof(*pixels));
    pthread_mutex_unlock(&p->output);
    return (int)frame;
}

size_t link_audio(LinkSession* s, int side, int16_t* samples, size_t capacity) {
    struct Player* p = &s->players[side];
    pthread_mutex_lock(&p->output);
    if (p->audioSize > capacity * 2) {
        p->audioStart = (p->audioStart + p->audioSize - capacity * 2) % AUDIO_SAMPLES;
        p->audioSize = capacity * 2;
    }
    size_t count = (capacity < p->audioSize ? capacity : p->audioSize) & ~(size_t)1;
    for (size_t i = 0; i < count; ++i) samples[i] = p->audio[(p->audioStart + i) % AUDIO_SAMPLES];
    p->audioStart = (p->audioStart + count) % AUDIO_SAMPLES;
    p->audioSize -= count;
    pthread_mutex_unlock(&p->output);
    return count;
}
