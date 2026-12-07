$ErrorActionPreference = 'Stop'
$jdk = 'C:\Users\Administrator\.jdks\temurin-8'
$javac = Join-Path $jdk 'bin\javac.exe'
$jarTool = Join-Path $jdk 'bin\jar.exe'
if (-not (Test-Path $javac)) { throw "JDK8 not found: $jdk" }

Write-Host '[1/4] compile'
if (Test-Path 'out\classes') { Remove-Item -Recurse -Force 'out\classes' }
New-Item -ItemType Directory -Force -Path 'out\classes' | Out-Null
$files = Get-ChildItem -Recurse -Filter *.java 'src' | ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -source 1.8 -target 1.8 -nowarn -cp 'lib\CatServer.jar' -d 'out\classes' $files
if ($LASTEXITCODE -ne 0) { throw 'compile failed' }

Write-Host '[2/4] unit tests'
New-Item -ItemType Directory -Force -Path 'out\test' | Out-Null
& $javac -encoding UTF-8 -source 1.8 -target 1.8 -nowarn -cp 'out\classes;lib\CatServer.jar' -d 'out\test' 'test\EngineTest.java'
& $javac -encoding UTF-8 -source 1.8 -target 1.8 -nowarn -d 'out\test' 'test\stub\org\apache\commons\lang\Validate.java'
& (Join-Path $jdk 'bin\java.exe') "-Dfile.encoding=UTF-8" -cp 'out\test;out\classes;lib\CatServer.jar' EngineTest
if ($LASTEXITCODE -ne 0) { throw 'unit tests failed' }

Write-Host '[3/4] package'
if (Test-Path 'out\jar') { Remove-Item -Recurse -Force 'out\jar' }
New-Item -ItemType Directory -Force -Path 'out\jar' | Out-Null
Copy-Item -Recurse 'out\classes\*' 'out\jar\'
Copy-Item 'resources\plugin.yml','resources\config.yml' 'out\jar\' -Force
$out = Join-Path (Get-Location).Path 'SlashBladeCleaner-1.0.0.jar'
if (Test-Path $out) { Remove-Item $out -Force }
& $jarTool cf $out -C 'out\jar' .

Write-Host "[4/4] done: $out"
