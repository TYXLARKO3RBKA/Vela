@echo off
setlocal
set "VELA=%~dp0"
if "%~1"=="" goto window
if /I "%~1"=="--hidden" goto window
"%VELA%runtime\bin\java.exe" -Xmx384m -XX:+UseSerialGC -cp "%VELA%Vela.jar;%VELA%lib\*" io.vela.client.Desk %*
exit /b %errorlevel%
:window
start "" "%VELA%runtime\bin\javaw.exe" -Xmx384m -XX:+UseSerialGC -cp "%VELA%Vela.jar;%VELA%lib\*" io.vela.client.Desk %*
