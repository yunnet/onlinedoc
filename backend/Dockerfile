FROM eclipse-temurin:17-jre-alpine

RUN ln -sf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && addgroup -S spring && adduser -S spring -G spring

ENV LANG C.UTF-8
ENV LC_ALL C.UTF-8

WORKDIR /app
COPY target/*.jar app.jar

RUN chown -R spring:spring /app

USER spring:spring

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD wget -q --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
