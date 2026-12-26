#pragma once

#include <atomic>
#include <condition_variable>
#include <deque>
#include <functional>
#include <map>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

#include "audio.h"
#include "libretro.h"
#include "video.h"

struct LaunchConfig {
    std::string core;
    std::string rom;
    std::string systemDir;
    std::string saveDir;
    std::string sramPath;
    std::string rtcPath;
    std::map<std::string, std::string> options;  // выбранное пользователем
};

struct CoreOption {
    std::string key;
    std::string label;
    std::vector<std::string> values;
};

struct CoreApi {
    void (*set_environment)(retro_environment_t);
    void (*set_video_refresh)(retro_video_refresh_t);
    void (*set_audio_sample)(retro_audio_sample_t);
    void (*set_audio_sample_batch)(retro_audio_sample_batch_t);
    void (*set_input_poll)(retro_input_poll_t);
    void (*set_input_state)(retro_input_state_t);
    void (*init)();
    void (*deinit)();
    void (*get_system_info)(retro_system_info*);
    void (*get_system_av_info)(retro_system_av_info*);
    bool (*load_game)(const retro_game_info*);
    void (*unload_game)();
    void (*run)();
    void (*reset)();
    size_t (*serialize_size)();
    bool (*serialize)(void*, size_t);
    bool (*unserialize)(const void*, size_t);
    void (*cheat_reset)();
    void (*cheat_set)(unsigned, bool, const char*);
    void* (*get_memory_data)(unsigned);
    size_t (*get_memory_size)(unsigned);
};

// Libretro-хост. Колбэки libretro не принимают контекст, поэтому экземпляр один на процесс.
// Ядро и OpenGL живут в собственном потоке, остальные потоки ставят ему задачи.
class Host {
public:
    static Host& instance();

    std::string start(const LaunchConfig& config);  // пустая строка = успех
    void stop();
    void setWindow(ANativeWindow* window);
    void setPaused(bool paused);
    void setButtons(uint32_t mask) { buttons_ = mask; }
    bool saveState(const std::string& path);
    bool loadState(const std::string& path);
    void flushSaves();
    std::vector<int32_t> screenshot();  // ширина, высота, ARGB
    void reset();
    void setCheats(const std::vector<std::string>& codes);  // заменяет весь набор
    void setRewind(bool enabled);
    void setRewinding(bool active) { rewinding_ = active; }
    void setSpeed(int speed);
    void setVideo(const VideoSettings& settings);
    std::string setShader(const std::string& fragment, const std::vector<std::pair<std::string, float>>& params);
    void setShaderParam(const std::string& name, float value);
    // По строке на опцию: ключ, название, текущее значение, варианты через '|' (разделитель \x1f).
    std::vector<std::string> options();
    void setOption(const std::string& key, const std::string& value);

private:
    Host() = default;

    void threadMain();
    void runSync(const std::function<void()>& task);
    std::string load(const LaunchConfig& config);
    void unload();
    void restoreMemory(unsigned id, const std::string& path);
    void storeMemory(unsigned id, const std::string& path, std::vector<uint8_t>& last);
    void storeSaves();
    float aspect() const;
    void redraw();
    void capture();
    void clearHistory();

    static bool environment(unsigned command, void* data);
    static void videoRefresh(const void* data, unsigned width, unsigned height, size_t pitch);
    static void audioSample(int16_t left, int16_t right);
    static size_t audioBatch(const int16_t* data, size_t frames);
    static void inputPoll() {}
    static int16_t inputState(unsigned port, unsigned device, unsigned index, unsigned id);

    std::recursive_mutex api_;  // вызовы извне идут по одному
    std::thread thread_;
    std::mutex mutex_;
    std::condition_variable wake_;
    std::deque<std::function<void()>> tasks_;
    bool quit_ = false;
    bool paused_ = false;
    bool loaded_ = false;
    int speed_ = 1;
    bool rewindEnabled_ = false;
    bool muted_ = false;
    std::atomic<bool> rewinding_{false};
    std::deque<std::vector<uint8_t>> history_;  // снимки состояния, новые в конце
    size_t historyBytes_ = 0;
    bool optionsChanged_ = false;
    std::vector<CoreOption> optionList_;

    void* library_ = nullptr;
    CoreApi core_{};
    LaunchConfig config_;
    retro_system_av_info av_{};
    std::map<std::string, std::string> options_;  // значения по умолчанию от ядра
    std::vector<uint8_t> romData_;
    std::vector<uint8_t> lastSram_;
    std::vector<uint8_t> lastRtc_;
    Frame frame_;
    VideoOutput video_;
    AudioOutput audio_;
    std::atomic<uint32_t> buttons_{0};
};
