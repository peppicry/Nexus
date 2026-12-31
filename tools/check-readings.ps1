param([Parameter(Mandatory)][int]$Transport)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$classes=Join-Path $root 'app\build\intermediates\built_in_kotlinc\debug\compileDebugKotlin\classes'
if (!(Test-Path -LiteralPath (Join-Path $classes 'app\nexus\access\Parser.class'))) {throw 'Compile debug first'}
$modules=Join-Path $HOME '.gradle\caches\modules-2\files-2.1'
$stdlib=Get-ChildItem (Join-Path $modules 'org.jetbrains.kotlin\kotlin-stdlib\2.4.21') -Recurse -Filter 'kotlin-stdlib-2.4.21.jar' | Select-Object -First 1
$json=Get-ChildItem (Join-Path $modules 'org.json\json\20240303') -Recurse -Filter 'json-20240303.jar' | Select-Object -First 1
$java=Join-Path $env:JAVA_HOME 'bin\java.exe'
& $java -cp "$classes;$($stdlib.FullName);$($json.FullName)" (Join-Path $PSScriptRoot 'ReadCheck.java') $Transport
if ($LASTEXITCODE -ne 0) {throw 'ReadCheck failed'}
