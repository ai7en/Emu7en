#include <algorithm>
#include <android/native_window_jni.h>
#include <jni.h>

#include "achievements.h"
#include "host.h"

namespace {

std::string toString(JNIEnv* env, jstring value) {
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

std::string element(JNIEnv* env, jobjectArray array, jsize index) {
    auto value = static_cast<jstring>(env->GetObjectArrayElement(array, index));
    std::string out = toString(env, value);
    env->DeleteLocalRef(value);
    return out;
}

}  // namespace

#define BRIDGE(type, name) extern "C" JNIEXPORT type JNICALL Java_com_ai7en_emu7en_core_NativeBridge_##name

BRIDGE(jstring, start)(JNIEnv* env, jobject, jstring core, jstring rom, jstring systemDir,
                       jstring saveDir, jstring sram, jstring rtc, jobjectArray options) {
    LaunchConfig config{toString(env, core), toString(env, rom), toString(env, systemDir),
                        toString(env, saveDir), toString(env, sram), toString(env, rtc), {}};
    // options: пары ключ, значение.
    for (jsize i = 0; i + 1 < env->GetArrayLength(options); i += 2) {
        config.options[element(env, options, i)] = element(env, options, i + 1);
    }
    const std::string error = Host::instance().start(config);
    return error.empty() ? nullptr : env->NewStringUTF(error.c_str());
}

BRIDGE(void, stop)(JNIEnv*, jobject) { Host::instance().stop(); }

BRIDGE(void, setSurface)(JNIEnv* env, jobject, jobject surface) {
    Host::instance().setWindow(surface ? ANativeWindow_fromSurface(env, surface) : nullptr);
}

BRIDGE(void, setPaused)(JNIEnv*, jobject, jboolean paused) { Host::instance().setPaused(paused); }

BRIDGE(void, setButtons)(JNIEnv*, jobject, jint mask) {
    Host::instance().setButtons(static_cast<uint32_t>(mask));
}

BRIDGE(jboolean, saveState)(JNIEnv* env, jobject, jstring path) {
    return Host::instance().saveState(toString(env, path));
}

BRIDGE(jboolean, loadState)(JNIEnv* env, jobject, jstring path) {
    return Host::instance().loadState(toString(env, path));
}

BRIDGE(void, flushSaves)(JNIEnv*, jobject) { Host::instance().flushSaves(); }

BRIDGE(jintArray, screenshot)(JNIEnv* env, jobject) {
    const std::vector<int32_t> pixels = Host::instance().screenshot();
    if (pixels.empty()) return nullptr;
    jintArray out = env->NewIntArray(static_cast<jsize>(pixels.size()));
    env->SetIntArrayRegion(out, 0, static_cast<jsize>(pixels.size()), pixels.data());
    return out;
}

BRIDGE(void, reset)(JNIEnv*, jobject) { Host::instance().reset(); }

BRIDGE(void, setSpeed)(JNIEnv*, jobject, jint speed) { Host::instance().setSpeed(speed); }

BRIDGE(void, setVideo)(JNIEnv*, jobject, jint aspect, jboolean integerScale, jboolean smooth, jint zoomMode, jint zoomPercent) {
    Host::instance().setVideo({static_cast<AspectMode>(aspect), integerScale == JNI_TRUE, smooth == JNI_TRUE,
                               static_cast<ZoomMode>(zoomMode), std::clamp(static_cast<int>(zoomPercent), 100, 200)});
}

BRIDGE(jstring, setShader)(JNIEnv* env, jobject, jstring source, jobjectArray names, jfloatArray values) {
    std::vector<std::pair<std::string, float>> params;
    jfloat* numbers = env->GetFloatArrayElements(values, nullptr);
    for (jsize i = 0; i < env->GetArrayLength(names); ++i) params.emplace_back(element(env, names, i), numbers[i]);
    env->ReleaseFloatArrayElements(values, numbers, JNI_ABORT);
    const std::string error = Host::instance().setShader(toString(env, source), params);
    return error.empty() ? nullptr : env->NewStringUTF(error.c_str());
}

BRIDGE(void, setShaderParam)(JNIEnv* env, jobject, jstring name, jfloat value) {
    Host::instance().setShaderParam(toString(env, name), value);
}

BRIDGE(jobjectArray, coreOptions)(JNIEnv* env, jobject) {
    const std::vector<std::string> options = Host::instance().options();
    jobjectArray out = env->NewObjectArray(static_cast<jsize>(options.size()),
                                           env->FindClass("java/lang/String"), nullptr);
    for (size_t i = 0; i < options.size(); ++i) {
        jstring value = env->NewStringUTF(options[i].c_str());
        env->SetObjectArrayElement(out, static_cast<jsize>(i), value);
        env->DeleteLocalRef(value);
    }
    return out;
}

BRIDGE(void, setCoreOption)(JNIEnv* env, jobject, jstring key, jstring value) {
    Host::instance().setOption(toString(env, key), toString(env, value));
}

BRIDGE(void, setRewind)(JNIEnv*, jobject, jboolean enabled) { Host::instance().setRewind(enabled == JNI_TRUE); }

BRIDGE(void, setRewinding)(JNIEnv*, jobject, jboolean active) { Host::instance().setRewinding(active == JNI_TRUE); }

BRIDGE(void, setCheats)(JNIEnv* env, jobject, jobjectArray codes) {
    std::vector<std::string> list;
    const jsize count = env->GetArrayLength(codes);
    for (jsize i = 0; i < count; ++i) list.push_back(element(env, codes, i));
    Host::instance().setCheats(list);
}

BRIDGE(void, raInit)(JNIEnv* env, jobject) { ra::init(env); }

BRIDGE(void, raConfigure)(JNIEnv*, jobject, jint console) { ra::configure(console); }

BRIDGE(void, raLogin)(JNIEnv* env, jobject, jstring user, jstring secret, jboolean token) {
    ra::login(toString(env, user), toString(env, secret), token == JNI_TRUE);
}

BRIDGE(void, raLogout)(JNIEnv*, jobject) { ra::logout(); }

BRIDGE(jboolean, raLoggedIn)(JNIEnv*, jobject) { return ra::loggedIn(); }

BRIDGE(void, raRespond)(JNIEnv* env, jobject, jlong id, jint status, jbyteArray body) {
    const jsize length = env->GetArrayLength(body);
    std::string text(static_cast<size_t>(length), '\0');
    if (length) env->GetByteArrayRegion(body, 0, length, reinterpret_cast<jbyte*>(&text[0]));
    ra::respond(id, status, text);
}

BRIDGE(jbyteArray, raList)(JNIEnv* env, jobject) {
    std::string all;
    for (const std::string& line : ra::list()) all += line + "\n";
    jbyteArray out = env->NewByteArray(static_cast<jsize>(all.size()));
    if (!all.empty()) env->SetByteArrayRegion(out, 0, static_cast<jsize>(all.size()), reinterpret_cast<const jbyte*>(all.data()));
    return out;
}
