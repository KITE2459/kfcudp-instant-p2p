Add-Type @"
using System; using System.Runtime.InteropServices;
public class KB2 { [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint m, IntPtr w, IntPtr l); }
"@
$p = Get-Process java -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -like 'Minecraft*' } | Select-Object -First 1
if (-not $p) { 'no window'; exit 1 }
function Key($vk,$sc){ [void][KB2]::PostMessage($p.MainWindowHandle,0x100,[IntPtr]$vk,[IntPtr](1 -bor ($sc -shl 16))); Start-Sleep -Milliseconds 80; [void][KB2]::PostMessage($p.MainWindowHandle,0x101,[IntPtr]$vk,[IntPtr](1 -bor ($sc -shl 16) -bor 0xC0000000)); Start-Sleep -Milliseconds 250 }
# 월드 경고 화면(실험 설정·다운그레이드): 버튼 순서가 [백업 후 열기][알고 있다][취소] — Tab 두 번 + Enter 로 "알고 있다"
Key 0x09 0x0F; Key 0x09 0x0F; Key 0x0D 0x1C
"keys $($p.MainWindowTitle)"
