#pragma once

#include <jni.h>

#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

/** RetroAchievements через rcheevos. HTTP, кэш и очередь выдаёт Kotlin (Achievements). */
namespace ra {

using MemoryData = void* (*)(unsigned id);
using MemorySize = size_t (*)(unsigned id);

void init(JNIEnv* env);

/** Консоль RetroAchievements для следующей игры; 0 — достижения выключены. */
void configure(int consoleId);

// Поток эмуляции.
void attach(const std::string& path, const uint8_t* data, size_t size, MemoryData memoryData, MemorySize memorySize);
void frame();
void reset();
void detach();

// Любой поток.
void login(const std::string& user, const std::string& secret, bool token);
void logout();
bool loggedIn();
void respond(int64_t id, int status, const std::string& body);
/** Строки «id\x1fсостояние\x1fочки\x1fназвание\x1fописание»; состояние 1 — получено. */
std::vector<std::string> list();

}  // namespace ra
