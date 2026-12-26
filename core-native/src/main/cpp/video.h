#pragma once

#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <android/native_window.h>

#include <cstdint>
#include <string>
#include <vector>

struct Frame {
    std::vector<uint8_t> pixels;  // строки без отступов
    unsigned width = 0;
    unsigned height = 0;
    bool xrgb8888 = false;
};

enum class AspectMode { Core = 0, FourByThree = 1, Stretch = 2, SixteenByNine = 3, ThreeByTwo = 4, OneByOne = 5 };
enum class ZoomMode { Fit = 0, Fill = 1, FitWidth = 2, FitHeight = 3 };

struct VideoSettings {
    AspectMode aspect = AspectMode::Core;
    bool integerScale = false;
    bool smooth = false;  // только для вывода без шейдера
    ZoomMode zoomMode = ZoomMode::Fit;
    int zoomPercent = 100;  // дополнительное увеличение, 100..200
};

// Вывод кадра через OpenGL ES. Все вызовы делаются из потока эмуляции.
class VideoOutput {
public:
    bool init();
    void destroy();
    void attach(ANativeWindow* window);  // забирает ссылку на окно
    void detach();
    void draw(const Frame& frame, float aspect);

    void configure(const VideoSettings& settings) { settings_ = settings; }
    // Пустой исходник отключает шейдер. Возвращает текст ошибки компиляции или пустую строку.
    std::string setShader(const std::string& fragment);
    void setShaderParam(const std::string& name, float value);

private:
    bool ensureTarget(int width, int height);
    void upload(const Frame& frame);

    EGLDisplay display_ = EGL_NO_DISPLAY;
    EGLConfig config_ = nullptr;
    EGLContext context_ = EGL_NO_CONTEXT;
    EGLSurface pbuffer_ = EGL_NO_SURFACE;
    EGLSurface surface_ = EGL_NO_SURFACE;
    ANativeWindow* window_ = nullptr;

    GLuint passthrough_ = 0;
    GLuint shader_ = 0;  // 0 — без шейдера
    GLuint quad_ = 0;
    GLuint texture_ = 0;
    GLuint target_ = 0;  // FBO: gl_FragCoord начинается с угла картинки, а не окна
    GLuint targetTexture_ = 0;
    int targetWidth_ = 0;
    int targetHeight_ = 0;

    GLint resolution_ = -1;
    GLint nativeResolution_ = -1;
    GLint time_ = -1;
    uint32_t frameCount_ = 0;
    VideoSettings settings_;
    std::vector<uint32_t> converted_;
};
