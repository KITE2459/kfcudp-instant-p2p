param([string]$Keys = "tab,enter", [string]$Click = "")
Add-Type @"
using System; using System.Runtime.InteropServices;
public class KB3 { [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint m, IntPtr w, IntPtr l); }
"@
# 시험 클라이언트(명령줄에 update-test 가 있는 java)의 창에만 키·클릭을 보낸다 — 사용자의 마인크래프트(프리즘 등)는 건드리지 않는다. 창 메시지라 마우스 커서를 움직이지 않는다
$cim = Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like '*KnotClient*' -and $_.CommandLine -like '*update-test*' } | Select-Object -First 1
if (-not $cim) { 'no updtest client'; exit 1 }
$p = Get-Process -Id $cim.ProcessId
$h = $p.MainWindowHandle
if ($h -eq 0) { 'no window handle'; exit 1 }
function Key($vk,$sc){ [void][KB3]::PostMessage($h,0x100,[IntPtr]$vk,[IntPtr](1 -bor ($sc -shl 16))); Start-Sleep -Milliseconds 80; [void][KB3]::PostMessage($h,0x101,[IntPtr]$vk,[IntPtr](1 -bor ($sc -shl 16) -bor 0xC0000000)); Start-Sleep -Milliseconds 250 }
if ($Click -ne "") {
  $xy = $Click.Split(','); $lp = [IntPtr](([int]$xy[1] -shl 16) -bor [int]$xy[0])
  [void][KB3]::PostMessage($h,0x200,[IntPtr]0,$lp); Start-Sleep -Milliseconds 150   # WM_MOUSEMOVE
  [void][KB3]::PostMessage($h,0x201,[IntPtr]1,$lp); Start-Sleep -Milliseconds 80    # WM_LBUTTONDOWN
  [void][KB3]::PostMessage($h,0x202,[IntPtr]0,$lp); Start-Sleep -Milliseconds 250   # WM_LBUTTONUP
}
foreach ($k in ($Keys.Split(',') | Where-Object { $_ -ne '' })) {
  switch ($k) { 'tab' { Key 0x09 0x0F } 'enter' { Key 0x0D 0x1C } 'esc' { Key 0x1B 0x01 } }
}
"keys sent to pid $($cim.ProcessId)"
