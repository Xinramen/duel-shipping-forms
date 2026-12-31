# Run from a clean main checkout after committing a higher version.txt.
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $branch = git branch --show-current
    if ($branch -ne 'main' -or (git status --porcelain)) {
        throw 'Commit your changes on main before publishing.'
    }
    if (-not $env:SIGNING_KEYSTORE -or -not $env:SIGNING_PASSWORD) {
        $keyFolder = Join-Path (Split-Path $PSScriptRoot) 'signing'
        $env:SIGNING_KEYSTORE = (Resolve-Path (Join-Path $keyFolder 'shipping.p12')).Path
        $protected = Get-Content (Join-Path $keyFolder 'password.dpapi') | ConvertTo-SecureString
        $env:SIGNING_PASSWORD = [Net.NetworkCredential]::new('', $protected).Password
    }
    python build.py
    if ($LASTEXITCODE) { throw 'APK build failed.' }
    $version = (Get-Content version.txt -Raw).Trim()
    $commit = git rev-parse HEAD
    git push origin main
    if ($LASTEXITCODE) { throw 'Source push failed.' }
    gh release create "v$version" build/DuelShippingForms.apk --repo Xinramen/duel-shipping-forms --target $commit --title "Duel Shipping Forms $version" --generate-notes
    if ($LASTEXITCODE) { throw 'Release creation failed. Check whether this version already exists.' }
} finally {
    Pop-Location
}
