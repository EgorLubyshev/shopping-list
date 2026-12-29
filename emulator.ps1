# Запуск эмулятора Android (внутри папки проекта).
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File emulator.ps1
#   powershell -NoProfile -ExecutionPolicy Bypass -File emulator.ps1 -Wait   # дождаться загрузки
#   powershell -NoProfile -ExecutionPolicy Bypass -File emulator.ps1 -Stop  # закрыть
#
# Эмулятор открывается отдельным окном на рабочем столе.
# AVD и образ системы лежат внутри проекта: android\avd и android\sdk\system-images.

param(
    [string]$Avd = 'shopping-api34',
    [switch]$Wait,
    [switch]$Stop
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
. (Join-Path $PSScriptRoot 'android\emu-env.ps1')

if ($Stop) {
    $serial = Get-EmulatorSerial
    if ($serial) {
        Invoke-Adb -s $serial emu kill | Out-Null
        Write-Host "эмулятор $serial останавливается"
    }
    Invoke-Adb kill-server | Out-Null
    Write-Host 'эмулятор остановлен'
    exit 0
}

if (-not (Test-Path -LiteralPath $EmuEmulator)) {
    throw "не найден эмулятор: $EmuEmulator"
}

# --- 1. AVD: создать, если нет ---
$avdDir = Join-Path $EmuAvdHome "$Avd.avd"
if (-not (Test-Path -LiteralPath $avdDir)) {
    Write-Host "создаю AVD $Avd ..."
    # avdmanager ждёт ответа "no" на вопрос про свой профиль железа.
    # $OutputEncoding = ASCII - иначе в ответ уходит BOM и avdmanager его не понимает.
    $OutputEncoding = New-Object System.Text.ASCIIEncoding
    'no' | & $EmuAvdMgr create avd -n $Avd -k (Get-EmulatorPackage) --force 2>&1 | Out-String | Write-Host
    if (-not (Test-Path -LiteralPath $avdDir)) { throw "avdmanager не создал AVD $Avd" }
}

# --- 2. Параметры AVD: 2 ГБ RAM, программный GPU, экран 1080x2280 ---
$cfg = Join-Path $avdDir 'config.ini'
$text = [System.IO.File]::ReadAllText($cfg)
$text = $text -replace '(?m)^hw\.ramSize=.*$', 'hw.ramSize=2048'
$text = $text -replace '(?m)^hw\.gpu\.mode=.*$', 'hw.gpu.mode=swiftshader_indirect'
$text = $text -replace '(?m)^hw\.gpu\.enabled=.*$', 'hw.gpu.enabled=yes'
$text = $text -replace '(?m)^hw\.lcd\.width=.*$', 'hw.lcd.width=1080'
$text = $text -replace '(?m)^hw\.lcd\.height=.*$', 'hw.lcd.height=2280'
$text = $text -replace '(?m)^hw\.lcd\.density=.*$', 'hw.lcd.density=440'
$text = $text -replace '(?m)^hw\.keyboard=.*$', 'hw.keyboard=yes'
$text = $text -replace '(?m)^hw\.mainKeys=.*$', 'hw.mainKeys=no'
[System.IO.File]::WriteAllText($cfg, $text, (New-Object System.Text.UTF8Encoding($false)))

# --- 3. Запуск окна эмулятора ---
$serial = Get-EmulatorSerial
if (-not $serial) {
    Write-Host 'запускаю эмулятор (окно откроется отдельно)...'
    $logDir = Join-Path $PSScriptRoot 'android'
    $outLog = Join-Path $logDir 'emulator.out.log'
    $errLog = Join-Path $logDir 'emulator.err.log'
    # stdin - тоже в файл, чтобы эмулятор не держал консоль родителя открытой.
    $inLog = Join-Path $logDir 'emulator.in'
    if (-not (Test-Path -LiteralPath $inLog)) { New-Item -ItemType File -Path $inLog | Out-Null }
    Start-Process -FilePath $EmuEmulator -WorkingDirectory (Split-Path $EmuEmulator) -ArgumentList @(
        '-avd', $Avd,
        '-memory', '2048',
        '-cores', '4',
        '-gpu', 'swiftshader_indirect',
        '-no-audio',
        '-no-boot-anim',
        '-no-snapshot-save'
    ) -RedirectStandardInput $inLog -RedirectStandardOutput $outLog -RedirectStandardError $errLog | Out-Null
    Write-Host "лог эмулятора: $outLog / $errLog"
} else {
    Write-Host "эмулятор уже запущен: $serial"
}

# --- 4. Ожидание загрузки ---
if ($Wait) {
    Write-Host 'жду загрузку Android (первый старт долгий)...'
    $deadline = (Get-Date).AddMinutes(10)
    $serial = $null
    while ((Get-Date) -lt $deadline) {
        $serial = Get-EmulatorSerial
        if ($serial) {
            $r = Invoke-Adb -s $serial shell getprop sys.boot_completed
            $boot = (($r.Out | ForEach-Object { $_.Trim() }) -join '').Trim()
            if ($boot -eq '1') {
                Write-Host "готов: $serial"
                exit 0
            }
        }
        Start-Sleep -Seconds 3
    }
    throw 'эмулятор не загрузился за 10 минут'
}
