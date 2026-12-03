# member-api 이미지. 빌드 컨텍스트는 member-api/ 디렉터리다.
#   docker build -t member-api:local -f infra/Dockerfile .
# 로컬에 JDK 가 없어도 되도록 컨테이너 안에서 Gradle 로 빌드한다.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
# 의존성만 먼저 받아 레이어 캐시를 살린다.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon -q dependencies > /dev/null
COPY src/main src/main
COPY infra/db infra/db
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon -q bootJar

FROM eclipse-temurin:25-jre
WORKDIR /app
ENV TZ=UTC
# 로그 디렉터리는 호스트에 마운트하며, 어떤 uid 로 실행해도 쓸 수 있게 한다.
RUN mkdir -p /app/logs && chmod 1777 /app/logs
COPY --from=build /workspace/build/libs/app.jar app.jar
USER 1000:1000
EXPOSE 8080
# 이미지에 curl 이 없으므로 bash 의 /dev/tcp 로 health 를 확인한다.
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --start-interval=1s --retries=3 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /actuator/health HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n" >&3 && grep -q "\"status\":\"UP\"" <&3'
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Duser.timezone=UTC", "-jar", "/app/app.jar"]
