LOCAL_PATH := $(call my-dir)
include $(CLEAR_VARS)
 
LOCAL_MODULE := pwncenc

FILE_LIST_C := $(wildcard $(LOCAL_PATH)/*.c)
FILE_LIST_CPP := $(wildcard $(LOCAL_PATH)/*.cpp)

LOCAL_SRC_FILES :=\
        $(FILE_LIST_C:$(LOCAL_PATH)/%=%) \
        $(FILE_LIST_CPP:$(LOCAL_PATH)/%=%) \

LOCAL_STATIC_LIBRARIES := cryptopp_static
 
include $(BUILD_SHARED_LIBRARY)

$(call import-add-path, $(LOCAL_PATH))
$(call import-module, cryptopp)

