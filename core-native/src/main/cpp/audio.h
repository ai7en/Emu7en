#pragma once

#include <oboe/Oboe.h>

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

// Стереовыход с кольцевым буфером. Заполненность буфера задаёт темп эмуляции.
class AudioOutput : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    bool open(int sampleRate);
    void close();
    void start();
    void pause();
    void write(const int16_t* samples, size_t frames);
    size_t bufferedFrames();
    bool healthy() const { return stream_ != nullptr && !lost_; }
    void reopenIfLost();

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* data, int32_t frames) override;
    void onErrorAfterClose(oboe::AudioStream*, oboe::Result) override { lost_ = true; }

private:
    std::shared_ptr<oboe::AudioStream> stream_;
    std::mutex mutex_;
    std::vector<int16_t> ring_;
    size_t head_ = 0;
    size_t size_ = 0;
    int sampleRate_ = 0;
    std::atomic<bool> lost_{false};
};
