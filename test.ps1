param([switch]$Database)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$classes = Join-Path $root 'build/test-classes'
$driver = Join-Path $root 'lib/postgresql-42.7.15.jar'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$mainFiles = Get-ChildItem (Join-Path $root 'src/main/java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
$testFiles = Get-ChildItem (Join-Path $root 'tests') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
$allFiles = @($mainFiles) + @($testFiles)
& javac --release 21 -encoding UTF-8 -cp $driver -d $classes $allFiles
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
& java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -ea -cp "$classes$([IO.Path]::PathSeparator)$driver" ru.mirea.practice.pool.PoolServiceTest
if ($LASTEXITCODE -ne 0) { throw 'Scenario tests failed.' }
if ($Database) {
    Push-Location $root
    try {
        & java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -ea -cp "$classes$([IO.Path]::PathSeparator)$driver" ru.mirea.practice.pool.DatabaseTest
        if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL tests failed.' }
    } finally { Pop-Location }
}
