#include "ds_player.h"

#include <cstdarg>
#include <cstdio>
#include <chrono>
#include <cstring>
#include <dlfcn.h>
#include <sys/stat.h>
#include <unistd.h>

namespace melonDS::Platform {

struct FileHandle {};
struct Thread { std::thread value; };
struct Semaphore { std::mutex lock; std::condition_variable changed; int count = 0; };
struct Mutex { std::mutex value; };

std::string GetLocalFilePath(const std::string& filename) { return filename; }
FileHandle* OpenFile(const std::string& path, FileMode mode) {
    bool writing = (mode & Write) != 0;
    bool reading = (mode & Read) != 0;
    const char* kind = "rb";
    if (writing) {
        if (mode & Append) kind = reading ? "a+b" : "ab";
        else if (mode & (Preserve | NoCreate)) kind = "r+b";
        else kind = reading ? "w+b" : "wb";
    }
    if ((mode & NoCreate) && !FileExists(path)) return nullptr;
    FILE* file = fopen(path.c_str(), kind);
    if (!file && writing && (mode & Preserve) && !(mode & NoCreate) && !FileExists(path)) {
        file = fopen(path.c_str(), "w+b");
    }
    return reinterpret_cast<FileHandle*>(file);
}
FileHandle* OpenLocalFile(const std::string&, FileMode) { return nullptr; }
bool FileExists(const std::string& path) { struct stat status{}; return stat(path.c_str(), &status) == 0; }
bool LocalFileExists(const std::string&) { return false; }
bool CheckFileWritable(const std::string& path) {
    auto file = OpenFile(path, FileMode(Write | Preserve));
    return file && CloseFile(file);
}
bool CheckLocalFileWritable(const std::string&) { return false; }
static FILE* fileOf(FileHandle* file) { return reinterpret_cast<FILE*>(file); }
bool CloseFile(FileHandle* file) { return file && fclose(fileOf(file)) == 0; }
bool IsEndOfFile(FileHandle* file) { return feof(fileOf(file)) != 0; }
bool FileReadLine(char* line, int count, FileHandle* file) { return fgets(line, count, fileOf(file)) != nullptr; }
u64 FilePosition(FileHandle* file) { return ftello(fileOf(file)); }
bool FileSeek(FileHandle* file, s64 offset, FileSeekOrigin origin) {
    int whence = origin == FileSeekOrigin::Start ? SEEK_SET : origin == FileSeekOrigin::Current ? SEEK_CUR : SEEK_END;
    return fseeko(fileOf(file), offset, whence) == 0;
}
void FileRewind(FileHandle* file) { rewind(fileOf(file)); }
u64 FileRead(void* data, u64 size, u64 count, FileHandle* file) { return fread(data, size, count, fileOf(file)); }
bool FileFlush(FileHandle* file) { return fflush(fileOf(file)) == 0; }
u64 FileWrite(const void* data, u64 size, u64 count, FileHandle* file) { return fwrite(data, size, count, fileOf(file)); }
u64 FileWriteFormatted(FileHandle* file, const char* format, ...) {
    va_list args;
    va_start(args, format);
    int count = vfprintf(fileOf(file), format, args);
    va_end(args);
    return count > 0 ? count : 0;
}
u64 FileLength(FileHandle* file) {
    auto position = FilePosition(file);
    if (!FileSeek(file, 0, FileSeekOrigin::End)) return 0;
    auto length = FilePosition(file);
    FileSeek(file, position, FileSeekOrigin::Start);
    return length;
}

void Log(LogLevel level, const char* fmt, ...) {
    if (level < Warn) return;
    va_list args;
    va_start(args, fmt);
    vfprintf(stderr, fmt, args);
    va_end(args);
}

Thread* Thread_Create(std::function<void()> func) { return new Thread{std::thread(std::move(func))}; }
void Thread_Wait(Thread* t) { if (t->value.joinable()) t->value.join(); }
void Thread_Free(Thread* t) { Thread_Wait(t); delete t; }
Semaphore* Semaphore_Create() { return new Semaphore; }
void Semaphore_Free(Semaphore* s) { delete s; }
void Semaphore_Reset(Semaphore* s) { std::lock_guard<std::mutex> lock(s->lock); s->count = 0; }
void Semaphore_Wait(Semaphore* s) {
    std::unique_lock<std::mutex> lock(s->lock);
    s->changed.wait(lock, [&] { return s->count > 0; });
    --s->count;
}
bool Semaphore_TryWait(Semaphore* s, int timeout) {
    std::unique_lock<std::mutex> lock(s->lock);
    if (s->count <= 0 && (timeout <= 0 || !s->changed.wait_for(lock, std::chrono::milliseconds(timeout),
            [&] { return s->count > 0; }))) return false;
    --s->count;
    return true;
}
void Semaphore_Post(Semaphore* s, int count) {
    {
        std::lock_guard<std::mutex> lock(s->lock);
        s->count += count;
    }
    s->changed.notify_all();
}
Mutex* Mutex_Create() { return new Mutex; }
void Mutex_Free(Mutex* m) { delete m; }
void Mutex_Lock(Mutex* m) { m->value.lock(); }
bool Mutex_TryLock(Mutex* m) { return m->value.try_lock(); }
void Mutex_Unlock(Mutex* m) { m->value.unlock(); }
void Sleep(u64 usecs) { std::this_thread::sleep_for(std::chrono::microseconds(usecs)); }
u64 GetUSCount() {
    return std::chrono::duration_cast<std::chrono::microseconds>(std::chrono::steady_clock::now().time_since_epoch()).count();
}
u64 GetMSCount() { return GetUSCount() / 1000; }

static DsPlayer& player(void* userdata) { return *static_cast<DsPlayer*>(userdata); }
void SignalStop(StopReason, void* userdata) { if (userdata) player(userdata).stopped = true; }
void WriteNDSSave(const u8* data, u32 length, u32, u32, void* userdata) {
    if (!userdata || !data || !length) return;
    auto& p = player(userdata);
    p.save.assign(data, data + length);
    if (!p.saveDirty) p.saveAt = std::chrono::steady_clock::now() + std::chrono::milliseconds(300);
    p.saveDirty = true;
}
void WriteGBASave(const u8*, u32, u32, u32, void*) {}
void WriteFirmware(const Firmware&, u32, u32, void*) {}
void WriteDateTime(int, int, int, int, int, int, void*) {}

void MP_Begin(void* u) { auto& p = player(u); p.wireless->Begin(p.id); }
void MP_End(void* u) { auto& p = player(u); p.wireless->End(p.id); }
int MP_SendPacket(u8* data, int len, u64 ts, void* u) { auto& p = player(u); return p.wireless->SendPacket(p.id, data, len, ts); }
int MP_RecvPacket(u8* data, u64* ts, void* u) { auto& p = player(u); return p.wireless->RecvPacket(p.id, data, ts); }
int MP_SendCmd(u8* data, int len, u64 ts, void* u) { auto& p = player(u); return p.wireless->SendCmd(p.id, data, len, ts); }
int MP_SendReply(u8* data, int len, u64 ts, u16 aid, void* u) { auto& p = player(u); return p.wireless->SendReply(p.id, data, len, ts, aid); }
int MP_SendAck(u8* data, int len, u64 ts, void* u) { auto& p = player(u); return p.wireless->SendAck(p.id, data, len, ts); }
int MP_RecvHostPacket(u8* data, u64* ts, void* u) { auto& p = player(u); return p.wireless->RecvHostPacket(p.id, data, ts); }
u16 MP_RecvReplies(u8* data, u64 ts, u16 aid, void* u) { auto& p = player(u); return p.wireless->RecvReplies(p.id, data, ts, aid); }

int Net_SendPacket(u8*, int, void*) { return 0; }
int Net_RecvPacket(u8*, void*) { return 0; }
void Camera_Start(int, void*) {}
void Camera_Stop(int, void*) {}
void Camera_CaptureFrame(int, u32* frame, int width, int height, bool, void*) {
    if (frame && width > 0 && height > 0) memset(frame, 0, width * height * sizeof(u32));
}
void Mic_Start(void*) {}
void Mic_Stop(void*) {}
int Mic_ReadInput(s16*, int, void*) { return 0; }
AACDecoder* AAC_Init() { return nullptr; }
void AAC_DeInit(AACDecoder*) {}
bool AAC_Configure(AACDecoder*, int, int) { return false; }
bool AAC_DecodeFrame(AACDecoder*, const void*, int, void*, int) { return false; }
bool Addon_KeyDown(KeyType, void*) { return false; }
void Addon_RumbleStart(u32, void*) {}
void Addon_RumbleStop(void*) {}
float Addon_MotionQuery(MotionQueryType, void*) { return 0; }
DynamicLibrary* DynamicLibrary_Load(const char* lib) { return reinterpret_cast<DynamicLibrary*>(dlopen(lib, RTLD_LAZY | RTLD_LOCAL)); }
void DynamicLibrary_Unload(DynamicLibrary* lib) { dlclose(lib); }
void* DynamicLibrary_LoadFunction(DynamicLibrary* lib, const char* name) { return dlsym(lib, name); }

} // namespace melonDS::Platform
