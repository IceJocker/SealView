@echo off
cd /d "%~dp0"
start "" ".venv\Scripts\pythonw.exe" reader.py "%~1"
