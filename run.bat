@echo off
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac -encoding UTF-8 -sourcepath src\main\java -d out src\main\java\tn\himaya\Main.java
if errorlevel 1 pause & exit /b 1
xcopy /e /i /y src\main\resources out >nul
java -cp out tn.himaya.Main %*
