#Requires -Version 7
<#
.SYNOPSIS
  KM 世界联调一键脚本：构建 -> 合笼 -> 起服 -> 自动进 TEST 世界 -> 按日志事件判定 -> 收尾杀服。
  在仓库根执行：.\tool\test-km.ps1
  退出码：0 全绿；1 构建挂；2 起服挂；3 进世界超时。
  加 -KeepUp 则验证通过后留服不杀（调 MCP 时用），默认杀服。
  加 -Probe 则透传 -PtestProbe=1 跑配方查询实验（RecipeQueryProbe，结果见 docs/草稿纸/01-...）。
#>
param(
  [string]$World = 'TEST-legacy',
  [int]$TimeoutSeconds = 600,
  [switch]$KeepUp,
  [switch]$Probe,
  [switch]$Case,
  [switch]$Catalyst
)
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.4.1'
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

Write-Output '[km] 0/4 清理残留服'
for ($i = 0; $i -lt 3; $i++) {
  $owner = (Get-NetTCPConnection -LocalPort 29711 -ErrorAction SilentlyContinue | Select-Object -First 1).OwningProcess
  if (-not $owner) { break }
  Stop-Process -Id $owner -Force -ErrorAction SilentlyContinue
  Start-Sleep -Seconds 5
}
Write-Output '[km] 1/4 构建双模组'
& "$Root\gradlew.bat" --no-daemon buildKernel buildMcp --max-workers=1
if ($LASTEXITCODE -ne 0) { Write-Output '[km] 构建失败'; exit 1 }

Write-Output '[km] 2/4 合笼 kernel 到 mcp 运行目录'
$ModsDir = Join-Path $Root 'gtnh_shell_mcp/run/client/mods'
New-Item -ItemType Directory -Force $ModsDir | Out-Null
$KernelJar = Get-ChildItem (Join-Path $Root 'gtnh_shell_kernel/build/libs/*-dev.jar') | Select-Object -First 1
Copy-Item -Force $KernelJar.FullName $ModsDir
Write-Output ('[km] 合笼：' + $KernelJar.Name)

Write-Output '[km] 3/4 后台起服'
$LogDir = Join-Path $Root 'gtnh_shell_mcp/run/client/logs'
New-Item -ItemType Directory -Force $LogDir | Out-Null
$Log = Join-Path $LogDir 'km-test.log'
if (Test-Path $Log) { Remove-Item -Force $Log }
$InitScript = Join-Path $Root 'tool/local-jdk17.init.gradle'
$Args = '--no-daemon --no-configuration-cache -I "' + $InitScript + '" -p gtnh_shell_mcp runClient17 -x :setupHotswapAgent17 "-PtestWorld=' + $World + '"'
if ($Probe) { $Args += ' -PtestProbe=1' }
if ($Case) { $Args += ' -PtestCase=1' }
if ($Catalyst) { $Args += ' -PtestCatalyst=1' }
$Proc = Start-Process -FilePath "$Root\gradlew.bat" -ArgumentList $Args -RedirectStandardOutput $Log -WindowStyle Hidden -PassThru
Write-Output ('[km] 服进程：' + $Proc.Id)

$booted = $false
$entered = $false
$failed = $false
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
try {
  while ((Get-Date) -lt $deadline) {
    if (Test-Path $Log) {
      $t = Get-Content $Log -Raw -ErrorAction SilentlyContinue
      if ($t -match 'BUILD FAILED|Cannot find a Java installation') { $failed = $true; break }
      if (-not $booted -and $t -match 'successfully loaded') { $booted = $true; Write-Output '[km] 起服 ok' }
      if ($t -match 'Loading dimension 0') { $entered = $true; break }
    }
    Start-Sleep -Seconds 10
  }
  if ($failed) { Write-Output '[km] 起服失败，看日志'; exit 2 }
  if (-not $entered) { Write-Output '[km] 进世界超时'; exit 3 }
  Write-Output '[km] 4/4 进世界 ok，查双 mod'
  $t = Get-Content $Log -Raw
  $hasKernel = $t -match 'gtnh_shell_kernel'
  $hasMcp = $t -match 'gtnh_shell_mcp'
  if (-not ($hasKernel -and $hasMcp)) { Write-Output '[km] 缺 mod，失败'; exit 3 }
  Write-Output '[km] 双 mod 都在，等 10 秒看服稳不稳'
  Start-Sleep -Seconds 10
  $alive = Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*lwjgl*' -or $_.CommandLine -like '*GradleStart*' }
  if ($alive) { Write-Output '[km] 彻底 ok，服已稳定'; exit 0 }
  Write-Output '[km] 服没挺住，失败'; exit 3
} finally {
  if ($KeepUp) {
    Write-Output ('[km] 留服：进程 ' + $Proc.Id + '，窗口不用关，日志 ' + $Log)
  } else {
    taskkill /PID $Proc.Id /T /F 2>$null | Out-Null
    Write-Output '[km] 服已回收'
  }
}
