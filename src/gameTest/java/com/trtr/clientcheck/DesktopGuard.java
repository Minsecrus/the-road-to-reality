package com.trtr.clientcheck;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;

/**
 * 客户端自检只许在隐藏桌面上运行（docs/032）。{@code scripts/run_client_hidden.ps1} 把它建的桌面名放进环境变量
 * {@code TRTR_HIDDEN_DESKTOP}；这里用 user32 查本线程实际所在的桌面，对不上、或就是用户的 {@code Default} 桌面，
 * 立刻结束进程。查不出来也结束：宁可不跑，不可在用户眼前开窗口。
 */
final class DesktopGuard {
    static final String ENVIRONMENT = "TRTR_HIDDEN_DESKTOP";
    private static final int UOI_NAME = 2;

    interface User32 extends Library {
        Pointer GetThreadDesktop(int threadId);

        boolean GetUserObjectInformationW(Pointer handle, int index, char[] buffer, int length, IntByReference needed);
    }

    interface Kernel32 extends Library {
        int GetCurrentThreadId();
    }

    static String currentDesktop() {
        User32 user32 = Native.load("user32", User32.class);
        Kernel32 kernel32 = Native.load("kernel32", Kernel32.class);
        Pointer desktop = user32.GetThreadDesktop(kernel32.GetCurrentThreadId());
        if (desktop == null) return null;
        char[] buffer = new char[256];
        if (!user32.GetUserObjectInformationW(desktop, UOI_NAME, buffer, buffer.length * 2, new IntByReference())) return null;
        return Native.toString(buffer);
    }

    /** 不在约定的隐藏桌面上就终止进程。返回桌面名。 */
    static String requireHiddenDesktop() {
        String expected = System.getenv(ENVIRONMENT);
        String actual;
        try {
            actual = currentDesktop();
        } catch (Throwable error) {
            actual = null;
            System.err.println("[trtr-client-check] cannot query the desktop: " + error);
        }
        if (expected == null || expected.isBlank() || actual == null || !expected.equals(actual) || actual.equalsIgnoreCase("Default")) {
            System.err.println("[trtr-client-check] REFUSING TO RUN: the client check must be started by scripts/run_client_hidden.ps1 "
                    + "on a hidden desktop (expected desktop '" + expected + "', actual '" + actual + "'). Halting.");
            System.err.flush();
            Runtime.getRuntime().halt(86);
        }
        return actual;
    }

    private DesktopGuard() {}
}
