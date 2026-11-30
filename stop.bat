@echo off
chcp 65001 >nul
title 云舒艺境 - 一键停止

echo ==========================================
echo   云舒艺境 · 本地一键停止脚本
echo ==========================================
echo.

echo [1/1] 正在安全停止前端 (3000)、后端 (8080)、MinIO (9000)...
powershell -NoProfile -Command ^
  "$allow = @('node', 'java', 'minio'); " ^
  "$ports = @(3000, 8080, 9000); " ^
  "foreach ($port in $ports) { " ^
  "  $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue; " ^
  "  foreach ($c in $conns) { " ^
  "    $proc = Get-Process -Id $c.OwningProcess -ErrorAction SilentlyContinue; " ^
  "    if ($proc -and ($allow -contains $proc.ProcessName.ToLower())) { " ^
  "      Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue; " ^
  "      Write-Host ('  [OK] 已停止 ' + $proc.ProcessName + ' (端口 ' + $port + ', PID ' + $proc.Id + ')') -ForegroundColor Green; " ^
  "    } " ^
  "  } " ^
  "}"

echo.
echo 所有服务已安全停止！
pause