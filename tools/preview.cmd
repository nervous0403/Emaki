@echo off
rem Windows wrapper for preview.sh: let PowerShell / cmd run preview without typing a shell path.
rem Usage: .\tools\preview   or   .\tools\preview.cmd [gradle args]
setlocal EnableExtensions
set "GITROOT="

if exist "%ProgramFiles%\Git\usr\bin\sh.exe" set "GITROOT=%ProgramFiles%\Git"
if not defined GITROOT if exist "%ProgramFiles(x86)%\Git\usr\bin\sh.exe" set "GITROOT=%ProgramFiles(x86)%\Git"
if not defined GITROOT if exist "%LOCALAPPDATA%\Programs\Git\usr\bin\sh.exe" set "GITROOT=%LOCALAPPDATA%\Programs\Git"

if not defined GITROOT (
  for /f "delims=" %%G in ('where git 2^>nul') do (
    if not defined GITROOT if exist "%%~dpG..\usr\bin\sh.exe" set "GITROOT=%%~dpG.."
  )
)

if not defined GITROOT (
  echo Git Bash not found. Install Git for Windows or run tools/preview.sh inside Git Bash.
  exit /b 1
)

rem MSYS tools (dirname, sed, awk, ...) live in usr\bin and are not in Windows PATH by default.
set "PATH=%GITROOT%\usr\bin;%GITROOT%\mingw64\bin;%PATH%"

"%GITROOT%\usr\bin\sh.exe" "%~dp0preview.sh" %*
exit /b %ERRORLEVEL%
