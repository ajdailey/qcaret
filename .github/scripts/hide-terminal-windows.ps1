# Hides the windows other programs show over the windows-11-arm runner desktop
# for the rest of the job: a covered test window prints black and reads as the
# covering window.
# - Windows Terminal: the runner's provisioning agent (provjobd.exe) starts
#   wsl.exe about every 90 seconds, and Windows 11 opens it in a Windows
#   Terminal window that takes the foreground and covers the test windows for
#   about a minute.
# - Console windows and "System Properties": the agent's console and a dialog
#   the image leaves open, which come up over the test windows when the
#   terminal is hidden.
# Starts a hidden PowerShell that hides each such window within 50 ms of its
# showing. A hidden terminal keeps the foreground until a test window takes it.
param([switch]$Watch)
$ErrorActionPreference = 'Stop'

if (-not $Watch) {
  $arguments = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $PSCommandPath, '-Watch')
  Start-Process powershell -WindowStyle Hidden -ArgumentList $arguments
  Write-Output 'Hiding terminal, console and System Properties windows'
  exit 0
}

Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;

public static class Covering {
  [DllImport("user32.dll", CharSet = CharSet.Unicode)]
  static extern IntPtr FindWindowEx(IntPtr parent, IntPtr after, string cls, string title);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr hwnd);
  [DllImport("user32.dll")] static extern bool ShowWindow(IntPtr hwnd, int command);

  // A window class, and its title or null for any title.
  static readonly string[][] Targets = {
    new string[] { "CASCADIA_HOSTING_WINDOW_CLASS", null },
    new string[] { "ConsoleWindowClass", null },
    new string[] { "#32770", "System Properties" },
  };

  // Hides every visible target window.
  public static void Hide() {
    foreach (string[] target in Targets) {
      IntPtr hwnd = IntPtr.Zero;
      while ((hwnd = FindWindowEx(IntPtr.Zero, hwnd, target[0], target[1])) != IntPtr.Zero) {
        if (IsWindowVisible(hwnd)) {
          ShowWindow(hwnd, 0);
        }
      }
    }
  }
}
'@

while ($true) {
  [Covering]::Hide()
  Start-Sleep -Milliseconds 50
}
