#include <jni.h>
#include <cstdlib>
#include <cstdint>

extern "C" JNIEXPORT jint JNICALL
Java_com_hivber_dragonhello_MainActivity_nativeRandom(JNIEnv*, jobject, jint bound) {
    if (bound <= 0) return 0;
    // Android bionic arc4random_uniform uses OS-provided cryptographic randomness.
    return static_cast<jint>(::arc4random_uniform(static_cast<uint32_t>(bound)));
}
