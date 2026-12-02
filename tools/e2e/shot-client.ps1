# 창의 그림 영역(제목 줄·테두리 제외)만 실제 크기로 저장한다 — 화면 배치를 픽셀로 잴 때. 사용: shot-client.ps1 -Out <png> -Name <닉네임>
param([string]$Out, [string]$Name)
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class PWC {
  [StructLayout(LayoutKind.Sequential)] public struct RECT { public int L, T, R, B; }
  [StructLayout(LayoutKind.Sequential)] public struct PT { public int X, Y; }
  [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint f);
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool ClientToScreen(IntPtr h, ref PT p);
}
"@
$id = (Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like '*KnotClient*' -and $_.CommandLine -like "*$Name*" } | Select-Object -First 1).ProcessId
$h = (Get-Process -Id $id).MainWindowHandle
$w = New-Object PWC+RECT; $c = New-Object PWC+RECT
[void][PWC]::GetWindowRect($h, [ref]$w); [void][PWC]::GetClientRect($h, [ref]$c)
$p = New-Object PWC+PT; [void][PWC]::ClientToScreen($h, [ref]$p)
$bmp = New-Object System.Drawing.Bitmap ($w.R - $w.L), ($w.B - $w.T)
$g = [System.Drawing.Graphics]::FromImage($bmp); $dc = $g.GetHdc()
[void][PWC]::PrintWindow($h, $dc, 2); $g.ReleaseHdc($dc)
$rect = New-Object System.Drawing.Rectangle ($p.X - $w.L), ($p.Y - $w.T), $c.R, $c.B
$bmp.Clone($rect, $bmp.PixelFormat).Save($Out); "saved $Out ($($c.R)x$($c.B))"
