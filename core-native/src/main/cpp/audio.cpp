#include "audio.h"

#include <algorithm>

bool AudioOutput::open(int sampleRate) {
    close();
    sampleRate_ = sampleRate;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        ring_.assign(static_cast<size_t>(sampleRate) / 4 * 2, 0);  // 250 мс
        head_ = size_ = 0;
    }
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Shared)
        ->setFormat(oboe::AudioFormat::I16)
        ->setChannelCount(oboe::ChannelCount::Stereo)
        ->setSampleRate(sampleRate)
        ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
        ->setUsage(oboe::Usage::Game)
        ->setDataCallback(this)
        ->setErrorCallback(this);
    lost_ = false;
    return builder.openStream(stream_) == oboe::Result::OK;
}

void AudioOutput::close() {
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

void AudioOutput::start() {
    if (stream_) stream_->requestStart();
}

void AudioOutput::pause() {
    if (stream_) stream_->requestPause();
}

void AudioOutput::reopenIfLost() {
    if (lost_ && open(sampleRate_)) start();
}

void AudioOutput::write(const int16_t* samples, size_t frames) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (ring_.empty()) return;
    const size_t count = std::min(frames * 2, ring_.size() - size_);
    for (size_t i = 0; i < count; ++i) ring_[(head_ + size_ + i) % ring_.size()] = samples[i];
    size_ += count;
}

size_t AudioOutput::bufferedFrames() {
    std::lock_guard<std::mutex> lock(mutex_);
    return size_ / 2;
}

oboe::DataCallbackResult AudioOutput::onAudioReady(oboe::AudioStream*, void* data, int32_t frames) {
    auto* out = static_cast<int16_t*>(data);
    const size_t wanted = static_cast<size_t>(frames) * 2;
    std::lock_guard<std::mutex> lock(mutex_);
    const size_t count = std::min(wanted, size_);
    for (size_t i = 0; i < count; ++i) out[i] = ring_[(head_ + i) % ring_.size()];
    std::fill(out + count, out + wanted, static_cast<int16_t>(0));
    if (!ring_.empty()) head_ = (head_ + count) % ring_.size();
    size_ -= count;
    return oboe::DataCallbackResult::Continue;
}
