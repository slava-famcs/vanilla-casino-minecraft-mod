param([string]$Jdk=$env:JAVA_HOME,[switch]$TestServer)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if (!$Jdk) { $Jdk=(Get-Item (Get-Command javac).Source).Directory.Parent.FullName }
$Jdk=(Resolve-Path $Jdk).Path
$hash='7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425'
New-Item .local,build -ItemType Directory -Force | Out-Null
if (!(Test-Path .local/paper.jar)) {
    Invoke-WebRequest "https://fill-data.papermc.io/v1/objects/$hash/paper-26.3-277.jar" -OutFile .local/paper.jar
}
if ((Get-FileHash .local/paper.jar).Hash -ne $hash) { throw 'Paper SHA-256 mismatch' }
if (!(Test-Path .local/libraries/io/papermc/paper/paper-api/26.3.build.277-stable/*.jar)) {
    Push-Location .local
    try {
        & "$Jdk/bin/java" -jar paper.jar --version
        if ($LASTEXITCODE) {throw 'Paper bootstrap failed'}
    } finally {Pop-Location}
}
$cp=(Get-ChildItem .local/libraries -Recurse -Filter *.jar).FullName -join ';'
$classes="build/classes-$([guid]::NewGuid())"
New-Item $classes -ItemType Directory | Out-Null
$sources=(Get-ChildItem src -Recurse -Filter *.java).FullName
if ($TestServer) {$sources+= (Get-ChildItem tests -Filter *.java).FullName}
& "$Jdk/bin/javac" --release 25 -encoding UTF-8 -proc:none -cp $cp -d $classes $sources
if ($LASTEXITCODE) {throw 'Compilation failed'}
$output=if ($TestServer) {'.local/plugins/VanillaCasino.jar'} else {'build/VanillaCasino.jar'}
if ($TestServer) {
    New-Item .local/plugins -ItemType Directory -Force | Out-Null
    (Get-Content plugin.yml -Raw).Replace('casino.Casino','casino.Smoke') | Set-Content "$classes/plugin.yml" -Encoding utf8
} else {Copy-Item plugin.yml "$classes/plugin.yml"}
& "$Jdk/bin/jar" --create --file $output -C $classes . pivots settings.yml
if ($LASTEXITCODE) {throw 'Packaging failed'}
Write-Output $output



