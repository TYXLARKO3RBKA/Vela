# Opens the packaged program as a person would: shortcuts, the window, the mouse, the tunnel. Only for a throw-away machine.
param([string]$Program,[string]$Out)
if($env:GITHUB_ACTIONS -ne 'true'){throw 'Only for a throw-away machine'}
$ErrorActionPreference='Continue';$bad=0
function Check($name,$ok){if($ok){"PASS $name"}else{"FAIL $name";$script:bad++}}
Add-Type -AssemblyName System.Windows.Forms,System.Drawing
Add-Type -Name M -Namespace V -MemberDefinition '[DllImport("user32.dll")]public static extern bool SetCursorPos(int x,int y);[DllImport("user32.dll")]public static extern void mouse_event(int f,int x,int y,int d,int e);[DllImport("user32.dll")]public static extern bool SetForegroundWindow(IntPtr h);[DllImport("user32.dll")]public static extern bool GetWindowRect(IntPtr h,out R r);public struct R{public int L,T,Rt,B;}'
function Shot($n){$b=[System.Windows.Forms.Screen]::PrimaryScreen.Bounds;$i=New-Object Drawing.Bitmap $b.Width,$b.Height;$g=[Drawing.Graphics]::FromImage($i);$g.CopyFromScreen(0,0,0,0,$i.Size);$i.Save("$Out\$n.png");$g.Dispose();$i.Dispose()}
function Vela($a){(& "$Program\Vela.cmd" $a 2>&1|Out-String).Trim()}
New-Item -ItemType Directory -Force $Out|Out-Null
cmd /c "`"$Program\Install.cmd`" < nul"|Out-Host
$link=Join-Path ([Environment]::GetFolderPath('CommonDesktopDirectory')) 'Vela.lnk';$Program=Join-Path $env:ProgramFiles 'Vela'
Check 'installed into Program Files' ((Test-Path "$Program\Vela.jar") -and (Test-Path 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\Vela'))
Check 'shortcuts' ((Test-Path $link) -and (Test-Path (Join-Path ([Environment]::GetFolderPath('CommonPrograms')) 'Vela.lnk')))
$loose=Get-ChildItem $Program -Recurse|Get-Acl|ForEach-Object{$p=$_.Path;$_.Access|Where-Object{$_.AccessControlType -eq 'Allow' -and $_.IdentityReference -match 'Users|Everyone|Authenticated' -and ($_.FileSystemRights -band [Security.AccessControl.FileSystemRights]'Write,Delete,ChangePermissions,TakeOwnership')}|ForEach-Object{$p}}
Check "usual programs cannot change the files ($(@($loose).Count))" (@($loose).Count -eq 0)
Invoke-Item $link
$w=$null;for($i=0;$i -lt 60 -and -not $w;$i++){Start-Sleep -Milliseconds 500;$w=Get-Process javaw -ErrorAction SilentlyContinue|Where-Object{$_.MainWindowHandle -ne 0}|Select-Object -First 1}
Check 'the window opens' ($null -ne $w)
Start-Sleep 5;$r=New-Object V.M+R
if($w){[void][V.M]::SetForegroundWindow($w.MainWindowHandle);[void][V.M]::GetWindowRect($w.MainWindowHandle,[ref]$r);"window '$($w.MainWindowTitle)' $($r.L),$($r.T) $($r.Rt),$($r.B) memory $([int]($w.WorkingSet64/1MB)) MB"}
Start-Sleep 1;Shot 'win-1-off'
$s=Vela '--status';"status: $s";Check 'the second start talks to the first' ($s.Length -gt 0)
# Several times: a fault that comes once in ten starts must not hide. The first start after the installation counts most.
for($n=1;$n -le 8;$n++){
  $t=Get-Date;"on $n`: $(Vela '--on')";for($i=0;$i -lt 60;$i++){Start-Sleep 1;if((Vela '--status') -eq 'Connected'){break}}
  "status: $(Vela '--status') after $([int]((Get-Date)-$t).TotalSeconds) s"
  $c=curl.exe -4 -sS -m 20 -o NUL -w '%{http_code}' https://www.gstatic.com/generate_204;Check "web through the window's tunnel $n ($c)" ($c -eq '204' -and (Get-NetAdapter vela0 -ErrorAction SilentlyContinue).Status -eq 'Up')
  if($n -lt 8){[void](Vela '--off');for($i=0;$i -lt 30;$i++){Start-Sleep 1;if(-not (Get-NetAdapter vela0 -ErrorAction SilentlyContinue)){break}};Start-Sleep 1}
}
Start-Sleep 2;Shot 'win-2-on'
# The right button over the list of servers.
$x=[int]($r.L+($r.Rt-$r.L)*.84);$y=[int]($r.T+($r.B-$r.T)*.42);[void][V.M]::SetCursorPos($x,$y);Start-Sleep -Milliseconds 400;[V.M]::mouse_event(8,0,0,0,0);[V.M]::mouse_event(16,0,0,0,0);Start-Sleep 2;Shot 'win-3-menu'
"off: $(Vela '--off')";for($i=0;$i -lt 30;$i++){Start-Sleep 1;if(-not (Get-NetAdapter vela0 -ErrorAction SilentlyContinue)){break}}
Check 'the tunnel is gone' (-not (Get-NetAdapter vela0 -ErrorAction SilentlyContinue))
"quit: $(Vela '--quit')";Start-Sleep 5;$left=@(Get-Process javaw,xray,sing-box -ErrorAction SilentlyContinue).Count;Check "nothing is left running ($left)" ($left -eq 0)
$c=curl.exe -4 -sS -m 20 -o NUL -w '%{http_code}' https://www.gstatic.com/generate_204;Check 'the network is back' ($c -eq '204')
cmd /c "`"$Program\Install.cmd`" -Quiet < nul"|Out-Host;Check 'installing again over itself' (Test-Path "$Program\Vela.jar")
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$Program\install.ps1" -Remove -Quiet;Check 'removed without a trace' (-not (Test-Path $Program) -and -not (Test-Path $link) -and (Test-Path "$env:LOCALAPPDATA\Vela5"))
Get-Process server -ErrorAction SilentlyContinue|Stop-Process -Force
"window checks failed: $bad";exit $bad
