
FROM eclipse-temurin:21-jdk

WORKDIR /app

# Copy Java source files and JDBC driver
COPY practical/ ./practical/

# Compile the application
RUN mkdir -p classes && \
    javac -cp practical/lib/postgresql-42.7.15.jar \
    -d classes \
    practical/Main.java \
    practical/DBConnection.java

# Run the application
CMD ["java", "-cp", "classes:practical/lib/postgresql-42.7.15.jar", "practical.Main"]
