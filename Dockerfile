FROM eclipse-temurin:19-jdk

WORKDIR /app

# Copy necessary files
COPY out/artifacts/melodySearchBackend_jar/melodySearchBackend.jar /app/myapp.jar
COPY lib /app/lib

# Set environment variables for file paths
ENV FILE_BASE_PATH=/app/files

# Include all JARs in the lib folder along with the main JAR, start the server on port PORT
CMD ["java", "-cp", "/app/myapp.jar:/app/lib/*", "serverCode.HttpServer", "PORT"]
