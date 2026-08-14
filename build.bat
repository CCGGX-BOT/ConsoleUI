@echo off
chcp 65001 >nul
cd /d "%~dp0"
where mvn >nul 2>nul
if errorlevel 1 (
  echo [错误] 未找到 Maven, 请先安装: https://maven.apache.org/
  pause
  exit /b 1
)
echo [1/2] 正在构建...
call mvn -B package
if errorlevel 1 (
  echo [错误] 构建失败, 请检查上方错误信息
  pause
  exit /b 1
)
echo.
echo [2/2] 构建成功!
echo       插件文件: target\ConsoleUI-1.0.0.jar
echo       将它放入服务器 plugins 文件夹后重启服务器即可
pause
