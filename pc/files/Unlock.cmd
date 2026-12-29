@echo off
rem Recovery after a crash while "Block the network without the tunnel" was on. Run it as administrator.
"%~dp0runtime\bin\java.exe" -cp "%~dp0Vela.jar;%~dp0lib\*" io.vela.client.WinLock || echo Run this file as administrator.
pause
