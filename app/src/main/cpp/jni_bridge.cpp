#include <jni.h>
#include <string>
#include <vector>
#include <fstream>
#include <iterator>
#include <android/log.h>
#include "elf_patcher.h"
#include "pattern_patch.h"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "NativePatch", __VA_ARGS__)

static std::vector<uint8_t> readFile(const std::string& path) {
    std::ifstream ifs(path, std::ios::binary);
    if (!ifs) return {};
    return std::vector<uint8_t>((std::istreambuf_iterator<char>(ifs)), std::istreambuf_iterator<char>());
}
static bool writeFile(const std::string& path, const std::vector<uint8_t>& data) {
    std::ofstream ofs(path, std::ios::binary | std::ios::trunc);
    if (!ofs) return false;
    ofs.write(reinterpret_cast<const char*>(data.data()), (std::streamsize)data.size());
    return ofs.good();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_repairipplus_nativebridge_NativePatcher_patchElfStringInFile(
        JNIEnv* env, jclass, jstring jPath, jstring jFrom, jstring jTo) {
    const char* p = env->GetStringUTFChars(jPath, nullptr);
    const char* f = env->GetStringUTFChars(jFrom, nullptr);
    const char* t = env->GetStringUTFChars(jTo, nullptr);
    auto data = readFile(p);
    ElfPatcher ep(std::move(data));
    auto res = ep.replaceAsciiString(f, t);
    bool wrote = res.ok && res.changes >= 0 ? writeFile(p, ep.bytes()) : false;
    env->ReleaseStringUTFChars(jPath, p);
    env->ReleaseStringUTFChars(jFrom, f);
    env->ReleaseStringUTFChars(jTo, t);
    if (!res.ok || !wrote) return -1;
    LOGI("patched %s -> %d changes", f, res.changes);
    return res.changes;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_repairipplus_nativebridge_NativePatcher_patchHexPatternInFile(
        JNIEnv* env, jclass, jstring jPath, jbyteArray jFrom, jbyteArray jTo) {
    const char* p = env->GetStringUTFChars(jPath, nullptr);
    jsize fl = env->GetArrayLength(jFrom), tl = env->GetArrayLength(jTo);
    std::vector<uint8_t> from(fl), to(tl);
    env->GetByteArrayRegion(jFrom, 0, fl, reinterpret_cast<jbyte*>(from.data()));
    env->GetByteArrayRegion(jTo, 0, tl, reinterpret_cast<jbyte*>(to.data()));
    auto data = readFile(p);
    int n = replaceAllBytes(data, from, to);
    bool wrote = (n >= 0) ? writeFile(p, data) : false;
    env->ReleaseStringUTFChars(jPath, p);
    return (wrote ? n : -1);
}

#include "native_patch_extra.h"

extern "C" JNIEXPORT jint JNICALL
Java_com_repairipplus_nativebridge_NativePatcher_neutralizeExportsByTokenInFile(
        JNIEnv* env, jclass, jstring jPath, jstring jToken) {
    const char* p = env->GetStringUTFChars(jPath, nullptr);
    const char* t = env->GetStringUTFChars(jToken, nullptr);
    auto data = readFile(p);
    int n = neutralizeExportFunctionsByNameToken(data, t);
    bool wrote = (n > 0) ? writeFile(p, data) : true;
    env->ReleaseStringUTFChars(jPath, p);
    env->ReleaseStringUTFChars(jToken, t);
    if (!wrote) return -1;
    return n;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_repairipplus_nativebridge_NativePatcher_advancedPairipPatchInFile(
        JNIEnv* env, jclass, jstring jPath) {
    const char* p = env->GetStringUTFChars(jPath, nullptr);
    auto data = readFile(p);
    int n = advancedPairipPatch(data);
    bool wrote = (n > 0) ? writeFile(p, data) : true;
    env->ReleaseStringUTFChars(jPath, p);
    if (!wrote) return -1;
    LOGI("advancedPairipPatch %s -> %d changes", p, n);
    return n;
}
