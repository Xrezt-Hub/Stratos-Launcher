#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <dlfcn.h>
#include <unistd.h>
#include <fcntl.h>
#include <pthread.h>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>
#include <atomic>
#include <mutex>

#define LOG_TAG "StratosJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

typedef jint (*CreateJavaVM_t)(JavaVM**, void**, void*);

namespace {
std::mutex g_surface_mutex;
ANativeWindow* g_native_window = nullptr;
std::atomic<int> g_window_width{1280};
std::atomic<int> g_window_height{720};
std::atomic<bool> g_input_pumping{false};
std::atomic<double> g_cursor_x{0.0};
std::atomic<double> g_cursor_y{0.0};
std::atomic<bool> g_cursor_grabbed{false};

JavaVM* g_android_vm = nullptr;
jobject g_log_callback = nullptr;
jmethodID g_on_log_method = nullptr;
std::atomic<bool> g_stdio_redirected{false};
int g_pipe_fds[2] = {-1, -1};

void emitLogToKotlin(int level, const std::string& line) {
    if (!g_android_vm || !g_log_callback || !g_on_log_method) return;
    JNIEnv* env = nullptr;
    bool attached = false;
    if (g_android_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (g_android_vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
        attached = true;
    }
    jstring jLine = env->NewStringUTF(line.c_str());
    env->CallVoidMethod(g_log_callback, g_on_log_method, level, jLine);
    env->DeleteLocalRef(jLine);
    if (attached) {
        g_android_vm->DetachCurrentThread();
    }
}

void* stdioReaderThread(void*) {
    char buffer[2048];
    std::string pending;
    while (true) {
        ssize_t n = read(g_pipe_fds[0], buffer, sizeof(buffer) - 1);
        if (n <= 0) break;
        buffer[n] = '\0';
        pending.append(buffer, static_cast<size_t>(n));
        size_t pos = 0;
        while ((pos = pending.find('\n')) != std::string::npos) {
            std::string line = pending.substr(0, pos);
            pending.erase(0, pos + 1);
            if (!line.empty()) {
                LOGI("[JVM] %s", line.c_str());
                emitLogToKotlin(1, line);
            }
        }
    }
    return nullptr;
}

void startStdioRedirect() {
    if (g_stdio_redirected.exchange(true)) return;
    if (pipe(g_pipe_fds) == 0) {
        dup2(g_pipe_fds[1], STDOUT_FILENO);
        dup2(g_pipe_fds[1], STDERR_FILENO);
        setvbuf(stdout, nullptr, _IOLBF, 0);
        setvbuf(stderr, nullptr, _IONBF, 0);
        pthread_t tid;
        pthread_create(&tid, nullptr, stdioReaderThread, nullptr);
        pthread_detach(tid);
    }
}

std::string jstringToStd(JNIEnv* env, jstring value) {
    if (!value) return "";
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return result;
}
} // namespace

// Exported symbols for LWJGL / Pojav-compatible GLFW Android window & input bridge
extern "C" {

__attribute__((visibility("default")))
ANativeWindow* stratosGetNativeWindow() {
    std::lock_guard<std::mutex> lock(g_surface_mutex);
    return g_native_window;
}

__attribute__((visibility("default")))
int stratosGetWindowWidth() {
    return g_window_width.load();
}

__attribute__((visibility("default")))
int stratosGetWindowHeight() {
    return g_window_height.load();
}

__attribute__((visibility("default")))
void pojavStartPumping() {
    g_input_pumping.store(true);
    LOGI("GLFW input pumping started");
}

__attribute__((visibility("default")))
void pojavStopPumping() {
    g_input_pumping.store(false);
    LOGI("GLFW input pumping stopped");
}

__attribute__((visibility("default")))
void pojavSetGrabbing(bool grabbing) {
    g_cursor_grabbed.store(grabbing);
}

__attribute__((visibility("default")))
bool stratosIsCursorGrabbed() {
    return g_cursor_grabbed.load();
}

__attribute__((visibility("default")))
double stratosGetCursorX() {
    return g_cursor_x.load();
}

__attribute__((visibility("default")))
double stratosGetCursorY() {
    return g_cursor_y.load();
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    g_android_vm = vm;
    return JNI_VERSION_1_6;
}

JNIEXPORT void JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeSetLogCallback(
    JNIEnv* env,
    jobject,
    jobject callback
) {
    if (g_log_callback) {
        env->DeleteGlobalRef(g_log_callback);
        g_log_callback = nullptr;
        g_on_log_method = nullptr;
    }
    if (callback) {
        g_log_callback = env->NewGlobalRef(callback);
        jclass cls = env->GetObjectClass(callback);
        g_on_log_method = env->GetMethodID(cls, "onNativeLog", "(ILjava/lang/String;)V");
        env->DeleteLocalRef(cls);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeSetEnv(
    JNIEnv* env,
    jobject,
    jstring key,
    jstring value
) {
    std::string k = jstringToStd(env, key);
    std::string v = jstringToStd(env, value);
    if (k.empty()) return JNI_FALSE;
    return setenv(k.c_str(), v.c_str(), 1) == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeChdir(
    JNIEnv* env,
    jobject,
    jstring path
) {
    std::string dir = jstringToStd(env, path);
    if (dir.empty()) return JNI_FALSE;
    return chdir(dir.c_str()) == 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeBindSurface(
    JNIEnv* env,
    jobject,
    jobject surface,
    jint width,
    jint height
) {
    std::lock_guard<std::mutex> lock(g_surface_mutex);
    if (g_native_window) {
        ANativeWindow_release(g_native_window);
        g_native_window = nullptr;
    }
    if (surface) {
        g_native_window = ANativeWindow_fromSurface(env, surface);
        g_window_width.store(width > 0 ? width : ANativeWindow_getWidth(g_native_window));
        g_window_height.store(height > 0 ? height : ANativeWindow_getHeight(g_native_window));
        LOGI("Bound ANativeWindow (%dx%d)", g_window_width.load(), g_window_height.load());
    }
}

JNIEXPORT void JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeSendKeyEvent(
    JNIEnv*,
    jobject,
    jint glfwKey,
    jint scancode,
    jint action,
    jint mods
) {
    if (!g_input_pumping.load()) return;
    LOGI("Key event forwarded: key=%d scancode=%d action=%d mods=%d", glfwKey, scancode, action, mods);
}

JNIEXPORT void JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeSendCursorPos(
    JNIEnv*,
    jobject,
    jdouble x,
    jdouble y
) {
    g_cursor_x.store(x);
    g_cursor_y.store(y);
}

JNIEXPORT void JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeSendMouseButton(
    JNIEnv*,
    jobject,
    jint button,
    jint action,
    jint mods
) {
    if (!g_input_pumping.load()) return;
    LOGI("Mouse button forwarded: button=%d action=%d mods=%d", button, action, mods);
}

JNIEXPORT void JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeSendScroll(
    JNIEnv*,
    jobject,
    jdouble xOffset,
    jdouble yOffset
) {
    if (!g_input_pumping.load()) return;
    LOGI("Scroll forwarded: dx=%.2f dy=%.2f", xOffset, yOffset);
}

JNIEXPORT jint JNICALL
Java_com_stratos_launcher_runtime_NativeJvmBridge_nativeLaunchJvm(
    JNIEnv* env,
    jobject,
    jstring jLibJvmPath,
    jstring jMainClass,
    jobjectArray jJvmOptions,
    jobjectArray jGameArgs
) {
    startStdioRedirect();

    std::string libJvmPath = jstringToStd(env, jLibJvmPath);
    std::string mainClassName = jstringToStd(env, jMainClass);
    for (char& ch : mainClassName) {
        if (ch == '.') ch = '/';
    }

    LOGI("Loading libjvm from: %s", libJvmPath.c_str());
    emitLogToKotlin(1, "Loading libjvm: " + libJvmPath);

    void* jvmHandle = dlopen(libJvmPath.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!jvmHandle) {
        const char* dlErr = dlerror();
        std::string msg = std::string("dlopen(libjvm.so) failed: ") + (dlErr ? dlErr : "unknown");
        LOGE("%s", msg.c_str());
        emitLogToKotlin(3, msg);
        return -10;
    }

    auto createJavaVM = reinterpret_cast<CreateJavaVM_t>(dlsym(jvmHandle, "JNI_CreateJavaVM"));
    if (!createJavaVM) {
        emitLogToKotlin(3, "dlsym(JNI_CreateJavaVM) failed");
        dlclose(jvmHandle);
        return -11;
    }

    jsize optCount = jJvmOptions ? env->GetArrayLength(jJvmOptions) : 0;
    std::vector<std::string> optStrings;
    optStrings.reserve(static_cast<size_t>(optCount));
    for (jsize i = 0; i < optCount; ++i) {
        auto item = static_cast<jstring>(env->GetObjectArrayElement(jJvmOptions, i));
        optStrings.push_back(jstringToStd(env, item));
        env->DeleteLocalRef(item);
    }

    std::vector<JavaVMOption> vmOptions(optStrings.size());
    for (size_t i = 0; i < optStrings.size(); ++i) {
        vmOptions[i].optionString = const_cast<char*>(optStrings[i].c_str());
        vmOptions[i].extraInfo = nullptr;
    }

    JavaVMInitArgs vmArgs{};
    vmArgs.version = JNI_VERSION_1_8;
    vmArgs.nOptions = static_cast<jint>(vmOptions.size());
    vmArgs.options = vmOptions.empty() ? nullptr : vmOptions.data();
    vmArgs.ignoreUnrecognized = JNI_TRUE;

    JavaVM* gameJvm = nullptr;
    JNIEnv* gameEnv = nullptr;
    jint createRes = createJavaVM(&gameJvm, reinterpret_cast<void**>(&gameEnv), &vmArgs);
    if (createRes != JNI_OK || !gameJvm || !gameEnv) {
        std::string msg = "JNI_CreateJavaVM failed with code " + std::to_string(createRes);
        LOGE("%s", msg.c_str());
        emitLogToKotlin(3, msg);
        dlclose(jvmHandle);
        return -12;
    }

    emitLogToKotlin(1, "JVM created successfully. Resolving main class: " + mainClassName);

    jclass mainCls = gameEnv->FindClass(mainClassName.c_str());
    if (!mainCls) {
        if (gameEnv->ExceptionCheck()) {
            gameEnv->ExceptionDescribe();
            gameEnv->ExceptionClear();
        }
        emitLogToKotlin(3, "Could not find main class: " + mainClassName);
        gameJvm->DestroyJavaVM();
        return -13;
    }

    jmethodID mainMethod = gameEnv->GetStaticMethodID(mainCls, "main", "([Ljava/lang/String;)V");
    if (!mainMethod) {
        emitLogToKotlin(3, "Could not locate public static void main(String[])");
        gameJvm->DestroyJavaVM();
        return -14;
    }

    jclass stringClass = gameEnv->FindClass("java/lang/String");
    jsize argCount = jGameArgs ? env->GetArrayLength(jGameArgs) : 0;
    jobjectArray mcArgs = gameEnv->NewObjectArray(argCount, stringClass, nullptr);
    for (jsize i = 0; i < argCount; ++i) {
        auto item = static_cast<jstring>(env->GetObjectArrayElement(jGameArgs, i));
        std::string argVal = jstringToStd(env, item);
        env->DeleteLocalRef(item);
        jstring gameArgStr = gameEnv->NewStringUTF(argVal.c_str());
        gameEnv->SetObjectArrayElement(mcArgs, i, gameArgStr);
        gameEnv->DeleteLocalRef(gameArgStr);
    }

    emitLogToKotlin(1, "Invoking Minecraft main() with " + std::to_string(argCount) + " arguments");
    gameEnv->CallStaticVoidMethod(mainCls, mainMethod, mcArgs);

    jint exitCode = 0;
    if (gameEnv->ExceptionCheck()) {
        gameEnv->ExceptionDescribe();
        gameEnv->ExceptionClear();
        exitCode = 1;
    }

    gameJvm->DestroyJavaVM();
    return exitCode;
}

} // extern "C"
