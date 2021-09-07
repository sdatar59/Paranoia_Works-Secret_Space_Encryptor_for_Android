TOP_PATH := $(call my-dir)
include $(TOP_PATH)/../../../jni-pwncenc/Android.mk
include $(TOP_PATH)/../../../../CryptoLibs/jni-Argon2/Android.mk
include $(TOP_PATH)/../../../../CryptoLibs/jni-Blake3/Android.mk
include $(TOP_PATH)/../../../../CryptoLibs/jni-scrypt/Android.mk
