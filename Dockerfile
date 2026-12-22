FROM mcr.microsoft.com/playwright/java:v1.49.0-jammy

WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline

COPY src/ src/
RUN ./mvnw -B test-compile

ENTRYPOINT ["./mvnw", "-B", "test", "-Pci"]
