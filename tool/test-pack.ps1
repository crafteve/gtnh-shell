#Requires -Version 7
<#
.SYNOPSIS
  整合包测试环境一键脚本（test-km.ps1 的升级版）：构建 -> 换 jar -> 起客户端 -> 按日志事件判定 -> 收尾。
.DESCRIPTION
  跑的是真实 GTNH 整合包实例（默认 GTNH_292_packtest，249 个 mod），不经过 Prism，
  直接用 java 命令启动，启动参数固化在 tool/pack-launch.template.psd1。

  客户端用离线身份启动（--username Tester、假令牌、单人世界），1.7.10 单人不需要正版校验，
  所以脚本里不保存任何账号令牌；存档只写在副本实例里，碰不到用户自己的 GTNH_292。

  判定链与 test-km.ps1 对齐：
    L1 端点就绪：日志出现 "MCP read-only endpoint"
    L2 进入世界：日志出现 "Loading dimension 0"（指定 -World 时才算）
    L3 用例全绿：日志出现 "[gt] RESULT n/n" 且 n == n（指定 -Case 时才算）

.PARAMETER Instance
  实例根目录（含 instance.cfg 与 .minecraft 的那层）。默认副本 GTNH_292_packtest。
.PARAMETER World
  自动进入的存档目录名；不传就停在主菜单。建议用 ASCII 名（如 packtest）。
.PARAMETER TimeoutSeconds
  整轮超时，默认 900 秒（整包启动慢，别按 dev 环境估）。
.PARAMETER KeepUp
  判定通过后留进程不杀（调 MCP 时用），默认杀掉。
.PARAMETER SkipBuild
  跳过构建，只换已有 jar 再起（改配置或重跑时用）。
.PARAMETER Case
  跑游戏内断言（ResourceGameTests）。
.PARAMETER SlotProbe
  跑通配槽位探针（SlotAliasProbe，日志搜 [wc]），采 NEI/GT 双层槽位数据。

.EXAMPLE
  .\tool\test-pack.ps1 -Case -World packtest
.EXAMPLE
  .\tool\test-pack.ps1 -SkipBuild -KeepUp
#>
param(
  [string]$Instance = 'D:\Minecraft\[1.7.10]GTNH\minecraft\coretweaks\GTNH_292_packtest',
  [string]$World = '',
  [int]$TimeoutSeconds = 900,
  [switch]$KeepUp,
  [switch]$SkipBuild,
  [switch]$Case,
  [switch]$Probe,
  [switch]$SlotProbe,
  [switch]$NoInject
)

$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-25.0.4.1'
$Root = Split-Path -Parent $PSScriptRoot
$Template = Join-Path $PSScriptRoot 'pack-launch.template.psd1'
$GameDir = Join-Path $Instance '.minecraft'
$ModsDir = Join-Path $GameDir 'mods'
$FmlLog = Join-Path $GameDir 'logs\fml-client-latest.log'
$LogDir = Join-Path $Root '.tmp'
$ScriptLog = Join-Path $LogDir 'pack-test.log'

New-Item -ItemType Directory -Force $LogDir | Out-Null
Set-Location $Root

function Write-Log([string]$message) {
  $line = '[' + (Get-Date -Format 'HH:mm:ss') + '] ' + $message
  Write-Output $line
  Add-Content -LiteralPath $ScriptLog -Value $line -Encoding utf8
}

function Read-Increment([string]$path, [ref]$offset) {
  if (-not (Test-Path -LiteralPath $path)) { return '' }
  $stream = [System.IO.File]::Open($path, 'Open', 'Read', 'ReadWrite')
  try {
    if ($offset.Value -gt $stream.Length) { $offset.Value = 0 }
    [void]$stream.Seek($offset.Value, 'Begin')
    $reader = New-Object System.IO.StreamReader($stream)
    $text = $reader.ReadToEnd()
    $offset.Value = $stream.Length
    $reader.Dispose()
    return $text
  } finally {
    $stream.Dispose()
  }
}

function Stop-Instance([string]$instancePath) {
  $needle = Split-Path -Leaf $instancePath
  $procs = Get-CimInstance Win32_Process -Filter "Name='java.exe' or Name='javaw.exe'" |
    Where-Object { $_.CommandLine -and $_.CommandLine.Contains($needle) }
  foreach ($proc in $procs) {
    Write-Log ('结束残留进程 ' + $proc.ProcessId)
    taskkill /PID $proc.ProcessId /T /F 2>$null | Out-Null
  }
}

Write-Log '0/5 预检'
if (-not (Test-Path -LiteralPath $Instance)) { Write-Log('实例不存在：' + $Instance); exit 2 }
if (-not (Test-Path -LiteralPath (Join-Path $GameDir 'mods'))) { Write-Log '实例缺少 .minecraft/mods'; exit 2 }
if (-not (Test-Path -LiteralPath $Template)) { Write-Log('模板缺失：' + $Template); exit 2 }
$tpl = Import-PowerShellDataFile -LiteralPath $Template
Write-Log ('实例 ' + (Split-Path -Leaf $Instance) + '，classpath ' + $tpl.Classpath.Count + ' 项，主类 ' + $tpl.MainClass)

Stop-Instance $Instance
for ($i = 0; $i -lt 3; $i++) {
  $owner = (Get-NetTCPConnection -LocalPort 29711 -ErrorAction SilentlyContinue | Select-Object -First 1).OwningProcess
  if (-not $owner) { break }
  Write-Log ('端口 29711 被 ' + $owner + ' 占用，结束它')
  Stop-Process -Id $owner -Force -ErrorAction SilentlyContinue
  Start-Sleep -Seconds 5
}

if (-not $SkipBuild) {
  Write-Log '1/5 构建 mcp'
  & (Join-Path $Root 'gradlew.bat') --no-daemon buildMcp --max-workers=1
  if ($LASTEXITCODE -ne 0) { Write-Log '构建失败'; exit 1 }
} else {
  Write-Log '1/5 跳过构建'
}

Write-Log '2/5 换 jar'
if ($NoInject) {
  Get-ChildItem -LiteralPath $ModsDir -Filter 'gtnh_shell_*' -ErrorAction SilentlyContinue | Remove-Item -Force
  Write-Log '2/5 不注入我们的模组（对照实验）'
} else {
# 内核是双端模组，客户端也要装：两个 jar 一起注入。
function Find-BuiltJar([string]$module, [string]$name) {
  Get-ChildItem -LiteralPath (Join-Path $Root ($module + '\build\libs')) -Filter ($name + '-*.jar') |
    Where-Object { $_.Name -notlike '*-dev*' -and $_.Name -notlike '*-sources*' } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1
}

$mcpJar = Find-BuiltJar 'gtnh_shell_mcp' 'gtnh_shell_mcp'
$kernelJar = Find-BuiltJar 'gtnh_shell_kernel' 'gtnh_shell_kernel'
if (-not $mcpJar) { Write-Log '找不到 mcp 构建产物'; exit 1 }
if (-not $kernelJar) { Write-Log '找不到 kernel 构建产物'; exit 1 }
Get-ChildItem -LiteralPath $ModsDir -Filter 'gtnh_shell_*' -ErrorAction SilentlyContinue | Remove-Item -Force
Copy-Item -LiteralPath $mcpJar.FullName -Destination $ModsDir
Copy-Item -LiteralPath $kernelJar.FullName -Destination $ModsDir
Write-Log ('注入 ' + $mcpJar.Name + ' 与 ' + $kernelJar.Name + '，mods 现有 ' + (Get-ChildItem -LiteralPath $ModsDir -Filter '*.jar').Count + ' 个 jar')
}

Write-Log '3/5 起客户端'
# 日志按次新建：删掉上一轮的 fml 日志，避免读到旧的 endpoint 行。
if (Test-Path -LiteralPath $FmlLog) { Remove-Item -LiteralPath $FmlLog -Force -ErrorAction SilentlyContinue }

$instFwd = $Instance.Replace('\', '/')
$classpath = $tpl.Classpath | ForEach-Object { $_ -replace '\{\{INSTANCE\}\}', $instFwd }
$jvmArgs = New-Object System.Collections.Generic.List[string]
$tpl.JvmArgs | ForEach-Object { $jvmArgs.Add($_) }
if ($Case) { $jvmArgs.Add('-Dgtnhshell.gametest=1') }
if ($Probe) { $jvmArgs.Add('-Dgtnhshell.specialProbe=1') }
if ($SlotProbe) { $jvmArgs.Add('-Dgtnhshell.slotProbe=1') }
if ($World) { $jvmArgs.Add(('-Dgtnhshell.testWorld=' + $World)) }

$gameArgs = @(
  '--username', 'Tester',
  '--version', $tpl.Version,
  '--gameDir', $GameDir,
  '--assetsDir', $tpl.AssetsDir,
  '--assetIndex', $tpl.AssetIndex,
  '--uuid', '00000000000000000000000000000001',
  '--accessToken', '0',
  '--userType', 'legacy',
  '--userProperties', '{}',
  '--tweakClass', $tpl.TweakClass
)

$argv = New-Object System.Collections.Generic.List[string]
$jvmArgs | ForEach-Object { $argv.Add($_) }
$argv.Add('-cp')
$argv.Add(($classpath -join ';'))
$argv.Add($tpl.MainClass)
$gameArgs | ForEach-Object { $argv.Add($_) }

$startInfo = [System.Diagnostics.ProcessStartInfo]::new($tpl.Java)
$startInfo.WorkingDirectory = $GameDir
$startInfo.UseShellExecute = $false
$startInfo.CreateNoWindow = $true
$startInfo.RedirectStandardOutput = $true
$startInfo.RedirectStandardError = $true
foreach ($arg in $argv) { $startInfo.ArgumentList.Add($arg) }

$process = [System.Diagnostics.Process]::Start($startInfo)
Write-Log ('客户端 PID ' + $process.Id)

$stdout = $process.StandardOutput.ReadToEndAsync()
$stderr = $process.StandardError.ReadToEndAsync()

Write-Log '4/5 等日志事件'
$offset = 0
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$l1 = $false
$l2 = (-not $World)
$l3 = (-not $Case)
$failed = $false
try {
  while ((Get-Date) -lt $deadline) {
    Start-Sleep -Seconds 5
    if ($process.HasExited) { $failed = $true; break }
    $chunk = Read-Increment $FmlLog ([ref]$offset)
    if (-not $chunk) { continue }
    if (-not $l1 -and ($NoInject -or $chunk -match 'MCP read-only endpoint')) {
      $l1 = $true
      Write-Log '端点就绪 ok'
    }
    if (-not $l2 -and $chunk -match 'Loading dimension 0') {
      $l2 = $true
      Write-Log '进入世界 ok'
    }
    if (-not $l3) {
      $match = [regex]::Match($chunk, '\[gt\] RESULT (\d+)/(\d+)')
      if ($match.Success) {
        $passed = [int]$match.Groups[1].Value
        $total = [int]$match.Groups[2].Value
        $l3 = ($total -gt 0 -and $passed -eq $total)
        Write-Log ('游戏内断言 ' + $passed + '/' + $total + ' ' + $(if ($l3) { 'ok' } else { '有失败' }))
      }
    }
    if ($l1 -and $l2 -and $l3) { break }
  }

  if ($failed) {
    Write-Log '客户端提前退出，看 stderr 与 logs'
    $out = $stdout.Result
    $err = $stderr.Result
    ($err -split "\r?\n" | Select-Object -Last 12) | ForEach-Object { Write-Log ('  ' + $_) }
    exit 2
  }

  Write-Log '5/5 判定'
  if (-not $l1) { Write-Log '端点没就绪，超时'; exit 3 }
  if (-not $l2) { Write-Log '没进世界，超时'; exit 3 }
  if (-not $l3) { Write-Log '游戏内断言有失败'; exit 4 }
  Write-Log '全部通过'
} finally {
  if ($KeepUp) {
    Write-Log ('留服：PID ' + $process.Id + '，日志 ' + $FmlLog)
  } else {
    taskkill /PID $process.Id /T /F 2>$null | Out-Null
    Write-Log '客户端已回收'
  }
}