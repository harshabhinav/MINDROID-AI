# Creates MINDROID's release signing key. Run it yourself, once, on your own PC:
#
#     powershell -ExecutionPolicy Bypass -File scripts\create-release-key.ps1
#
# The key and its passwords are stored in %USERPROFILE%\.mindroid-keys (outside the project and
# outside OneDrive), so they are never committed, uploaded or synced. KEEP A BACKUP of that folder
# somewhere safe and private: if the key is lost, updates to the released app can never be
# installed over it again.
$ErrorActionPreference = "Stop"

$keyDir = Join-Path $env:USERPROFILE ".mindroid-keys"
$keystore = Join-Path $keyDir "mindroid-release.jks"
$properties = Join-Path $keyDir "keystore.properties"
if (Test-Path $keystore) {
    Write-Host "A release key already exists at $keystore. Nothing was changed."
    exit 0
}

$keytool = Join-Path $env:USERPROFILE ".jdks\jdk-21.0.13.1+2\bin\keytool.exe"
if (-not (Test-Path $keytool)) { $keytool = "keytool" }

New-Item -ItemType Directory -Force $keyDir | Out-Null

$secure = Read-Host "Choose a password for the key (at least 8 characters)" -AsSecureString
$password = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
if ($password.Length -lt 8) { throw "The password must be at least 8 characters." }
$name = Read-Host "Your name or organisation, as it should appear in the certificate"

# The password is passed through environment variables, not the command line, so it does not
# appear in the process list.
$env:MINDROID_KEY_PASSWORD = $password
& $keytool -genkeypair -v `
    -keystore $keystore -storetype PKCS12 `
    -alias mindroid -keyalg RSA -keysize 4096 -validity 10000 `
    -storepass:env MINDROID_KEY_PASSWORD -keypass:env MINDROID_KEY_PASSWORD `
    -dname "CN=$name, O=MINDROID AI"
Remove-Item Env:\MINDROID_KEY_PASSWORD

@"
storeFile=$($keystore.Replace('\', '/'))
storePassword=$password
keyAlias=mindroid
keyPassword=$password
"@ | Set-Content -Encoding ascii $properties

Write-Host ""
Write-Host "Release key created:  $keystore"
Write-Host "Gradle settings:      $properties"
Write-Host "Back up the folder $keyDir somewhere safe and private. Never share it."
