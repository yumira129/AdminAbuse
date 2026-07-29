@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo ============================================
echo   Сборка плагина AdminAbuse
echo ============================================
call mvn clean package
if errorlevel 1 (
  echo.
  echo [ОШИБКА] Сборка не удалась. Читай текст выше.
  pause
  exit /b 1
)
echo.
echo [ГОТОВО] Файл лежит тут: %~dp0target\AdminAbuse.jar
echo Кидай его в папку plugins/ на сервере.
pause
