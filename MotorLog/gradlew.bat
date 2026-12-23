@echo off
setlocal
set "WRAPPER=%~dp0gradle\wrapper\gradle-wrapper.jar"
set "JAVA=java"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
"%JAVA%" -classpath "%WRAPPER%" org.gradle.wrapper.GradleWrapperMain %*
