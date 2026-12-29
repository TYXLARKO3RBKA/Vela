@echo off
rem Installs Vela into Program Files. Without rights Vela.cmd still works from this folder.
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0install.ps1" %*
pause
