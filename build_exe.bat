@echo off
setlocal enabledelayedexpansion

set PROYECTO=Compilador Timotomata - Generador de Ejecutable (.exe)
set JAVAFX_VER=23.0.2
if not defined LOCALAPPDATA set "LOCALAPPDATA=%TEMP%"
set "CACHE_DIR=%LOCALAPPDATA%\Timotomata"
set "JAVAFX_ZIP=%CACHE_DIR%\javafx-sdk-%JAVAFX_VER%.zip"
set "JAVAFX_DIR=%CACHE_DIR%\javafx-sdk-%JAVAFX_VER%"
set "RICH_DIR=%CACHE_DIR%\richtextfx"
set "RICH_CP=%RICH_DIR%\*"
set "SRC_DIR=%~dp0src"
set "OUT_DIR=%CACHE_DIR%\out"
set "DIST_DIR=%~dp0dist"

if not exist "%CACHE_DIR%\" mkdir "%CACHE_DIR%"

echo ===== %PROYECTO% =====
echo.

REM ===============================================================
REM  1. DETECTAR JDK
REM ===============================================================

set JAVAC_CMD=
set JAVA_CMD=

REM Opcion A: JAVA_HOME
if defined JAVA_HOME (
    if exist "!JAVA_HOME!\bin\javac.exe" (
        set JAVAC_CMD="!JAVA_HOME!\bin\javac"
        set JAVA_CMD="!JAVA_HOME!\bin\java"
        goto :jdk_found
    )
)

REM Opcion B: Buscar en PATH
for /f "tokens=*" %%i in ('where javac 2^>nul') do (
    set JAVAC_CMD="%%i"
    for %%f in ("%%i") do set JAVA_DIR=%%~dpf
    set JAVA_CMD="!JAVA_DIR!java"
    goto :jdk_found
)

REM Opcion C: Buscar en Program Files
for /f "tokens=*" %%i in ('dir /b /ad "C:\Program Files\Java\jdk*" 2^>nul') do (
    if exist "C:\Program Files\Java\%%i\bin\javac.exe" (
        set JAVAC_CMD="C:\Program Files\Java\%%i\bin\javac"
        set JAVA_CMD="C:\Program Files\Java\%%i\bin\java"
        goto :jdk_found
    )
)

REM Opcion D: Eclipse Temurin instalado con winget
for /f "tokens=*" %%i in ('dir /b /ad "C:\Program Files\Eclipse Adoptium\jdk*" 2^>nul') do (
    if exist "C:\Program Files\Eclipse Adoptium\%%i\bin\javac.exe" (
        set JAVAC_CMD="C:\Program Files\Eclipse Adoptium\%%i\bin\javac"
        set JAVA_CMD="C:\Program Files\Eclipse Adoptium\%%i\bin\java"
        goto :jdk_found
    )
)

echo [ERROR] No se encontro JDK 17+ instalado.
echo.
echo Para instalar JDK:
echo   1. Ve a https://adoptium.net/
echo   2. Descarga el instalador para Windows
echo   3. Ejecutalo y marca "Add to PATH"
echo.
pause
exit /b 1

:jdk_found
for %%f in (%JAVA_CMD%) do set "JAVA_BIN=%%~dpf"
if not exist "%JAVA_BIN%jpackage.exe" (
    echo [ERROR] El JDK detectado no incluye jpackage.exe: "%JAVA_BIN%"
    pause
    exit /b 1
)
echo [1/4] JDK detectado: %JAVAC_CMD%
echo       javac, jar y jpackage disponibles.
echo.

REM ===============================================================
REM  2. VERIFICAR / DESCARGAR JAVAFX Y RICHTEXTFX
REM ===============================================================

if exist "%JAVAFX_DIR%\lib\javafx.controls.jar" goto javafx_ready

echo [2/4] Descargando JavaFX SDK %JAVAFX_VER%...
echo      (Esto solo ocurre la primera vez)
echo.

set DOWNLOAD_URL=https://download2.gluonhq.com/openjfx/%JAVAFX_VER%/openjfx-%JAVAFX_VER%_windows-x64_bin-sdk.zip
set "TIMOTOMATA_FX_URL=!DOWNLOAD_URL!"
set "TIMOTOMATA_FX_ZIP=!JAVAFX_ZIP!"
set "TIMOTOMATA_CACHE=!CACHE_DIR!"
powershell -NoProfile -Command "$ErrorActionPreference = 'Stop'; Invoke-WebRequest -Uri $env:TIMOTOMATA_FX_URL -OutFile $env:TIMOTOMATA_FX_ZIP -UseBasicParsing"
if errorlevel 1 goto javafx_download_error

echo      Extrayendo...
powershell -NoProfile -Command "$ErrorActionPreference = 'Stop'; Expand-Archive -LiteralPath $env:TIMOTOMATA_FX_ZIP -DestinationPath $env:TIMOTOMATA_CACHE -Force"
if not exist "%JAVAFX_DIR%\lib\javafx.controls.jar" goto javafx_extract_error
echo [OK] JavaFX SDK listo.

:javafx_ready
echo [2/4] JavaFX SDK %JAVAFX_VER% encontrado.

if exist "%RICH_DIR%\richtextfx.jar" if exist "%RICH_DIR%\reactfx.jar" if exist "%RICH_DIR%\undofx.jar" if exist "%RICH_DIR%\flowless.jar" if exist "%RICH_DIR%\wellbehavedfx.jar" goto richtext_ready

echo [2B/4] Descargando RichTextFX...
if not exist "%RICH_DIR%\" mkdir "%RICH_DIR%"
set "TIMOTOMATA_RICH_DIR=!RICH_DIR!"
set "TIMOTOMATA_RICH_BASE=https://repo.maven.apache.org/maven2"
powershell -NoProfile -Command "$ErrorActionPreference = 'Stop'; $base=$env:TIMOTOMATA_RICH_BASE; $dir=$env:TIMOTOMATA_RICH_DIR; $items=@{'richtextfx'='org/fxmisc/richtext/richtextfx/0.11.2/richtextfx-0.11.2.jar'; 'reactfx'='org/reactfx/reactfx/2.0-M5/reactfx-2.0-M5.jar'; 'undofx'='org/fxmisc/undo/undofx/2.1.1/undofx-2.1.1.jar'; 'flowless'='org/fxmisc/flowless/flowless/0.7.2/flowless-0.7.2.jar'; 'wellbehavedfx'='org/fxmisc/wellbehaved/wellbehavedfx/0.3.3/wellbehavedfx-0.3.3.jar'}; foreach($name in $items.Keys) { Invoke-WebRequest -Uri ($base + '/' + $items[$name]) -OutFile (Join-Path $dir ($name + '.jar')) -UseBasicParsing -ErrorAction Stop }"
if errorlevel 1 goto richtext_error

:richtext_ready
echo [2B/4] RichTextFX disponible.
echo.

REM ===============================================================
REM  3. COMPILAR CODIGO FUENTE ACTUALIZADO
REM ===============================================================

echo [3/4] Compilando codigo fuente...

if exist "%OUT_DIR%" rmdir /S /Q "%OUT_DIR%"
mkdir "%OUT_DIR%\timotomata\ui"
copy /Y "%SRC_DIR%\timotomata\ui\estilos.css" "%OUT_DIR%\timotomata\ui\estilos.css" >nul 2>&1
copy /Y "%SRC_DIR%\timotomata\ui\*.png" "%OUT_DIR%\timotomata\ui\" >nul 2>&1

set MODULES=--module-path "%JAVAFX_DIR%/lib" --add-modules javafx.controls,javafx.graphics

set "SOURCE_FILES="
for /r "%SRC_DIR%" %%f in (*.java) do set "SOURCE_FILES=!SOURCE_FILES! "%%f""

if not defined SOURCE_FILES (
    echo [ERROR] No se encontraron archivos fuente Java en "%SRC_DIR%".
    pause
    exit /b 1
)

%JAVAC_CMD% -encoding UTF-8 %MODULES% -cp "%RICH_CP%" -d "%OUT_DIR%" !SOURCE_FILES! 2>&1

if errorlevel 1 (
    echo.
    echo [ERROR] Compilacion fallida. No se genero el .exe.
    pause
    exit /b 1
)

echo [OK] Compilacion exitosa.
echo.

REM ===============================================================
REM  4. EMPAQUETAR Y GENERAR Timotomata.exe
REM ===============================================================

echo [4/4] Generando Timotomata.exe actualizado...

set "PKG_DIR=%CACHE_DIR%\package"
set "PKG_INPUT=%PKG_DIR%\input"
set "APP_IMAGE=%DIST_DIR%\Timotomata"
set "APP_OLD=%DIST_DIR%\Timotomata_old"

if exist "%APP_OLD%" rmdir /S /Q "%APP_OLD%" >nul 2>&1
if exist "%APP_IMAGE%" (
    move /Y "%APP_IMAGE%" "%APP_OLD%" >nul 2>&1
    if exist "%APP_IMAGE%" goto package_locked
    rmdir /S /Q "%APP_OLD%" >nul 2>&1
)

if exist "%PKG_DIR%" rmdir /S /Q "%PKG_DIR%"
mkdir "%PKG_INPUT%"

REM Copiar dependencias de RichTextFX junto al JAR principal
copy /Y "%RICH_DIR%\*.jar" "%PKG_INPUT%\" >nul 2>&1

> "%PKG_DIR%\MANIFEST.MF" echo Main-Class: timotomata.ui.MainApp
>> "%PKG_DIR%\MANIFEST.MF" echo Class-Path: richtextfx.jar reactfx.jar undofx.jar flowless.jar wellbehavedfx.jar

"%JAVA_BIN%jar.exe" --create --file "%PKG_INPUT%\Timotomata.jar" --manifest "%PKG_DIR%\MANIFEST.MF" -C "%OUT_DIR%" . >nul 2>&1
if errorlevel 1 goto package_error

"%JAVA_BIN%jpackage.exe" --type app-image --name Timotomata --dest "%DIST_DIR%" --input "%PKG_INPUT%" --main-jar Timotomata.jar --main-class timotomata.ui.MainApp --module-path "%JAVA_BIN%..\jmods;%JAVAFX_DIR%\lib" --add-modules java.base,java.desktop,javafx.controls,javafx.graphics --java-options "-Dfile.encoding=UTF-8" --java-options "--add-modules=javafx.controls,javafx.graphics" --app-version 1.0
if errorlevel 1 goto package_error

REM Copiar DLLs nativas de JavaFX al runtime empaquetado para que el .exe sea autonomo
copy /Y "%JAVAFX_DIR%\bin\*.dll" "%APP_IMAGE%\runtime\bin\" >nul 2>&1

echo.
echo [OK] Ejecutable generado exitosamente en:
echo      "%APP_IMAGE%\Timotomata.exe"
echo.
pause
exit /b 0

:package_locked
echo.
echo [ERROR] No se pudo actualizar Timotomata.exe porque esta en uso.
echo         Cierra Timotomata.exe y vuelve a ejecutar este script.
echo.
pause
exit /b 1

:package_error
echo.
echo [ERROR] Ocurrio un fallo al empaquetar Timotomata.exe con jpackage.
echo.
pause
exit /b 1

:javafx_download_error
echo.
echo [ERROR] No se pudo descargar JavaFX automaticamente.
echo Descargalo manualmente desde https://gluonhq.com/products/javafx/
echo y guardalo en: "%JAVAFX_ZIP%"
pause
exit /b 1

:javafx_extract_error
echo [ERROR] No se pudo extraer JavaFX.
pause
exit /b 1

:richtext_error
echo [ERROR] No se pudo descargar RichTextFX.
echo Revisa la conexion a internet y vuelve a ejecutar este script.
pause
exit /b 1
