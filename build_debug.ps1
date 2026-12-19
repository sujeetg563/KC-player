# KC Player - Debug APK Build Script
$env:JAVA_HOME  = "C:\Program Files\Java\jdk-23"
$env:ANDROID_HOME = "C:\Android"
$env:PATH = "C:\Program Files\Java\jdk-23\bin;C:\Android\cmdline-tools\latest\bin;C:\Android\platform-tools;" + $env:PATH

Set-Location "C:\Users\SE Sujeet\Documents\kc-player-1.0.0"

Write-Host "=== Environment ===" -ForegroundColor Cyan
Write-Host "JAVA_HOME  : $env:JAVA_HOME"
Write-Host "ANDROID_HOME: $env:ANDROID_HOME"
java -version 2>&1

Write-Host "`n=== Starting assembleDebug ===" -ForegroundColor Cyan
.\gradlew.bat assembleDebug --no-daemon 2>&1

Write-Host "`n=== Checking for APK ===" -ForegroundColor Cyan
$apk = Get-ChildItem -Path "app\build\outputs\apk\debug" -Filter "*.apk" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($apk) {
    Write-Host "SUCCESS! APK: $($apk.FullName)" -ForegroundColor Green
    Write-Host "Size: $([math]::Round($apk.Length/1MB,2)) MB"
} else {
    Write-Host "APK not found - build may have failed." -ForegroundColor Red
}
