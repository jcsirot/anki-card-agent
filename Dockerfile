# Simple packaging stage — JAR is pre-built by deploy.sh before docker build.
# This avoids running Maven inside Docker under QEMU emulation (Apple Silicon).
FROM eclipse-temurin:21-jre-jammy
WORKDIR /deployment
COPY target/quarkus-app/lib/ /deployment/lib/
COPY target/quarkus-app/*.jar /deployment/
COPY target/quarkus-app/app/ /deployment/app/
COPY target/quarkus-app/quarkus/ /deployment/quarkus/

EXPOSE 8080
USER 1001

ENTRYPOINT ["java", \
  "-Djava.util.logging.manager=org.jboss.logmanager.LogManager", \
  "-jar", "/deployment/quarkus-run.jar"]
