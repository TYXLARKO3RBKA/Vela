# Puts Vela into Program Files, where programs without rights cannot change it. -Remove takes it away again.
param([switch]$Remove,[switch]$Quiet)
$ErrorActionPreference='Stop'
$from=$PSScriptRoot;$to=Join-Path $env:ProgramFiles 'Vela'
$me=New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
if(-not $me.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)){
  $a='-NoLogo -NoProfile -ExecutionPolicy Bypass -File "'+$PSCommandPath+'" -Quiet';if($Remove){$a+=' -Remove'}
  try{$p=Start-Process "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -Verb RunAs -ArgumentList $a -WindowStyle Hidden -Wait -PassThru}catch{if(-not $Quiet){'Administrator rights were not given.'};exit 1}
  if($p.ExitCode -eq 0){
    foreach($d in 'Programs','Desktop'){$l=Join-Path ([Environment]::GetFolderPath($d)) 'Vela.lnk';if(Test-Path $l){Remove-Item $l -Force}}
    if(-not $Quiet){if($Remove){'Vela is removed.'}else{'Done. Vela is in the Start menu and on the desktop.'}}
  }elseif(-not $Quiet){'The installation did not finish.'}
  exit $p.ExitCode
}
$links=foreach($d in 'CommonPrograms','CommonDesktopDirectory'){Join-Path ([Environment]::GetFolderPath($d)) 'Vela.lnk'}
$key='HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\Vela'
function Running{Get-Process java,javaw,xray,sing-box -ErrorAction SilentlyContinue|Where-Object{$_.Path -and $_.Path.StartsWith($to+'\',[StringComparison]::OrdinalIgnoreCase)}}
if(Running){& "$to\Vela.cmd" --quit|Out-Null;for($i=0;$i -lt 40 -and (Running);$i++){Start-Sleep -Milliseconds 500};if(Running){exit 2}}
if($Remove){
  if((Get-ItemProperty 'HKLM:\Software\Vela' -ErrorAction SilentlyContinue).NetworkLock){& "$to\runtime\bin\java.exe" -cp "$to\Vela.jar;$to\lib\*" io.vela.client.WinLock|Out-Null}
  foreach($l in $links){if(Test-Path $l){Remove-Item $l -Force}}
  foreach($k in $key,'HKLM:\Software\Vela'){if(Test-Path $k){Remove-Item $k -Recurse -Force}}
  Set-Location $env:SystemRoot;if(Test-Path $to){Remove-Item $to -Recurse -Force};exit 0
}
if($from -ne $to){
  $new="$to.new";if(Test-Path $new){Remove-Item $new -Recurse -Force};New-Item -ItemType Directory $new|Out-Null
  foreach($f in 'Vela.jar','lib','runtime','licenses','xray.exe','sing-box.exe','wintun.dll','cores.sha256','cores.sig','geoip.dat','geosite.dat','Vela.cmd','Install.cmd','install.ps1','Unlock.cmd','vela.ico','README.txt'){Copy-Item (Join-Path $from $f) $new -Recurse}
  # A copied file could keep rights of its old folder. Here only the rules of Program Files count.
  & "$env:SystemRoot\System32\icacls.exe" $new /reset /T /C /Q|Out-Null
  & "$new\runtime\bin\java.exe" -cp "$new\Vela.jar;$new\lib\*" io.vela.client.CoreCheck $new windows|Out-Null
  if($LASTEXITCODE -ne 0){Remove-Item $new -Recurse -Force;exit 3}
  if(Test-Path $to){Remove-Item $to -Recurse -Force};Rename-Item $new $to
}
$w=New-Object -ComObject WScript.Shell
foreach($p in $links){$l=$w.CreateShortcut($p);$l.TargetPath="$to\runtime\bin\javaw.exe";$l.Arguments='-Xmx384m -XX:+UseSerialGC -cp "'+$to+'\Vela.jar;'+$to+'\lib\*" io.vela.client.Desk';$l.WorkingDirectory=$to;$l.IconLocation="$to\vela.ico";$l.Save()}
New-Item $key -Force|Out-Null
@{DisplayName='Vela';DisplayVersion='@VERSION@';Publisher='Vela';DisplayIcon="$to\vela.ico";InstallLocation=$to;UninstallString='powershell.exe -NoProfile -ExecutionPolicy Bypass -File "'+$to+'\install.ps1" -Remove'}.GetEnumerator()|ForEach-Object{Set-ItemProperty $key $_.Key $_.Value}
exit 0
