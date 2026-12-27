#include "achievements.h"

#include <android/log.h>

#include <cstring>
#include <mutex>
#include <unordered_map>

extern "C" {
#include "rc_client.h"
#include "rc_consoles.h"
#include "rc_libretro.h"
}

namespace ra {
namespace {

JavaVM* g_vm = nullptr;
jclass g_class = nullptr;
jmethodID g_request = nullptr;
jmethodID g_event = nullptr;
jmethodID g_login = nullptr;

rc_client_t* g_client = nullptr;
int g_console = 0;
bool g_attached = false;
rc_libretro_memory_regions_t g_regions{};
MemoryData g_memoryData = nullptr;
MemorySize g_memorySize = nullptr;
std::vector<uint8_t> g_rom;
std::string g_path;

struct Pending {
    rc_client_server_callback_t callback;
    void* data;
};
std::mutex g_mutex;
std::unordered_map<int64_t, Pending> g_pending;
int64_t g_next = 1;

struct Detacher {
    ~Detacher() {
        if (g_vm) g_vm->DetachCurrentThread();
    }
};

JNIEnv* env() {
    JNIEnv* result = nullptr;
    if (g_vm->GetEnv(reinterpret_cast<void**>(&result), JNI_VERSION_1_6) == JNI_OK) return result;
    g_vm->AttachCurrentThread(&result, nullptr);
    thread_local Detacher detacher;
    (void)detacher;
    return result;
}

jbyteArray bytes(JNIEnv* e, const char* text) {
    const size_t length = text ? strlen(text) : 0;
    jbyteArray out = e->NewByteArray(static_cast<jsize>(length));
    if (length) e->SetByteArrayRegion(out, 0, static_cast<jsize>(length), reinterpret_cast<const jbyte*>(text));
    return out;
}

std::string badgeUrl(const rc_client_achievement_t* achievement, bool unlocked) {
    char url[256];
    const int state = unlocked ? RC_CLIENT_ACHIEVEMENT_STATE_UNLOCKED : RC_CLIENT_ACHIEVEMENT_STATE_ACTIVE;
    return rc_client_achievement_get_image_url(achievement, state, url, sizeof(url)) == RC_OK ? url : "";
}

void sendEvent(int type, const char* title, const char* text, int number, const std::string& image = "") {
    JNIEnv* e = env();
    jbyteArray a = bytes(e, title);
    jbyteArray b = bytes(e, text);
    jbyteArray c = bytes(e, image.c_str());
    e->CallStaticVoidMethod(g_class, g_event, type, a, b, number, c);
    e->DeleteLocalRef(c);
    e->DeleteLocalRef(a);
    e->DeleteLocalRef(b);
}

void coreMemory(uint32_t id, rc_libretro_core_memory_info_t* info) {
    info->data = g_memoryData ? static_cast<uint8_t*>(g_memoryData(id)) : nullptr;
    info->size = g_memorySize ? g_memorySize(id) : 0;
}

uint32_t readMemory(uint32_t address, uint8_t* buffer, uint32_t count, rc_client_t*) {
    return rc_libretro_memory_read(&g_regions, address, buffer, count);
}

void serverCall(const rc_api_request_t* request, rc_client_server_callback_t callback, void* data, rc_client_t*) {
    int64_t id;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        id = g_next++;
        g_pending[id] = {callback, data};
    }
    JNIEnv* e = env();
    jbyteArray url = bytes(e, request->url);
    jbyteArray post = request->post_data ? bytes(e, request->post_data) : nullptr;
    jbyteArray type = bytes(e, request->content_type);
    e->CallStaticVoidMethod(g_class, g_request, static_cast<jlong>(id), url, post, type);
    e->DeleteLocalRef(url);
    if (post) e->DeleteLocalRef(post);
    e->DeleteLocalRef(type);
}

void onEvent(const rc_client_event_t* event, rc_client_t*) {
    switch (event->type) {
        case RC_CLIENT_EVENT_ACHIEVEMENT_TRIGGERED:
            sendEvent(1, event->achievement->title, event->achievement->description,
                      static_cast<int>(event->achievement->points), badgeUrl(event->achievement, true));
            break;
        case RC_CLIENT_EVENT_GAME_COMPLETED:
            sendEvent(15, "", "", 0);
            break;
        case RC_CLIENT_EVENT_SERVER_ERROR:
            sendEvent(16, event->server_error->api, event->server_error->error_message, 0);
            break;
        case RC_CLIENT_EVENT_DISCONNECTED:
            sendEvent(17, "", "", 0);
            break;
        case RC_CLIENT_EVENT_RECONNECTED:
            sendEvent(18, "", "", 0);
            break;
        default:
            break;
    }
}

void loadDone(int result, const char* error, rc_client_t* client, void*) {
    if (result != RC_OK) {
        sendEvent(101, error ? error : "", "", result);
        return;
    }
    const rc_client_game_t* game = rc_client_get_game_info(client);
    rc_client_user_game_summary_t summary{};
    rc_client_get_user_game_summary(client, &summary);
    const std::string stats = std::to_string(summary.num_unlocked_achievements) + "/" +
                              std::to_string(summary.num_promoted_achievements) + "/" +
                              std::to_string(summary.points_unlocked) + "/" +
                              std::to_string(summary.points_available);
    sendEvent(100, game ? game->title : "", stats.c_str(), 0);
}

void loginDone(int result, const char* error, rc_client_t* client, void*) {
    JNIEnv* e = env();
    const rc_client_user_t* user = result == RC_OK ? rc_client_get_user_info(client) : nullptr;
    jbyteArray message = bytes(e, error);
    jbyteArray name = bytes(e, user ? user->display_name : "");
    jbyteArray token = bytes(e, user ? user->token : "");
    e->CallStaticVoidMethod(g_class, g_login, static_cast<jboolean>(result == RC_OK), message, name, token);
    e->DeleteLocalRef(message);
    e->DeleteLocalRef(name);
    e->DeleteLocalRef(token);
}

rc_client_t* client() {
    if (!g_client) {
        g_client = rc_client_create(readMemory, serverCall);
        rc_client_set_event_handler(g_client, onEvent);
        // Перемотка и сохранения разрешены, поэтому только обычный режим.
        rc_client_set_hardcore_enabled(g_client, 0);
    }
    return g_client;
}

}  // namespace

void init(JNIEnv* e) {
    e->GetJavaVM(&g_vm);
    if (g_class) return;
    jclass local = e->FindClass("com/ai7en/emu7en/core/Achievements");
    g_class = static_cast<jclass>(e->NewGlobalRef(local));
    g_request = e->GetStaticMethodID(g_class, "request", "(J[B[B[B)V");
    g_event = e->GetStaticMethodID(g_class, "event", "(I[B[BI[B)V");
    g_login = e->GetStaticMethodID(g_class, "loginResult", "(Z[B[B[B)V");
}

void configure(int consoleId) { g_console = consoleId; }

void attach(const std::string& path, const uint8_t* data, size_t size, MemoryData memoryData, MemorySize memorySize) {
    if (g_console == 0 || !g_class) return;
    detach();
    g_memoryData = memoryData;
    g_memorySize = memorySize;
    rc_libretro_memory_init(&g_regions, nullptr, coreMemory, static_cast<uint32_t>(g_console));
    g_rom.assign(data, data + size);
    g_path = path;
    g_attached = true;
    rc_client_begin_identify_and_load_game(client(), static_cast<uint32_t>(g_console), g_path.c_str(), g_rom.data(),
                                           g_rom.size(), loadDone, nullptr);
}

void frame() {
    if (g_attached) rc_client_do_frame(g_client);
}

void reset() {
    if (g_attached) rc_client_reset(g_client);
}

void detach() {
    if (!g_attached) return;
    g_attached = false;
    rc_client_unload_game(g_client);
    rc_libretro_memory_destroy(&g_regions);
    g_rom.clear();
    g_rom.shrink_to_fit();
}

void login(const std::string& user, const std::string& secret, bool token) {
    if (token) {
        rc_client_begin_login_with_token(client(), user.c_str(), secret.c_str(), loginDone, nullptr);
    } else {
        rc_client_begin_login_with_password(client(), user.c_str(), secret.c_str(), loginDone, nullptr);
    }
}

void logout() {
    if (g_client) rc_client_logout(g_client);
}

bool loggedIn() { return g_client && rc_client_get_user_info(g_client) != nullptr; }

void respond(int64_t id, int status, const std::string& body) {
    Pending pending;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        auto it = g_pending.find(id);
        if (it == g_pending.end()) return;
        pending = it->second;
        g_pending.erase(it);
    }
    rc_api_server_response_t response{};
    response.body = body.c_str();
    response.body_length = body.size();
    response.http_status_code = status;
    pending.callback(&response, pending.data);
}

std::vector<std::string> list() {
    std::vector<std::string> out;
    if (!g_attached || !g_client) return out;
    rc_client_achievement_list_t* all = rc_client_create_achievement_list(
        g_client, RC_CLIENT_ACHIEVEMENT_CATEGORY_PROMOTED, RC_CLIENT_ACHIEVEMENT_LIST_GROUPING_LOCK_STATE);
    if (!all) return out;
    for (uint32_t b = 0; b < all->num_buckets; ++b) {
        const rc_client_achievement_bucket_t& bucket = all->buckets[b];
        for (uint32_t i = 0; i < bucket.num_achievements; ++i) {
            const rc_client_achievement_t* a = bucket.achievements[i];
            out.push_back(std::to_string(a->id) + "\x1f" + (a->unlocked ? "1" : "0") + "\x1f" +
                          std::to_string(a->points) + "\x1f" + (a->title ? a->title : "") + "\x1f" +
                          (a->description ? a->description : "") + "\x1f" + badgeUrl(a, a->unlocked));
        }
    }
    rc_client_destroy_achievement_list(all);
    return out;
}

}  // namespace ra
