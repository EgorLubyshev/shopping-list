# Правка кода -> пересборка -> результат на экране компьютера (без телефона).
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File run.ps1
#
# Что делает:
#   1) поднимает эмулятор Android (если ещё не запущен) и ждёт загрузки;
#   2) пересобирает apk через build.ps1 (иконки, JVM-тест хранилища, aapt2, javac, d8, zipalign, apksigner);
#   3) ставит свежий apk в эмулятор через adb install -r;
#   4) перезапускает приложение.
#
# Ключи:
#   -SkipBuild   не пересобирать (только поставить и запустить)
#   -Avd <имя>   другой AVD (по умолчанию shopping-api34)

param(
    [switch]$SkipBuild,
    [string]$Avd = 'shopping-api34'
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
. (Join-Path $PSScriptRoot 'android\emu-env.ps1')

# --- 1. Эмулятор ---
if (-not (Get-EmulatorSerial)) {
    Write-Host '=== 1. Запуск эмулятора ==='
    & (Join-Path $PSScriptRoot 'emulator.ps1') -Avd $Avd -Wait
    if ($LASTEXITCODE -ne 0) { throw 'эмулятор не поднялся' }
} else {
    Write-Host '=== 1. Эмулятор уже запущен ==='
}
$serial = Get-EmulatorSerial
if (-not $serial) { throw 'устройство не видно adb' }
Write-Host "устройство: $serial"

# --- 2. Пересборка apk ---
if (-not $SkipBuild) {
    Write-Host '=== 2. Пересборка apk ==='
    & (Join-Path $PSScriptRoot 'build.ps1')
    if ($LASTEXITCODE -ne 0) { throw 'сборка провалилась' }
} else {
    Write-Host '=== 2. Сборка пропущена (-SkipBuild) ==='
}

# Путь к apk - ASCII (короткое имя 8.3): adb не любит не-ASCII пути.
$apk = Join-Path $EmuRoot 'build\final.apk'
if (-not (Test-Path -LiteralPath $apk)) { throw "нет apk: $apk" }
Write-Host "apk: $apk ($((Get-Item -LiteralPath $apk).Length) б)"

# --- 3. Установка ---
Write-Host '=== 3. Установка в эмулятор ==='
$r = Invoke-Adb -s $serial install -r $apk
$r.Out | ForEach-Object { Write-Host $_ }
if ($r.Code -ne 0) { throw 'adb install провалился' }

# --- 4. Запуск ---
Write-Host '=== 4. Запуск приложения ==='
$r = Invoke-Adb -s $serial shell am force-stop com.lubyshev.shoppinglist
$r = Invoke-Adb -s $serial shell am start -n com.lubyshev.shoppinglist/.MainActivity
$r.Out | ForEach-Object { Write-Host $_ }
Start-Sleep -Seconds 2

Write-Host ''
Write-Host 'ГОТОВО: приложение запущено в эмуляторе.'
Write-Host "снимок экрана: & `"$EmuAdb`" -s $serial exec-out screencap -p > screenshot.png"
