#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <jni.h>
#include <poll.h>
#include <signal.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/resource.h>
#include <sys/syscall.h>
#include <sys/wait.h>
#include <termios.h>
#include <time.h>
#include <unistd.h>

#define ENGINE(name) Java_com_nexcode_ide_feature_terminal_NativePty_##name
#define UNUSED __attribute__((unused))
enum { MAX_VALUE = 8192, MAX_ENV = 32, CHUNK = 16384 };

static void fail(JNIEnv *env, const char *message) {
    jclass type = (*env)->FindClass(env, "java/io/IOException");
    if (type != NULL) (*env)->ThrowNew(env, type, message);
}

static int copy_string(JNIEnv *env, jbyteArray bytes, char *result) {
    if (bytes == NULL) return -1;
    jsize length = (*env)->GetArrayLength(env, bytes);
    if (length < 1 || length >= MAX_VALUE) return -1;
    (*env)->GetByteArrayRegion(env, bytes, 0, length, (jbyte *) result);
    if ((*env)->ExceptionCheck(env) || memchr(result, '\0', length)) return -1;
    result[length] = '\0';
    return 0;
}

static int set_size(int fd, int rows, int columns, int width, int height) {
    if (rows < 2 || rows > 256 || columns < 4 || columns > 256 ||
        width < 1 || width > 65535 || height < 1 || height > 65535) return -1;
    struct winsize size = {
        .ws_row = rows, .ws_col = columns, .ws_xpixel = width, .ws_ypixel = height
    };
    return ioctl(fd, TIOCSWINSZ, &size);
}

static void child_error(const char *message, size_t length, int status) {
    (void) write(STDERR_FILENO, message, length);
    _exit(status);
}

static void exec_shell(int master, int guard, const char *slave, int directory,
                       char *environment[], rlim_t max_fd) {
    if (setsid() == -1) {
        _exit(126);
    }
    close(master);
    int terminal = open(slave, O_RDWR);
    if (terminal < 0) _exit(126);
    close(guard);
    if (dup2(terminal, STDIN_FILENO) < 0 || dup2(terminal, STDOUT_FILENO) < 0 ||
        dup2(terminal, STDERR_FILENO) < 0) _exit(126);

    struct sigaction action = { .sa_handler = SIG_DFL };
    sigemptyset(&action.sa_mask);
    const int signals[] = { SIGHUP, SIGINT, SIGQUIT, SIGPIPE, SIGTERM, SIGCHLD, SIGTSTP, SIGTTIN, SIGTTOU };
    for (size_t i = 0; i < sizeof(signals) / sizeof(signals[0]); i++) {
        sigaction(signals[i], &action, NULL);
    }
    sigset_t unblocked;
    sigemptyset(&unblocked);
    sigprocmask(SIG_SETMASK, &unblocked, NULL);

    if (fchdir(directory) < 0) {
        const char message[] = "Cannot enter the terminal working directory.\n";
        child_error(message, sizeof(message) - 1, 126);
    }

    // Only async-signal-safe operations are used after fork, before exec.
    // Bypass ART fdsan ownership bookkeeping in the forked child only.
    for (rlim_t fd = 3; fd < max_fd; fd++) syscall(__NR_close, (int) fd);
    char *const argv[] = { "/system/bin/sh", "-i", NULL };
    execve(argv[0], argv, environment);
    const char message[] = "Cannot execute the Android shell.\n";
    child_error(message, sizeof(message) - 1, 127);
}

JNIEXPORT jlong JNICALL ENGINE(startNative)(JNIEnv *env, jobject self UNUSED,
        jbyteArray cwd, jobjectArray vars, jint rows, jint columns, jint width, jint height) {
    char cwd_path[MAX_VALUE];
    if (vars == NULL || copy_string(env, cwd, cwd_path) < 0) {
        if (!(*env)->ExceptionCheck(env)) fail(env, "Invalid terminal working directory");
        return -1;
    }
    jsize count = (*env)->GetArrayLength(env, vars);
    if (count < 1 || count > MAX_ENV) {
        fail(env, "Invalid terminal environment");
        return -1;
    }
    char *environment[MAX_ENV + 1] = {0};
    int directory = -1, master = -1, guard = -1;
    pid_t child = -1;
    const char *error = "Invalid terminal environment";

    for (jsize i = 0; i < count; i++) {
        jbyteArray value = (jbyteArray) (*env)->GetObjectArrayElement(env, vars, i);
        if ((*env)->ExceptionCheck(env)) goto done;
        char buffer[MAX_VALUE];
        int copied = copy_string(env, value, buffer);
        if (value != NULL) (*env)->DeleteLocalRef(env, value);
        if (copied < 0 || strchr(buffer, '=') == NULL) goto done;
        environment[i] = strdup(buffer);
        if (environment[i] == NULL) goto done;
    }

    error = "Cannot open terminal working directory";
    directory = open(cwd_path, O_RDONLY | O_DIRECTORY | O_CLOEXEC);
    if (directory < 0) goto done;
    error = "Cannot allocate Android PTY";
    master = posix_openpt(O_RDWR | O_NOCTTY | O_CLOEXEC | O_NONBLOCK);
    char slave[64];
    if (master < 0 || grantpt(master) < 0 || unlockpt(master) < 0 ||
        ptsname_r(master, slave, sizeof(slave)) != 0) goto done;
    // Keep the slave open across fork so the reader cannot see EOF before exec.
    guard = open(slave, O_RDWR | O_NOCTTY | O_CLOEXEC);
    if (guard < 0 || set_size(master, rows, columns, width, height) < 0) goto done;

    struct termios attributes;
    if (tcgetattr(guard, &attributes) < 0) goto done;
    attributes.c_iflag |= IUTF8;
    attributes.c_iflag &= ~(IXON | IXOFF);
    if (tcsetattr(guard, TCSANOW, &attributes) < 0) goto done;

    struct rlimit limit;
    rlim_t max_fd = getrlimit(RLIMIT_NOFILE, &limit) == 0 ? limit.rlim_cur : 65536;
    if (max_fd == RLIM_INFINITY) max_fd = 1048576;
    error = "Cannot start the Android shell process";
    child = fork();
    if (child == 0) exec_shell(master, guard, slave, directory, environment, max_fd);

done:
    if (guard >= 0) close(guard);
    if (directory >= 0) close(directory);
    for (jsize i = 0; i < count; i++) free(environment[i]);
    if (child < 0) {
        if (master >= 0) close(master);
        if (!(*env)->ExceptionCheck(env)) fail(env, error);
        return -1;
    }
    return ((jlong) child << 32) | (uint32_t) master;
}

JNIEXPORT jint JNICALL ENGINE(readNative)(JNIEnv *env, jobject self UNUSED, jint fd,
                                         jbyteArray output, jint capacity, jint timeout) {
    if (output == NULL || capacity < 1 || capacity > CHUNK ||
        capacity > (*env)->GetArrayLength(env, output) || timeout < 0 || timeout > 100) {
        fail(env, "Invalid PTY read buffer");
        return -1;
    }
    struct pollfd event = { .fd = fd, .events = POLLIN };
    int ready = poll(&event, 1, timeout);
    if (ready == 0 || (ready < 0 && errno == EINTR)) return 0;
    if (ready < 0) {
        fail(env, "PTY poll failed");
        return -1;
    }
    jbyte buffer[CHUNK];
    ssize_t count = read(fd, buffer, capacity);
    if (count > 0) {
        (*env)->SetByteArrayRegion(env, output, 0, (jsize) count, buffer);
        return (jint) count;
    }
    if (count < 0 && (errno == EAGAIN || errno == EINTR)) return 0;
    if (count < 0 && errno != EIO) fail(env, "PTY read failed");
    return -1;
}

JNIEXPORT jint JNICALL ENGINE(writeNative)(JNIEnv *env, jobject self UNUSED, jint fd,
                                          jbyteArray input, jint offset) {
    jsize size = input == NULL ? 0 : (*env)->GetArrayLength(env, input);
    if (size < 1 || size > CHUNK || offset < 0 || offset >= size) {
        fail(env, "Invalid PTY write buffer");
        return -1;
    }
    jbyte buffer[CHUNK];
    (*env)->GetByteArrayRegion(env, input, offset, size - offset, buffer);
    if ((*env)->ExceptionCheck(env)) return -1;
    ssize_t count = write(fd, buffer, size - offset);
    if (count < 0 && (errno == EAGAIN || errno == EINTR)) return 0;
    if (count < 0 && errno != EIO) fail(env, "PTY write failed");
    return (jint) count;
}

JNIEXPORT jboolean JNICALL ENGINE(resizeNative)(JNIEnv *env UNUSED, jobject self UNUSED,
        jint fd, jint rows, jint columns, jint width, jint height) {
    return set_size(fd, rows, columns, width, height) == 0;
}

static pid_t foreground(int fd, pid_t shell) {
    pid_t group = tcgetpgrp(fd);
    // Only signal a foreground job owned by this PTY's shell session.
    return group > 1 && group != shell ? group : -1;
}

JNIEXPORT jboolean JNICALL ENGINE(hasForegroundNative)(JNIEnv *env UNUSED, jobject self UNUSED,
        jint fd, jint shell) {
    return foreground(fd, shell) > 0;
}

JNIEXPORT jboolean JNICALL ENGINE(interruptNative)(JNIEnv *env UNUSED, jobject self UNUSED,
        jint fd, jint shell) {
    pid_t group = foreground(fd, shell);
    return group > 0 && kill(-group, SIGINT) == 0;
}

JNIEXPORT jint JNICALL ENGINE(statusNative)(JNIEnv *env UNUSED, jobject self UNUSED, jint pid) {
    int status;
    pid_t result = waitpid(pid, &status, WNOHANG);
    if (result == 0 || (result < 0 && errno == EINTR)) return INT32_MIN;
    if (result < 0) return INT32_MAX;
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return -WTERMSIG(status);
    return INT32_MIN;
}

JNIEXPORT void JNICALL ENGINE(closeNative)(JNIEnv *env UNUSED, jobject self UNUSED,
                                          jint fd, jint pid, jboolean reaped) {
    if (reaped) {
        close(fd);
        return;
    }

    pid_t group = foreground(fd, pid);
    if (group > 0) kill(-group, SIGHUP);
    kill(pid, SIGHUP);

    int status;
    const struct timespec pause = { .tv_nsec = 10000000 };
    for (int attempt = 0; attempt < 20; attempt++) {
        pid_t result = waitpid(pid, &status, WNOHANG);
        if (result == pid || (result < 0 && errno == ECHILD)) {
            close(fd);
            return;
        }
        nanosleep(&pause, NULL);
    }
    group = foreground(fd, pid);
    if (group > 0) kill(-group, SIGKILL);
    kill(pid, SIGKILL);
    close(fd);
    while (waitpid(pid, &status, 0) < 0 && errno == EINTR) {}
}
