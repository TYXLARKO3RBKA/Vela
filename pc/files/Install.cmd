@echo off
rem Adds Vela to the Start menu and the desktop of this user. No administrator rights.
setlocal
set "VELA=%~dp0"
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -Command "$ErrorActionPreference='Stop';$d=$env:VELA.TrimEnd('\');$w=New-Object -ComObject WScript.Shell;foreach($p in [Environment]::GetFolderPath('Programs'),[Environment]::GetFolderPath('Desktop')){$l=$w.CreateShortcut((Join-Path $p 'Vela.lnk'));$l.TargetPath=$d+'\runtime\bin\javaw.exe';$l.Arguments='-Xmx384m -XX:+UseSerialGC -cp \"'+$d+'\Vela.jar;'+$d+'\lib\*\" io.vela.client.Desk';$l.WorkingDirectory=$d;$l.IconLocation=$d+'\vela.ico';$l.Save()}"
if errorlevel 1 (echo Could not create the shortcuts. Start Vela.cmd instead.& pause& exit /b 1)
echo Done. Vela is in the Start menu and on the desktop.
pause
