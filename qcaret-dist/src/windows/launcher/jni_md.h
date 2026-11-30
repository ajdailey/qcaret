/* The Windows definitions jni.h takes from jni_md.h; jni.h comes from the build JDK. */
#ifndef QCARET_JNI_MD_H
#define QCARET_JNI_MD_H

#define JNIEXPORT __declspec(dllexport)
#define JNIIMPORT __declspec(dllimport)
#define JNICALL __stdcall

typedef int jint;
typedef long long jlong;
typedef signed char jbyte;

#endif
