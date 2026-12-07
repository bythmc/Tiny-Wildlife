$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$tools = Join-Path $root '.tools'
$jdkDir = Join-Path $tools 'jdk17'
$gradleVersion = '8.1.1'
$gradleDir = Join-Path $tools "gradle-$gradleVersion"
$log = Join-Path $root 'build.log'
$errores = Join-Path $root 'errores.txt'

New-Item -ItemType Directory -Force -Path $tools | Out-Null

if (-not (Test-Path (Join-Path $jdkDir 'bin\java.exe'))) {
    Write-Host 'Descargando JDK 17...'
    $zip = Join-Path $tools 'jdk17.zip'
    $tmp = Join-Path $tools 'jdk-extract'
    Invoke-WebRequest -Uri 'https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse' -OutFile $zip -UseBasicParsing
    if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
    Expand-Archive -Path $zip -DestinationPath $tmp -Force
    $inner = Get-ChildItem $tmp -Directory | Select-Object -First 1
    if (Test-Path $jdkDir) { Remove-Item $jdkDir -Recurse -Force }
    Move-Item $inner.FullName $jdkDir
    Remove-Item $tmp -Recurse -Force
    Remove-Item $zip -Force
}

if (-not (Test-Path (Join-Path $gradleDir 'bin\gradle.bat'))) {
    Write-Host "Descargando Gradle $gradleVersion..."
    $zip = Join-Path $tools "gradle-$gradleVersion-bin.zip"
    Invoke-WebRequest -Uri "https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip" -OutFile $zip -UseBasicParsing
    Expand-Archive -Path $zip -DestinationPath $tools -Force
    Remove-Item $zip -Force
}

$env:JAVA_HOME = $jdkDir
$env:PATH = "$jdkDir\bin;$env:PATH"

if (Test-Path $errores) { Remove-Item $errores -Force }
Set-Content -Path $log -Value '' -Encoding UTF8

# Con 2>&1 en PowerShell 5.1 las lineas de stderr llegan como ErrorRecord; ToString() devuelve la linea original.
$ErrorActionPreference = 'Continue'
& (Join-Path $gradleDir 'bin\gradle.bat') build --no-daemon --console=plain 2>&1 | ForEach-Object {
    $linea = $_.ToString()
    Write-Host $linea
    Add-Content -Path $log -Value $linea -Encoding UTF8
}
$codigo = $LASTEXITCODE
$ErrorActionPreference = 'Stop'

if ($codigo -ne 0) {
    $lineas = Get-Content $log
    $primero = $null
    for ($i = 0; $i -lt $lineas.Count; $i++) {
        if ($lineas[$i] -match 'error:') { $primero = $i; break }
    }
    if ($null -ne $primero) {
        $desde = [Math]::Max(0, $primero - 2)
        $salida = $lineas[$desde..($lineas.Count - 1)] | Select-Object -First 300
    } else {
        $salida = $lineas | Select-Object -Last 80
    }
    $salida | Set-Content -Path $errores -Encoding UTF8
}

exit $codigo
