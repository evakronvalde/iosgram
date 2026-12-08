<#
.SYNOPSIS
  iOSgram Baseline Benchmark Suite for Samsung Galaxy A55 (SM-A556E, Android 16 / One UI 8)
.EXAMPLE
  .\a55_baseline.ps1 -Mode info
  .\a55_baseline.ps1 -Mode startup -Runs 5
  .\a55_baseline.ps1 -Mode soak -Minutes 15
  .\a55_baseline.ps1 -Mode soak -Minutes 10 -AutoScroll
  .\a55_baseline.ps1 -Mode music -Minutes 20
  .\a55_baseline.ps1 -Mode idle-start
  .\a55_baseline.ps1 -Mode idle-end -IdleDir .\iosgram_bench\idle_73909_...
  .\a55_baseline.ps1 -Mode full
.NOTES
  For REAL battery drain (% / mAh), connect via Wireless ADB and UNPLUG the USB cable!
    adb pair IP:PAIR_PORT
    adb connect IP:PORT
#>
param(
  [ValidateSet('info','startup','soak','music','idle-start','idle-end','full')]
  [string]$Mode = 'full',
  [int]$Runs = 5,
  [int]$Minutes = 15,
  [switch]$AutoScroll,
  [string]$IdleDir = '',
  [string]$AdbPath = 'adb',
  [string]$OutRoot = '.\iosgram_bench'
)

$ErrorActionPreference = 'Stop'
$Pkg = 'org.telegram.messenger.iosui'
$Act = 'org.telegram.messenger.iosui/org.telegram.ui.LaunchActivity'
$Ts  = (Get-Date).ToString('yyyyMMdd_HHmmss')

function Invoke-Adb {
  param([string[]]$CmdArgs)
  & $AdbPath @CmdArgs 2>$null
}

function Assert-Device {
  $state = (Invoke-Adb @('get-state') | Out-String).Trim()
  if ($state -ne 'device') {
    throw "No authorized ADB device (state='$state'). Run '$AdbPath devices' and accept USB debugging on Galaxy A55."
  }
}

function Get-VerCode {
  $m = (Invoke-Adb @('shell','dumpsys','package',$Pkg) | Select-String 'versionCode=(\d+)' | Select-Object -First 1)
  if ($m) { return $m.Matches[0].Groups[1].Value }
  return 'unknown'
}

function Get-AppUid {
  $m = (Invoke-Adb @('shell','dumpsys','package',$Pkg) | Select-String '(?:userId|appId)=(\d+)' | Select-Object -First 1)
  if ($m) { return $m.Matches[0].Groups[1].Value }
  return ''
}

function Get-AppPid {
  return (Invoke-Adb @('shell','pidof','-s',$Pkg) | Out-String).Trim()
}

function Get-BatteryInfo {
  $raw = Invoke-Adb @('shell','dumpsys','battery')
  $lvl = (($raw | Select-String '^\s*level:\s*(\d+)') | Select-Object -First 1)
  $tmp = (($raw | Select-String '^\s*temperature:\s*(\d+)') | Select-Object -First 1)
  $usb = (($raw | Select-String '^\s*USB powered:\s*(\w+)') | Select-Object -First 1)
  return @{
    Level = if ($lvl) { [int]$lvl.Matches[0].Groups[1].Value } else { 0 }
    TempC = if ($tmp) { [math]::Round([int]$tmp.Matches[0].Groups[1].Value / 10.0, 1) } else { 0.0 }
    Usb   = if ($usb) { $usb.Matches[0].Groups[1].Value } else { 'unknown' }
  }
}

function Get-ThermalStatus {
  $m = (Invoke-Adb @('shell','dumpsys','thermalservice') | Select-String 'Thermal Status:\s*(.+)$' | Select-Object -First 1)
  if ($m) { return $m.Matches[0].Groups[1].Value.Trim() }
  return 'N/A'
}

function Get-UidNetBytes {
  param([string]$Uid)
  if (-not $Uid) { return @{ Rx = 0L; Tx = 0L } }
  $lines = Invoke-Adb @('shell','dumpsys','netstats','detail')
  $inUid = $false
  [long]$rx = 0; [long]$tx = 0
  foreach ($l in $lines) {
    if ($l -match "uid=$Uid\b") { $inUid = $true; continue }
    if ($l -match 'ident=\[') { $inUid = $false }
    if ($inUid -and $l -match 'rb=(\d+).*tb=(\d+)') {
      $rx += [long]$Matches[1]
      $tx += [long]$Matches[2]
    }
  }
  return @{ Rx = $rx; Tx = $tx }
}

function Parse-MemInfo {
  param([string]$Text)
  function Grab($pat) {
    if ($Text -match $pat) { return [int]$Matches[1] }
    return 0
  }
  return @{
    Pss      = Grab 'TOTAL PSS:\s*(\d+)'
    Rss      = Grab 'TOTAL RSS:\s*(\d+)'
    Java     = Grab 'Java Heap:\s*(\d+)'
    Native   = Grab 'Native Heap:\s*(\d+)'
    Code     = Grab 'Code:\s*(\d+)'
    Graphics = Grab 'Graphics:\s*(\d+)'
    SwapPss  = Grab 'TOTAL SWAP PSS:\s*(\d+)'
    Views    = Grab 'Views:\s*(\d+)'
    ViewRoot = Grab 'ViewRootImpl:\s*(\d+)'
    Acts     = Grab 'Activities:\s*(\d+)'
    WebViews = Grab 'WebViews:\s*(\d+)'
  }
}

function Save-DeviceInfo {
  param([string]$Dir)
  New-Item -ItemType Directory -Force -Path $Dir | Out-Null
  $bat = Get-BatteryInfo
  $info = @(
    "=== Timestamp ==="
    (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')
    "=== Device ==="
    "model: $((Invoke-Adb @('shell','getprop','ro.product.model') | Out-String).Trim())"
    "soc: $((Invoke-Adb @('shell','getprop','ro.hardware') | Out-String).Trim()) / $((Invoke-Adb @('shell','getprop','ro.board.platform') | Out-String).Trim())"
    "abi: $((Invoke-Adb @('shell','getprop','ro.product.cpu.abi') | Out-String).Trim())"
    "android: $((Invoke-Adb @('shell','getprop','ro.build.version.release') | Out-String).Trim()) (SDK $((Invoke-Adb @('shell','getprop','ro.build.version.sdk') | Out-String).Trim()))"
    "one_ui: $((Invoke-Adb @('shell','getprop','ro.build.version.oneui') | Out-String).Trim())"
    "build: $((Invoke-Adb @('shell','getprop','ro.build.display.id') | Out-String).Trim())"
    "display: $((Invoke-Adb @('shell','wm','size') | Out-String).Trim()) | $((Invoke-Adb @('shell','wm','density') | Out-String).Trim())"
    "battery_start: $($bat.Level)% | $($bat.TempC)C | usb_powered=$($bat.Usb)"
    "thermal_start: $(Get-ThermalStatus)"
    "=== Package ==="
    (Invoke-Adb @('shell','dumpsys','package',$Pkg) | Select-String 'versionCode=|versionName=|userId=|targetSdk=|firstInstallTime=|lastUpdateTime=' | Select-Object -First 12 | ForEach-Object { $_.Line.Trim() })
  )
  $path = Join-Path $Dir 'device_info.txt'
  $info | Out-File -Encoding utf8 $path
  Write-Host "[OK] Saved $path"
}

function Run-Startup {
  param([string]$Dir, [int]$Count)
  $csv = Join-Path $Dir 'startup.csv'
  'mode,run,wait_time_ms,total_time_ms,launch_state' | Out-File -Encoding utf8 $csv
  $coldTotals = @(); $warmTotals = @()

  Write-Host ">>> Running $Count COLD starts (do not touch phone)..."
  for ($i = 1; $i -le $Count; $i++) {
    Invoke-Adb @('shell','am','force-stop',$Pkg) | Out-Null
    Start-Sleep -Seconds 3
    $out = (Invoke-Adb @('shell','am','start','-W','-n',$Act) | Out-String)
    $w = if ($out -match 'WaitTime:\s*(\d+)') { [int]$Matches[1] } else { 0 }
    $t = if ($out -match 'TotalTime:\s*(\d+)') { [int]$Matches[1] } else { 0 }
    $s = if ($out -match 'LaunchState:\s*(\S+)') { $Matches[1] } else { 'UNKNOWN' }
    $coldTotals += $t
    $row = "cold,$i,$w,$t,$s"
    $row | Add-Content -Encoding utf8 $csv
    Write-Host "  $row"
    Start-Sleep -Seconds 2
  }

  Write-Host ">>> Running $Count WARM starts..."
  for ($i = 1; $i -le $Count; $i++) {
    Invoke-Adb @('shell','input','keyevent','3') | Out-Null
    Start-Sleep -Seconds 2
    $out = (Invoke-Adb @('shell','am','start','-W','-n',$Act) | Out-String)
    $w = if ($out -match 'WaitTime:\s*(\d+)') { [int]$Matches[1] } else { 0 }
    $t = if ($out -match 'TotalTime:\s*(\d+)') { [int]$Matches[1] } else { 0 }
    $s = if ($out -match 'LaunchState:\s*(\S+)') { $Matches[1] } else { 'UNKNOWN' }
    $warmTotals += $t
    $row = "warm,$i,$w,$t,$s"
    $row | Add-Content -Encoding utf8 $csv
    Write-Host "  $row"
    Start-Sleep -Seconds 1
  }

  $cAvg = [math]::Round(($coldTotals | Measure-Object -Average).Average, 1)
  $wAvg = [math]::Round(($warmTotals | Measure-Object -Average).Average, 1)
  $sum = @("Cold TotalTime avg: $cAvg ms (n=$Count)", "Warm TotalTime avg: $wAvg ms (n=$Count)")
  $sum | Out-File -Encoding utf8 (Join-Path $Dir 'startup_summary.txt')
  $sum | ForEach-Object { Write-Host $_ }
}

function Run-Soak {
  param([string]$Dir, [int]$DurMin, [bool]$Auto)
  $uid = Get-AppUid
  Write-Host ">>> Starting ${DurMin}-minute SOAK (AutoScroll=$Auto, uid=$uid)"
  Invoke-Adb @('shell','dumpsys','batterystats','--reset') | Out-Null
  Invoke-Adb @('shell','dumpsys','gfxinfo',$Pkg,'reset') | Out-Null
  Invoke-Adb @('logcat','-c') | Out-Null

  $bat0 = Get-BatteryInfo
  $net0 = Get-UidNetBytes -Uid $uid
  $csv  = Join-Path $Dir 'soak_samples.csv'
  'minute,utc,pid,cpu_pct,threads,bat_pct,bat_temp_c,thermal,pss_kb,rss_kb,java_kb,native_kb,code_kb,graphics_kb,swap_pss_kb,views,viewroots,activities,webviews,net_rx_kb_delta,net_tx_kb_delta' | Out-File -Encoding utf8 $csv

  $pssList = @()
  for ($m = 0; $m -le $DurMin; $m++) {
    $utc = (Get-Date).ToUniversalTime().ToString('HH:mm:ss')
    $appPid = Get-AppPid
    $cpu = '0'; $thr = '0'
    if ($appPid) {
      $topLine = (Invoke-Adb @('shell','top','-b','-n','1','-p',$appPid) | Select-String "^\s*$appPid\b" | Select-Object -First 1)
      if ($topLine) {
        $parts = ($topLine.Line.Trim() -split '\s+')
        if ($parts.Length -ge 9) { $cpu = $parts[8] }
      }
      $stLine = (Invoke-Adb @('shell',"grep -s '^Threads:' /proc/$appPid/status") | Out-String).Trim()
      if ($stLine -match '(\d+)') { $thr = $Matches[1] }
      $memTxt = (Invoke-Adb @('shell','dumpsys','meminfo',$Pkg) | Out-String)
      $mem = Parse-MemInfo -Text $memTxt
    } else {
      $mem = @{ Pss=0; Rss=0; Java=0; Native=0; Code=0; Graphics=0; SwapPss=0; Views=0; ViewRoot=0; Acts=0; WebViews=0 }
    }
    $bat = Get-BatteryInfo
    $thm = Get-ThermalStatus
    $net = Get-UidNetBytes -Uid $uid
    $drx = [math]::Floor(($net.Rx - $net0.Rx) / 1024)
    $dtx = [math]::Floor(($net.Tx - $net0.Tx) / 1024)
    $pssList += $mem.Pss

    "$m,$utc,$appPid,$cpu,$thr,$($bat.Level),$($bat.TempC),$thm,$($mem.Pss),$($mem.Rss),$($mem.Java),$($mem.Native),$($mem.Code),$($mem.Graphics),$($mem.SwapPss),$($mem.Views),$($mem.ViewRoot),$($mem.Acts),$($mem.WebViews),$drx,$dtx" | Add-Content -Encoding utf8 $csv
    Write-Host ("[{0,2}/{1} min] PID={2} CPU={3}% THR={4} BAT={5}% TEMP={6}C PSS={7}KB NET=+{8}/-{9}KB" -f $m,$DurMin,$appPid,$cpu,$thr,$bat.Level,$bat.TempC,$mem.Pss,$drx,$dtx)

    if ($m -lt $DurMin) {
      if ($Auto) {
        for ($k = 0; $k -lt 10; $k++) { Invoke-Adb @('shell','input','swipe','540','1650','540','650','220') | Out-Null; Start-Sleep -Seconds 2 }
        for ($k = 0; $k -lt 10; $k++) { Invoke-Adb @('shell','input','swipe','540','650','540','1650','220') | Out-Null; Start-Sleep -Seconds 2 }
        Start-Sleep -Seconds 20
      } else {
        Start-Sleep -Seconds 60
      }
    }
  }

  Invoke-Adb @('shell','dumpsys','gfxinfo',$Pkg) | Out-File -Encoding utf8 (Join-Path $Dir 'gfxinfo_full.txt')
  Invoke-Adb @('shell','dumpsys','meminfo',$Pkg) | Out-File -Encoding utf8 (Join-Path $Dir 'meminfo_before_trim.txt')
  Invoke-Adb @('shell','input','keyevent','3') | Out-Null
  Start-Sleep -Seconds 3
  Invoke-Adb @('shell','am','send-trim-memory',$Pkg,'RUNNING_LOW') | Out-Null
  Start-Sleep -Seconds 5
  Invoke-Adb @('shell','dumpsys','meminfo',$Pkg) | Out-File -Encoding utf8 (Join-Path $Dir 'meminfo_after_running_low.txt')
  Invoke-Adb @('shell','am','send-trim-memory',$Pkg,'COMPLETE') | Out-Null
  Start-Sleep -Seconds 5
  Invoke-Adb @('shell','dumpsys','meminfo',$Pkg) | Out-File -Encoding utf8 (Join-Path $Dir 'meminfo_after_complete.txt')
  Invoke-Adb @('shell','dumpsys','batterystats',$Pkg) | Out-File -Encoding utf8 (Join-Path $Dir 'batterystats_soak.txt')
  Invoke-Adb @('shell','dumpsys','activity','exit-info',$Pkg) | Out-File -Encoding utf8 (Join-Path $Dir 'exit_info.txt')
  (Invoke-Adb @('logcat','-d','-v','time','*:E') | Select-String -Pattern 'telegram|iosgram|AndroidRuntime|FATAL|ExoPlayer|Media3|wsproxy|vosk|ForegroundService') | Out-File -Encoding utf8 (Join-Path $Dir 'logcat_errors.txt')

  $bat1 = Get-BatteryInfo
  $gfxHits = Get-Content (Join-Path $Dir 'gfxinfo_full.txt') | Select-String 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Missed Vsync|Slow UI thread|Slow bitmap|Slow issue draw' | Select-Object -First 16 | ForEach-Object { $_.Line.Trim() }
  $stats = $pssList | Measure-Object -Minimum -Maximum -Average
  $summary = @(
    "# iOSgram Soak Summary ($((Get-Date).ToUniversalTime().ToString('yyyy-MM-dd HH:mm UTC')))"
    "- versionCode: $(Get-VerCode)"
    "- duration_min: $DurMin (AutoScroll=$Auto)"
    "- usb_powered: $($bat1.Usb)"
    "- battery: $($bat0.Level)% -> $($bat1.Level)% (delta $($bat1.Level - $bat0.Level)%)"
    "- temp: $($bat0.TempC)C -> $($bat1.TempC)C"
    "- PSS KB: min=$($stats.Minimum) | max=$($stats.Maximum) | avg=$([math]::Round($stats.Average,0))"
    "- before trim:    $((Get-Content (Join-Path $Dir 'meminfo_before_trim.txt') | Select-String 'TOTAL PSS:' | Select-Object -First 1))"
    "- after RUN_LOW:  $((Get-Content (Join-Path $Dir 'meminfo_after_running_low.txt') | Select-String 'TOTAL PSS:' | Select-Object -First 1))"
    "- after COMPLETE: $((Get-Content (Join-Path $Dir 'meminfo_after_complete.txt') | Select-String 'TOTAL PSS:' | Select-Object -First 1))"
    ""
    "## Frame Timing (gfxinfo)"
  ) + $gfxHits
  $sumPath = Join-Path $Dir 'summary.md'
  $summary | Out-File -Encoding utf8 $sumPath
  Write-Host "`n[OK] Saved summary to $sumPath"
  $summary | ForEach-Object { Write-Host $_ }
}

Assert-Device
$ver = Get-VerCode

switch ($Mode) {
  'info' {
    $d = Join-Path $OutRoot "info_${ver}_$Ts"
    Save-DeviceInfo -Dir $d
    Get-Content (Join-Path $d 'device_info.txt')
  }
  'startup' {
    $d = Join-Path $OutRoot "startup_${ver}_$Ts"
    Save-DeviceInfo -Dir $d
    Run-Startup -Dir $d -Count $Runs
  }
  'soak' {
    $d = Join-Path $OutRoot "soak_${ver}_$Ts"
    Save-DeviceInfo -Dir $d
    Run-Soak -Dir $d -DurMin $Minutes -Auto $AutoScroll.IsPresent
  }
  'music' {
    $d = Join-Path $OutRoot "music_${ver}_$Ts"
    Save-DeviceInfo -Dir $d
    Write-Host ">>> Start music playback (progressive + HLS), make 5 fast skips, then lock screen."
    Run-Soak -Dir $d -DurMin $Minutes -Auto $false
  }
  'idle-start' {
    $d = Join-Path $OutRoot "idle_${ver}_$Ts"
    Save-DeviceInfo -Dir $d
    Invoke-Adb @('shell','dumpsys','batterystats','--reset') | Out-Null
    Invoke-Adb @('shell','dumpsys','batterystats','--enable','full-wake-history') | Out-Null
    $uid = Get-AppUid
    $bat = Get-BatteryInfo
    $net = Get-UidNetBytes -Uid $uid
    @{
      startUtc = (Get-Date).ToUniversalTime().ToString('o')
      startBat = $bat.Level
      uid      = $uid
      rx0      = $net.Rx
      tx0      = $net.Tx
    } | ConvertTo-Json | Out-File -Encoding utf8 (Join-Path $d 'idle_state.json')
    Invoke-Adb @('shell','input','keyevent','3') | Out-Null
    Write-Host "[OK] Idle armed in $d. UNPLUG USB, turn screen OFF for 2-8 hours, then run:"
    Write-Host "  .\a55_baseline.ps1 -Mode idle-end -IdleDir `"$d`""
  }
  'idle-end' {
    if (-not $IdleDir) { throw 'Specify -IdleDir <path>' }
    $st = Get-Content (Join-Path $IdleDir 'idle_state.json') | ConvertFrom-Json
    $durMin = [math]::Round(((Get-Date).ToUniversalTime() - [datetime]::Parse($st.startUtc).ToUniversalTime()).TotalMinutes, 1)
    $bat = Get-BatteryInfo
    $net = Get-UidNetBytes -Uid $st.uid
    Invoke-Adb @('shell','dumpsys','batterystats','--charged',$Pkg) | Out-File -Encoding utf8 (Join-Path $IdleDir 'batterystats_idle.txt')
    Invoke-Adb @('shell','dumpsys','procstats','--hours','8',$Pkg) | Out-File -Encoding utf8 (Join-Path $IdleDir 'procstats_idle.txt')
    Invoke-Adb @('shell','dumpsys','activity','exit-info',$Pkg) | Out-File -Encoding utf8 (Join-Path $IdleDir 'exit_info_idle.txt')
    (Invoke-Adb @('shell','dumpsys','alarm') | Select-String -Pattern $Pkg -Context 0,1) | Out-File -Encoding utf8 (Join-Path $IdleDir 'alarms_idle.txt')
    $rate = if ($durMin -gt 0) { [math]::Round(($st.startBat - $bat.Level) / ($durMin / 60.0), 2) } else { 0 }
    $sum = @(
      "# iOSgram Idle Summary"
      "- duration_min: $durMin"
      "- battery: $($st.startBat)% -> $($bat.Level)% ($rate %/hour)"
      "- net delta: RX +$([math]::Floor(($net.Rx - $st.rx0)/1024)) KB | TX +$([math]::Floor(($net.Tx - $st.tx0)/1024)) KB"
    )
    $sum | Out-File -Encoding utf8 (Join-Path $IdleDir 'idle_summary.md')
    $sum | ForEach-Object { Write-Host $_ }
  }
  'full' {
    $d = Join-Path $OutRoot "baseline_${ver}_$Ts"
    Save-DeviceInfo -Dir $d
    Run-Startup -Dir $d -Count $Runs
    Run-Soak -Dir $d -DurMin $Minutes -Auto $AutoScroll.IsPresent
  }
}
