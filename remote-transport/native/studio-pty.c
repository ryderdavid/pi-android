// Native TerminalSession owns this local PTY. Its peer is the same app UID.
// Relay bytes unchanged. A zero-size record carries the current grid size.
#include <arpa/inet.h>
#include <errno.h>
#include <poll.h>
#include <signal.h>
#include <stddef.h>
#include <stdint.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <termios.h>
#include <unistd.h>

static volatile sig_atomic_t resized = 1;
static void winch(int sig) { (void)sig; resized = 1; }

static int send_all(int fd, const void *data, size_t length) {
    const char *p = data;
    while (length) {
        ssize_t n = write(fd, p, length);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return -1;
        p += n;
        length -= (size_t)n;
    }
    return 0;
}

int main(int argc, char **argv) {
    struct sockaddr_un addr = { .sun_family = AF_UNIX };
    if (argc != 2 || strlen(argv[1]) >= sizeof(addr.sun_path) - 1) return 2;
    const size_t len = strlen(argv[1]);
    memcpy(addr.sun_path + 1, argv[1], len);
    int fd = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (fd < 0 || connect(fd, (struct sockaddr *)&addr,
            offsetof(struct sockaddr_un, sun_path) + len + 1) < 0) return 3;
    struct ucred peer;
    socklen_t peer_size = sizeof(peer);
    if (getsockopt(fd, SOL_SOCKET, SO_PEERCRED, &peer, &peer_size) || peer.uid != getuid()) return 4;
    struct termios raw;
    if (tcgetattr(STDIN_FILENO, &raw)) return 5;
    cfmakeraw(&raw);
    if (tcsetattr(STDIN_FILENO, TCSANOW, &raw)) return 6;
    struct sigaction sa = {.sa_handler = winch};
    sigemptyset(&sa.sa_mask);
    sigaction(SIGWINCH, &sa, NULL);
    struct pollfd fds[] = {{STDIN_FILENO, POLLIN, 0}, {fd, POLLIN, 0}};
    unsigned char buf[8192];
    for (;;) {
        if (resized) {
            resized = 0;
            struct winsize sz = {0};
            if (!ioctl(STDIN_FILENO, TIOCGWINSZ, &sz) && sz.ws_col && sz.ws_row) {
                const uint16_t dims[] = {0, htons(sz.ws_col), htons(sz.ws_row)};
                if (send_all(fd, dims, sizeof dims)) return 7;
            }
        }
        int ready = poll(fds, 2, 1000);
        if (ready < 0 && errno == EINTR) continue;
        if (ready < 0) return 8;
        for (int i = 0; i < 2; ++i) {
            if (!fds[i].revents) continue;
            ssize_t n = read(fds[i].fd, buf, sizeof buf);
            if (n < 0 && errno == EINTR) continue;
            if (n <= 0) return 0;
            uint16_t size = htons((uint16_t)n);
            if (!i && send_all(fd, &size, sizeof size)) return 9;
            if (send_all(i ? STDOUT_FILENO : fd, buf, (size_t)n)) return 10;
        }
    }
}
