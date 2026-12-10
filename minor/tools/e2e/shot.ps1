param([string]$Out, [string]$Name)
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class PWN { [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint f); }
"@
$id = (Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like '*KnotClient*' -and $_.CommandLine -like "*$Name*" } | Select-Object -First 1).ProcessId
$p = Get-Process -Id $id
$bmp = New-Object System.Drawing.Bitmap 976,579
$g = [System.Drawing.Graphics]::FromImage($bmp); $dc = $g.GetHdc()
[void][PWN]::PrintWindow($p.MainWindowHandle, $dc, 2); $g.ReleaseHdc($dc)
$bmp.Save($Out); "saved $Out"
