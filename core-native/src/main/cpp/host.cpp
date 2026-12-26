#include "host.h"
#include "achievements.h"

#include <android/log.h>
#include <dlfcn.h>

#include <chrono>
#include <cstdarg>
#include <cstdio>
#include <cstring>
#include <future>

namespace {

void coreLog(retro_log_level level, const char* format, ...) {
    va_list args;
    va_start(args, format);
    __android_log_vprint(level >= RETRO_LOG_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO,
                         "libretro", format, args);
    va_end(args);
}

bool readFile(const std::string& path, std::vector<uint8_t>& out) {
    FILE* file = fopen(path.c_str(), "rb");
    if (!file) return false;
    fseek(file, 0, SEEK_END);
    const long size = ftell(file);
    fseek(file, 0, SEEK_SET);
    out.resize(size > 0 ? static_cast<size_t>(size) : 0);
    const bool ok = fread(out.data(), 1, out.size(), file) == out.size();
    fclose(file);
    return ok;
}

// Запись через временный файл: сбой посреди записи не портит прежнее сохранение.
bool writeFile(const std::string& path, const void* data, size_t size) {
    const std::string tmp = path + ".tmp";
    FILE* file = fopen(tmp.c_str(), "wb");
    if (!file) return false;
    bool ok = fwrite(data, 1, size, file) == size;
    ok = (fclose(file) == 0) && ok;
    return ok && rename(tmp.c_str(), path.c_str()) == 0;
}

template <typename T>
bool resolve(void* library, T& target, const char* name) {
    target = reinterpret_cast<T>(dlsym(library, name));
    return target != nullptr;
}

}  // namespace

Host& Host::instance() {
    static Host host;
    return host;
}

std::string Host::start(const LaunchConfig& config) {
    std::lock_guard<std::recursive_mutex> api(api_);
    stop();
    quit_ = false;
    paused_ = false;
    thread_ = std::thread(&Host::threadMain, this);
    std::string error;
    runSync([&] { error = load(config); });
    if (!error.empty()) stop();
    return error;
}

void Host::stop() {
    std::lock_guard<std::recursive_mutex> api(api_);
    if (!thread_.joinable()) return;
    runSync([this] {
        unload();
        quit_ = true;
    });
    thread_.join();
}

void Host::setWindow(ANativeWindow* window) {
    std::lock_guard<std::recursive_mutex> api(api_);
    if (!thread_.joinable()) {
        if (window) ANativeWindow_release(window);
        return;
    }
    runSync([this, window] {
        if (window) {
            video_.attach(window);
            video_.draw(frame_, aspect());
        } else {
            video_.detach();
        }
    });
}

void Host::setPaused(bool paused) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([this, paused] {
        if (!loaded_ || paused_ == paused) return;
        paused_ = paused;
        if (paused) {
            audio_.pause();
            storeSaves();
        } else {
            audio_.start();
        }
    });
}

bool Host::saveState(const std::string& path) {
    std::lock_guard<std::recursive_mutex> api(api_);
    bool ok = false;
    runSync([&] {
        if (!loaded_) return;
        std::vector<uint8_t> state(core_.serialize_size());
        ok = !state.empty() && core_.serialize(state.data(), state.size()) &&
             writeFile(path, state.data(), state.size());
    });
    return ok;
}

bool Host::loadState(const std::string& path) {
    std::lock_guard<std::recursive_mutex> api(api_);
    bool ok = false;
    runSync([&] {
        std::vector<uint8_t> state;
        ok = loaded_ && readFile(path, state) && !state.empty() &&
             core_.unserialize(state.data(), state.size());
        if (ok) clearHistory();
    });
    return ok;
}

void Host::setCheats(const std::vector<std::string>& codes) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([&] {
        if (!loaded_) return;
        core_.cheat_reset();
        unsigned index = 0;
        for (const auto& code : codes) core_.cheat_set(index++, true, code.c_str());
    });
}

void Host::flushSaves() {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([this] { storeSaves(); });
}

std::vector<int32_t> Host::screenshot() {
    std::lock_guard<std::recursive_mutex> api(api_);
    std::vector<int32_t> out;
    runSync([&] {
        if (frame_.width == 0) return;
        const size_t count = static_cast<size_t>(frame_.width) * frame_.height;
        out.reserve(count + 2);
        out.push_back(static_cast<int32_t>(frame_.width));
        out.push_back(static_cast<int32_t>(frame_.height));
        for (size_t i = 0; i < count; ++i) {
            uint32_t argb;
            if (frame_.xrgb8888) {
                uint32_t pixel;
                memcpy(&pixel, frame_.pixels.data() + i * 4, 4);
                argb = 0xFF000000u | pixel;
            } else {
                uint16_t pixel;
                memcpy(&pixel, frame_.pixels.data() + i * 2, 2);
                const uint32_t r = (pixel >> 11) & 0x1F;
                const uint32_t g = (pixel >> 5) & 0x3F;
                const uint32_t b = pixel & 0x1F;
                argb = 0xFF000000u | ((r * 255 / 31) << 16) | ((g * 255 / 63) << 8) | (b * 255 / 31);
            }
            out.push_back(static_cast<int32_t>(argb));
        }
    });
    return out;
}

void Host::redraw() {
    video_.draw(frame_, aspect());
}

void Host::setRewind(bool enabled) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([this, enabled] {
        rewindEnabled_ = enabled;
        if (!enabled) clearHistory();
    });
}

void Host::clearHistory() {
    history_.clear();
    historyBytes_ = 0;
}

void Host::capture() {
    // Не больше 64 МБ и 600 снимков (около минуты); у крупных состояний история короче.
    constexpr size_t kMaxBytes = 64 * 1024 * 1024;
    constexpr size_t kMaxSnapshots = 600;
    std::vector<uint8_t> state(core_.serialize_size());
    if (state.empty() || state.size() > kMaxBytes || !core_.serialize(state.data(), state.size())) return;
    historyBytes_ += state.size();
    history_.push_back(std::move(state));
    while (history_.size() > kMaxSnapshots || historyBytes_ > kMaxBytes) {
        historyBytes_ -= history_.front().size();
        history_.pop_front();
    }
}

void Host::reset() {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([this] {
        if (loaded_) core_.reset();
        ra::reset();
        clearHistory();
    });
}

void Host::setSpeed(int speed) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([this, speed] { speed_ = speed < 1 ? 1 : (speed > 4 ? 4 : speed); });
}

void Host::setVideo(const VideoSettings& settings) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([&] {
        video_.configure(settings);
        redraw();
    });
}

std::string Host::setShader(const std::string& fragment,
                            const std::vector<std::pair<std::string, float>>& params) {
    std::lock_guard<std::recursive_mutex> api(api_);
    std::string error;
    runSync([&] {
        error = video_.setShader(fragment);
        for (const auto& [name, value] : params) video_.setShaderParam(name, value);
        redraw();
    });
    return error;
}

void Host::setShaderParam(const std::string& name, float value) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([&] {
        video_.setShaderParam(name, value);
        redraw();
    });
}

std::vector<std::string> Host::options() {
    std::lock_guard<std::recursive_mutex> api(api_);
    std::vector<std::string> out;
    runSync([&] {
        for (const auto& option : optionList_) {
            std::string values;
            for (const auto& value : option.values) values += (values.empty() ? "" : "|") + value;
            out.push_back(option.key + '\x1f' + option.label + '\x1f' + options_[option.key] + '\x1f' + values);
        }
    });
    return out;
}

void Host::setOption(const std::string& key, const std::string& value) {
    std::lock_guard<std::recursive_mutex> api(api_);
    runSync([&] {
        options_[key] = value;
        optionsChanged_ = true;
    });
}

void Host::runSync(const std::function<void()>& task) {
    if (!thread_.joinable()) return;
    std::promise<void> done;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        tasks_.emplace_back([&] {
            task();
            done.set_value();
        });
    }
    wake_.notify_one();
    done.get_future().wait();
}

void Host::threadMain() {
    using Clock = std::chrono::steady_clock;
    video_.init();
    auto next = Clock::now();
    unsigned frames = 0;
    unsigned sinceSnapshot = 0;
    unsigned rewindTick = 0;

    while (true) {
        std::deque<std::function<void()>> pending;
        {
            std::unique_lock<std::mutex> lock(mutex_);
            if (tasks_.empty() && (!loaded_ || paused_)) wake_.wait(lock, [this] { return !tasks_.empty(); });
            pending.swap(tasks_);
        }
        for (auto& task : pending) task();
        if (quit_) break;
        if (!loaded_ || paused_) continue;

        if (rewinding_ && rewindEnabled_) {
            // Назад по снимку раз в два кадра: втрое быстрее игры, без звука.
            if (++rewindTick % 2 == 0 && !history_.empty()) {
                const auto& state = history_.back();
                core_.unserialize(state.data(), state.size());
                if (history_.size() > 1) {
                    historyBytes_ -= state.size();
                    history_.pop_back();
                }
                muted_ = true;
                core_.run();
                muted_ = false;
                redraw();
            }
            const double rate = av_.timing.fps > 1.0 ? av_.timing.fps : 60.0;
            next += std::chrono::duration_cast<Clock::duration>(std::chrono::duration<double>(1.0 / rate));
            if (next < Clock::now()) next = Clock::now();
            std::this_thread::sleep_until(next);
            continue;
        }

        // Ускорение: несколько кадров ядра на один вывод, звук отбрасывается.
        for (int i = 0; i < speed_; ++i) {
            core_.run();
            ra::frame();
        }
        redraw();
        if (++frames % 600 == 0) storeSaves();
        if (rewindEnabled_ && (sinceSnapshot += speed_) >= 6) {
            sinceSnapshot = 0;
            capture();
        }

        audio_.reopenIfLost();
        const double fps = av_.timing.fps > 1.0 ? av_.timing.fps : 60.0;
        if (speed_ == 1 && audio_.healthy()) {
            // Темп по звуку: ждём, пока в буфере не останется около трёх кадров.
            const auto target = static_cast<size_t>(av_.timing.sample_rate / fps * 3);
            const auto deadline = Clock::now() + std::chrono::milliseconds(50);
            while (audio_.bufferedFrames() > target && Clock::now() < deadline) {
                std::this_thread::sleep_for(std::chrono::milliseconds(1));
            }
            next = Clock::now();
        } else {
            next += std::chrono::duration_cast<Clock::duration>(std::chrono::duration<double>(1.0 / fps));
            if (next < Clock::now()) next = Clock::now();
            std::this_thread::sleep_until(next);
        }
    }
    video_.destroy();
}

std::string Host::load(const LaunchConfig& config) {
    config_ = config;
    library_ = dlopen(config.core.c_str(), RTLD_NOW | RTLD_LOCAL);
    if (!library_) return std::string("Не удалось загрузить ядро: ") + dlerror();

    bool ok = true;
#define RESOLVE(name) ok = resolve(library_, core_.name, "retro_" #name) && ok
    RESOLVE(set_environment);
    RESOLVE(set_video_refresh);
    RESOLVE(set_audio_sample);
    RESOLVE(set_audio_sample_batch);
    RESOLVE(set_input_poll);
    RESOLVE(set_input_state);
    RESOLVE(init);
    RESOLVE(deinit);
    RESOLVE(get_system_info);
    RESOLVE(get_system_av_info);
    RESOLVE(load_game);
    RESOLVE(unload_game);
    RESOLVE(run);
    RESOLVE(reset);
    RESOLVE(serialize_size);
    RESOLVE(serialize);
    RESOLVE(unserialize);
    RESOLVE(cheat_reset);
    RESOLVE(cheat_set);
    RESOLVE(get_memory_data);
    RESOLVE(get_memory_size);
#undef RESOLVE
    if (!ok) {
        dlclose(library_);
        library_ = nullptr;
        return "Файл не является ядром libretro";
    }

    core_.set_environment(environment);
    core_.init();
    core_.set_video_refresh(videoRefresh);
    core_.set_audio_sample(audioSample);
    core_.set_audio_sample_batch(audioBatch);
    core_.set_input_poll(inputPoll);
    core_.set_input_state(inputState);

    retro_system_info info{};
    core_.get_system_info(&info);
    retro_game_info game{};
    game.path = config_.rom.c_str();
    if (!info.need_fullpath) {
        if (!readFile(config_.rom, romData_) || romData_.empty()) {
            unload();
            return "Не удалось прочитать файл игры";
        }
        game.data = romData_.data();
        game.size = romData_.size();
    }
    if (!core_.load_game(&game)) {
        unload();
        return "Ядро не смогло открыть игру";
    }
    loaded_ = true;
    core_.get_system_av_info(&av_);
    {
        // Хеш игры считается по файлу целиком, даже если ядру нужен только путь.
        std::vector<uint8_t> hashData;
        const std::vector<uint8_t>* rom = &romData_;
        if (romData_.empty() && readFile(config_.rom, hashData)) rom = &hashData;
        if (!rom->empty()) {
            ra::attach(config_.rom, rom->data(), rom->size(),
                       [](unsigned id) { return Host::instance().core_.get_memory_data(id); },
                       [](unsigned id) { return Host::instance().core_.get_memory_size(id); });
        }
    }
    restoreMemory(RETRO_MEMORY_SAVE_RAM, config_.sramPath);
    restoreMemory(RETRO_MEMORY_RTC, config_.rtcPath);
    lastSram_.clear();
    lastRtc_.clear();
    if (audio_.open(static_cast<int>(av_.timing.sample_rate + 0.5))) audio_.start();
    return "";
}

void Host::unload() {
    ra::detach();
    if (loaded_) {
        storeSaves();
        core_.unload_game();
        loaded_ = false;
    }
    audio_.close();
    if (library_) {
        core_.deinit();
        dlclose(library_);
        library_ = nullptr;
    }
    options_.clear();
    optionList_.clear();
    optionsChanged_ = false;
    speed_ = 1;
    rewindEnabled_ = false;
    muted_ = false;
    rewinding_ = false;
    clearHistory();
    romData_.clear();
    frame_ = Frame{};
    buttons_ = 0;
}

void Host::restoreMemory(unsigned id, const std::string& path) {
    void* memory = core_.get_memory_data(id);
    const size_t size = core_.get_memory_size(id);
    std::vector<uint8_t> data;
    if (memory && size && readFile(path, data)) {
        memcpy(memory, data.data(), data.size() < size ? data.size() : size);
    }
}

void Host::storeMemory(unsigned id, const std::string& path, std::vector<uint8_t>& last) {
    const auto* memory = static_cast<const uint8_t*>(core_.get_memory_data(id));
    const size_t size = core_.get_memory_size(id);
    if (!memory || !size) return;
    if (last.size() == size && memcmp(last.data(), memory, size) == 0) return;
    if (writeFile(path, memory, size)) last.assign(memory, memory + size);
}

void Host::storeSaves() {
    if (!loaded_) return;
    storeMemory(RETRO_MEMORY_SAVE_RAM, config_.sramPath, lastSram_);
    storeMemory(RETRO_MEMORY_RTC, config_.rtcPath, lastRtc_);
}

float Host::aspect() const {
    if (av_.geometry.aspect_ratio > 0.f) return av_.geometry.aspect_ratio;
    if (frame_.height == 0) return 4.f / 3.f;
    return static_cast<float>(frame_.width) / static_cast<float>(frame_.height);
}

bool Host::environment(unsigned command, void* data) {
    Host& host = instance();
    switch (command) {
        case RETRO_ENVIRONMENT_GET_CAN_DUPE:
            *static_cast<bool*>(data) = true;
            return true;
        case RETRO_ENVIRONMENT_SET_PIXEL_FORMAT: {
            const auto format = *static_cast<const retro_pixel_format*>(data);
            if (format != RETRO_PIXEL_FORMAT_RGB565 && format != RETRO_PIXEL_FORMAT_XRGB8888) return false;
            host.frame_.xrgb8888 = format == RETRO_PIXEL_FORMAT_XRGB8888;
            return true;
        }
        case RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY:
            *static_cast<const char**>(data) = host.config_.systemDir.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY:
            *static_cast<const char**>(data) = host.config_.saveDir.c_str();
            return true;
        case RETRO_ENVIRONMENT_GET_LOG_INTERFACE:
            static_cast<retro_log_callback*>(data)->log = coreLog;
            return true;
        case RETRO_ENVIRONMENT_SET_VARIABLES: {
            // Формат: "Описание; значение_по_умолчанию|другое|...".
            host.optionList_.clear();
            for (auto* v = static_cast<const retro_variable*>(data); v && v->key; ++v) {
                const std::string spec = v->value ? v->value : "";
                const size_t start = spec.find("; ");
                if (start == std::string::npos) continue;
                CoreOption option{v->key, spec.substr(0, start), {}};
                for (size_t from = start + 2; from <= spec.size();) {
                    size_t to = spec.find('|', from);
                    if (to == std::string::npos) to = spec.size();
                    option.values.push_back(spec.substr(from, to - from));
                    from = to + 1;
                }
                if (option.values.empty()) continue;
                std::string value = option.values.front();
                const auto chosen = host.config_.options.find(option.key);
                if (chosen != host.config_.options.end()) {
                    for (const auto& candidate : option.values) {
                        if (candidate == chosen->second) value = candidate;
                    }
                }
                host.options_[option.key] = value;
                host.optionList_.push_back(std::move(option));
            }
            return true;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE: {
            auto* variable = static_cast<retro_variable*>(data);
            const auto found = host.options_.find(variable->key);
            variable->value = found == host.options_.end() ? nullptr : found->second.c_str();
            return variable->value != nullptr;
        }
        case RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE:
            *static_cast<bool*>(data) = host.optionsChanged_;
            host.optionsChanged_ = false;
            return true;
        case RETRO_ENVIRONMENT_SET_GEOMETRY:
            host.av_.geometry = *static_cast<const retro_game_geometry*>(data);
            return true;
        case RETRO_ENVIRONMENT_SET_SYSTEM_AV_INFO: {
            const auto next = *static_cast<const retro_system_av_info*>(data);
            const bool rateChanged = next.timing.sample_rate != host.av_.timing.sample_rate;
            host.av_ = next;
            if (rateChanged && host.loaded_ &&
                host.audio_.open(static_cast<int>(next.timing.sample_rate + 0.5))) {
                host.audio_.start();
            }
            return true;
        }
        default:
            return false;
    }
}

void Host::videoRefresh(const void* data, unsigned width, unsigned height, size_t pitch) {
    if (!data) return;  // повтор предыдущего кадра
    Frame& frame = instance().frame_;
    const size_t row = static_cast<size_t>(width) * (frame.xrgb8888 ? 4 : 2);
    frame.width = width;
    frame.height = height;
    frame.pixels.resize(row * height);
    for (unsigned y = 0; y < height; ++y) {
        memcpy(frame.pixels.data() + y * row, static_cast<const uint8_t*>(data) + y * pitch, row);
    }
}

void Host::audioSample(int16_t left, int16_t right) {
    const int16_t samples[2] = {left, right};
    if (instance().speed_ == 1 && !instance().muted_) instance().audio_.write(samples, 1);
}

size_t Host::audioBatch(const int16_t* data, size_t frames) {
    if (instance().speed_ == 1 && !instance().muted_) instance().audio_.write(data, frames);
    return frames;
}

int16_t Host::inputState(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port != 0 || device != RETRO_DEVICE_JOYPAD || id > 15) return 0;
    return static_cast<int16_t>((instance().buttons_.load() >> id) & 1u);
}
