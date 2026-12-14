$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$classes = Join-Path $root 'build/classes'
$driver = Join-Path $root 'lib/postgresql-42.7.15.jar'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$files = Get-ChildItem (Join-Path $root 'src/main/java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName }
& javac --release 21 -encoding UTF-8 -cp $driver -d $classes @files
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
& java '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -cp "$classes$([IO.Path]::PathSeparator)$driver" ru.mirea.practice.pool.app.Main @args
exit $LASTEXITCODE
