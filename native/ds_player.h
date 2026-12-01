#ifndef DUAL_LINK_DS_PLAYER_H
#define DUAL_LINK_DS_PLAYER_H

#include <array>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <deque>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "NDS.h"
#include "net/LocalMP.h"

struct DsPlayer {
    static constexpr int Width = 256;
    static constexpr int Height = 192;
    static constexpr int ImageSize = Width * Height;

    melonDS::LocalMP* wireless = nullptr;
    int id = 0;
    std::string savePath;
    std::vector<uint8_t> save;
    std::chrono::steady_clock::time_point saveAt;
    bool saveDirty = false;

    std::unique_ptr<melonDS::NDS> core;
    std::thread worker;
    std::atomic<bool> stopped{false};
    std::atomic<unsigned> keys{0};
    std::atomic<int> stylus{-1};

    std::mutex output;
    std::array<uint32_t, ImageSize * 2> pixels{};
    std::deque<int16_t> pcm;
    unsigned frame = 0;
};

struct DsSession {
    melonDS::LocalMP wireless;
    DsPlayer players[2];
    std::mutex gate;
    std::condition_variable wake;
    bool stopping = false;
    bool paused = false;
};
#endif
