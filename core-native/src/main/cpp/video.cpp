#include "video.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace {

// GLSL ES 1.00: этого ждут сторонние однопроходные .frag.
// Строка кадра 0 — верх картинки, поэтому v переворачивается.
const char* kVertex = R"(#version 100
attribute vec2 a_pos;
varying vec2 v_uv;
void main() {
    v_uv = vec2(a_pos.x, 1.0 - a_pos.y);
    gl_Position = vec4(a_pos * 2.0 - 1.0, 0.0, 1.0);
})";

const char* kPassthrough = R"(#version 100
precision mediump float;
uniform sampler2D u_tex;
varying vec2 v_uv;
void main() {
    gl_FragColor = vec4(texture2D(u_tex, v_uv).rgb, 1.0);
})";

GLuint compile(GLenum type, const char* source, std::string& error) {
    GLuint shader = glCreateShader(type);
    glShaderSource(shader, 1, &source, nullptr);
    glCompileShader(shader);
    GLint ok = 0;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &ok);
    if (ok) return shader;
    char log[1024] = {};
    glGetShaderInfoLog(shader, sizeof(log), nullptr, log);
    error = log[0] ? log : "shader compile error";
    glDeleteShader(shader);
    return 0;
}

GLuint link(const char* fragmentSource, std::string& error) {
    const GLuint vertex = compile(GL_VERTEX_SHADER, kVertex, error);
    if (!vertex) return 0;
    const GLuint fragment = compile(GL_FRAGMENT_SHADER, fragmentSource, error);
    if (!fragment) {
        glDeleteShader(vertex);
        return 0;
    }
    GLuint program = glCreateProgram();
    glAttachShader(program, vertex);
    glAttachShader(program, fragment);
    glBindAttribLocation(program, 0, "a_pos");
    glLinkProgram(program);
    glDeleteShader(vertex);
    glDeleteShader(fragment);
    GLint ok = 0;
    glGetProgramiv(program, GL_LINK_STATUS, &ok);
    if (ok) return program;
    char log[1024] = {};
    glGetProgramInfoLog(program, sizeof(log), nullptr, log);
    error = log[0] ? log : "shader link error";
    glDeleteProgram(program);
    return 0;
}

GLuint createTexture() {
    GLuint texture = 0;
    glGenTextures(1, &texture);
    glBindTexture(GL_TEXTURE_2D, texture);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    return texture;
}

}  // namespace

bool VideoOutput::init() {
    display_ = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (!eglInitialize(display_, nullptr, nullptr)) return false;

    const EGLint configAttribs[] = {
        EGL_RENDERABLE_TYPE, 0x0040 /* EGL_OPENGL_ES3_BIT */,
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT | EGL_PBUFFER_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_NONE};
    EGLint count = 0;
    if (!eglChooseConfig(display_, configAttribs, &config_, 1, &count) || count < 1) return false;

    const EGLint contextAttribs[] = {EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE};
    context_ = eglCreateContext(display_, config_, EGL_NO_CONTEXT, contextAttribs);
    const EGLint pbufferAttribs[] = {EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE};
    pbuffer_ = eglCreatePbufferSurface(display_, config_, pbufferAttribs);
    if (context_ == EGL_NO_CONTEXT || !eglMakeCurrent(display_, pbuffer_, pbuffer_, context_)) return false;

    std::string error;
    passthrough_ = link(kPassthrough, error);

    const GLfloat corners[] = {0.f, 0.f, 1.f, 0.f, 0.f, 1.f, 1.f, 1.f};
    glGenBuffers(1, &quad_);
    glBindBuffer(GL_ARRAY_BUFFER, quad_);
    glBufferData(GL_ARRAY_BUFFER, sizeof(corners), corners, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 0, nullptr);

    texture_ = createTexture();
    return passthrough_ != 0;
}

void VideoOutput::attach(ANativeWindow* window) {
    detach();
    window_ = window;
    surface_ = eglCreateWindowSurface(display_, config_, window_, nullptr);
    if (surface_ != EGL_NO_SURFACE) eglMakeCurrent(display_, surface_, surface_, context_);
}

void VideoOutput::detach() {
    if (surface_ != EGL_NO_SURFACE) {
        eglMakeCurrent(display_, pbuffer_, pbuffer_, context_);
        eglDestroySurface(display_, surface_);
        surface_ = EGL_NO_SURFACE;
    }
    if (window_) {
        ANativeWindow_release(window_);
        window_ = nullptr;
    }
}

std::string VideoOutput::setShader(const std::string& fragment) {
    std::string error;
    GLuint next = 0;
    if (!fragment.empty()) next = link(fragment.c_str(), error);
    // При ошибке остаётся вывод без шейдера.
    if (shader_) glDeleteProgram(shader_);
    shader_ = next;
    if (shader_) {
        resolution_ = glGetUniformLocation(shader_, "u_resolution");
        nativeResolution_ = glGetUniformLocation(shader_, "u_native_resolution");
        time_ = glGetUniformLocation(shader_, "u_time");
    }
    return error;
}

void VideoOutput::setShaderParam(const std::string& name, float value) {
    if (!shader_) return;
    glUseProgram(shader_);
    glUniform1f(glGetUniformLocation(shader_, name.c_str()), value);
}

void VideoOutput::upload(const Frame& frame) {
    glBindTexture(GL_TEXTURE_2D, texture_);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    if (frame.xrgb8888) {
        // В памяти B,G,R,X — меняем местами R и B, чтобы шейдерам не приходилось.
        const size_t count = static_cast<size_t>(frame.width) * frame.height;
        converted_.resize(count);
        for (size_t i = 0; i < count; ++i) {
            uint32_t p;
            memcpy(&p, frame.pixels.data() + i * 4, 4);
            converted_[i] = 0xFF000000u | ((p & 0xFFu) << 16) | (p & 0xFF00u) | ((p >> 16) & 0xFFu);
        }
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, frame.width, frame.height, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, converted_.data());
    } else {
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGB565, frame.width, frame.height, 0,
                     GL_RGB, GL_UNSIGNED_SHORT_5_6_5, frame.pixels.data());
    }
    const GLint filter = shader_ || settings_.smooth ? GL_LINEAR : GL_NEAREST;
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
}

bool VideoOutput::ensureTarget(int width, int height) {
    if (target_ && width == targetWidth_ && height == targetHeight_) return true;
    if (!target_) {
        glGenFramebuffers(1, &target_);
        targetTexture_ = createTexture();
    }
    glBindTexture(GL_TEXTURE_2D, targetTexture_);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, nullptr);
    glBindFramebuffer(GL_FRAMEBUFFER, target_);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, targetTexture_, 0);
    const bool ok = glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE;
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    targetWidth_ = ok ? width : 0;
    targetHeight_ = ok ? height : 0;
    return ok;
}

void VideoOutput::draw(const Frame& frame, float aspect) {
    if (surface_ == EGL_NO_SURFACE || frame.width == 0) return;

    EGLint width = 0;
    EGLint height = 0;
    eglQuerySurface(display_, surface_, EGL_WIDTH, &width);
    eglQuerySurface(display_, surface_, EGL_HEIGHT, &height);

    switch (settings_.aspect) {
        case AspectMode::FourByThree: aspect = 4.f / 3.f; break;
        case AspectMode::SixteenByNine: aspect = 16.f / 9.f; break;
        case AspectMode::ThreeByTwo: aspect = 3.f / 2.f; break;
        case AspectMode::OneByOne: aspect = 1.f; break;
        default: break;
    }

    int w = width;
    int h = static_cast<int>(std::lround(width / aspect));
    if (h > height) {
        h = height;
        w = static_cast<int>(std::lround(height * aspect));
    }
    if (settings_.aspect == AspectMode::Stretch) {
        w = width;
        h = height;
    } else if (settings_.zoomMode == ZoomMode::Fill) {
        // Заполнить экран целиком, лишнее обрезается.
        w = std::max(width, static_cast<int>(std::lround(height * aspect)));
        h = static_cast<int>(std::lround(w / aspect));
    } else if (settings_.zoomMode == ZoomMode::FitWidth) {
        w = width;
        h = static_cast<int>(std::lround(width / aspect));
    } else if (settings_.zoomMode == ZoomMode::FitHeight) {
        h = height;
        w = static_cast<int>(std::lround(height * aspect));
    } else if (settings_.integerScale) {
        // Целое число пикселей экрана на строку кадра; если кадр не помещается — обычное вписывание.
        const int scale = std::min(h / static_cast<int>(frame.height),
                                   static_cast<int>(w / (frame.height * aspect)));
        if (scale >= 1) {
            h = scale * static_cast<int>(frame.height);
            w = static_cast<int>(std::lround(h * aspect));
        }
    }
    if (settings_.zoomPercent > 100) {
        w = w * settings_.zoomPercent / 100;
        h = h * settings_.zoomPercent / 100;
    }
    // Поверхность шейдера не больше 4096 по стороне.
    w = std::clamp(w, 1, 4096);
    h = std::clamp(h, 1, 4096);
    const int x = (width - w) / 2;
    const int y = (height - h) / 2;

    upload(frame);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glViewport(0, 0, width, height);
    glClearColor(0.f, 0.f, 0.f, 1.f);
    glClear(GL_COLOR_BUFFER_BIT);

    const bool shaded = shader_ && ensureTarget(w, h);
    glBindTexture(GL_TEXTURE_2D, texture_);
    if (shaded) {
        glBindFramebuffer(GL_FRAMEBUFFER, target_);
        glViewport(0, 0, w, h);
        glUseProgram(shader_);
        glUniform2f(resolution_, static_cast<float>(w), static_cast<float>(h));
        glUniform2f(nativeResolution_, static_cast<float>(frame.width), static_cast<float>(frame.height));
        // Счётчик кадров по кругу, чтобы float не терял точность.
        glUniform1f(time_, static_cast<float>(++frameCount_ % (1u << 20)));
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, target_);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0);
        glBlitFramebuffer(0, 0, w, h, x, y, x + w, y + h, GL_COLOR_BUFFER_BIT, GL_NEAREST);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    } else {
        glViewport(x, y, w, h);
        glUseProgram(passthrough_);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }
    eglSwapBuffers(display_, surface_);
}

void VideoOutput::destroy() {
    if (display_ == EGL_NO_DISPLAY) return;
    detach();
    eglMakeCurrent(display_, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    if (pbuffer_ != EGL_NO_SURFACE) eglDestroySurface(display_, pbuffer_);
    if (context_ != EGL_NO_CONTEXT) eglDestroyContext(display_, context_);
    eglTerminate(display_);
    display_ = EGL_NO_DISPLAY;
    // Объекты GL удалены вместе с контекстом.
    passthrough_ = shader_ = quad_ = texture_ = target_ = targetTexture_ = 0;
    targetWidth_ = targetHeight_ = 0;
    frameCount_ = 0;
    settings_ = VideoSettings{};
}
