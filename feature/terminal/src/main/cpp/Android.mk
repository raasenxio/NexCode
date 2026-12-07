LOCAL_PATH := $(call my-dir)

include $(CLEAR_VARS)
LOCAL_MODULE := nexcode_pty
LOCAL_SRC_FILES := nexcode_pty.c
LOCAL_CFLAGS := -Wall -Wextra -Werror -fvisibility=hidden
include $(BUILD_SHARED_LIBRARY)
