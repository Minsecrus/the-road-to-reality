<#
.SYNOPSIS
Runs a program on a separate, never-displayed Windows desktop, guarded by a cursor watchdog (docs/032).

.DESCRIPTION
The Minecraft client grabs the mouse pointer (ClipCursor) and takes the keyboard focus. Somebody is working on
this machine, so the client must never get a window on the desktop that person sees.

This script creates a second desktop in the same window station with CreateDesktop (user32) and starts the
command with CreateProcess, STARTUPINFO.lpDesktop naming that desktop. Windows of that process and of every
child process live on the hidden desktop: they are not drawn, never receive input and cannot take the focus of
the interactive desktop. The process is put into a job object with KILL_ON_JOB_CLOSE, so the whole process tree
dies when this script ends for any reason, including being killed itself.

While the command runs a watchdog checks four times a second:
  * the cursor clip rectangle (GetClipCursor): if it differs from the rectangle recorded before the start and is
    smaller than the virtual screen, something confined the pointer;
  * the top-level windows of the interactive desktop: if a visible window belongs to a process of the job, or a
    new visible window belongs to a java/javaw process that had none before, the client escaped;
  * the timeout.
On a violation or the timeout the job is terminated at once; on a violation ClipCursor(NULL) frees the pointer.
Afterwards the script verifies that the job is empty and closes the desktop.

Exit code: the exit code of the command; 250 timeout; 251 watchdog violation; 252 the launcher itself failed.
A JSON summary is written to the pipeline.

.PARAMETER CommandLine
The complete command line to run (program and arguments, quoted as for cmd.exe).

.PARAMETER SelfTest
Starts a harmless windowed program on the hidden desktop and proves that its window exists there and not on the
interactive desktop. Run this before the first real launch. The default program is charmap.exe: on Windows 11
notepad.exe is a stub that hands over to the packaged Notepad through an activation broker, which is not a
child process and would prove nothing about CreateProcess desktops.

.EXAMPLE
pwsh scripts/run_client_hidden.ps1 -SelfTest
pwsh scripts/run_client_hidden.ps1 -CommandLine '"C:\path\java.exe" @args.txt' -WorkingDirectory run\client-check -TimeoutSeconds 420 -OutputFile run\client-check\console.log
#>
param(
    [Parameter(Position = 0)][string]$CommandLine,
    [string]$WorkingDirectory = (Get-Location).Path,
    [int]$TimeoutSeconds = 600,
    [string]$OutputFile,
    [switch]$SelfTest,
    [string]$SelfTestProgram = "$env:WINDIR\System32\charmap.exe",
    [int]$SelfTestSeconds = 5
)

$ErrorActionPreference = 'Stop'

if (-not ('Trtr.HiddenDesktop' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Collections.Generic;
using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;

namespace Trtr {
    public sealed class RunResult {
        public int ExitCode;
        public bool TimedOut;
        public string Violation = "";
        public string Desktop = "";
        public string LauncherDesktop = "";
        public string InputDesktopAtEnd = "";
        public string ClipBefore = "";
        public string ClipAfter = "";
        public string VirtualScreen = "";
        public int WatchdogChecks;
        public int MaxProcessesInJob;
        public int ProcessesLeft;
        public double Seconds;
        public List<string> HiddenWindows = new List<string>();
        public List<string> InteractiveWindowsOfJob = new List<string>();
    }

    public static class HiddenDesktop {
        [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }

        [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
        struct STARTUPINFO {
            public int cb; public string lpReserved; public string lpDesktop; public string lpTitle;
            public int dwX, dwY, dwXSize, dwYSize, dwXCountChars, dwYCountChars, dwFillAttribute, dwFlags;
            public short wShowWindow, cbReserved2; public IntPtr lpReserved2, hStdInput, hStdOutput, hStdError;
        }
        [StructLayout(LayoutKind.Sequential)] struct PROCESS_INFORMATION { public IntPtr hProcess, hThread; public int dwProcessId, dwThreadId; }
        [StructLayout(LayoutKind.Sequential)] struct SECURITY_ATTRIBUTES { public int nLength; public IntPtr lpSecurityDescriptor; public int bInheritHandle; }
        [StructLayout(LayoutKind.Sequential)]
        struct JOBOBJECT_BASIC_LIMIT_INFORMATION {
            public long PerProcessUserTimeLimit, PerJobUserTimeLimit; public uint LimitFlags; public UIntPtr MinimumWorkingSetSize, MaximumWorkingSetSize;
            public uint ActiveProcessLimit; public UIntPtr Affinity; public uint PriorityClass, SchedulingClass;
        }
        [StructLayout(LayoutKind.Sequential)] struct IO_COUNTERS { public ulong a, b, c, d, e, f; }
        [StructLayout(LayoutKind.Sequential)]
        struct JOBOBJECT_EXTENDED_LIMIT_INFORMATION {
            public JOBOBJECT_BASIC_LIMIT_INFORMATION BasicLimitInformation; public IO_COUNTERS IoInfo;
            public UIntPtr ProcessMemoryLimit, JobMemoryLimit, PeakProcessMemoryUsed, PeakJobMemoryUsed;
        }

        delegate bool EnumWindowsProc(IntPtr hwnd, IntPtr lParam);

        [DllImport("user32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern IntPtr CreateDesktop(string name, IntPtr device, IntPtr devmode, int flags, uint access, IntPtr security);
        [DllImport("user32.dll", SetLastError = true)] static extern bool CloseDesktop(IntPtr desktop);
        [DllImport("user32.dll", SetLastError = true)] static extern IntPtr GetThreadDesktop(int threadId);
        [DllImport("user32.dll", SetLastError = true)] static extern IntPtr OpenInputDesktop(int flags, bool inherit, uint access);
        [DllImport("user32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern bool GetUserObjectInformation(IntPtr handle, int index, StringBuilder info, int length, out int needed);
        [DllImport("user32.dll")] static extern bool EnumWindows(EnumWindowsProc callback, IntPtr lParam);
        [DllImport("user32.dll")] static extern bool EnumDesktopWindows(IntPtr desktop, EnumWindowsProc callback, IntPtr lParam);
        [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr hwnd);
        [DllImport("user32.dll")] static extern int GetWindowThreadProcessId(IntPtr hwnd, out int processId);
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr hwnd, StringBuilder text, int max);
        [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetClassName(IntPtr hwnd, StringBuilder text, int max);
        [DllImport("user32.dll")] public static extern bool GetClipCursor(out RECT rect);
        [DllImport("user32.dll")] public static extern bool ClipCursor(IntPtr rect);
        [DllImport("user32.dll")] static extern int GetSystemMetrics(int index);
        [DllImport("kernel32.dll")] static extern int GetCurrentThreadId();
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern bool CreateProcess(string app, StringBuilder commandLine, IntPtr processSecurity, IntPtr threadSecurity, bool inherit,
            uint flags, IntPtr environment, string directory, ref STARTUPINFO startup, out PROCESS_INFORMATION info);
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
        static extern IntPtr CreateFile(string name, uint access, uint share, ref SECURITY_ATTRIBUTES security, uint disposition, uint flags, IntPtr template);
        [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)] static extern IntPtr CreateJobObject(IntPtr security, string name);
        [DllImport("kernel32.dll", SetLastError = true)]
        static extern bool SetInformationJobObject(IntPtr job, int infoClass, ref JOBOBJECT_EXTENDED_LIMIT_INFORMATION info, int length);
        [DllImport("kernel32.dll", SetLastError = true)]
        static extern bool QueryInformationJobObject(IntPtr job, int infoClass, IntPtr info, int length, IntPtr returned);
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool AssignProcessToJobObject(IntPtr job, IntPtr process);
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool TerminateJobObject(IntPtr job, uint exitCode);
        [DllImport("kernel32.dll", SetLastError = true)] static extern uint ResumeThread(IntPtr thread);
        [DllImport("kernel32.dll", SetLastError = true)] static extern uint WaitForSingleObject(IntPtr handle, uint milliseconds);
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool GetExitCodeProcess(IntPtr process, out uint code);
        [DllImport("kernel32.dll", SetLastError = true)] static extern bool CloseHandle(IntPtr handle);

        const uint GENERIC_ALL = 0x10000000, GENERIC_READ = 0x80000000, GENERIC_WRITE = 0x40000000;
        const uint CREATE_SUSPENDED = 0x4, CREATE_NEW_PROCESS_GROUP = 0x200, CREATE_UNICODE_ENVIRONMENT = 0x400;
        const int STARTF_USESTDHANDLES = 0x100;
        const uint JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE = 0x2000;
        static readonly IntPtr INVALID = new IntPtr(-1);

        public static string Describe(RECT r) { return r.Left + "," + r.Top + " " + (r.Right - r.Left) + "x" + (r.Bottom - r.Top); }

        public static RECT VirtualScreen() {
            RECT r = new RECT();
            r.Left = GetSystemMetrics(76); r.Top = GetSystemMetrics(77);
            r.Right = r.Left + GetSystemMetrics(78); r.Bottom = r.Top + GetSystemMetrics(79);
            return r;
        }

        static bool Same(RECT a, RECT b) { return a.Left == b.Left && a.Top == b.Top && a.Right == b.Right && a.Bottom == b.Bottom; }

        static bool SmallerThan(RECT clip, RECT screen) {
            return clip.Left > screen.Left || clip.Top > screen.Top || clip.Right < screen.Right || clip.Bottom < screen.Bottom;
        }

        static string NameOf(IntPtr handle) {
            if (handle == IntPtr.Zero) return "(none)";
            StringBuilder text = new StringBuilder(256); int needed;
            return GetUserObjectInformation(handle, 2, text, 256 * 2, out needed) ? text.ToString() : "(unknown)";
        }

        public static string InputDesktopName() {
            IntPtr handle = OpenInputDesktop(0, false, 0x0001);
            if (handle == IntPtr.Zero) return "(not accessible: " + Marshal.GetLastWin32Error() + ")";
            try { return NameOf(handle); } finally { CloseDesktop(handle); }
        }

        static List<int> JobProcesses(IntPtr job) {
            List<int> result = new List<int>();
            int size = 8 + IntPtr.Size * 4096;
            IntPtr buffer = Marshal.AllocHGlobal(size);
            try {
                if (QueryInformationJobObject(job, 3, buffer, size, IntPtr.Zero)) {
                    int count = Marshal.ReadInt32(buffer, 4);
                    for (int i = 0; i < count; i++) result.Add((int)Marshal.ReadIntPtr(buffer, 8 + i * IntPtr.Size).ToInt64());
                }
            } finally { Marshal.FreeHGlobal(buffer); }
            return result;
        }

        sealed class Window { public IntPtr Handle; public int ProcessId; public string Text; }

        static List<Window> Windows(IntPtr desktop, bool visibleOnly) {
            List<Window> result = new List<Window>();
            EnumWindowsProc callback = delegate(IntPtr hwnd, IntPtr lParam) {
                if (visibleOnly && !IsWindowVisible(hwnd)) return true;
                int pid; GetWindowThreadProcessId(hwnd, out pid);
                StringBuilder title = new StringBuilder(256), cls = new StringBuilder(256);
                GetWindowText(hwnd, title, 256); GetClassName(hwnd, cls, 256);
                Window window = new Window(); window.Handle = hwnd; window.ProcessId = pid;
                window.Text = "pid " + pid + " [" + cls + "] \"" + title + "\"" + (IsWindowVisible(hwnd) ? "" : " (not visible)");
                result.Add(window);
                return true;
            };
            if (desktop == IntPtr.Zero) EnumWindows(callback, IntPtr.Zero); else EnumDesktopWindows(desktop, callback, IntPtr.Zero);
            GC.KeepAlive(callback);
            return result;
        }

        static bool IsJava(int pid) {
            try {
                string name = Process.GetProcessById(pid).ProcessName.ToLowerInvariant();
                return name == "java" || name == "javaw";
            } catch (Exception) { return false; }
        }

        /// <param name="settleSeconds">Self-test: after this many seconds list the windows of both desktops and stop the program.</param>
        public static RunResult Run(string commandLine, string directory, int timeoutSeconds, string outputFile, int settleSeconds) {
            RunResult result = new RunResult();
            Stopwatch clock = Stopwatch.StartNew();
            string name = "trtr_hidden_" + Process.GetCurrentProcess().Id + "_" + Environment.TickCount;
            result.Desktop = name;
            result.LauncherDesktop = NameOf(GetThreadDesktop(GetCurrentThreadId()));
            RECT screen = VirtualScreen(), before;
            GetClipCursor(out before);
            result.VirtualScreen = Describe(screen);
            result.ClipBefore = Describe(before);

            HashSet<long> javaWindowsBefore = new HashSet<long>();
            foreach (Window window in Windows(IntPtr.Zero, true)) if (IsJava(window.ProcessId)) javaWindowsBefore.Add(window.Handle.ToInt64());

            IntPtr desktop = CreateDesktop(name, IntPtr.Zero, IntPtr.Zero, 0, GENERIC_ALL, IntPtr.Zero);
            if (desktop == IntPtr.Zero) throw new Win32Exception(Marshal.GetLastWin32Error(), "CreateDesktop failed");
            IntPtr job = IntPtr.Zero, output = INVALID, input = INVALID;
            PROCESS_INFORMATION process = new PROCESS_INFORMATION();
            try {
                job = CreateJobObject(IntPtr.Zero, null);
                if (job == IntPtr.Zero) throw new Win32Exception(Marshal.GetLastWin32Error(), "CreateJobObject failed");
                JOBOBJECT_EXTENDED_LIMIT_INFORMATION limits = new JOBOBJECT_EXTENDED_LIMIT_INFORMATION();
                limits.BasicLimitInformation.LimitFlags = JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE;
                if (!SetInformationJobObject(job, 9, ref limits, Marshal.SizeOf(typeof(JOBOBJECT_EXTENDED_LIMIT_INFORMATION))))
                    throw new Win32Exception(Marshal.GetLastWin32Error(), "SetInformationJobObject failed");

                STARTUPINFO startup = new STARTUPINFO();
                startup.cb = Marshal.SizeOf(typeof(STARTUPINFO));
                startup.lpDesktop = "WinSta0\\" + name;
                bool inherit = false;
                if (!string.IsNullOrEmpty(outputFile)) {
                    SECURITY_ATTRIBUTES security = new SECURITY_ATTRIBUTES();
                    security.nLength = Marshal.SizeOf(typeof(SECURITY_ATTRIBUTES)); security.bInheritHandle = 1;
                    output = CreateFile(outputFile, GENERIC_WRITE, 3, ref security, 2, 0x80, IntPtr.Zero);
                    if (output == INVALID) throw new Win32Exception(Marshal.GetLastWin32Error(), "cannot open the output file");
                    input = CreateFile("NUL", GENERIC_READ, 3, ref security, 3, 0, IntPtr.Zero);
                    startup.dwFlags = STARTF_USESTDHANDLES;
                    startup.hStdOutput = output; startup.hStdError = output; startup.hStdInput = input;
                    inherit = true;
                }
                // The client check refuses to start unless it finds itself on exactly this desktop (DesktopGuard.java).
                Environment.SetEnvironmentVariable("TRTR_HIDDEN_DESKTOP", name);
                // Suspended until it is inside the job: no child can be created outside it.
                if (!CreateProcess(null, new StringBuilder(commandLine), IntPtr.Zero, IntPtr.Zero, inherit,
                        CREATE_SUSPENDED | CREATE_NEW_PROCESS_GROUP | CREATE_UNICODE_ENVIRONMENT, IntPtr.Zero, directory, ref startup, out process))
                    throw new Win32Exception(Marshal.GetLastWin32Error(), "CreateProcess failed");
                if (!AssignProcessToJobObject(job, process.hProcess)) {
                    int error = Marshal.GetLastWin32Error();
                    TerminateJobObject(job, 252);
                    uint ignored; GetExitCodeProcess(process.hProcess, out ignored);
                    try { Process.GetProcessById(process.dwProcessId).Kill(); } catch (Exception) { }
                    throw new Win32Exception(error, "AssignProcessToJobObject failed; the process was killed before it ran");
                }
                ResumeThread(process.hThread);

                bool listed = false;
                while (true) {
                    bool exited = WaitForSingleObject(process.hProcess, 250) == 0;
                    result.WatchdogChecks++;
                    List<int> pids = JobProcesses(job);
                    if (pids.Count > result.MaxProcessesInJob) result.MaxProcessesInJob = pids.Count;

                    RECT clip;
                    if (GetClipCursor(out clip) && !Same(clip, before) && SmallerThan(clip, screen)) {
                        result.Violation = "cursor clip rectangle changed from " + Describe(before) + " to " + Describe(clip);
                    }
                    foreach (Window window in Windows(IntPtr.Zero, true)) {
                        if (pids.Contains(window.ProcessId)) {
                            result.InteractiveWindowsOfJob.Add(window.Text);
                            result.Violation = "a window of the hidden process tree is on the interactive desktop: " + window.Text;
                        } else if (!javaWindowsBefore.Contains(window.Handle.ToInt64()) && IsJava(window.ProcessId)) {
                            result.Violation = "a new java window appeared on the interactive desktop: " + window.Text;
                        }
                    }
                    if (result.Violation.Length > 0) {
                        TerminateJobObject(job, 251);
                        ClipCursor(IntPtr.Zero);
                        break;
                    }
                    if (exited && pids.Count == 0) break;
                    if (settleSeconds > 0 && !listed && clock.Elapsed.TotalSeconds >= settleSeconds) {
                        listed = true;
                        foreach (Window window in Windows(desktop, false)) if (pids.Contains(window.ProcessId)) result.HiddenWindows.Add(window.Text);
                        TerminateJobObject(job, 0);
                    }
                    if (clock.Elapsed.TotalSeconds >= timeoutSeconds) {
                        result.TimedOut = true;
                        TerminateJobObject(job, 250);
                        break;
                    }
                }
                WaitForSingleObject(process.hProcess, 10000);
                uint code; GetExitCodeProcess(process.hProcess, out code);
                result.ExitCode = result.Violation.Length > 0 ? 251 : result.TimedOut ? 250 : unchecked((int)code);
                for (int attempt = 0; attempt < 40 && JobProcesses(job).Count > 0; attempt++) {
                    TerminateJobObject(job, 250);
                    Thread.Sleep(250);
                }
                result.ProcessesLeft = JobProcesses(job).Count;
            } finally {
                if (job != IntPtr.Zero) { TerminateJobObject(job, 250); CloseHandle(job); }
                if (process.hThread != IntPtr.Zero) CloseHandle(process.hThread);
                if (process.hProcess != IntPtr.Zero) CloseHandle(process.hProcess);
                if (output != INVALID) CloseHandle(output);
                if (input != INVALID) CloseHandle(input);
                // The desktop is destroyed when the last handle and the last process on it are gone.
                for (int attempt = 0; attempt < 20 && !CloseDesktop(desktop); attempt++) Thread.Sleep(250);
            }
            RECT after; GetClipCursor(out after);
            result.ClipAfter = Describe(after);
            result.InputDesktopAtEnd = InputDesktopName();
            result.Seconds = Math.Round(clock.Elapsed.TotalSeconds, 1);
            return result;
        }
    }
}
'@
}

function Get-TitledWindows {
    Get-Process | Where-Object MainWindowTitle | ForEach-Object { '{0}:{1}:{2}' -f $_.Id, $_.ProcessName, $_.MainWindowTitle } | Sort-Object
}

try {
    $WorkingDirectory = (Resolve-Path -LiteralPath $WorkingDirectory).Path
    if ($OutputFile) {
        $OutputFile = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputFile)
    }
    if ($SelfTest) {
        if (-not (Test-Path -LiteralPath $SelfTestProgram)) { throw "self-test program not found: $SelfTestProgram" }
        $before = @(Get-TitledWindows)
        $result = [Trtr.HiddenDesktop]::Run('"' + $SelfTestProgram + '"', $WorkingDirectory, 60, $null, $SelfTestSeconds)
        $after = @(Get-TitledWindows)
        $name = [IO.Path]::GetFileNameWithoutExtension($SelfTestProgram)
        $appeared = @($after | Where-Object { $before -notcontains $_ } | Where-Object { $_ -match (':' + [regex]::Escape($name) + ':') })
        $leftover = @(Get-Process -Name $name -ErrorAction SilentlyContinue | Where-Object { $_.StartTime -gt (Get-Date).AddSeconds(-($result.Seconds + 5)) })
        $passed = ($result.HiddenWindows.Count -gt 0) -and ($result.InteractiveWindowsOfJob.Count -eq 0) -and
            ($appeared.Count -eq 0) -and ($result.Violation -eq '') -and ($result.ProcessesLeft -eq 0) -and ($leftover.Count -eq 0) -and
            ($result.ClipBefore -eq $result.ClipAfter)
        [pscustomobject]@{
            SelfTest                    = if ($passed) { 'PASSED' } else { 'FAILED' }
            Program                     = $SelfTestProgram
            HiddenDesktop               = $result.Desktop
            LauncherDesktop             = $result.LauncherDesktop
            InputDesktopAtEnd           = $result.InputDesktopAtEnd
            WindowsOnHiddenDesktop      = $result.HiddenWindows
            WindowsOnInteractiveDesktop = $result.InteractiveWindowsOfJob
            NewTitledWindowsOfProgram   = $appeared
            Violation                   = $result.Violation
            ProcessesLeftInJob          = $result.ProcessesLeft
            ProcessesLeftByName         = $leftover.Count
            ClipBefore                  = $result.ClipBefore
            ClipAfter                   = $result.ClipAfter
            VirtualScreen               = $result.VirtualScreen
            WatchdogChecks              = $result.WatchdogChecks
        } | ConvertTo-Json -Depth 4
        if ($passed) { exit 0 } else { exit 252 }
    }
    if (-not $CommandLine) { throw 'give -CommandLine or -SelfTest' }
    $result = [Trtr.HiddenDesktop]::Run($CommandLine, $WorkingDirectory, $TimeoutSeconds, $OutputFile, 0)
    $result | ConvertTo-Json -Depth 4
    exit $result.ExitCode
} catch {
    Write-Error -ErrorAction Continue $_
    try { [void][Trtr.HiddenDesktop] } catch { }
    exit 252
}
