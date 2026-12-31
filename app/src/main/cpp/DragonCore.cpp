#include <jni.h>
#include <mutex>
#include <random>

namespace {
std::mutex rngMutex;
std::mt19937_64& generator() {
    static std::mt19937_64 rng([] {
        std::random_device rd;
        std::seed_seq seed{rd(), rd(), rd(), rd(), rd(), rd(), rd(), rd()};
        return std::mt19937_64(seed);
    }());
    return rng;
}
}

extern "C" JNIEXPORT jint JNICALL
Java_com_hivber_dragonhello_MainActivity_nativeRandom(JNIEnv*, jobject, jint bound) {
    if (bound <= 0) return 0;
    std::lock_guard<std::mutex> lock(rngMutex);
    std::uniform_int_distribution<jint> distribution(0, bound - 1);
    return distribution(generator());
}
