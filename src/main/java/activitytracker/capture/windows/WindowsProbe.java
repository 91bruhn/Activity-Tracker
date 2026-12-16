package activitytracker.capture.windows;

import activitytracker.capture.ForegroundWindow;
import activitytracker.capture.PlatformProbe;
import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.platform.win32.WinNT.HANDLE;
import com.sun.jna.platform.win32.WinUser.LASTINPUTINFO;
import com.sun.jna.ptr.IntByReference;

import java.time.Duration;
import java.util.Optional;

/**
 * Windows-Implementierung ueber Win32-Aufrufe per JNA:
 * {@code GetForegroundWindow} fuer das aktive Fenster und {@code GetLastInputInfo} fuer den Leerlauf.
 * Ein globaler Tastatur- oder Maus-Hook ist dafuer nicht noetig.
 */
public final class WindowsProbe implements PlatformProbe {

    private static final int MAX_PATH_CHARS = 1024;

    @Override
    public Optional<ForegroundWindow> foregroundWindow() {
        HWND hwnd = User32.INSTANCE.GetForegroundWindow();
        if (hwnd == null) {
            return Optional.empty();
        }
        String title = windowTitle(hwnd);
        String exePath = exePath(hwnd);
        return Optional.of(new ForegroundWindow(ForegroundWindow.appNameFromExe(exePath), exePath, title));
    }

    @Override
    public Duration timeSinceLastInput() {
        LASTINPUTINFO info = new LASTINPUTINFO();
        if (!User32.INSTANCE.GetLastInputInfo(info)) {
            return Duration.ZERO;
        }
        // Beide Werte sind 32-Bit-Millisekundenzaehler; die vorzeichenlose Differenz ist auch nach einem Ueberlauf (49 Tage) korrekt.
        int now = Kernel32.INSTANCE.GetTickCount();
        return Duration.ofMillis(Integer.toUnsignedLong(now - info.dwTime));
    }

    private static String windowTitle(HWND hwnd) {
        int length = User32.INSTANCE.GetWindowTextLength(hwnd);
        if (length <= 0) {
            return "";
        }
        char[] buffer = new char[length + 1];
        User32.INSTANCE.GetWindowText(hwnd, buffer, buffer.length);
        return Native.toString(buffer);
    }

    private static String exePath(HWND hwnd) {
        IntByReference pid = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(hwnd, pid);
        HANDLE process = Kernel32.INSTANCE.OpenProcess(WinNT.PROCESS_QUERY_LIMITED_INFORMATION, false, pid.getValue());
        if (process == null) {
            return "";
        }
        try {
            char[] buffer = new char[MAX_PATH_CHARS];
            IntByReference size = new IntByReference(buffer.length);
            if (!Kernel32.INSTANCE.QueryFullProcessImageName(process, 0, buffer, size)) {
                return "";
            }
            return new String(buffer, 0, size.getValue());
        } finally {
            Kernel32.INSTANCE.CloseHandle(process);
        }
    }
}
