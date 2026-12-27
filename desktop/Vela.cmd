@echo off
cd /d "%~dp0"
set "MODE="
if /I "%~1"=="--classic" set "MODE=-Dvela.classic=true"
runtime\bin\java.exe %MODE% -cp "Vela.jar;json.jar;yaml.jar;zxing.jar" io.vela.client.Desktop
if errorlevel 1 pause
