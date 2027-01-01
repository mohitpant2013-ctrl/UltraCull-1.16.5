@echo off
setlocal
cd /d "%~dp0.."
if not exist build\verification mkdir build\verification
javac -source 8 -target 8 -d build\verification src\main\java\dev\mohit\ultracull\VoxelRayTracer.java src\main\java\dev\mohit\ultracull\ProgressiveChunkUploads.java src\main\java\dev\mohit\ultracull\WorkerCountMath.java src\main\java\dev\mohit\ultracull\VerticalSectionWindowMath.java verification\VoxelRayTracerSmokeTest.java
if errorlevel 1 exit /b 1
java -cp build\verification dev.mohit.ultracull.VoxelRayTracerSmokeTest
