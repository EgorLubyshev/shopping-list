# Сборка «Список покупок» — свой пайплайн на build-tools 34.0.0 (aapt2 + javac + d8 + zipalign + apksigner).
# Запуск: powershell -NoProfile -ExecutionPolicy Bypass -File build.ps1
#
# Все пути к aapt2/d8/zipalign/apksigner заданы ОТНОСИТЕЛЬНЫМИ: в пути проекта есть
# кириллица, а нативные утилиты Android SDK не умеют такие пути.

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Set-Location $PSScriptRoot

$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
$env:GRADLE_USER_HOME = 'android\.gradle-home'

$bt = 'android\sdk\build-tools\34.0.0'
$platform = 'android\sdk\platforms\android-34\android.jar'
$src = 'app\src\main'
$build = 'build'
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
$javac = Join-Path $env:JAVA_HOME 'bin\javac.exe'
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$jdbc = ((Get-ChildItem 'tools\lib' -Filter *.jar | ForEach-Object { $_.FullName }) -join ';')

# Ключ подписи и пароли лежат в android\keystore.properties — этот файл вне git,
# поэтому пароль от ключа в репозиторий не попадает.
$keystoreProps = 'android\keystore.properties'
if (-not (Test-Path -LiteralPath $keystoreProps)) {
    throw 'Нет android\keystore.properties: укажите keystore, alias, storepass и keypass'
}
$props = @{}
Get-Content -LiteralPath $keystoreProps | ForEach-Object {
    if ($_ -match '^\s*([^#=\s][^=]*?)\s*=\s*(.*?)\s*$') { $props[$matches[1].Trim()] = $matches[2] }
}
$keystore = $props['keystore']
$ksAlias  = $props['alias']
$ksPass   = $props['storepass']
$keyPass  = $props['keypass']
if (-not $keystore -or -not $ksAlias -or -not $ksPass) { throw 'В android\keystore.properties не хватает keystore, alias или storepass' }
if (-not $keyPass) { $keyPass = $ksPass }

foreach ($d in @($build, "$build\classes", "$build\gen", "$build\tools", "$build\testclasses", 'android\keystore')) {
    New-Item -ItemType Directory -Force -Path $d | Out-Null
}

function Run($exe, [string[]]$arguments, [string]$label) {
    Write-Host "--- $label ---"
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) { throw "$label failed (exit $LASTEXITCODE)" }
}

Write-Host '=== 1. Иконка ==='
Run $javac @('-encoding','UTF-8','-d',"$build\tools",'tools\Icons.java') 'javac Icons'
Run $java @('-cp',"$build\tools",'Icons',"$src\res") 'генерация иконок'

Write-Host '=== 2. Проверка хранилища в JVM (настоящий SQLite) ==='
$coreNames = @('Db.java','Schema.java','Category.java','Item.java','Product.java','Row.java','Fmt.java','Repo.java','RowBuilder.java','CardShot.java','DragRules.java','ReorderRules.java','SwipeRules.java','Migrations.java')
$coreSrc = @(Get-ChildItem -Filter *.java "$src\java\com\lubyshev\shoppinglist" | Where-Object { $coreNames -contains $_.Name } | ForEach-Object { $_.FullName })
$testSrc = @(Get-ChildItem -Recurse -Filter *.java 'tools\test\java' | ForEach-Object { $_.FullName })
& $javac -encoding UTF-8 -cp $jdbc -d "$build\testclasses" ($coreSrc + $testSrc)
if ($LASTEXITCODE -ne 0) { throw 'javac test failed' }
& $java "-cp" ("$build\testclasses;$jdbc") 'com.lubyshev.shoppinglist.RepoTest'
if ($LASTEXITCODE -ne 0) { throw 'JVM-тест хранилища провален' }

Write-Host '=== 3. Ресурсы ==='
Run "$bt\aapt2.exe" @('compile','--dir',"$src\res",'-o',"$build\compiled.zip") 'aapt2 compile'
Run "$bt\aapt2.exe" @('link','-o',"$build\unsigned.apk",'-I',$platform,'--manifest',"$src\AndroidManifest.xml",'--java',"$build\gen",'--min-sdk-version','21','--target-sdk-version','34',"$build\compiled.zip") 'aapt2 link'

Write-Host '=== 4. Java -> classes.dex ==='
$allSrc = @(Get-ChildItem -Recurse -Filter *.java "$src\java" | ForEach-Object { $_.FullName }) + @(Get-ChildItem -Recurse -Filter *.java "$build\gen" | ForEach-Object { $_.FullName })
# android.jar кладём в classpath, а не в bootclasspath: в android.jar заглушки
# java.lang.invoke.LambdaMetafactory без методов, и javac не может собрать лямбды.
& $javac -encoding UTF-8 -source 8 -target 8 -nowarn -cp $platform -d "$build\classes" $allSrc
if ($LASTEXITCODE -ne 0) { throw 'javac app failed' }

$classFiles = @()
foreach ($f in $allSrc) {
    $base = [System.IO.Path]::GetFileNameWithoutExtension($f)
    $dir = "$build\classes\com\lubyshev\shoppinglist"
    $main = "$dir\$base.class"
    if (Test-Path $main) {
        $classFiles += $main
        $classFiles += @(Get-ChildItem -Path $dir -Filter "$base`$*.class" -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
    }
}

$dexDir = "$build\dex"
$i = 1
while (Test-Path $dexDir) { $i++; $dexDir = "$build\dex$i" }
New-Item -ItemType Directory -Force -Path $dexDir | Out-Null
$d8Args = @('-cp',"$bt\lib\d8.jar",'com.android.tools.r8.D8','--min-api','21','--lib',$platform,'--output',$dexDir) + @($classFiles | ForEach-Object { $_ })
Run $java $d8Args 'd8'
if (-not (Test-Path "$dexDir\classes.dex")) { throw 'd8 не создал classes.dex' }

Write-Host '=== 5. classes.dex в apk ==='
$apk = "$build\unsigned.apk"
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open($apk, [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $old = $zip.GetEntry('classes.dex')
    if ($old) { $old.Delete() }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$dexDir\classes.dex", 'classes.dex') | Out-Null
} finally { $zip.Dispose() }

Write-Host '=== 6. Выравнивание и подпись ==='
Run "$bt\zipalign.exe" @('-f','-p','4',$apk,"$build\aligned.apk") 'zipalign'

if (-not (Test-Path $keystore)) {
    Write-Host 'генерирую keystore'
    & $keytool -genkeypair -v -keystore $keystore -alias $ksAlias -keyalg RSA -keysize 2048 -validity 10000 -storepass $ksPass -keypass $keyPass -dname 'CN=Shopping List, OU=Personal, O=Personal, L=Moscow, ST=Moscow, C=RU'
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }
}

Run "$bt\apksigner.bat" @('sign','--ks',$keystore,'--ks-key-alias',$ksAlias,'--ks-pass',('pass:' + $ksPass),'--key-pass',('pass:' + $keyPass),'--out',"$build\final.apk","$build\aligned.apk") 'apksigner sign'

Write-Host '=== 7. Итоговый файл с кириллическим именем ==='
$outApk = 'Список покупок.apk'
Copy-Item -LiteralPath "$build\final.apk" -Destination $outApk -Force
$h1 = (Get-FileHash -LiteralPath "$build\final.apk" -Algorithm SHA256).Hash
$h2 = (Get-FileHash -LiteralPath $outApk -Algorithm SHA256).Hash
if ($h1 -ne $h2) { throw 'копия apk отличается по хэшу' }
Write-Host "SHA256: $h2"

Write-Host '=== 8. Проверка ==='
& "$bt\aapt.exe" dump badging "$build\final.apk"
& "$bt\apksigner.bat" verify --print-certs "$build\final.apk"
Get-Item -LiteralPath $outApk | Select-Object Name,Length,LastWriteTime | Format-List
Write-Host "ГОТОВО: $outApk"
