@echo off
chcp 65001 >nul
title 云舒艺境 - 一键启动

echo ==========================================
echo   云舒艺境 · 本地一键启动脚本
echo ==========================================
echo.

echo [1/3] 检查基础服务端口 (MySQL:3306 / Redis:6379 / MinIO:9000)...
powershell -NoProfile -Command ^
  "$ports = @{ 'MySQL'=3306; 'Redis'=6379; 'MinIO'=9000 }; " ^
  "foreach ($k in $ports.Keys) { " ^
  "  $ok = Test-NetConnection -ComputerName 127.0.0.1 -Port $ports[$k] -InformationLevel Quiet -WarningAction SilentlyContinue; " ^
  "  if ($ok) { Write-Host ('  [OK] ' + $k + ' (' + $ports[$k] + ') 已运行') -ForegroundColor Green } " ^
  "  else { Write-Host ('  [!] ' + $k + ' (' + $ports[$k] + ') 未检测到监听，请确认已启动') -ForegroundColor Yellow } " ^
  "}"
echo.

powershell -NoProfile -Command "if (-not (Test-NetConnection -ComputerName 127.0.0.1 -Port 9000 -InformationLevel Quiet -WarningAction SilentlyContinue)) { exit 1 }"
if errorlevel 1 (
  echo [*] 正在启动 MinIO 服务...
  start "MinIO Server" cmd /k "cd /d D:\java\minio\bin && start-minio.bat"
  timeout /t 2 /nobreak >nul
)

echo [2/3] 启动后端服务 (Spring Boot :8080)...
if "%EMP_JWT_SECRET%"=="" set "EMP_JWT_SECRET=yunshu-academy-dev-jwt-secret-key-please-change-in-prod-32bytes"
start "EMP-Backend (8080)" cmd /k "cd /d %~dp0emp-server && mvn spring-boot:run"

echo [3/3] 启动前端服务 (Vite :3000)...
start "EMP-Frontend (3000)" cmd /k "cd /d %~dp0 && npm run dev"

echo.
echo 前后端已在新窗口启动！
echo   - 前端地址: http://localhost:3000
echo   - 后端地址: http://localhost:8080/api
echo.
timeout /t 3 /nobreak >nul
start http://localhost:3000