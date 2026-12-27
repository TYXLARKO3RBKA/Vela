// Linux-only stand-ins for Xray's packet reader. No actual network is used.
package tun

import (
	"github.com/xtls/xray-core/common/platform"
	"golang.org/x/sys/unix"
	"strconv"
	"testing"
)

type Config struct{}
type Tun interface{ Close() error }
type fdTun struct{ fd int }

func newFdTun(fd, mtu int) *fdTun { return &fdTun{fd: fd} }
func (f *fdTun) closeFile() error { return unix.Close(f.fd) }

func TestServiceKeepsDescriptor(t *testing.T) {
	for _, opt := range []struct {
		name  string
		flags int
		fail  bool
	}{
		{"reader closes", unix.O_RDWR, false},
		// O_PATH can be duplicated but rejects F_SETFL.
		{"nonblocking mode fails", unix.O_PATH, true},
	} {
		t.Run(opt.name, func(t *testing.T) {
			owner, err := unix.Open("/dev/null", opt.flags|unix.O_CLOEXEC, 0)
			if err != nil {
				t.Fatal(err)
			}
			defer unix.Close(owner)
			t.Setenv(platform.TunFdKey, strconv.Itoa(owner))
			reader, err := NewTun(&Config{})
			if (err != nil) != opt.fail {
				t.Fatalf("unexpected constructor result %v", err)
			}
			if reader != nil {
				if reader.(*AndroidTun).fd == owner {
					t.Fatal("reader uses service descriptor")
				}
				if err = reader.Close(); err != nil {
					t.Fatal(err)
				}
			}
			if _, err = unix.FcntlInt(uintptr(owner), unix.F_GETFD, 0); err != nil {
				t.Fatal("lost service descriptor", err)
			}
		})
	}
}
func TestMalformedDescriptor(t *testing.T) {
	t.Setenv(platform.TunFdKey, "invalid")
	if _, err := NewTun(&Config{}); err == nil {
		t.Fatal("invalid descriptor accepted")
	}
}
