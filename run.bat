@echo off
rem Starts the RuneLite dev client with Tidy Tabs loaded. Double-click it or run "run.bat" from a terminal.
rem Close the RuneLite window before running it again: a running client keeps the build files locked.
cd /d "%~dp0"
call gradlew.bat run
if errorlevel 1 pause
