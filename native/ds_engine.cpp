#include "ds_engine.h"
#include "ds_player.h"

#include <algorithm>
#include <cstring>
#include <fstream>
#include <unistd.h>

using namespace std::chrono;
using melonDS::NDS;
using melonDS::NDSArgs;

namespace {

constexpr size_t MaxRom = 1024 * 1024 * 1024;
constexpr size_t MaxSave = 2 * 1024 * 1024;

bool validRom(const uint8_t* bytes, size_t length) {
    melonDS::NDSHeader header{};
    if (length < sizeof(header)) return false;
    std::memcpy(&header, bytes, sizeof(header));
    auto contains = [length](uint32_t offset, uint32_t size) {
        return offset >= 0x200 && offset % 4 == 0 && size != 0
            && offset <= length && ((static_cast<size_t>(size) + 3) & ~size_t(3)) <= length - offset;
    };
    uint32_t arm9Size = header.ARM9Size;
    if (header.ARM9ROMOffset >= 0x4000 && header.ARM9ROMOffset < 0x8000) {
        arm9Size = std::max(arm9Size, 0x800u);
    }
    return contains(header.ARM9ROMOffset, arm9Size) && contains(header.ARM7ROMOffset, header.ARM7Size);
}

std::unique_ptr<uint8_t[]> readBytes(std::ifstream& file, size_t max, size_t& length,
                                     size_t allocation = 0) {
    length = 0;
    auto count = file.tellg();
    if (count <= 0 || static_cast<uint64_t>(count) > max) return {};
    size_t fileSize = static_cast<size_t>(count);
    size_t size = std::max(allocation, fileSize);
    std::unique_ptr<uint8_t[]> bytes(new uint8_t[size]);
    file.seekg(0);
    if (!file.read(reinterpret_cast<char*>(bytes.get()), count)) return {};
    std::fill(bytes.get() + fileSize, bytes.get() + size, 0);
    length = fileSize;
    return bytes;
}

size_t romAllocation(std::ifstream& file) {
    auto length = file.tellg();
    if (length <= 0 || static_cast<uint64_t>(length) > MaxRom) return 0;
    size_t padded = 1;
    while (padded < static_cast<size_t>(length)) padded *= 2;
    return padded;
}

bool writeSave(DsPlayer& p) {
    if (!p.saveDirty) return true;
    auto tmp = p.savePath + ".ds-temp";
    FILE* file = fopen(tmp.c_str(), "wb");
    if (!file) return false;
    bool ok = fwrite(p.save.data(), 1, p.save.size(), file) == p.save.size();
    if (ok) ok = fflush(file) == 0 && fsync(fileno(file)) == 0;
    ok = fclose(file) == 0 && ok;
    ok = ok && rename(tmp.c_str(), p.savePath.c_str()) == 0;
    if (!ok) unlink(tmp.c_str());
    p.saveDirty = !ok;
    p.saveAt = steady_clock::now() + seconds(1);
    return ok;
}

void updateOutput(DsPlayer& p) {
    auto& gpu = p.core->GPU;
    const auto& front = gpu.Framebuffer[gpu.FrontBuffer];
    int16_t chunk[2048];
    int count = p.core->SPU.ReadOutput(chunk, 1024) * 2;
    std::lock_guard<std::mutex> lock(p.output);
    if (front[0] && front[1]) {
        for (int screen = 0; screen < 2; ++screen) {
            for (int i = 0; i < DsPlayer::ImageSize; ++i) {
                uint32_t color = front[screen][i];
                // Software renderer stores B, G, R, A bytes on little endian.
                p.pixels[screen * DsPlayer::ImageSize + i] = color | 0xFF000000u;
            }
        }
        ++p.frame;
    }
    p.pcm.insert(p.pcm.end(), chunk, chunk + count);
    if (p.pcm.size() > 8192) p.pcm.erase(p.pcm.begin(), p.pcm.end() - 8192);
}

void run(DsSession& session, DsPlayer& p) {
    constexpr auto frameDuration = nanoseconds(16715113);
    auto deadline = steady_clock::now();
    int lastTouch = -1;
    for (;;) {
        {
            std::unique_lock<std::mutex> lock(session.gate);
            session.wake.wait(lock, [&] { return session.stopping || !session.paused; });
            if (session.stopping) break;
        }
        if (p.stopped) break;

        p.core->SetKeyMask(~p.keys.load());
        int touch = p.stylus.load();
        if (touch != lastTouch) {
            if (touch < 0) p.core->ReleaseScreen();
            else p.core->TouchScreen(touch & 255, touch >> 8);
            lastTouch = touch;
        }

        p.core->RunFrame();
        updateOutput(p);
        if (p.saveDirty && steady_clock::now() >= p.saveAt) writeSave(p);

        auto now = steady_clock::now();
        if (deadline < now - frameDuration * 3) deadline = now;
        deadline += frameDuration;
        std::unique_lock<std::mutex> lock(session.gate);
        session.wake.wait_until(lock, deadline, [&] { return session.stopping || session.paused; });
    }
    p.core->Stop();
    if (!writeSave(p)) melonDS::Platform::Log(melonDS::Platform::Error, "Could not write DS save\n");
}

} // namespace

DsSession* ds_open(const char* const rom[2], const char* const save[2], int* error) {
    *error = 5;
    std::unique_ptr<DsSession, decltype(&ds_close)> session(nullptr, ds_close);
    try {
        session.reset(new DsSession);
        for (int side = 0; side < 2; side++) {
            auto& p = session->players[side];
            p.id = side;
            p.wireless = &session->wireless;
            p.savePath = save[side];

            size_t romLength = 0;
            *error = side + 1;
            std::ifstream romFile(rom[side], std::ios::binary | std::ios::ate);
            // Pad trimmed ROMs during the initial read to avoid a second full-size buffer in melonDS.
            size_t allocation = romAllocation(romFile);
            if (allocation == 0) return nullptr;
            auto romBytes = readBytes(romFile, MaxRom, romLength, allocation);
            if (!romBytes || !validRom(romBytes.get(), romLength)) return nullptr;

            melonDS::NDSCart::NDSCartArgs cartArgs{};
            std::ifstream saveFile(save[side], std::ios::binary | std::ios::ate);
            if (saveFile && saveFile.tellg() > 0) {
                *error = side + 3;
                size_t saveLength = 0;
                cartArgs.SRAM = readBytes(saveFile, MaxSave, saveLength);
                if (!cartArgs.SRAM) return nullptr;
                cartArgs.SRAMLength = saveLength;
            }

            *error = side + 1;
            auto cart = melonDS::NDSCart::ParseROM(std::move(romBytes), allocation, &p, std::move(cartArgs));
            if (!cart) return nullptr;
            NDSArgs args;
            args.OutputSampleRate = 44100;
            args.Firmware.GetHeader().MacAddr[5] += side;
            args.Firmware.UpdateChecksums();
            p.core = std::make_unique<NDS>(std::move(args), &p);
            p.core->SetNDSCart(std::move(cart));
            p.core->Reset();
            p.core->SetupDirectBoot("game.nds");
        }
        *error = 5;
        for (auto& p : session->players) p.core->Start();
        for (auto& p : session->players) p.worker = std::thread(run, std::ref(*session), std::ref(p));
    } catch (const std::bad_alloc&) {
        *error = 7;
        return nullptr;
    } catch (const std::exception&) {
        return nullptr;
    }
    *error = 0;
    return session.release();
}

void ds_close(DsSession* s) {
    if (!s) return;
    {
        std::lock_guard<std::mutex> lock(s->gate);
        s->stopping = true;
    }
    s->wake.notify_all();
    for (auto& player : s->players) {
        if (player.worker.joinable()) player.worker.join();
    }
    delete s;
}

void ds_pause(DsSession* s, int paused) {
    {
        std::lock_guard<std::mutex> lock(s->gate);
        s->paused = paused;
    }
    s->wake.notify_all();
}

void ds_input(DsSession* s, int side, unsigned keys) { s->players[side].keys = keys; }

void ds_touch(DsSession* s, int side, int x, int y) {
    s->players[side].stylus = x < 0 || y < 0 ? -1 : ((y << 8) | x);
}

int ds_video(DsSession* s, int side, uint32_t* pixels, unsigned previous) {
    auto& p = s->players[side];
    std::lock_guard<std::mutex> lock(p.output);
    if (p.frame != previous) std::copy(p.pixels.begin(), p.pixels.end(), pixels);
    return static_cast<int>(p.frame);
}

size_t ds_audio(DsSession* s, int side, int16_t* samples, size_t capacity) {
    auto& p = s->players[side];
    std::lock_guard<std::mutex> lock(p.output);
    if (p.pcm.size() > capacity * 2) p.pcm.erase(p.pcm.begin(), p.pcm.end() - capacity * 2);
    auto count = std::min(p.pcm.size(), capacity) & ~size_t(1);
    std::copy_n(p.pcm.begin(), count, samples);
    p.pcm.erase(p.pcm.begin(), p.pcm.begin() + count);
    return count;
}
